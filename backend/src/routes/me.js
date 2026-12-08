import { Router } from 'express';
import { collections, isMongoConnected } from '../db.js';
import { getAuth, isFirebaseReady } from '../firebase.js';
import { sessionsRouter } from './sessions.js';
import { emitUserEvent, hasUserClients } from '../syncEvents.js';
import { deleteFromR2 } from '../r2.js';
import { invalidateAuthCaches } from '../middleware/auth.js';
import { isAllowlistedAdmin } from '../middleware/adminAuth.js';
import { fitAndScoreCandidates } from '../taste/tasteModel.js';

export const meRouter = Router();

const PRESENCE_TTL_MS = 3 * 60_000;
const uidLocks = new Map();

function withUidLock(uid, fn) {
  const prev = uidLocks.get(uid) || Promise.resolve();
  const next = prev.then(fn, fn);
  const tail = next.then(
    () => {
      if (uidLocks.get(uid) === tail) uidLocks.delete(uid);
    },
    () => {
      if (uidLocks.get(uid) === tail) uidLocks.delete(uid);
    },
  );
  uidLocks.set(uid, tail);
  return next;
}

// Active multi-device session tracking & remote revocation
meRouter.use('/sessions', sessionsRouter);

const USERNAME_REGEX = /^[a-z0-9.@]{3,24}$/;
const USERNAME_RULE_MESSAGE = 'Username must be 3-24 characters using only a-z, 0-9, . and @.';

function normalizeUsername(raw) {
  return String(raw || '').trim().toLowerCase();
}

function defaultUsername(email, name, uid) {
  const cleaned = normalizeUsername(name || (email ? email.split('@')[0] : '') || 'user')
    .replace(/[^a-z0-9.@]/g, '');
  const base = cleaned || 'user';
  const suffix =
    String(uid || '').replace(/[^a-z0-9]/gi, '').slice(-4).toLowerCase() ||
    String(Math.floor(1000 + Math.random() * 9000));
  return `${base.slice(0, 18)}.${suffix}`;
}

async function ensureUserDoc(reqUser) {
  const { uid, email, name, picture, provider } = reqUser;
  const users = collections.users();
  const existing = await users.findOne({ _id: uid });
  if (existing) return existing;

  const now = Date.now();
  for (let attempt = 0; attempt < 5; attempt++) {
    const candidateUsername =
      attempt === 0
        ? defaultUsername(email, name, uid)
        : `${defaultUsername(email, name, uid).slice(0, 18)}.${Math.floor(1000 + Math.random() * 9000)}`;
    try {
      await users.updateOne(
        { _id: uid },
        {
          $setOnInsert: {
            _id: uid,
            email: email || '',
            username: candidateUsername,
            displayName: name || (email ? email.split('@')[0] : 'Harmonix Listener'),
            avatarUrl: picture || '',
            avatarKey: '',
            country: '',
            prefs: {},
            settings: {},
            listeningStatus: null,
            role: isAllowlistedAdmin(uid, email) ? 'admin' : 'user',
            status: 'active',
            authProvider: provider || 'firebase',
            createdAt: now,
            updatedAt: now,
            lastActiveAt: now,
          },
        },
        { upsert: true },
      );
      return await users.findOne({ _id: uid });
    } catch (err) {
      if (err?.code === 11000 && attempt < 4) continue;
      throw err;
    }
  }
  return users.findOne({ _id: uid });
}

meRouter.get('/', async (req, res, next) => {
  try {
    const doc = await ensureUserDoc(req.user);
    res.json(doc);
  } catch (err) {
    next(err);
  }
});

meRouter.get('/profile', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const [userDoc, statsDoc, friendsCount, playlistsCount, likedDoc] = await Promise.all([
      ensureUserDoc(req.user),
      collections.userStats().findOne({ _id: uid }),
      collections.friends().countDocuments({
        $or: [{ fromUid: uid, status: 'accepted' }, { toUid: uid, status: 'accepted' }],
      }),
      collections.playlists().countDocuments({ uid }),
      collections.likedSongs().findOne({ _id: uid }),
    ]);

    res.json({
      user: userDoc,
      stats: statsDoc || {
        _id: uid,
        totalPlays: 0,
        totalListeningMs: 0,
        topArtists: [],
        topTracks: [],
        topGenres: [],
        dailyUsage: {},
        streakDays: 0,
        lastPlayedAt: null,
        updatedAt: 0,
      },
      friendsCount,
      playlistsCount,
      likedCount: Array.isArray(likedDoc?.tracks) ? likedDoc.tracks.length : 0,
    });
  } catch (err) {
    next(err);
  }
});

