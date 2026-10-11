import { getAuth } from '../firebase.js';

/**
 * Verifies the Firebase ID token in `Authorization: Bearer <jwt>` and attaches
 * the caller's uid/email to `req.user`. Every data route sits behind this, so
 * a request can only ever touch its own uid's documents. Rejects with 401 on a
 * missing, malformed, or invalid/expired token.
 */
export async function requireAuth(req, res, next) {
  const header = req.get('authorization') || '';
  const match = header.match(/^Bearer (.+)$/i);
  if (!match) {
    return res.status(401).json({ error: 'missing_token' });
  }
  try {
    // checkRevoked=true so a signed-out/disabled session is rejected immediately
    // rather than remaining valid until the token's natural expiry.
    const decoded = await getAuth().verifyIdToken(match[1], true);
    req.user = {
      uid: decoded.uid,
      email: decoded.email || null,
      name: decoded.name || null,
    };
    next();
  } catch {
    // Do not echo the token or the raw Firebase error to the client.
    res.status(401).json({ error: 'invalid_token' });
  }
}
