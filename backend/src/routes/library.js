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

    await libraries.updateOne(
      { _id: uid },
      { $set: { doc, updatedAt: stamp, syncedAt: now } },
      { upsert: true },
    );
    res.json({ updatedAt: stamp, syncedAt: now });
  } catch (err) {
    next(err);
  }
});
