import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import { config } from './config.js';
import { getDb } from './db.js';
import { requireAuth } from './middleware/auth.js';
import { rateLimit } from './middleware/rateLimit.js';
import { meRouter } from './routes/me.js';
import { libraryRouter } from './routes/library.js';
import { shareRouter } from './routes/share.js';

/**
 * Builds the Express app. Kept separate from server.js so it can be imported
 * in tests without binding a port.
 */
export function createApp() {
  const app = express();

  // Behind Render's proxy — trust the first hop so req.ip / rate limiting see the
  // real client address rather than the proxy's.
  app.set('trust proxy', 1);

  // Content security policy is disabled so dynamic music previews and remote cover CDN images render.
  app.use(helmet({ contentSecurityPolicy: false }));
  app.use(
    cors({
      origin: config.corsOrigins.length ? config.corsOrigins : false,
    }),
  );

  // Global throttle on every request, plus a tighter limit on the authenticated
  // (token-verifying, DB-writing) routes to blunt credential/token brute force and
  // write-amplification abuse.
  const globalLimiter = rateLimit({ windowMs: 60_000, max: 120, name: 'global' });
  const authLimiter = rateLimit({ windowMs: 60_000, max: 30, name: 'auth' });
  app.use(globalLimiter);

  app.use(express.json({ limit: '2mb' }));

  // Public health check — verifies DB connectivity, not just process liveness, so a
  // broken Mongo connection makes Render's health check fail instead of routing to it.
  app.get('/health', async (_req, res) => {
    try {
      await getDb().command({ ping: 1 });
      res.json({ ok: true });
    } catch {
      res.status(503).json({ ok: false, error: 'db_unavailable' });
    }
  });

  // Public deep-linking and OpenGraph preview landing pages.
  app.use('/share', shareRouter);
  app.use('/track', (req, res, next) => {
    req.url = '/track' + req.url;
    shareRouter(req, res, next);
  });
  app.use('/playlist', (req, res, next) => {
    req.url = '/playlist' + req.url;
    shareRouter(req, res, next);
  });
  app.use('/album', (req, res, next) => {
    req.url = '/album' + req.url;
    shareRouter(req, res, next);
  });
  app.use('/artist', (req, res, next) => {
    req.url = '/artist' + req.url;
    shareRouter(req, res, next);
  });

  // Everything below requires a valid Firebase ID token.
  app.use('/me', authLimiter, requireAuth, meRouter);
  app.use('/library', authLimiter, requireAuth, libraryRouter);

  app.use((_req, res) => res.status(404).json({ error: 'not_found' }));

  // Central error handler — never leak internals to the client.
  // eslint-disable-next-line no-unused-vars
  app.use((err, _req, res, _next) => {
    console.error('[error]', err?.message || err);
    res.status(500).json({ error: 'internal_error' });
  });

  return app;
}
