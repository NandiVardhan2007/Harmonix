import crypto from 'node:crypto';
import { Router } from 'express';
import { collections } from '../db.js';
import { getAuth, isFirebaseReady } from '../firebase.js';
import { sendOtpEmail } from '../mailer.js';
import { rateLimit } from '../middleware/rateLimit.js';

export const authRouter = Router();

const otpLimiter = rateLimit({ windowMs: 60_000, max: 10, name: 'auth_otp' });

const OTP_TTL_MS = 10 * 60_000;
const MAX_ATTEMPTS = 5;

function normalizeEmail(raw) {
  return String(raw || '').trim().toLowerCase();
}

function isValidEmail(email) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}

function hashOtp(email, purpose, code) {
  return crypto
    .createHash('sha256')
    .update(`${purpose}:${email}:${String(code).trim()}`)
    .digest('hex');
}

async function createAndSendOtp(email, purpose) {
  const code = String(crypto.randomInt(100000, 1000000));
  const now = Date.now();
  const expiresAt = now + OTP_TTL_MS;

  await collections.emailOtps().updateOne(
    { _id: `${purpose}:${email}` },
    {
      $set: {
        email,
        purpose,
        codeHash: hashOtp(email, purpose, code),
        attempts: 0,
        createdAt: now,
        expiresAt,
        expiresAtDate: new Date(expiresAt),
      },
    },
    { upsert: true },
  );

  return sendOtpEmail({ to: email, code, purpose });
}

async function verifyStoredOtp(email, purpose, code, { consumeOnSuccess = true } = {}) {
  const key = `${purpose}:${email}`;
  const doc = await collections.emailOtps().findOne({ _id: key });
  if (!doc) {
    return { ok: false, status: 400, error: 'otp_not_found', message: 'No verification code found. Please request a new one.' };
  }
  if (Date.now() > doc.expiresAt) {
    await collections.emailOtps().deleteOne({ _id: key });
    return { ok: false, status: 400, error: 'otp_expired', message: 'Verification code expired. Please request a new one.' };
  }
  if ((doc.attempts || 0) >= MAX_ATTEMPTS) {
    await collections.emailOtps().deleteOne({ _id: key });
    return { ok: false, status: 429, error: 'too_many_attempts', message: 'Too many invalid attempts. Please request a new code.' };
  }

  const candidateHash = hashOtp(email, purpose, code);
  if (candidateHash !== doc.codeHash) {
    await collections.emailOtps().updateOne(
      { _id: key },
      { $inc: { attempts: 1 } },
    );
    return { ok: false, status: 400, error: 'invalid_otp', message: 'Invalid 6-digit verification code.' };
  }

  if (consumeOnSuccess) {
    await collections.emailOtps().deleteOne({ _id: key });
  }
  return { ok: true, key };
}

/**
 * POST /auth/otp/send
 * Sends a 6-digit email verification code for signup.
 */
authRouter.post('/otp/send', otpLimiter, async (req, res, next) => {
  try {
    const email = normalizeEmail(req.body?.email);
    const purpose = req.body?.purpose === 'recovery' ? 'recovery' : 'signup';
    if (!isValidEmail(email)) {
      return res.status(400).json({ error: 'invalid_email', message: 'Please enter a valid email address.' });
    }

    const delivery = await createAndSendOtp(email, purpose);
    res.json({ ok: true, sent: true, provider: delivery.provider });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /auth/otp/verify
 * Verifies the 6-digit signup OTP and marks the Firebase user's email as verified.
 */
authRouter.post('/otp/verify', otpLimiter, async (req, res, next) => {
  try {
    const email = normalizeEmail(req.body?.email);
    const code = String(req.body?.code || req.body?.token || '').trim();
    const purpose = req.body?.purpose === 'recovery' ? 'recovery' : 'signup';

    if (!isValidEmail(email) || !code) {
      return res.status(400).json({ error: 'missing_fields', message: 'Email and 6-digit code are required.' });
    }

    const result = await verifyStoredOtp(email, purpose, code);
    if (!result.ok) {
      return res.status(result.status).json({ error: result.error, message: result.message });
    }

    if (purpose === 'signup' && isFirebaseReady() && getAuth()) {
      try {
        const fbUser = await getAuth().getUserByEmail(email);
        if (!fbUser.emailVerified) {
          await getAuth().updateUser(fbUser.uid, { emailVerified: true });
        }
      } catch (err) {
        if (err?.code !== 'auth/user-not-found') {
          console.warn('[auth] Could not mark Firebase emailVerified:', err.message);
        }
      }
    }

    res.json({ ok: true, verified: true });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /auth/password-reset/send
 * Sends a 6-digit password recovery code via email.
 */
authRouter.post('/password-reset/send', otpLimiter, async (req, res, next) => {
  try {
    const email = normalizeEmail(req.body?.email);
    if (!isValidEmail(email)) {
      return res.status(400).json({ error: 'invalid_email', message: 'Please enter a valid email address.' });
    }

    if (isFirebaseReady() && getAuth()) {
      try {
        await getAuth().getUserByEmail(email);
      } catch (err) {
        if (err?.code === 'auth/user-not-found') {
          return res.status(404).json({
            error: 'user_not_found',
            message: 'No Harmonix account found for that email address.',
          });
        }
        throw err;
      }
    }

    const delivery = await createAndSendOtp(email, 'recovery');
    res.json({ ok: true, sent: true, provider: delivery.provider });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /auth/password-reset/confirm
 * Verifies the 6-digit recovery code and updates the user's Firebase password.
 */
authRouter.post('/password-reset/confirm', otpLimiter, async (req, res, next) => {
  try {
    const email = normalizeEmail(req.body?.email);
    const code = String(req.body?.code || req.body?.token || '').trim();
    const newPassword = String(req.body?.newPassword || req.body?.password || '');

    if (!isValidEmail(email) || !code || newPassword.length < 6) {
      return res.status(400).json({
        error: 'invalid_request',
        message: 'Valid email, 6-digit code, and password (min 6 chars) are required.',
      });
    }

    const result = await verifyStoredOtp(email, 'recovery', code, { consumeOnSuccess: false });
    if (!result.ok) {
      return res.status(result.status).json({ error: result.error, message: result.message });
    }

    if (!isFirebaseReady() || !getAuth()) {
      return res.status(503).json({
        error: 'firebase_admin_unavailable',
        message: 'Firebase Admin SDK is not configured on the server.',
      });
    }

    const fbUser = await getAuth().getUserByEmail(email);
    await getAuth().updateUser(fbUser.uid, {
      password: newPassword,
      emailVerified: true,
    });
    await collections.emailOtps().deleteOne({ _id: result.key });
    await Promise.all([
      getAuth().revokeRefreshTokens(fbUser.uid).catch(() => {}),
      collections.sessions().updateMany(
        { uid: fbUser.uid },
        { $set: { revoked: true, revokedAt: Date.now() } },
      ).catch(() => {}),
    ]);

    res.json({ ok: true, updated: true });
  } catch (err) {
    if (err?.code === 'auth/user-not-found') {
      return res.status(404).json({ error: 'user_not_found', message: 'No account found for that email.' });
    }
    next(err);
  }
});
