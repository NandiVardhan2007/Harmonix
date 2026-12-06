const express = require('express');

function asyncRoute(handler) {
  return (req, res) => Promise.resolve(handler(req, res)).catch((error) => {
    if (error.code === 'FORBIDDEN') return res.status(403).json({ error: 'forbidden' });
    return res.status(503).json({ error: 'service_unavailable' });
  });
}

function createSessionRegisterRouter({ sessions } = {}) {
  const router = express.Router();

  router.post('/register', asyncRoute(async (req, res) => {
    const metadata = req.body || {};
    if (typeof metadata.device_name !== 'string' || typeof metadata.device_type !== 'string' ||
        !['android', 'desktop'].includes(metadata.device_type)) {
      return res.status(400).json({ error: 'invalid_request' });
    }
    const session = await sessions.register(req.userId, req.sessionId, {
      device_name: metadata.device_name,
      device_type: metadata.device_type,
    }, req.supabase);
    if (!session) return res.status(409).json({ error: 'session_not_registered' });
    return res.json({ session });
  }));

  return router;
}

function createSessionRouter({ sessions, pushDevices } = {}) {
  const router = express.Router();

  router.post('/heartbeat', asyncRoute(async (req, res) => {
    const updated = await sessions.heartbeat(req.userId, req.sessionId, req.supabase);
    if (!updated) return res.status(409).json({ error: 'session_not_active' });
    return res.status(204).end();
  }));

  router.get('/', asyncRoute(async (req, res) => {
    return res.json({ sessions: await sessions.list(req.userId, req.supabase) });
  }));

  router.delete('/', asyncRoute(async (req, res) => {
    if (req.query.scope !== 'others') return res.status(400).json({ error: 'invalid_scope' });
    const revoked = await sessions.revokeOthers(req.userId, req.sessionId, req.supabase);
    return res.json({ revoked });
  }));

  router.delete('/:id', asyncRoute(async (req, res) => {
    const revoked = await sessions.revoke(req.userId, req.sessionId, req.params.id, req.supabase);
    if (!revoked) return res.status(404).json({ error: 'session_not_found' });
    return res.status(204).end();
  }));

  return router;
}

function createPushDeviceRouter({ pushDevices } = {}) {
  const router = express.Router();
  router.put('/push-devices', asyncRoute(async (req, res) => {
    const { token, platform } = req.body || {};
    if (typeof token !== 'string' || token.length < 10 || token.length > 4096 ||
        !['android', 'ios', 'web'].includes(platform)) {
      return res.status(400).json({ error: 'invalid_request' });
    }
    await pushDevices.register(req.userId, req.sessionId, { token, platform }, req.supabase);
    return res.status(204).end();
  }));

  router.delete('/push-devices', asyncRoute(async (req, res) => {
    const { token } = req.body || {};
    if (typeof token !== 'string' || token.length < 10 || token.length > 4096) {
      return res.status(400).json({ error: 'invalid_request' });
    }
    await pushDevices.remove(req.userId, req.sessionId, token, req.supabase);
    return res.status(204).end();
  }));

  return router;
}

module.exports = { createSessionRouter, createSessionRegisterRouter, createPushDeviceRouter };
