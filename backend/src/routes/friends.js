import { Router } from 'express';
import { collections } from '../db.js';
import { emitUserEvent } from '../syncEvents.js';

export const friendsRouter = Router();

const PRESENCE_TTL_MS = 3 * 60_000;

function friendPairId(a, b) {
  return [String(a), String(b)].sort().join(':');
}

function formatListeningStatus(raw, lastActiveAt = null) {
  const now = Date.now();
  if (raw && raw.isListening && raw.title && now - (raw.updatedAt || 0) <= PRESENCE_TTL_MS) {
    return {
      isListening: true,
      trackId: raw.trackId || null,
      title: raw.title,
      artist: raw.artist || '',
      album: raw.album || '',
      artworkUrl: raw.artworkUrl || '',
      updatedAt: raw.updatedAt || now,
    };
  }
  return {
    isListening: false,
    trackId: null,
    title: null,
    artist: null,
    album: null,
    artworkUrl: null,
    updatedAt: raw?.updatedAt || lastActiveAt || null,
  };
}

function publicUserCard(u) {
  if (!u) return null;
  return {
    uid: u._id,
    username: u.username || '',
    displayName: u.displayName || 'Harmonix Listener',
    avatarUrl: u.avatarUrl || '',
    lastActiveAt: u.lastActiveAt || null,
    listeningStatus: formatListeningStatus(u.listeningStatus, u.lastActiveAt),
  };
}

friendsRouter.get('/', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const rows = await collections
      .friends()
      .find({ $or: [{ fromUid: uid }, { toUid: uid }] })
      .sort({ updatedAt: -1 })
      .toArray();

    const otherUids = [...new Set(rows.map((r) => (r.fromUid === uid ? r.toUid : r.fromUid)))];

    // Single batch query instead of N+1 findOne calls
    const userDocs = otherUids.length
      ? await collections
          .users()
          .find(
            { _id: { $in: otherUids } },
            { projection: { username: 1, displayName: 1, avatarUrl: 1, lastActiveAt: 1, listeningStatus: 1, status: 1 } },
          )
          .toArray()
      : [];

    const userMap = new Map();
    for (const u of userDocs) {
      if (u && u.status !== 'suspended') {
        userMap.set(u._id, publicUserCard(u));
      }
    }

    const friends = [];
    const incomingRequests = [];
    const outgoingRequests = [];

    for (const r of rows) {
      const otherUid = r.fromUid === uid ? r.toUid : r.fromUid;
      const profile = userMap.get(otherUid);
      if (!profile) continue;
      if (r.status === 'accepted') {
        friends.push({ ...profile, since: r.updatedAt || r.createdAt });
      } else if (r.status === 'pending') {
        if (r.toUid === uid) {
          incomingRequests.push({ requestId: r._id, from: profile, createdAt: r.createdAt });
        } else {
          outgoingRequests.push({ requestId: r._id, to: profile, createdAt: r.createdAt });
        }
      }
    }

    res.json({ friends, incomingRequests, outgoingRequests });
  } catch (err) {
    next(err);
  }
});

friendsRouter.get('/search', async (req, res, next) => {
  try {
    const rawQ = String(req.query?.q || '').trim().toLowerCase();
    const strippedQ = rawQ.replace(/^@/, '');
    if (rawQ.length < 2 && strippedQ.length < 2) {
      return res.json({ users: [] });
    }
    const qPattern = strippedQ.length >= 2 ? strippedQ : rawQ;
    const regex = new RegExp(qPattern.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i');
    const rawRegex = rawQ !== qPattern ? new RegExp(rawQ.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i') : null;
    const matches = await collections
      .users()
      .find(
        {
          $or: [
            { username: { $regex: regex } },
            ...(rawRegex ? [{ username: { $regex: rawRegex } }] : []),
            { displayName: { $regex: regex } },
          ],
        },
        { projection: { username: 1, displayName: 1, avatarUrl: 1, lastActiveAt: 1, listeningStatus: 1, status: 1 } },
      )
      .limit(20)
      .toArray();

    res.json({
      users: matches
        .filter((u) => u._id !== req.user.uid && u.status !== 'suspended')
        .map(publicUserCard),
    });
  } catch (err) {
    next(err);
  }
});

friendsRouter.post('/request', async (req, res, next) => {
  try {
    const fromUid = req.user.uid;
    let { toUid, username } = req.body || {};

    let target = null;
    if (toUid) {
      target = await collections.users().findOne({ _id: String(toUid) });
    } else if (username) {
      const exactClean = String(username).trim().toLowerCase();
      target = await collections.users().findOne({ username: exactClean });
      if (!target && exactClean.startsWith('@')) {
        target = await collections.users().findOne({ username: exactClean.slice(1) });
      }
    }

    if (!target || target.status === 'suspended') {
      return res.status(404).json({ error: 'user_not_found', message: 'No user found with that username.' });
    }

    toUid = target._id;
    if (!toUid || toUid === fromUid) {
      return res.status(400).json({ error: 'invalid_target', message: 'You cannot add yourself as a friend.' });
    }

    const pairId = friendPairId(fromUid, toUid);
    const existing = await collections.friends().findOne({ _id: pairId });
    if (existing?.status === 'accepted') {
      return res.json({ ok: true, status: 'accepted', message: 'Already friends.' });
    }

    const now = Date.now();
    // Mutual request auto-accepts
    if (existing?.status === 'pending' && existing.fromUid === toUid && existing.toUid === fromUid) {
      await collections.friends().updateOne(
        { _id: pairId },
        { $set: { status: 'accepted', updatedAt: now } },
      );
      emitUserEvent(toUid, 'friend_accepted', { uid: fromUid, updatedAt: now });
      return res.json({ ok: true, requestId: pairId, status: 'accepted' });
    }

    if (existing?.status === 'pending' && existing.fromUid === fromUid) {
      return res.json({ ok: true, requestId: pairId, status: 'pending' });
    }

    await collections.friends().updateOne(
      { _id: pairId },
      {
        $set: {
          fromUid,
          toUid,
          status: 'pending',
          updatedAt: now,
        },
        $setOnInsert: { createdAt: now },
      },
      { upsert: true },
    );

    emitUserEvent(toUid, 'friend_request', { fromUid, createdAt: now });
    res.status(201).json({ ok: true, requestId: pairId, status: 'pending' });
  } catch (err) {
    next(err);
  }
});

friendsRouter.post('/respond', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const { requestId, fromUid, action } = req.body || {};
    const id = requestId || (fromUid ? friendPairId(uid, fromUid) : null);
    if (!id || !['accept', 'reject'].includes(action)) {
      return res.status(400).json({ error: 'invalid_request' });
    }

    const existing = await collections.friends().findOne({ _id: id });
    if (!existing || existing.toUid !== uid) {
      return res.status(404).json({ error: 'request_not_found' });
    }

    if (action === 'reject') {
      await collections.friends().deleteOne({ _id: id });
      return res.json({ ok: true, status: 'rejected' });
    }

    const now = Date.now();
    await collections.friends().updateOne(
      { _id: id },
      { $set: { status: 'accepted', updatedAt: now } },
    );
    emitUserEvent(existing.fromUid, 'friend_accepted', { uid, updatedAt: now });
    res.json({ ok: true, status: 'accepted' });
  } catch (err) {
    next(err);
  }
});

friendsRouter.delete('/:friendUid', async (req, res, next) => {
  try {
    const id = friendPairId(req.user.uid, req.params.friendUid);
    const result = await collections.friends().deleteOne({ _id: id });
    res.json({ deleted: result.deletedCount > 0 });
  } catch (err) {
    next(err);
  }
});
