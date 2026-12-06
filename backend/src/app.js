const express = require('express');
const cors = require('cors');
const helmet = require('helmet');
const { requireAuth } = require('./middleware/require-auth');
const { requireActiveSession } = require('./middleware/require-active-session');

function createApp(dependencies = {}) {
  const app = express();
  const allowedOrigins = dependencies.allowedOrigins ??
    (process.env.CORS_ORIGINS || '').split(',').map((origin) => origin.trim()).filter(Boolean);
  const checkSupabase = dependencies.checkSupabase || (async () => false);

  app.disable('x-powered-by');
  app.use(helmet());
  app.use(cors({
    origin(origin, callback) {
      callback(null, !origin || allowedOrigins.includes(origin));
    },
  }));
  app.use(express.json({ limit: '100kb' }));

  app.get('/ping', (_request, response) => response.status(200).json({ ok: true }));
  app.get('/api/v1/health', async (_request, response) => {
    try {
      const connected = await checkSupabase();
      return response.status(connected ? 200 : 503).json({ ok: Boolean(connected) });
    } catch {
      return response.status(503).json({ ok: false });
    }
  });

  app.use('/api/v1', dependencies.requireAuth || requireAuth, dependencies.requireActiveSession || requireActiveSession);

  return app;
}

module.exports = { createApp };
