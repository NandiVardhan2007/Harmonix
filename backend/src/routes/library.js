import { Router } from 'express';
import { collections } from '../db.js';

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

libraryRouter.get('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const found = await collections.libraries().findOne({ _id: uid });
    if (!found) return res.json({ updatedAt: 0, doc: null });
    res.json({ updatedAt: found.updatedAt || 0, doc: found.doc ?? null });
  } catch (err) {
    next(err);
  }
});

libraryRouter.put('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const { doc, updatedAt } = req.body || {};
    if (doc == null || typeof doc !== 'object' || Array.isArray(doc)) {
      return res.status(400).json({ error: 'missing_doc' });
    }
    const now = Date.now();
    const stamp = Number(updatedAt) || now;
    const libraries = collections.libraries();

    // Optimistic concurrency: only overwrite when the incoming stamp is newer than
    // what's stored, so a device PUTing a stale blob can't silently clobber a newer
    // server document. On first write (no doc yet) insert fresh; a concurrent insert
    // falls through to the conditional update.
    const existing = await libraries.findOne({ _id: uid }, { projection: { updatedAt: 1 } });
    if (!existing) {
      try {
        await libraries.insertOne({ _id: uid, doc, updatedAt: stamp, syncedAt: now });
        return res.json({ updatedAt: stamp, syncedAt: now });
      } catch (err) {
        if (err?.code !== 11000) throw err; // not a duplicate-key race → real error
      }
    }

    const result = await libraries.updateOne(
      { _id: uid, updatedAt: { $lt: stamp } },
      { $set: { doc, updatedAt: stamp, syncedAt: now } },
    );
    if (result.matchedCount === 0) {
      // A newer (or equal) document already exists — reject rather than clobber. The
      // client re-pulls, re-merges and retries. Return the server's current stamp.
      const current = await libraries.findOne({ _id: uid }, { projection: { updatedAt: 1 } });
      return res.status(409).json({ error: 'conflict', updatedAt: current?.updatedAt || 0 });
    }
    res.json({ updatedAt: stamp, syncedAt: now });
  } catch (err) {
    next(err);
  }
});
