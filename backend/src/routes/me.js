import { Router } from 'express';
import { collections } from '../db.js';
import { getAuth } from '../firebase.js';

/**
 * Profile + preferences, one document per user keyed by `_id = uid`.
 *   GET    /me  → current profile (creates a stub from the token on first call)
 *   PUT    /me  → upsert displayName / country / prefs
 *   DELETE /me  → permanently delete the account: wipes the user's profile and
 *                 library documents, then deletes the Firebase auth user itself.
 */
export const meRouter = Router();

meRouter.get('/', async (req, res, next) => {
  try {
    const { uid, email, name } = req.user;
    const users = collections.users();
    // Atomic upsert: two concurrent first-call GETs for a new user would both
    // findOne→null and both insertOne, and the second insert throws a duplicate-key
    // 500. $setOnInsert creates the stub only when absent, with no race.
    await users.updateOne(
      { _id: uid },
      {
        $setOnInsert: {
          _id: uid,
          email,
          displayName: name || (email ? email.split('@')[0] : ''),
          country: '',
          prefs: {},
          updatedAt: Date.now(),
        },
      },
      { upsert: true },
    );
    const doc = await users.findOne({ _id: uid });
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
    if (prefs && typeof prefs === 'object' && !Array.isArray(prefs)) set.prefs = prefs;

    const users = collections.users();
    await users.updateOne({ _id: uid }, { $set: set }, { upsert: true });
    res.json(await users.findOne({ _id: uid }));
  } catch (err) {
    next(err);
  }
});

meRouter.delete('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    // 1. Wipe the user's data documents (profile + whole-library blob).
    await Promise.all([
      collections.users().deleteOne({ _id: uid }),
      collections.libraries().deleteOne({ _id: uid }),
    ]);
    // 2. Delete the Firebase auth user. Ignore "user not found" — the goal
    //    (no such account) is already satisfied if they were removed elsewhere.
    try {
      await getAuth().deleteUser(uid);
    } catch (err) {
      if (err?.code !== 'auth/user-not-found') throw err;
    }
    res.json({ deleted: true });
  } catch (err) {
    next(err);
  }
});
