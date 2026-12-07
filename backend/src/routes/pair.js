import { Router } from 'express';
import crypto from 'crypto';
import { requireAuth } from '../middleware/auth.js';
import { collections } from '../db.js';

export const pairRouter = Router();

// In-memory sliding session store with 5-minute TTL
const sessions = new Map();

// Housekeeping: purge expired sessions every 60s
setInterval(() => {
  const now = Date.now();
  for (const [id, sess] of sessions.entries()) {
    if (sess.expiresAt < now) {
      sessions.delete(id);
    }
  }
}, 60_000).unref();

function generatePairingCode() {
  const num = Math.floor(100000 + Math.random() * 900000); // 6 digits
  return `HX-${num.toString().slice(0, 3)}-${num.toString().slice(3)}`;
}

/**
 * POST /pair/session
 * Desktop requests a new pairing session with QR code payload & 6-digit code
 */
pairRouter.post('/session', (req, res) => {
  const sessionId = `hx_sess_${crypto.randomBytes(12).toString('hex')}`;
  const pairingCode = generatePairingCode();
  const secret = crypto.randomBytes(16).toString('hex');
  const clientInfo = req.body?.clientInfo || 'Harmonix Desktop';

  const session = {
    sessionId,
    pairingCode,
    secret,
    clientInfo,
    status: 'pending', // 'pending' | 'authorized' | 'rejected'
    createdAt: Date.now(),
    expiresAt: Date.now() + 5 * 60 * 1000, // 5 minutes
    user: null,
    token: null,
    device: null,
  };

  sessions.set(sessionId, session);

  res.json({
    sessionId,
    pairingCode,
    secret,
    expiresAt: session.expiresAt,
    qrPayload: `harmonix://pair?session=${sessionId}&secret=${secret}&code=${pairingCode}`,
  });
});

/**
 * GET /pair/status?sessionId=...&secret=...
 * Desktop polls this to check if mobile has authorized the session
 */
pairRouter.get('/status', (req, res) => {
  const { sessionId, secret } = req.query;
  if (!sessionId || !secret) {
    return res.status(400).json({ error: 'missing_params' });
  }

  const session = sessions.get(sessionId);
  if (!session) {
    return res.json({ status: 'expired' });
  }

  if (session.secret !== secret) {
    return res.status(403).json({ error: 'invalid_secret' });
  }

  if (session.expiresAt < Date.now()) {
    sessions.delete(sessionId);
    return res.json({ status: 'expired' });
  }

  if (session.status === 'authorized') {
    const responseData = {
      status: 'authorized',
      user: session.user,
      token: session.token,
      device: session.device,
    };
    // Clean up after successful retrieval
    setTimeout(() => sessions.delete(sessionId), 10_000);
    return res.json(responseData);
  }

  res.json({
    status: session.status,
    expiresInSeconds: Math.max(0, Math.round((session.expiresAt - Date.now()) / 1000)),
  });
});

/**
 * POST /pair/authorize
 * Mobile app calls this with Firebase auth token after scanning QR or typing pairing code
 */
pairRouter.post('/authorize', requireAuth, (req, res) => {
  const { sessionId, pairingCode, deviceName } = req.body || {};

  let targetSession = null;
  if (sessionId) {
    targetSession = sessions.get(sessionId);
  } else if (pairingCode) {
    const cleanCode = pairingCode.trim().toUpperCase();
    for (const sess of sessions.values()) {
      if (sess.pairingCode.toUpperCase() === cleanCode) {
        targetSession = sess;
        break;
      }
    }
  }

  if (!targetSession) {
    return res.status(404).json({ error: 'Session not found or expired' });
  }

  if (targetSession.expiresAt < Date.now()) {
    sessions.delete(targetSession.sessionId);
    return res.status(410).json({ error: 'Pairing session expired. Please refresh on desktop.' });
  }

  const rawToken = (req.headers.authorization || '').replace(/^Bearer\s+/i, '');

  targetSession.status = 'authorized';
  targetSession.user = {
    uid: req.user.uid,
    email: req.user.email,
    displayName: req.user.name || req.user.email?.split('@')[0] || 'Harmonix User',
    photoUrl: req.user.picture || null,
  };
  targetSession.token = rawToken;
  targetSession.device = deviceName || 'Harmonix Mobile';

  // Automatically register active session in the database
  collections.sessions().updateOne(
    { sessionId: targetSession.sessionId },
    {
      $set: {
        uid: req.user.uid,
        sessionId: targetSession.sessionId,
        deviceName: targetSession.clientInfo || 'Harmonix Desktop',
        platform: 'windows',
        clientVersion: '2.2.1',
        ip: req.ip || req.headers['x-forwarded-for'] || '127.0.0.1',
        createdAt: Date.now(),
        lastActive: Date.now(),
        revoked: false,
      },
    },
    { upsert: true }
  ).catch((e) => console.warn('Pair session registration notice:', e.message));

  res.json({
    ok: true,
    message: 'Device linked successfully!',
    pairedWith: targetSession.clientInfo,
  });
});
