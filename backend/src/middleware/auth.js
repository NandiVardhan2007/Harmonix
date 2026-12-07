import { getAuth, isFirebaseReady } from '../firebase.js';
import { collections } from '../db.js';
import { config } from '../config.js';

// Short-TTL LRU-like caches to avoid 4 DB round-trips on every authenticated request.
const CACHE_TTL_MS = 15_000;
const MAX_CACHE_SIZE = 5000;
const sessionCache = new Map(); // sessionId -> { revoked, ts }
const userStatusCache = new Map(); // uid -> { suspended, ts }

function setCache(map, key, val) {
  if (map.size >= MAX_CACHE_SIZE) {
    const firstKey = map.keys().next().value;
    if (firstKey !== undefined) map.delete(firstKey);
  }
  map.set(key, { ...val, ts: Date.now() });
}

export function invalidateAuthCaches({ uid, sessionId } = {}) {
  if (uid) userStatusCache.delete(uid);
  if (sessionId) sessionCache.delete(sessionId);
}

/**
 * Authentication & Active Session Verification Middleware
 * 1. Verifies the Firebase ID token in `Authorization: Bearer <jwt>`
 * 2. Checks if the caller's session ID (`x-session-id`) has been remotely revoked
 * 3. Updates session & user last-active timestamp (throttled)
 */
export async function requireAuth(req, res, next) {
  const header = req.get('authorization') || '';
  const match = header.match(/^Bearer (.+)$/i);
  const queryToken = typeof req.query?.token === 'string' ? req.query.token.trim() : '';
  const token = match ? match[1].trim() : queryToken;
  if (!token) {
    return res.status(401).json({ error: 'missing_token', message: 'Sign in required to access Harmonix Cloud' });
  }

  const sessionId =
    req.get('x-session-id') ||
    (typeof req.query?.sessionId === 'string' ? req.query.sessionId.trim() : '') ||
    req.body?.sessionId ||
    null;

  try {
    let user = null;

    if (isFirebaseReady() && getAuth()) {
      const decoded = await getAuth().verifyIdToken(token, false);
      user = {
        uid: decoded.uid,
        email: decoded.email || null,
        name: decoded.name || null,
        picture: decoded.picture || null,
        provider: decoded.firebase?.sign_in_provider || 'firebase',
      };
    } else if (config.nodeEnv !== 'production') {
      // Decode JWT payload for local development/testing only when Firebase Admin is not initialized
      if (token.startsWith('dev_')) {
        user = {
          uid: token,
          email: `${token}@harmonix.local`,
          name: 'Harmonix Dev',
          picture: null,
          provider: 'dev',
        };
      } else {
        try {
          const parts = token.split('.');
          if (parts.length === 3) {
            const payload = JSON.parse(Buffer.from(parts[1], 'base64url').toString('utf8'));
            user = {
              uid: payload.user_id || payload.sub || payload.uid,
              email: payload.email || null,
              name: payload.name || null,
              picture: payload.picture || null,
              provider: payload.firebase?.sign_in_provider || 'jwt',
            };
          }
        } catch {
          // Invalid JWT format
        }
      }
    }

    if (!user || !user.uid) {
      return res.status(401).json({ error: 'invalid_token', message: 'Session token expired or invalid' });
    }

    const now = Date.now();
    const isRegisteringSession = req.originalUrl?.includes('/me/sessions/register') || req.path?.endsWith('/register');
    if (sessionId && !isRegisteringSession) {
      try {
        const cachedSess = sessionCache.get(sessionId);
        if (cachedSess && now - cachedSess.ts < CACHE_TTL_MS) {
          if (cachedSess.revoked) {
            return res.status(401).json({
              error: 'session_revoked',
              message: 'This device session has been signed out remotely.',
            });
          }
        } else {
          const sessionDoc = await collections.sessions().findOne({ sessionId }, { projection: { revoked: 1 } });
          const revoked = Boolean(sessionDoc?.revoked);
          setCache(sessionCache, sessionId, { revoked });
          if (revoked) {
            return res.status(401).json({
              error: 'session_revoked',
              message: 'This device session has been signed out remotely.',
            });
          }
          if (sessionDoc) {
            collections.sessions().updateOne(
              { sessionId },
              { $set: { lastActive: now } }
            ).catch(() => {});
          }
        }
      } catch {
        // Non-blocking
      }
    }

    try {
      const cachedUser = userStatusCache.get(user.uid);
      if (cachedUser && now - cachedUser.ts < CACHE_TTL_MS) {
        if (cachedUser.suspended) {
          return res.status(403).json({
            error: 'account_suspended',
            message: 'Your Harmonix account has been suspended by an administrator.',
          });
        }
      } else {
        const userDoc = await collections.users().findOne({ _id: user.uid }, { projection: { status: 1 } });
        const suspended = userDoc?.status === 'suspended';
        setCache(userStatusCache, user.uid, { suspended });
        if (suspended) {
          return res.status(403).json({
            error: 'account_suspended',
            message: 'Your Harmonix account has been suspended by an administrator.',
          });
        }
        if (userDoc) {
          collections.users().updateOne(
            { _id: user.uid },
            { $set: { lastActiveAt: now } },
          ).catch(() => {});
        }
      }
    } catch {
      // Non-blocking
    }

    req.user = user;
    req.sessionId = sessionId;
    next();
  } catch (err) {
    res.status(401).json({ error: 'invalid_token', message: 'Authentication verification failed' });
  }
}
