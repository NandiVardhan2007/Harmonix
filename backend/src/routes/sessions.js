import { Router } from 'express';
import crypto from 'crypto';
import { collections } from '../db.js';
import { emitUserEvent } from '../syncEvents.js';
import { invalidateAuthCaches } from '../middleware/auth.js';

export const sessionsRouter = Router();

/**
 * GET /me/sessions
 * List all active sessions/devices for the authenticated user
 */
sessionsRouter.get('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const currentSessionId = req.sessionId;

    const docs = await collections.sessions()
      .find({ uid, revoked: { $ne: true } })
      .sort({ lastActive: -1 })
      .toArray();

    // Deduplicate so only the most recent session per physical device is listed
    const seenDevices = new Set();
    const staleSessionIds = [];
    const validDocs = [];

    for (const s of docs) {
      const key = `${s.platform || 'unknown'}:${s.deviceName || 'unknown'}`;
      if (seenDevices.has(key)) {
        staleSessionIds.push(s.sessionId);
      } else {
        seenDevices.add(key);
        validDocs.push(s);
      }
    }

    if (staleSessionIds.length > 0) {
      collections.sessions().updateMany(
        { sessionId: { $in: staleSessionIds } },
        { $set: { revoked: true, revokedAt: Date.now() } }
      ).catch(() => {});
    }

    const sessions = validDocs.map((s) => ({
      sessionId: s.sessionId,
      deviceName: s.deviceName || 'Harmonix Client',
      platform: s.platform || 'desktop',
      ip: s.ip || '127.0.0.1',
      clientVersion: s.clientVersion || '2.2.1',
      createdAt: s.createdAt || s.lastActive,
      lastActive: s.lastActive || Date.now(),
      isCurrent: s.sessionId === currentSessionId,
    }));

    res.json({ ok: true, sessions });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /me/sessions/register
 * Register or update the current client's device session
 */
sessionsRouter.post('/register', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const { sessionId, deviceName, platform, clientVersion } = req.body || {};

    const sid = sessionId || req.sessionId || `hx_sess_${crypto.randomBytes(10).toString('hex')}`;
    const now = Date.now();
    const clientIp = req.ip || req.headers['x-forwarded-for'] || req.socket.remoteAddress || '127.0.0.1';

    await collections.sessions().updateOne(
      { sessionId: sid },
      {
        $set: {
          uid,
          sessionId: sid,
          deviceName: deviceName || 'Harmonix Client',
          platform: platform || 'windows',
          clientVersion: clientVersion || '2.2.1',
          ip: clientIp,
          userAgent: req.headers['user-agent'] || 'Harmonix',
          lastActive: now,
          revoked: false,
        },
        $unset: {
          revokedAt: '',
        },
        $setOnInsert: {
          createdAt: now,
        },
      },
      { upsert: true }
    );

    // Prune older zombie sessions for the exact same device
    if (deviceName) {
      await collections.sessions().updateMany(
        {
          uid,
          deviceName,
          sessionId: { $ne: sid },
          revoked: { $ne: true },
        },
        {
          $set: {
            revoked: true,
            revokedAt: now,
          },
        }
      ).catch(() => {});
    }

    emitUserEvent(
      uid,
      'session_registered',
      { sessionId: sid, deviceName: deviceName || 'Harmonix Client', platform: platform || 'windows' },
      sid,
    );

    res.json({
      ok: true,
      sessionId: sid,
      message: 'Session registered successfully',
    });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /me/sessions/heartbeat
 * Keep-alive ping for active session
 */
sessionsRouter.post('/heartbeat', async (req, res, next) => {
  try {
    const sid = req.sessionId || req.body?.sessionId;
    if (!sid) return res.status(400).json({ error: 'missing_session_id' });

    await collections.sessions().updateOne(
      { sessionId: sid, uid: req.user.uid },
      { $set: { lastActive: Date.now() } }
    );

    res.json({ ok: true, timestamp: Date.now() });
  } catch (err) {
    next(err);
  }
});

/**
 * DELETE /me/sessions/:sessionId
 * Remotely revoke a specific session (sign out that device)
 */
sessionsRouter.delete('/:sessionId', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const { sessionId } = req.params;

    if (!sessionId) {
      return res.status(400).json({ error: 'missing_session_id' });
    }

    await collections.sessions().updateOne(
      { sessionId, uid },
      {
        $set: {
          revoked: true,
          revokedAt: Date.now(),
        },
      }
    );

    invalidateAuthCaches({ sessionId });
    emitUserEvent(uid, 'session_revoked', { sessionId });

    res.json({
      ok: true,
      message: 'Session revoked successfully. The device will be signed out.',
      revokedSessionId: sessionId,
    });
  } catch (err) {
    next(err);
  }
});

/**
 * DELETE /me/sessions
 * Revoke all other sessions for this user (except the current one)
 */
sessionsRouter.delete('/', async (req, res, next) => {
  try {
    const { uid } = req.user;
    const currentSessionId = req.sessionId || req.body?.currentSessionId || req.query?.currentSessionId || req.get('x-session-id');

    const filter = { uid };
    if (currentSessionId) {
      filter.sessionId = { $ne: currentSessionId };
    }

    await collections.sessions().updateMany(
      filter,
      {
        $set: {
          revoked: true,
          revokedAt: Date.now(),
        },
      }
    );

    emitUserEvent(uid, 'session_revoked', { allExceptCurrent: true, exceptSessionId: currentSessionId || null });

    res.json({
      ok: true,
      message: 'All other device sessions have been revoked.',
    });
  } catch (err) {
    next(err);
  }
});
