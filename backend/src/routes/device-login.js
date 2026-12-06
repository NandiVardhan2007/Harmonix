const express = require('express');

function asyncRoute(handler) {
  return (req, res) => Promise.resolve(handler(req, res)).catch((error) => {
    if (error.code === 'RATE_LIMITED') return res.status(429).json({ error: 'rate_limited' });
    if (error.code === 'FORBIDDEN') return res.status(403).json({ error: 'forbidden' });
    return res.status(503).json({ error: 'service_unavailable' });
  });
}

function createDeviceLoginRouter({ loginRequests } = {}) {
  const router = express.Router();

  router.post('/start', asyncRoute(async (req, res) => {
    const email = typeof req.body?.email === 'string' ? req.body.email.trim() : '';
    const device = req.body?.device;
    if (!email || email.length > 320 || !device || typeof device.name !== 'string' ||
        typeof device.type !== 'string' || device.type !== 'desktop') {
      return res.status(400).json({ error: 'invalid_request' });
    }
    const result = await loginRequests.start(email, device, req.ip);
    return res.status(202).json({
      request_id: result.id,
      request_secret: result.secret,
      status: 'pending',
      expires_at: result.expiresAt,
    });
  }));

  router.get('/:id/status', asyncRoute(async (req, res) => {
    const secret = req.get('x-request-secret') || '';
    const status = secret ? await loginRequests.status(req.params.id, secret) : null;
    return res.json({ status: ['pending', 'approved', 'denied', 'expired'].includes(status) ? status : 'expired' });
  }));

  return router;
}

function createDeviceLoginCompleteRouter({ loginRequests } = {}) {
  const router = express.Router();
  router.post('/complete', asyncRoute(async (req, res) => {
    const secret = typeof req.body?.request_secret === 'string' ? req.body.request_secret : '';
    if (!secret) return res.status(400).json({ error: 'invalid_request' });
    const completed = await loginRequests.complete(secret, req.userId, req.sessionId);
    if (!completed) return res.status(409).json({ error: 'request_not_approved' });
    return res.status(200).json({ status: 'approved' });
  }));
  return router;
}

function createDeviceLoginRecoverRouter({ loginRequests, now = () => Date.now() } = {}) {
  const router = express.Router();
  router.post('/:id/recover', asyncRoute(async (req, res) => {
    const secret = typeof req.body?.request_secret === 'string' ? req.body.request_secret : '';
    if (!secret) return res.status(400).json({ error: 'invalid_request' });
    const nowSeconds = now() / 1000;
    const hasFreshEmailOtp = (req.authMethods || []).some(({ method, timestamp }) =>
      ['otp', 'email/signup'].includes(method) && Number.isFinite(timestamp) &&
      timestamp <= nowSeconds + 30 && timestamp >= nowSeconds - 10 * 60);
    if (!hasFreshEmailOtp) return res.status(403).json({ error: 'email_otp_required' });
    const recovered = await loginRequests.recover(req.params.id, secret, req.userId, req.sessionId);
    if (!recovered) return res.status(409).json({ error: 'request_not_recoverable' });
    return res.status(200).json({ status: 'approved' });
  }));
  return router;
}

function createMeDeviceLoginRouter({ loginRequests } = {}) {
  const router = express.Router();
  router.get('/device-login-requests', asyncRoute(async (req, res) => {
    const requests = await loginRequests.listPending(req.userId, req.sessionId, req.supabase);
    return res.json({ requests });
  }));

  router.post('/device-login-requests/:id/:action', asyncRoute(async (req, res) => {
    if (!['approve', 'deny'].includes(req.params.action)) return res.status(404).json({ error: 'not_found' });
    const action = req.params.action;
    const changed = await loginRequests.transition(req.params.id, req.userId, req.sessionId, action, req.supabase);
    if (!changed) return res.status(409).json({ error: 'request_not_pending' });
    return res.json({ status: action === 'approve' ? 'approved' : 'denied' });
  }));

  return router;
}

module.exports = { createDeviceLoginRouter, createDeviceLoginCompleteRouter, createDeviceLoginRecoverRouter, createMeDeviceLoginRouter };
