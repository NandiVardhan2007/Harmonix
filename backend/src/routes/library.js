import { Router } from 'express';
import { collections } from '../db.js';
import { emitUserEvent, subscribeUserEvents } from '../syncEvents.js';

/**
 * Whole-library document sync — one document per user, keyed by `_id = uid`.
 * The app stores its library as a single JSON blob (playlists + liked + history,
 * the same shape BackupRepository produces), so the server keeps that blob
 * opaque and only tracks `updatedAt` for coarse conflict awareness. The client
 * does the actual union merge; the server is durable storage + the fan-out
 * point for other devices.
 *
 *   GET /library  → { updatedAt, doc }   (updatedAt 0 + doc null when none yet)
 *   PUT /library  → upsert { doc, updatedAt }; body: { doc, updatedAt? }
 */
export const libraryRouter = Router();

libraryRouter.get('/events', (req, res) => {
  subscribeUserEvents(req.user.uid, req.sessionId, req, res);
});

libraryRouter.get('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const found = await collections.libraries().findOne({ _id: uid });
    if (!found) {
      console.log(`[library] GET uid=${uid.slice(0, 8)} -> empty`);
      return res.json({ updatedAt: 0, revision: 0, doc: null });
    }
    const revision = Number(found.revision) || Number(found.updatedAt) || 0;
    const likesCount = Array.isArray(found.doc?.likes)
      ? found.doc.likes.length
      : Array.isArray(found.doc?.likedSongs)
        ? found.doc.likedSongs.length
        : 0;
    const plsCount = Array.isArray(found.doc?.playlists) ? found.doc.playlists.length : 0;
    console.log(`[library] GET uid=${uid.slice(0, 8)} rev=${revision} likes=${likesCount} playlists=${plsCount}`);
    res.json({ updatedAt: found.updatedAt || 0, revision, doc: found.doc ?? null });
  } catch (err) {
    next(err);
  }
});

libraryRouter.put('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const { doc, updatedAt, baseRevision } = req.body || {};
    if (doc == null || typeof doc !== 'object' || Array.isArray(doc)) {
      return res.status(400).json({ error: 'missing_doc' });
    }
    const libraries = collections.libraries();
    const existing = await libraries.findOne({ _id: uid });
    const currentRev = existing ? (Number(existing.revision) || Number(existing.updatedAt) || 0) : 0;

    if (baseRevision !== undefined && Number(baseRevision) !== currentRev) {
      return res.status(409).json({ error: 'revision_conflict', revision: currentRev });
    }

    const now = Date.now();
    const stamp = Number(updatedAt) || now;
    const nextRevision = Math.max(now, currentRev + 1);

    if (baseRevision !== undefined) {
      if (!existing) {
        try {
          await libraries.insertOne({ _id: uid, doc, updatedAt: stamp, revision: nextRevision, syncedAt: now });
        } catch (err) {
          if (err?.code === 11000) {
            const latest = await libraries.findOne({ _id: uid });
            const latestRev = latest ? (Number(latest.revision) || Number(latest.updatedAt) || 0) : 0;
            return res.status(409).json({ error: 'revision_conflict', revision: latestRev });
          }
          throw err;
        }
      } else {
        const updateRes = await libraries.updateOne(
          {
            _id: uid,
            $or: [{ revision: currentRev }, { revision: { $exists: false } }],
          },
          { $set: { doc, updatedAt: stamp, revision: nextRevision, syncedAt: now } },
        );
        if (!updateRes.matchedCount) {
          const latest = await libraries.findOne({ _id: uid });
          const latestRev = latest ? (Number(latest.revision) || Number(latest.updatedAt) || 0) : 0;
          return res.status(409).json({ error: 'revision_conflict', revision: latestRev });
        }
      }
    } else {
      await libraries.updateOne(
        { _id: uid },
        { $set: { doc, updatedAt: stamp, revision: nextRevision, syncedAt: now } },
        { upsert: true },
      );
    }

    // Mirror likedSongs and playlists into normalized collections if present
    const likedArray = Array.isArray(doc.likedSongs)
      ? doc.likedSongs
      : Array.isArray(doc.likes)
        ? doc.likes
        : null;
    if (likedArray) {
      collections.likedSongs().updateOne(
        { _id: uid },
        { $set: { uid, tracks: likedArray, updatedAt: stamp } },
        { upsert: true },
      ).catch(() => {});
    }
    if (Array.isArray(doc.playlists)) {
      const validPlaylists = doc.playlists.filter((p) => p && (p.id || p.playlistId));
      const validIds = validPlaylists.map((p) => String(p.id || p.playlistId));
      const playlistsColl = collections.playlists();
      playlistsColl.deleteMany({ uid, playlistId: { $nin: validIds } }).catch(() => {});
      if (validPlaylists.length > 0) {
        const ops = validPlaylists.map((p) => {
          const pid = String(p.id || p.playlistId);
          return {
            updateOne: {
              filter: { _id: `${uid}:${pid}` },
              update: {
                $set: {
                  uid,
                  playlistId: pid,
                  name: String(p.name || 'Playlist'),
                  description: String(p.description || ''),
                  coverUrl: String(p.coverUrl || p.imageUrl || ''),
                  tracks: Array.isArray(p.tracks) ? p.tracks : [],
                  updatedAt: stamp,
                },
                $setOnInsert: { createdAt: stamp, isPublic: false },
              },
              upsert: true,
            },
          };
        });
        playlistsColl.bulkWrite(ops, { ordered: false }).catch(() => {});
      }
    }

    const likesCount = likedArray ? likedArray.length : 0;
    const plsCount = Array.isArray(doc.playlists) ? doc.playlists.length : 0;
    console.log(`[library] PUT uid=${uid.slice(0, 8)} rev=${nextRevision} likes=${likesCount} playlists=${plsCount}`);

    emitUserEvent(
      uid,
      'library_updated',
      { revision: nextRevision, updatedAt: stamp, sourceSessionId: req.sessionId || null },
      req.sessionId || null,
    );
    res.json({ updatedAt: stamp, revision: nextRevision, syncedAt: now });
  } catch (err) {
    next(err);
  }
});
