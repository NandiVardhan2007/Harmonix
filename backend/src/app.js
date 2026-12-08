import express from 'express';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import cors from 'cors';
import helmet from 'helmet';
import { config } from './config.js';
import { getDb } from './db.js';
import { requireAuth } from './middleware/auth.js';
import { rateLimit } from './middleware/rateLimit.js';
import { meRouter } from './routes/me.js';
import { libraryRouter } from './routes/library.js';
import { shareRouter } from './routes/share.js';
import { pairRouter } from './routes/pair.js';
import { authRouter } from './routes/auth.js';
import { friendsRouter } from './routes/friends.js';
import { feedbackRouter } from './routes/feedback.js';
import { filesRouter } from './routes/files.js';
import { adminRouter } from './routes/admin.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

/**
 * Builds the Express app with hardened security headers, rate limiting, and size boundaries.
 * Kept separate from server.js so it can be imported in tests without binding a port.
 */
export function createApp() {
  const app = express();

  // Behind Render's proxy — trust the first hop so req.ip / rate limiting see the
  // real client address rather than the proxy's.
  app.set('trust proxy', 1);

  // Hardened security headers via Helmet
  app.use(
    helmet({
      contentSecurityPolicy: false, // Disabled to allow external cover CDNs and previews to render
      crossOriginEmbedderPolicy: false,
      crossOriginResourcePolicy: { policy: 'cross-origin' },
      dnsPrefetchControl: { allow: false },
      frameguard: { action: 'deny' },
      hidePoweredBy: true,
      hsts: { maxAge: 31536000, includeSubDomains: true, preload: true },
      ieNoOpen: true,
      noSniff: true,
      referrerPolicy: { policy: 'strict-origin-when-cross-origin' },
      xssFilter: true,
    }),
  );

  app.use(
    cors({
      origin: config.corsOrigins.length ? config.corsOrigins : false,
      methods: ['GET', 'POST', 'PUT', 'DELETE', 'OPTIONS'],
      allowedHeaders: ['Content-Type', 'Authorization', 'X-Admin-Key', 'X-Session-Id'],
      maxAge: 86400,
    }),
  );

  // Global IP throttle: 120 requests per minute per IP
  const globalLimiter = rateLimit({ windowMs: 60_000, max: 120, name: 'global' });
  app.use(globalLimiter);

  // Dedicated rate limiter for share and deep link preview scrapers: 30 requests per minute
  const shareLimiter = rateLimit({ windowMs: 60_000, max: 30, name: 'share' });

  // Tighter authenticated rate limit keyed by User UID: 60 requests per minute per account
  const authLimiter = rateLimit({
    windowMs: 60_000,
    max: 60,
    name: 'auth',
    keyGenerator: (req) => req.user?.uid || req.ip,
  });

  // Strict request body limit to protect against memory exhaustion DoS
  app.use(express.json({ limit: '10mb' }));

  // Public root & health check — verifies DB connectivity and satisfies platform health probes
  app.use((req, res, next) => {
    if (req.path === '/' || req.path.includes('health') || req.path === '/ping') {
      res.on('finish', () => {
        console.log(`[probe] ${req.method} ${req.originalUrl} -> ${res.statusCode}`);
      });
    }
    next();
  });

  app.get('/', (_req, res) => {
    res.json({ ok: true, service: 'harmonix-backend', status: 'healthy' });
  });

  app.get(['/health', '/healthz', '/ping', '/api/health', '/api/v1/health'], async (_req, res) => {
    try {
      await getDb().command({ ping: 1 });
      res.json({ ok: true, status: 'healthy' });
    } catch {
      res.status(503).json({ ok: false, error: 'db_unavailable' });
    }
  });

  // Public sponsor endpoint returning configured UPI payment intent / link
  app.get(['/sponsor', '/api/v1/sponsor'], (req, res) => {
    const upiId = config.sponsorUpiId || null;
    const payeeName = config.sponsorPayeeName || '';
    const sponsorUrl = config.sponsorUrl || null;
    const upiUri = upiId
      ? (() => {
          const params = new URLSearchParams({ pa: upiId, tn: 'Sponsor Harmonix', cu: 'INR' });
          if (payeeName) params.set('pn', payeeName);
          return `upi://pay?${params.toString()}`;
        })()
      : null;

    if (req.query.redirect === '1' && (upiUri || sponsorUrl)) {
      return res.redirect(302, upiUri || sponsorUrl);
    }

    res.json({
      configured: Boolean(upiUri || sponsorUrl),
      upiId,
      payeeName,
      upiUri,
      sponsorUrl,
    });
  });

  // Public deep-linking and OpenGraph preview landing pages with rate limiting
  app.use('/share', shareLimiter, shareRouter);
  for (const prefix of ['/track', '/playlist', '/album', '/artist']) {
    app.use(prefix, shareLimiter, (req, res, next) => {
      req.url = prefix + req.url;
      shareRouter(req, res, next);
    });
  }

  // Device pairing for Harmonix Desktop & Mobile (QR Code & Linking Code)
  app.use('/pair', pairRouter);
  app.use('/api/v1/pair', pairRouter);

  // Email OTP verification & password reset routes
  app.use('/auth', authRouter);
  app.use('/api/v1/auth', authRouter);

  // Authenticated routes: requireAuth runs first so authLimiter throttles by user UID
  app.use('/me', requireAuth, authLimiter, meRouter);
  app.use('/api/v1/me', requireAuth, authLimiter, meRouter);
  app.use('/library', requireAuth, authLimiter, libraryRouter);
  app.use('/api/v1/library', requireAuth, authLimiter, libraryRouter);
  app.use('/friends', requireAuth, authLimiter, friendsRouter);
  app.use('/api/v1/friends', requireAuth, authLimiter, friendsRouter);

  // Feedback & bug reports (MongoDB)
  app.use('/feedback', feedbackRouter);
  app.use('/api/v1/feedback', feedbackRouter);

  // Profile pictures & file uploads (Cloudflare R2)
  app.use('/files', filesRouter);
  app.use('/api/v1/files', filesRouter);

  // Admin Panel API & Web Dashboard
  app.use('/admin/api', adminRouter);
  app.get('/admin', (_req, res) => {
    res.sendFile(path.join(__dirname, 'admin', 'index.html'));
  });

  app.use((req, res) => {
    console.log(`[404] ${req.method} ${req.originalUrl}`);
    res.status(404).json({ error: 'not_found' });
  });

  // Central error handler — never leak stack traces or internal errors to client
  // eslint-disable-next-line no-unused-vars
  app.use((err, _req, res, _next) => {
    console.error('[error]', err?.message || err);
    res.status(500).json({ error: 'internal_error' });
  });

  return app;
}
