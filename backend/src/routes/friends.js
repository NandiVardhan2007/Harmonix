import { Router } from 'express';
import { collections } from '../db.js';
import { emitUserEvent } from '../syncEvents.js';

export const friendsRouter = Router();

function friendPairId(a, b) {
  return [String(a), String(b)].sort().join(':');
}

function publicUserCard(u) {
  if (!u) return null;
  return {
    uid: u._id,
    username: u.username || '',
    displayName: u.displayName || 'Harmonix Listener',
    avatarUrl: u.avatarUrl || '',
    lastActiveAt: u.lastActiveAt || null,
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

    const otherUids = new Set();
    for (const r of rows) {
      otherUids.add(r.fromUid === uid ? r.toUid : r.fromUid);
    }

    const userDocs = await Promise.all(
      [...otherUids].map((id) => collections.users().findOne({ _id: id })),
    );
    const userMap = new Map(userDocs.filter(Boolean).map((u) => [u._id, publicUserCard(u)]));

    const friends = [];
    const incomingRequests = [];
    const outgoingRequests = [];

    for (const r of rows) {
      const otherUid = r.fromUid === uid ? r.toUid : r.fromUid;
      const profile = userMap.get(otherUid) || { uid: otherUid, username: '', displayName: 'User', avatarUrl: '' };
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
    const q = String(req.query?.q || '').trim().toLowerCase();
    if (q.length < 2) {
      return res.json({ users: [] });
    }
    const regex = new RegExp(q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i');
    const matches = await collections
      .users()
      .find({
        $or: [{ username: { $regex: regex } }, { displayName: { $regex: regex } }],
      })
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

    if (!toUid && username) {
      const target = await collections.users().findOne({ username: String(username).trim().toLowerCase() });
      if (!target) {
        return res.status(404).json({ error: 'user_not_found', message: 'No user found with that username.' });
      }
      toUid = target._id;
    }

    if (!toUid || toUid === fromUid) {
      return res.status(400).json({ error: 'invalid_target', message: 'Valid target user is required.' });
    }

    const pairId = friendPairId(fromUid, toUid);
    const existing = await collections.friends().findOne({ _id: pairId });
    if (existing?.status === 'accepted') {
      return res.json({ ok: true, status: 'accepted', message: 'Already friends.' });
    }

    const now = Date.now();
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
