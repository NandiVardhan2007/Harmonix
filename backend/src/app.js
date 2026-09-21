import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import { config } from './config.js';
import { requireAuth } from './middleware/auth.js';
import { meRouter } from './routes/me.js';
import { libraryRouter } from './routes/library.js';

/**
 * Builds the Express app. Kept separate from server.js so it can be imported
 * in tests without binding a port.
 */
export function createApp() {
  const app = express();

  app.use(helmet());
  app.use(
    cors({
      origin: config.corsOrigins.length ? config.corsOrigins : false,
    }),
  );
  app.use(express.json({ limit: '2mb' }));

  // Public health check — no auth, no DB touch beyond process liveness.
  app.get('/health', (_req, res) => res.json({ ok: true }));

  // Everything below requires a valid Firebase ID token.
  app.use('/me', requireAuth, meRouter);
  app.use('/library', requireAuth, libraryRouter);

  app.use((_req, res) => res.status(404).json({ error: 'not_found' }));

  // Central error handler — never leak internals to the client.
  // eslint-disable-next-line no-unused-vars
  app.use((err, _req, res, _next) => {
    console.error('[error]', err?.message || err);
    res.status(500).json({ error: 'internal_error' });
  });

  return app;
}
