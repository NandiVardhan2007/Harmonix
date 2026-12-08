import crypto from 'node:crypto';
import { config } from '../config.js';
import { collections } from '../db.js';
import { getAuth, isFirebaseReady } from '../firebase.js';

function safeEqual(a, b) {
  const bufA = Buffer.from(String(a || ''));
  const bufB = Buffer.from(String(b || ''));
  if (bufA.length !== bufB.length || bufA.length === 0) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

export function isAllowlistedAdmin(uid, email) {
  return (
    (uid && config.adminUids.includes(uid)) ||
    (email && config.adminEmails.includes(String(email).toLowerCase()))
  );
}

/**
 * Admin authorization middleware.
 * Accepts:
 *  1) X-Admin-Key header matching ADMIN_API_KEY
 *  2) Authorization: Bearer <firebase-id-token> for a user with role === 'admin' or listed in ADMIN_EMAILS/ADMIN_UIDS
 */
export async function requireAdmin(req, res, next) {
  const adminKey = req.get('x-admin-key') || '';
  if (config.adminApiKey && safeEqual(adminKey, config.adminApiKey)) {
    req.admin = { type: 'api_key', email: 'admin@harmonix.local', uid: 'admin_key' };
    return next();
  }

  const header = req.get('authorization') || '';
  const match = header.match(/^Bearer (.+)$/i);
  const token = match ? match[1].trim() : '';
  if (!token) {
    return res.status(401).json({
      error: 'admin_unauthorized',
      message: 'Admin API key or admin Firebase token required.',
    });
  }

  try {
    let uid = null;
    let email = null;

    if (isFirebaseReady() && getAuth()) {
      const decoded = await getAuth().verifyIdToken(token, true);
      uid = decoded.uid;
      email = decoded.email || null;
      if (decoded.admin === true) {
        req.admin = { type: 'firebase_claim', uid, email };
        return next();
      }
    } else if (config.nodeEnv !== 'production' && token.startsWith('dev_')) {
      uid = token;
      email = `${token}@harmonix.local`;
    }

    if (!uid) {
      return res.status(401).json({ error: 'invalid_admin_token' });
    }

    const userDoc = await collections.users().findOne({ _id: uid });

    if (isAllowlistedAdmin(uid, email) || userDoc?.role === 'admin') {
      req.admin = { type: 'user_role', uid, email };
      return next();
    }

    return res.status(403).json({
      error: 'admin_forbidden',
      message: 'This account does not have administrator privileges.',
    });
  } catch {
    return res.status(401).json({ error: 'invalid_admin_token' });
  }
}
