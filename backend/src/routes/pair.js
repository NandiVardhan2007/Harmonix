import { Router } from 'express';
import crypto from 'node:crypto';
import { requireAuth } from '../middleware/auth.js';
import { collections } from '../db.js';

export const pairRouter = Router();

const PAIR_TTL_MS = 5 * 60 * 1000;

function generatePairingCode() {
  const num = crypto.randomInt(100000, 1000000);
  return `HX-${num.toString().slice(0, 3)}-${num.toString().slice(3)}`;
}

/**
 * POST /pair/session
 * Desktop requests a new pairing session with QR code payload & 6-digit code
 */
pairRouter.post('/session', async (req, res, next) => {
  try {
    const sessionId = `hx_sess_${crypto.randomBytes(12).toString('hex')}`;
    const pairingCode = generatePairingCode();
    const secret = crypto.randomBytes(16).toString('hex');
    const clientInfo = String(req.body?.clientInfo || 'Harmonix Desktop').slice(0, 120);
    const now = Date.now();
    const expiresAt = now + PAIR_TTL_MS;

    const session = {
      _id: sessionId,
      sessionId,
      pairingCode,
      secret,
      clientInfo,
      status: 'pending',
      createdAt: now,
      expiresAt,
      expiresAtDate: new Date(expiresAt),
      user: null,
      token: null,
      device: null,
    };

    await collections.pairSessions().insertOne(session);

    res.json({
      sessionId,
      pairingCode,
      secret,
      expiresAt,
      qrPayload: `harmonix://pair?session=${sessionId}&secret=${secret}&code=${pairingCode}`,
    });
  } catch (err) {
    next(err);
  }
});

/**
 * GET /pair/status?sessionId=...&secret=...
 * Desktop polls this to check if mobile has authorized the session
 */
pairRouter.get('/status', async (req, res, next) => {
  try {
    const { sessionId, secret } = req.query;
    if (!sessionId || !secret) {
      return res.status(400).json({ error: 'missing_params' });
    }

    const session = await collections.pairSessions().findOne({ _id: String(sessionId) });
    if (!session) {
      return res.json({ status: 'expired' });
    }

    const bufA = Buffer.from(String(session.secret || ''));
    const bufB = Buffer.from(String(secret));
    if (bufA.length !== bufB.length || bufA.length === 0 || !crypto.timingSafeEqual(bufA, bufB)) {
      return res.status(403).json({ error: 'invalid_secret' });
    }

    if (session.expiresAt < Date.now()) {
      await collections.pairSessions().deleteOne({ _id: session._id });
      return res.json({ status: 'expired' });
    }

    if (session.status === 'authorized') {
      const responseData = {
        status: 'authorized',
        user: session.user,
        token: session.token,
        device: session.device,
      };
      await collections.pairSessions().deleteOne({ _id: session._id });
      return res.json(responseData);
    }

    res.json({
      status: session.status,
      expiresInSeconds: Math.max(0, Math.round((session.expiresAt - Date.now()) / 1000)),
    });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /pair/authorize
 * Mobile app calls this with Firebase auth token after scanning QR or typing pairing code
 */
pairRouter.post('/authorize', requireAuth, async (req, res, next) => {
  try {
    const { sessionId, pairingCode, deviceName } = req.body || {};

    let targetSession = null;
    if (sessionId) {
      targetSession = await collections.pairSessions().findOne({ _id: String(sessionId) });
    } else if (pairingCode) {
      const cleanCode = String(pairingCode).trim().toUpperCase();
      targetSession = await collections.pairSessions().findOne({ pairingCode: cleanCode });
    }

    if (!targetSession) {
      return res.status(404).json({ error: 'Session not found or expired' });
    }

    if (targetSession.expiresAt < Date.now()) {
      await collections.pairSessions().deleteOne({ _id: targetSession._id });
      return res.status(410).json({ error: 'Pairing session expired. Please refresh on desktop.' });
    }

    const rawToken = (req.headers.authorization || '').replace(/^Bearer\s+/i, '');
    const user = {
      uid: req.user.uid,
      email: req.user.email,
      displayName: req.user.name || req.user.email?.split('@')[0] || 'Harmonix User',
      photoUrl: req.user.picture || null,
    };
    const device = String(deviceName || 'Harmonix Mobile').slice(0, 120);

    await collections.pairSessions().updateOne(
      { _id: targetSession._id },
      {
        $set: {
          status: 'authorized',
          user,
          token: rawToken,
          device,
        },
      },
    );

    const now = Date.now();
    collections.sessions().updateOne(
      { sessionId: targetSession.sessionId },
      {
        $set: {
          uid: req.user.uid,
          sessionId: targetSession.sessionId,
          deviceName: targetSession.clientInfo || 'Harmonix Desktop',
          platform: 'windows',
          clientVersion: '3.0.0',
          ip: req.ip || req.headers['x-forwarded-for'] || '127.0.0.1',
          createdAt: now,
          lastActive: now,
          revoked: false,
        },
      },
      { upsert: true },
    ).catch((e) => console.warn('Pair session registration notice:', e.message));

    res.json({
      ok: true,
      message: 'Device linked successfully!',
      pairedWith: targetSession.clientInfo,
    });
  } catch (err) {
    next(err);
  }
});