meRouter.get('/username-available', async (req, res, next) => {
  try {
    const username = normalizeUsername(req.query?.username);
    if (!USERNAME_REGEX.test(username)) {
      return res.json({ available: false, reason: USERNAME_RULE_MESSAGE });
    }
    const existing = await collections.users().findOne({ username });
    const available = !existing || existing._id === req.user.uid;
    res.json({ available, username });
  } catch (err) {
    next(err);
  }
});

meRouter.put('/', async (req, res, next) => {
  try {
    const { uid, email } = req.user;
    const { displayName, username, avatarUrl, country, prefs, settings } = req.body || {};
    const users = collections.users();
    const set = { updatedAt: Date.now(), lastActiveAt: Date.now() };
    if (email) set.email = email;
    if (typeof displayName === 'string') set.displayName = displayName.trim().slice(0, 80);
    if (typeof country === 'string') set.country = country.trim().slice(0, 64);
    if (typeof avatarUrl === 'string') set.avatarUrl = avatarUrl.trim().slice(0, 65_536);
    if (prefs && typeof prefs === 'object' && !Array.isArray(prefs)) set.prefs = prefs;
    if (settings && typeof settings === 'object' && !Array.isArray(settings)) set.settings = settings;

    if (typeof username === 'string') {
      const clean = normalizeUsername(username);
      if (!USERNAME_REGEX.test(clean)) {
        return res.status(400).json({
          error: 'invalid_username',
          message: USERNAME_RULE_MESSAGE,
        });
      }
      const taken = await users.findOne({ username: clean });
      if (taken && taken._id !== uid) {
        return res.status(409).json({
          error: 'username_taken',
          message: 'That username is already taken.',
        });
      }
      set.username = clean;
    }

    try {
      await users.updateOne({ _id: uid }, { $set: set }, { upsert: true });
    } catch (err) {
      if (err?.code === 11000) {
        return res.status(409).json({
          error: 'username_taken',
          message: 'That username is already taken.',
        });
      }
      throw err;
    }
    const updated = await users.findOne({ _id: uid });
    emitUserEvent(
      uid,
      'profile_updated',
      {
        username: updated?.username,
        displayName: updated?.displayName,
        avatarUrl: updated?.avatarUrl,
        prefs: updated?.prefs || {},
        settings: updated?.settings || {},
        updatedAt: set.updatedAt,
        sourceSessionId: req.sessionId || null,
      },
      req.sessionId || null,
    );
    res.json(updated);
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Live Listening Presence
// ---------------------------------------------------------------------------

meRouter.put('/presence', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const body = req.body || {};
    const isListening = Boolean(body.isListening ?? body.isPlaying);
    const now = Date.now();

    const listeningStatus = isListening && body.title
      ? {
          isListening: true,
          trackId: body.trackId ? String(body.trackId).slice(0, 128) : null,
          title: String(body.title).trim().slice(0, 200),
          artist: String(body.artist || '').trim().slice(0, 200),
          album: String(body.album || '').trim().slice(0, 200),
          artworkUrl: typeof body.artworkUrl === 'string' ? body.artworkUrl.trim().slice(0, 1024) : '',
          durationMs: Math.max(0, Number(body.durationMs) || 0),
          positionMs: Math.max(0, Number(body.positionMs) || 0),
          updatedAt: now,
          expiresAt: now + PRESENCE_TTL_MS,
        }
      : {
          isListening: false,
          trackId: null,
          title: null,
          artist: null,
          album: null,
          artworkUrl: null,
          durationMs: 0,
          positionMs: 0,
          updatedAt: now,
          expiresAt: now,
        };

    await collections.users().updateOne(
      { _id: uid },
      { $set: { listeningStatus, lastActiveAt: now, updatedAt: now } },
      { upsert: true },
    );

    const friendRows = await collections
      .friends()
      .find({
        status: 'accepted',
        $or: [{ fromUid: uid }, { toUid: uid }],
      })
      .toArray();

    for (const row of friendRows) {
      const friendUid = row.fromUid === uid ? row.toUid : row.fromUid;
      if (hasUserClients(friendUid)) {
        emitUserEvent(friendUid, 'friend_presence', { uid, listeningStatus });
      }
    }

    res.json({ ok: true, listeningStatus });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// User Settings
// ---------------------------------------------------------------------------

meRouter.get('/settings', async (req, res, next) => {
  try {
    const doc = await collections.users().findOne({ _id: req.user.uid });
    res.json({
      settings: doc?.settings || {},
      prefs: doc?.prefs || {},
      updatedAt: doc?.updatedAt || 0,
    });
  } catch (err) {
    next(err);
  }
});

meRouter.put('/settings', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const incoming = req.body?.settings && typeof req.body.settings === 'object' ? req.body.settings : req.body;
    if (!incoming || typeof incoming !== 'object' || Array.isArray(incoming)) {
      return res.status(400).json({ error: 'invalid_settings' });
    }
    const now = Date.now();
    await collections.users().updateOne(
      { _id: uid },
      { $set: { settings: incoming, updatedAt: now, lastActiveAt: now } },
      { upsert: true },
    );
    emitUserEvent(uid, 'settings_updated', { settings: incoming, updatedAt: now }, req.sessionId || null);
    res.json({ ok: true, settings: incoming, updatedAt: now });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Playlists (individual CRUD)
// ---------------------------------------------------------------------------

meRouter.get('/playlists', async (req, res, next) => {
  try {
    const items = await collections
      .playlists()
      .find({ uid: req.user.uid })
      .sort({ updatedAt: -1 })
      .toArray();
    res.json({ playlists: items });
  } catch (err) {
    next(err);
  }
});

meRouter.post('/playlists', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const { playlistId, name, description, coverUrl, tracks, isPublic } = req.body || {};
    if (!name || typeof name !== 'string') {
      return res.status(400).json({ error: 'missing_name', message: 'Playlist name is required.' });
    }
    const id = String(playlistId || `pl_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`).trim();
    const now = Date.now();
    const doc = {
      _id: `${uid}:${id}`,
      uid,
      playlistId: id,
      name: name.trim().slice(0, 120),
      description: typeof description === 'string' ? description.trim().slice(0, 500) : '',
      coverUrl: typeof coverUrl === 'string' ? coverUrl.trim() : '',
      tracks: Array.isArray(tracks) ? tracks : [],
      isPublic: Boolean(isPublic),
      createdAt: now,
      updatedAt: now,
    };
    await collections.playlists().updateOne({ _id: doc._id }, { $set: doc }, { upsert: true });
    res.status(201).json(doc);
  } catch (err) {
    next(err);
  }
});

meRouter.put('/playlists/:playlistId', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const { playlistId } = req.params;
    const key = `${uid}:${playlistId}`;
    const existing = await collections.playlists().findOne({ _id: key });
    const now = Date.now();
    const { name, description, coverUrl, tracks, isPublic } = req.body || {};
    const set = {
      uid,
      playlistId,
      updatedAt: now,
      ...(typeof name === 'string' ? { name: name.trim().slice(0, 120) } : {}),
      ...(typeof description === 'string' ? { description: description.trim().slice(0, 500) } : {}),
      ...(typeof coverUrl === 'string' ? { coverUrl: coverUrl.trim() } : {}),
      ...(Array.isArray(tracks) ? { tracks } : {}),
      ...(typeof isPublic === 'boolean' ? { isPublic } : {}),
    };
    if (!existing) {
      set.createdAt = now;
      if (!set.name) set.name = 'Untitled Playlist';
      if (!set.tracks) set.tracks = [];
    }
    await collections.playlists().updateOne({ _id: key }, { $set: set }, { upsert: true });
    const updated = await collections.playlists().findOne({ _id: key });
    res.json(updated);
  } catch (err) {
    next(err);
  }
});

meRouter.delete('/playlists/:playlistId', async (req, res, next) => {
  try {
    const key = `${req.user.uid}:${req.params.playlistId}`;
    const result = await collections.playlists().deleteOne({ _id: key });
    res.json({ deleted: result.deletedCount > 0 });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Liked Songs
// ---------------------------------------------------------------------------

meRouter.get('/liked-songs', async (req, res, next) => {
  try {
    const doc = await collections.likedSongs().findOne({ _id: req.user.uid });
    res.json({ tracks: doc?.tracks || [], updatedAt: doc?.updatedAt || 0 });
  } catch (err) {
    next(err);
  }
});

meRouter.put('/liked-songs', async (req, res, next) => {
  try {
    const tracks = Array.isArray(req.body?.tracks) ? req.body.tracks : null;
    if (!tracks) {
      return res.status(400).json({ error: 'invalid_tracks', message: 'tracks array is required.' });
    }
    const now = Date.now();
    await collections.likedSongs().updateOne(
      { _id: req.user.uid },
      { $set: { uid: req.user.uid, tracks, updatedAt: now } },
      { upsert: true },
    );
    res.json({ ok: true, count: tracks.length, updatedAt: now });
  } catch (err) {
    next(err);
  }
});

meRouter.post('/liked-songs/toggle', async (req, res, next) => {
  try {
    const track = req.body?.track || req.body;
    if (!track || !track.id) {
      return res.status(400).json({ error: 'invalid_track', message: 'track with id is required.' });
    }
    const uid = req.user.uid;
    const out = await withUidLock(uid, async () => {
      const existing = await collections.likedSongs().findOne({ _id: uid });
      const tracks = Array.isArray(existing?.tracks) ? [...existing.tracks] : [];
      const idx = tracks.findIndex((t) => String(t.id) === String(track.id));
      let liked = false;
      if (idx >= 0) {
        tracks.splice(idx, 1);
      } else {
        tracks.unshift({ ...track, likedAt: Date.now() });
        liked = true;
      }
      const now = Date.now();
      await collections.likedSongs().updateOne(
        { _id: uid },
        { $set: { uid, tracks, updatedAt: now } },
        { upsert: true },
      );
      return { ok: true, liked, count: tracks.length, updatedAt: now };
    });
    res.json(out);
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// User Stats & Usage Tracking
// ---------------------------------------------------------------------------

meRouter.get('/stats', async (req, res, next) => {
  try {
    const doc = await collections.userStats().findOne({ _id: req.user.uid });
    res.json(
      doc || {
        _id: req.user.uid,
        totalPlays: 0,
        totalListeningMs: 0,
        topArtists: [],
        topTracks: [],
        topGenres: [],
        dailyUsage: {},
        streakDays: 0,
        lastPlayedAt: null,
        updatedAt: 0,
      },
    );
  } catch (err) {
    next(err);
  }
});

meRouter.put('/stats', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const body = req.body || {};
    const now = Date.now();
    const set = {
      uid,
      updatedAt: now,
      ...(typeof body.totalPlays === 'number' ? { totalPlays: body.totalPlays } : {}),
      ...(typeof body.totalListeningMs === 'number' ? { totalListeningMs: body.totalListeningMs } : {}),
      ...(Array.isArray(body.topArtists) ? { topArtists: body.topArtists } : {}),
      ...(Array.isArray(body.topTracks) ? { topTracks: body.topTracks } : {}),
      ...(Array.isArray(body.topGenres) ? { topGenres: body.topGenres } : {}),
      ...(body.dailyUsage && typeof body.dailyUsage === 'object' ? { dailyUsage: body.dailyUsage } : {}),
      ...(typeof body.streakDays === 'number' ? { streakDays: body.streakDays } : {}),
      ...(body.lastPlayedAt ? { lastPlayedAt: body.lastPlayedAt } : {}),
    };
    await collections.userStats().updateOne({ _id: uid }, { $set: set }, { upsert: true });
    const updated = await collections.userStats().findOne({ _id: uid });
    res.json(updated);
  } catch (err) {
    next(err);
  }
});

meRouter.post('/stats/play', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const { trackId, title, artist, genre, durationMs = 0 } = req.body || {};
    const out = await withUidLock(uid, async () => {
      const now = Date.now();
      const today = new Date(now).toISOString().slice(0, 10);
      const existing = (await collections.userStats().findOne({ _id: uid })) || {
        _id: uid,
        uid,
        totalPlays: 0,
        totalListeningMs: 0,
        topArtists: [],
        topTracks: [],
        topGenres: [],
        dailyUsage: {},
        streakDays: 0,
        lastPlayedAt: null,
      };

      const addMs = Math.max(0, Number(durationMs) || 0);
      const yesterday = new Date(now - 86_400_000).toISOString().slice(0, 10);
      const lastDay = existing.lastPlayedAt ? new Date(existing.lastPlayedAt).toISOString().slice(0, 10) : null;
      let streakDays = Number(existing.streakDays) || 0;
      if (lastDay === today) {
        streakDays = Math.max(1, streakDays);
      } else if (lastDay === yesterday) {
        streakDays = streakDays + 1;
      } else {
        streakDays = 1;
      }

      const bumpCount = (list, keyField, keyVal, extra = {}) => {
        if (!keyVal) return list;
        const arr = Array.isArray(list) ? [...list] : [];
        const idx = arr.findIndex((item) => item[keyField] === keyVal);
        if (idx >= 0) {
          arr[idx] = { ...arr[idx], ...extra, count: (arr[idx].count || 0) + 1 };
        } else {
          arr.push({ [keyField]: keyVal, ...extra, count: 1 });
        }
        return arr.sort((a, b) => (b.count || 0) - (a.count || 0)).slice(0, 50);
      };

      const topArtists = bumpCount(existing.topArtists, 'name', artist);
      const topGenres = bumpCount(existing.topGenres, 'name', genre);
      const topTracks = bumpCount(existing.topTracks, 'trackId', trackId, { title: title || '', artist: artist || '' });

      if (isMongoConnected()) {
        await collections.userStats().updateOne(
          { _id: uid },
          {
            $inc: {
              totalPlays: 1,
              totalListeningMs: addMs,
              [`dailyUsage.${today}.plays`]: 1,
              [`dailyUsage.${today}.listeningMs`]: addMs,
            },
            $set: {
              uid,
              topArtists,
              topTracks,
              topGenres,
              streakDays,
              lastPlayedAt: now,
              updatedAt: now,
            },
          },
          { upsert: true },
        );
        const updatedDoc = await collections.userStats().findOne({ _id: uid });
        return { ok: true, ...updatedDoc };
      }

      const totalPlays = (Number(existing.totalPlays) || 0) + 1;
      const totalListeningMs = (Number(existing.totalListeningMs) || 0) + addMs;
      const dailyUsage = { ...(existing.dailyUsage || {}) };
      const dayEntry = dailyUsage[today] || { plays: 0, listeningMs: 0 };
      dailyUsage[today] = {
        plays: (dayEntry.plays || 0) + 1,
        listeningMs: (dayEntry.listeningMs || 0) + addMs,
      };

      const updated = {
        uid,
        totalPlays,
        totalListeningMs,
        topArtists,
        topTracks,
        topGenres,
        dailyUsage,
        streakDays,
        lastPlayedAt: now,
        updatedAt: now,
      };
      await collections.userStats().updateOne({ _id: uid }, { $set: updated }, { upsert: true });
      return { ok: true, ...updated };
    });
    res.json(out);
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// User Downloads
// ---------------------------------------------------------------------------

meRouter.get('/downloads', async (req, res, next) => {
  try {
    const items = await collections
      .userDownloads()
      .find({ uid: req.user.uid })
      .sort({ downloadedAt: -1 })
      .toArray();
    res.json({ downloads: items });
  } catch (err) {
    next(err);
  }
});

meRouter.post('/downloads', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const { trackId, title, artist, album, source, quality, sizeBytes, r2Key, fileUrl, deviceId } = req.body || {};
    if (!trackId) {
      return res.status(400).json({ error: 'missing_track_id' });
    }
    const now = Date.now();
    const doc = {
      _id: `${uid}:${trackId}`,
      uid,
      trackId: String(trackId),
      title: String(title || 'Unknown Title'),
      artist: String(artist || 'Unknown Artist'),
      album: String(album || ''),
      source: String(source || 'saavn'),
      quality: String(quality || '320'),
      sizeBytes: Number(sizeBytes) || 0,
      r2Key: r2Key || null,
      fileUrl: fileUrl || null,
      deviceId: deviceId || req.sessionId || null,
      downloadedAt: now,
    };
    await collections.userDownloads().updateOne({ _id: doc._id }, { $set: doc }, { upsert: true });
    res.status(201).json(doc);
  } catch (err) {
    next(err);
  }
});

meRouter.delete('/downloads/:trackId', async (req, res, next) => {
  try {
    const result = await collections.userDownloads().deleteOne({ _id: `${req.user.uid}:${req.params.trackId}` });
    res.json({ deleted: result.deletedCount > 0 });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Taste Engine
// ---------------------------------------------------------------------------

meRouter.get('/taste', async (req, res, next) => {
  try {
    const doc = await collections.tasteProfiles().findOne({ _id: req.user.uid });
    res.json(
      doc || {
        _id: req.user.uid,
        genres: {},
        artists: {},
        moods: {},
        audioFeatures: {},
        recentSignals: [],
        updatedAt: 0,
      },
    );
  } catch (err) {
    next(err);
  }
});

meRouter.put('/taste', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const { genres, artists, moods, audioFeatures, recentSignals } = req.body || {};
    const now = Date.now();
    const set = {
      uid,
      updatedAt: now,
      ...(genres && typeof genres === 'object' ? { genres } : {}),
      ...(artists && typeof artists === 'object' ? { artists } : {}),
      ...(moods && typeof moods === 'object' ? { moods } : {}),
      ...(audioFeatures && typeof audioFeatures === 'object' ? { audioFeatures } : {}),
      ...(Array.isArray(recentSignals) ? { recentSignals: recentSignals.slice(0, 200) } : {}),
    };
    await collections.tasteProfiles().updateOne({ _id: uid }, { $set: set }, { upsert: true });
    const updated = await collections.tasteProfiles().findOne({ _id: uid });
    res.json(updated);
  } catch (err) {
    next(err);
  }
});

meRouter.post('/taste/signal', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const { action = 'play', trackId, artist, genre, mood, weight = 1 } = req.body || {};
    const out = await withUidLock(uid, async () => {
      const now = Date.now();
      const existing = (await collections.tasteProfiles().findOne({ _id: uid })) || {
        _id: uid,
        uid,
        genres: {},
        artists: {},
        moods: {},
        audioFeatures: {},
        recentSignals: [],
      };

      const delta = action === 'skip' ? -0.5 : action === 'like' ? 2 * Number(weight) : Number(weight) || 1;
      const genres = { ...(existing.genres || {}) };
      const artists = { ...(existing.artists || {}) };
      const moods = { ...(existing.moods || {}) };
      if (genre) genres[genre] = Math.max(0, (Number(genres[genre]) || 0) + delta);
      if (artist) artists[artist] = Math.max(0, (Number(artists[artist]) || 0) + delta);
      if (mood) moods[mood] = Math.max(0, (Number(moods[mood]) || 0) + delta);

      const recentSignals = [
        { action, trackId: trackId || null, artist: artist || null, genre: genre || null, mood: mood || null, ts: now },
        ...(Array.isArray(existing.recentSignals) ? existing.recentSignals : []),
      ].slice(0, 200);

      await collections.tasteProfiles().updateOne(
        { _id: uid },
        { $set: { uid, genres, artists, moods, recentSignals, updatedAt: now } },
        { upsert: true },
      );
      return { ok: true, genres, artists, moods, updatedAt: now };
    });
    res.json(out);
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Recommendations
// ---------------------------------------------------------------------------

meRouter.get('/recommendations', async (req, res, next) => {
  try {
    const doc = await collections.recommendations().findOne({ _id: req.user.uid });
    res.json(
      doc || {
        _id: req.user.uid,
        items: [],
        playlists: [],
        artists: [],
        generatedAt: 0,
        modelVersion: 'harmonix-taste-v1',
        updatedAt: 0,
      },
    );
  } catch (err) {
    next(err);
  }
});

meRouter.put('/recommendations', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const { items, playlists, artists, modelVersion } = req.body || {};
    const now = Date.now();
    const doc = {
      uid,
      items: Array.isArray(items) ? items : [],
      playlists: Array.isArray(playlists) ? playlists : [],
      artists: Array.isArray(artists) ? artists : [],
      modelVersion: typeof modelVersion === 'string' ? modelVersion : 'harmonix-taste-v1',
      generatedAt: now,
      updatedAt: now,
    };
    await collections.recommendations().updateOne({ _id: uid }, { $set: doc }, { upsert: true });
    res.json(doc);
  } catch (err) {
    next(err);
  }
});

meRouter.post('/recommendations/score', async (req, res, next) => {
  try {
    const uid = req.user.uid;
    const { candidates = [], timeOfDay = 'evening' } = req.body || {};
    if (!Array.isArray(candidates)) {
      return res.status(400).json({ error: 'invalid_candidates', message: 'candidates must be an array' });
    }
    const [tasteDoc, statsDoc] = await Promise.all([
      collections.tasteProfiles().findOne({ _id: uid }),
      collections.userStats().findOne({ _id: uid }),
    ]);
    const scored = fitAndScoreCandidates({
      tasteDoc: tasteDoc || {},
      statsDoc: statsDoc || {},
      candidates: candidates.slice(0, 200),
      timeOfDay,
    });
    res.json({
      modelVersion: 'harmonix-taste-ml-v1',
      items: scored,
    });
  } catch (err) {
    next(err);
  }
});

meRouter.get('/export', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const [profile, library, playlists, liked, stats, downloads, taste, recs, sessions] = await Promise.all([
      collections.users().findOne({ _id: uid }),
      collections.libraries().findOne({ _id: uid }),
      collections.playlists().find({ uid }).toArray(),
      collections.likedSongs().findOne({ _id: uid }),
      collections.userStats().findOne({ _id: uid }),
      collections.userDownloads().find({ uid }).toArray(),
      collections.tasteProfiles().findOne({ _id: uid }),
      collections.recommendations().findOne({ _id: uid }),
      collections.sessions().find({ uid }).toArray(),
    ]);
    res.json({
      exportedAt: new Date().toISOString(),
      profile: profile || null,
      library: library?.doc || null,
      playlists,
      likedSongs: liked?.tracks || [],
      stats: stats || null,
      downloads,
      tasteProfile: taste || null,
      recommendations: recs || null,
      sessions: sessions.map((s) => ({
        sessionId: s.sessionId,
        deviceName: s.deviceName,
        platform: s.platform,
        createdAt: s.createdAt,
        lastActive: s.lastActive,
      })),
    });
  } catch (err) {
    next(err);
  }
});

meRouter.delete('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const profile = await collections.users().findOne({ _id: uid });
    if (profile?.avatarKey) {
      deleteFromR2(profile.avatarKey).catch(() => {});
    }

    await Promise.all([
      collections.users().deleteOne({ _id: uid }),
      collections.libraries().deleteOne({ _id: uid }),
      collections.playlists().deleteMany({ uid }),
      collections.likedSongs().deleteOne({ _id: uid }),
      collections.userStats().deleteOne({ _id: uid }),
      collections.userDownloads().deleteMany({ uid }),
      collections.tasteProfiles().deleteOne({ _id: uid }),
      collections.recommendations().deleteOne({ _id: uid }),
      collections.friends().deleteMany({ $or: [{ fromUid: uid }, { toUid: uid }] }),
      collections.sessions().deleteMany({ uid }),
    ]);

    invalidateAuthCaches({ uid });
    if (isFirebaseReady() && getAuth()) {
      try {
        await getAuth().deleteUser(uid);
      } catch (err) {
        if (err?.code !== 'auth/user-not-found') throw err;
      }
    }
    res.json({ deleted: true });
  } catch (err) {
    next(err);
  }
});
