import { Router } from 'express';
import { collections } from '../db.js';

/**
 * Profile + preferences, one document per user keyed by `_id = uid`.
 *   GET  /me  → current profile (creates a stub from the token on first call)
 *   PUT  /me  → upsert displayName / country / prefs
 */
export const meRouter = Router();

meRouter.get('/', async (req, res, next) => {
  try {
    const { uid, email, name } = req.user;
    const users = collections.users();
    let doc = await users.findOne({ _id: uid });
    if (!doc) {
      doc = {
        _id: uid,
        email,
        displayName: name || (email ? email.split('@')[0] : ''),
        country: '',
        prefs: {},
        updatedAt: Date.now(),
      };
      await users.insertOne(doc);
    }
    res.json(doc);
  } catch (err) {
    next(err);
  }
});

meRouter.put('/', async (req, res, next) => {
  try {
    const { uid, email } = req.user;
    const { displayName, country, prefs } = req.body || {};
    const set = { email, updatedAt: Date.now() };
    if (typeof displayName === 'string') set.displayName = displayName;
    if (typeof country === 'string') set.country = country;
    if (prefs && typeof prefs === 'object') set.prefs = prefs;

    const users = collections.users();
    await users.updateOne({ _id: uid }, { $set: set }, { upsert: true });
    res.json(await users.findOne({ _id: uid }));
  } catch (err) {
    next(err);
  }
});
