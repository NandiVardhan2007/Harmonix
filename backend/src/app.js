const express = require('express');
const cors = require('cors');
const helmet = require('helmet');
const { requireAuth } = require('./middleware/require-auth');
const { requireActiveSession } = require('./middleware/require-active-session');
const { createDeviceLoginRouter, createDeviceLoginCompleteRouter, createDeviceLoginRecoverRouter, createMeDeviceLoginRouter } = require('./routes/device-login');
const { createSessionRouter, createSessionRegisterRouter, createPushDeviceRouter } = require('./routes/sessions');
const { createLibraryRouter } = require('./routes/library');
const { createAccountRouter } = require('./routes/account');
const { createSupportRouter } = require('./routes/support');

function createApp(dependencies = {}) {
  const app = express();
  const allowedOrigins = dependencies.allowedOrigins ??
    (process.env.CORS_ORIGINS || '').split(',').map((origin) => origin.trim()).filter(Boolean);
  const checkSupabase = dependencies.checkSupabase || (async () => false);

  app.disable('x-powered-by');
  app.set('trust proxy', 1);
  app.use(helmet());
  app.use(cors({
    origin(origin, callback) {
      const localDesktopOrigin = /^tauri:\/\/localhost$|^https?:\/\/(localhost|127\.0\.0\.1|tauri\.localhost)(:\d+)?$/i.test(origin || '');
      callback(null, !origin || allowedOrigins.includes(origin) || localDesktopOrigin);
    },
  }));
  app.use(express.json({ limit: '1mb' }));

  app.get('/ping', (_request, response) => response.status(200).json({ ok: true }));
  app.get('/api/v1/health', async (_request, response) => {
    try {
      const connected = await checkSupabase();
      return response.status(connected ? 200 : 503).json({ ok: Boolean(connected) });
    } catch {
      return response.status(503).json({ ok: false });
    }
  });

  app.use('/api/v1/device-login-requests', createDeviceLoginRouter({ loginRequests: dependencies.loginRequests }));
  app.use('/api/v1', createSupportRouter({ support: dependencies.support, optionalAuth: dependencies.optionalSupportAuth, rateLimit: dependencies.supportRateLimit }));
  app.use('/api/v1', dependencies.requireAuth || requireAuth);
  app.use('/api/v1/device-login-requests', createDeviceLoginCompleteRouter({ loginRequests: dependencies.loginRequests }));
  app.use('/api/v1/device-login-requests', createDeviceLoginRecoverRouter({ loginRequests: dependencies.loginRequests }));
  app.use('/api/v1/me/sessions', createSessionRegisterRouter({ sessions: dependencies.sessions }));
  app.use('/api/v1', dependencies.requireActiveSession || requireActiveSession);
  app.use('/api/v1/me', createMeDeviceLoginRouter({ loginRequests: dependencies.loginRequests }));
  app.use('/api/v1/me/sessions', createSessionRouter({ sessions: dependencies.sessions }));
  app.use('/api/v1/me', createPushDeviceRouter({ pushDevices: dependencies.pushDevices }));
  app.use('/api/v1/library', createLibraryRouter({ library: dependencies.library }));
  app.use('/api/v1/me', createAccountRouter({ account: dependencies.account }));

  return app;
}

module.exports = { createApp };
