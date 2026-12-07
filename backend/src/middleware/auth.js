import { getAuth, isFirebaseReady } from '../firebase.js';
import { collections } from '../db.js';

/**
 * Authentication & Active Session Verification Middleware
 * 1. Verifies the Firebase ID token in `Authorization: Bearer <jwt>`
 * 2. Checks if the caller's session ID (`x-session-id`) has been remotely revoked
 * 3. Updates session last-active timestamp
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
      const decoded = await getAuth().verifyIdToken(token, true);
      user = {
        uid: decoded.uid,
        email: decoded.email || null,
        name: decoded.name || null,
        picture: decoded.picture || null,
        provider: decoded.firebase?.sign_in_provider || 'firebase',
      };
    } else {
      // Decode JWT payload for local development when Firebase Admin key is not present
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

    // Check if the specific session has been revoked remotely
    // Allow /me/sessions/register to proceed so a client can re-activate or register a session
    const isRegisteringSession = req.originalUrl?.includes('/me/sessions/register') || req.path?.endsWith('/register');
    if (sessionId && !isRegisteringSession) {
      try {
        const sessionDoc = await collections.sessions().findOne({ sessionId });
        if (sessionDoc && sessionDoc.revoked) {
          return res.status(401).json({
            error: 'session_revoked',
            message: 'This device session has been signed out remotely.',
          });
        }

        // Asynchronously touch lastActive
        if (sessionDoc) {
          collections.sessions().updateOne(
            { sessionId },
            { $set: { lastActive: Date.now() } }
          ).catch(() => {});
        }
      } catch {
        // Non-blocking
      }
    }

    // Check if account is suspended
    try {
      const userDoc = await collections.users().findOne({ _id: user.uid });
      if (userDoc?.status === 'suspended') {
        return res.status(403).json({
          error: 'account_suspended',
          message: 'Your Harmonix account has been suspended by an administrator.',
        });
      }
      if (userDoc) {
        collections.users().updateOne(
          { _id: user.uid },
          { $set: { lastActiveAt: Date.now() } },
        ).catch(() => {});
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
