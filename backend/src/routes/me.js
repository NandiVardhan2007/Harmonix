import { Router } from 'express';
import { collections } from '../db.js';
import { getAuth } from '../firebase.js';
import { sessionsRouter } from './sessions.js';
import { emitUserEvent } from '../syncEvents.js';

export const meRouter = Router();

// Active multi-device session tracking & remote revocation
meRouter.use('/sessions', sessionsRouter);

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
    const updated = await users.findOne({ _id: uid });
    emitUserEvent(
      uid,
      'profile_updated',
      {
        displayName: updated?.displayName,
        prefs: updated?.prefs || {},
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

meRouter.get('/export', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const [profile, library, sessions] = await Promise.all([
      collections.users().findOne({ _id: uid }),
      collections.libraries().findOne({ _id: uid }),
      collections.sessions().find({ uid }).toArray(),
    ]);
    res.json({
      exportedAt: new Date().toISOString(),
      profile: profile || null,
      library: library?.doc || null,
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
