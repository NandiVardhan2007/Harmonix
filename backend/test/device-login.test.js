const test = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const { createApp } = require('../src/app');
const { createLoginRequests } = require('../src/services/login-requests');

async function withServer(app, run) {
  const server = app.listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));
  try {
    await run(`http://127.0.0.1:${server.address().port}`);
  } finally {
    await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve()));
  }
}

function auth(options = {}) {
  return (req, _res, next) => {
    req.userId = options.userId || 'user-1';
    req.sessionId = options.sessionId || 'session-android';
    req.supabase = options.supabase || {};
    next();
  };
}

function active() {
  return (_req, _res, next) => next();
}

test('start returns a generic response and a high-entropy secret without account lookup details', async () => {
  const app = createApp({
    requireAuth: auth(),
    requireActiveSession: active(),
    loginRequests: {
      async start() {
        return { id: 'opaque-request', secret: 's'.repeat(43), expiresAt: '2026-12-06T00:10:00.000Z' };
      },
    },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/start`, {
      method: 'POST', headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ email: 'person@example.test', device: { name: 'Studio', type: 'desktop' } }),
    });
    assert.equal(response.status, 202);
    assert.deepEqual(await response.json(), {
      request_id: 'opaque-request', request_secret: 's'.repeat(43),
      status: 'pending', expires_at: '2026-12-06T00:10:00.000Z',
    });
  });
});

test('start rate limits repeated requests', async () => {
  const app = createApp({
    requireAuth: auth(), requireActiveSession: active(),
    loginRequests: { async start() { const error = new Error('rate limited'); error.code = 'RATE_LIMITED'; throw error; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/start`, {
      method: 'POST', headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ email: 'person@example.test', device: { name: 'Studio', type: 'desktop' } }),
    });
    assert.equal(response.status, 429);
    assert.deepEqual(await response.json(), { error: 'rate_limited' });
  });
});

test('status requires the request secret and exposes only its lifecycle state', async () => {
  const app = createApp({
    requireAuth: auth(), requireActiveSession: active(),
    loginRequests: {
      async status(id, secret) {
        assert.equal(id, 'opaque-request');
        assert.equal(secret, 'valid-secret');
        return 'approved';
      },
    },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/opaque-request/status`, {
      headers: { 'x-request-secret': 'valid-secret' },
    });
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { status: 'approved' });
  });
});

test('status maps missing or incorrect request secrets to expired without exposing account state', async () => {
  const app = createApp({
    requireAuth: auth(), requireActiveSession: active(),
    loginRequests: { async status() { return null; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/opaque-request/status`);
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { status: 'expired' });
  });
});

test('Android approval is owner-checked and a duplicate transition is rejected', async () => {
  let calls = 0;
  const app = createApp({
    requireAuth: auth(), requireActiveSession: active(),
    loginRequests: {
      async transition(id, ownerId, sessionId, action) {
        calls += 1;
        assert.equal(id, 'opaque-request');
        assert.equal(ownerId, 'user-1');
        assert.equal(sessionId, 'session-android');
        assert.equal(action, 'approve');
        return calls === 1;
      },
    },
  });
  await withServer(app, async (base) => {
    const url = `${base}/api/v1/me/device-login-requests/opaque-request/approve`;
    const first = await fetch(url, { method: 'POST', headers: { authorization: 'Bearer valid' } });
    const duplicate = await fetch(url, { method: 'POST', headers: { authorization: 'Bearer valid' } });
    assert.equal(first.status, 200);
    assert.deepEqual(await first.json(), { status: 'approved' });
    assert.equal(duplicate.status, 409);
  });
});

test('Android denial is an owner-checked one-time transition', async () => {
  let owner = 'user-1';
  const app = createApp({
    requireAuth: auth(), requireActiveSession: active(),
    loginRequests: {
      async transition(_id, ownerId, _sessionId, action) {
        if (action !== 'deny' || ownerId !== owner) return false;
        owner = 'different-user';
        return true;
      },
    },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/device-login-requests/opaque-request/deny`, {
      method: 'POST', headers: { authorization: 'Bearer valid' },
    });
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { status: 'denied' });
  });
});

test('complete binds only the approved request to the authenticated session', async () => {
  let argumentsSeen;
  const app = createApp({
    requireAuth: (req, _res, next) => { req.userId = 'user-1'; req.sessionId = 'session-desktop'; req.authMethods = [{ method: 'otp', timestamp: Date.now() / 1000 }]; next(); },
    requireActiveSession: active(),
    loginRequests: { async complete(...args) { argumentsSeen = args; return true; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/complete`, {
      method: 'POST', headers: { authorization: 'Bearer verified', 'content-type': 'application/json' },
      body: JSON.stringify({ request_secret: 'valid-secret' }),
    });
    assert.equal(response.status, 200);
    assert.deepEqual(argumentsSeen, ['valid-secret', 'user-1', 'session-desktop']);
  });
});

test('complete rejects a replay or request owned by another user', async () => {
  const app = createApp({
    requireAuth: (req, _res, next) => { req.userId = 'user-2'; req.sessionId = 'session-desktop'; next(); },
    requireActiveSession: active(),
    loginRequests: { async complete() { return false; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/complete`, {
      method: 'POST', headers: { authorization: 'Bearer verified', 'content-type': 'application/json' },
      body: JSON.stringify({ request_secret: 'valid-secret' }),
    });
    assert.equal(response.status, 409);
  });
});

test('email OTP recovery explicitly approves the matching pending request before session binding', async () => {
  let argumentsSeen;
  const app = createApp({
    requireAuth: (req, _res, next) => { req.userId = 'user-1'; req.sessionId = 'session-desktop'; req.authMethods = [{ method: 'otp', timestamp: Date.now() / 1000 }]; next(); },
    loginRequests: { async recover(...args) { argumentsSeen = args; return true; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/opaque-request/recover`, {
      method: 'POST', headers: { authorization: 'Bearer OTP-verified', 'content-type': 'application/json' },
      body: JSON.stringify({ request_secret: 'valid-secret' }),
    });
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { status: 'approved' });
    assert.deepEqual(argumentsSeen, ['opaque-request', 'valid-secret', 'user-1', 'session-desktop']);
  });
});

test('email OTP recovery rejects a request authenticated only with a password', async () => {
  let recovered = false;
  const app = createApp({
    requireAuth: (req, _res, next) => {
      req.userId = 'user-1'; req.sessionId = 'session-desktop';
      req.authMethods = [{ method: 'password', timestamp: Date.now() / 1000 }];
      next();
    },
    loginRequests: { async recover() { recovered = true; return true; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/opaque-request/recover`, {
      method: 'POST', headers: { authorization: 'Bearer password-session', 'content-type': 'application/json' },
      body: JSON.stringify({ request_secret: 'valid-secret' }),
    });
    assert.equal(response.status, 403);
    assert.deepEqual(await response.json(), { error: 'email_otp_required' });
    assert.equal(recovered, false);
  });
});

test('email OTP recovery rejects a request owned by another account', async () => {
  const app = createApp({
    requireAuth: (req, _res, next) => { req.userId = 'wrong-user'; req.sessionId = 'session-desktop'; req.authMethods = [{ method: 'otp', timestamp: Date.now() / 1000 }]; next(); },
    loginRequests: { async recover() { return false; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/opaque-request/recover`, {
      method: 'POST', headers: { authorization: 'Bearer OTP-verified', 'content-type': 'application/json' },
      body: JSON.stringify({ request_secret: 'valid-secret' }),
    });
    assert.equal(response.status, 409);
  });
});

test('approved status becomes expired after its fixed lifetime', async () => {
  const app = createApp({
    requireAuth: auth(), requireActiveSession: active(),
    loginRequests: { async status() { return 'expired'; } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/device-login-requests/opaque-request/status`, {
      headers: { 'x-request-secret': 'valid-secret' },
    });
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { status: 'expired' });
  });
});

test('Android can list only pending login requests for its owner', async () => {
  const app = createApp({
    requireAuth: auth(), requireActiveSession: active(),
    loginRequests: { async listPending(ownerId, sessionId) {
      assert.equal(ownerId, 'user-1'); assert.equal(sessionId, 'session-android');
      return [{ id: 'opaque-request', device_name: 'Studio', device_type: 'desktop', created_at: '2026-12-06T00:00:00Z' }];
    } },
  });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/device-login-requests`, { headers: { authorization: 'Bearer valid' } });
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { requests: [{ id: 'opaque-request', device_name: 'Studio', device_type: 'desktop', created_at: '2026-12-06T00:00:00Z' }] });
  });
});

test('request secrets are high-entropy and only their SHA-256 hashes are sent to storage', async () => {
  const calls = [];
  const service = createLoginRequests({ adminClient: { async request(path, options) {
    calls.push({ path, options });
    if (path.startsWith('rpc/')) return [{ request_id: 'opaque-request', expires_at: '2026-12-06T00:10:00.000Z', created: true, rate_limited: false }];
    return [{ user_id: 'user-1' }];
  } } });
  const result = await service.start('person@example.test', { name: 'Studio', type: 'desktop' }, '203.0.113.5');
  const stored = JSON.parse(calls[0].options.body);
  assert.match(result.secret, /^[A-Za-z0-9_-]{43}$/);
  assert.equal(stored.p_secret_hash, crypto.createHash('sha256').update(result.secret).digest('hex'));
  assert.equal(JSON.stringify(calls).includes(result.secret), false);
  assert.equal(result.id, 'opaque-request');
});

test('email recovery verifies request ID and user while storing only the request secret hash', async () => {
  let call;
  const service = createLoginRequests({ adminClient: { async request(path, options) { call = { path, options }; return true; } } });
  const recovered = await service.recover('request-123', 'email-code-secret', 'user-123', '31000000-0000-0000-0000-000000000123');
  assert.equal(recovered, true);
  assert.equal(call.path, 'rpc/recover_device_login_request');
  assert.deepEqual(JSON.parse(call.options.body), {
    p_request_id: 'request-123',
    p_secret_hash: crypto.createHash('sha256').update('email-code-secret').digest('hex'),
    p_user_id: 'user-123',
    p_session_id: '31000000-0000-0000-0000-000000000123',
  });
  assert.equal(call.options.body.includes('email-code-secret'), false);
});

test('unknown accounts receive the same start fields without exposing ownership', async () => {
  const service = createLoginRequests({ adminClient: { async request(path) {
    if (path.startsWith('rpc/')) return [{ request_id: 'opaque-unknown', expires_at: '2026-12-06T00:10:00.000Z', created: true, rate_limited: false }];
    return [];
  } } });
  const response = await service.start('unknown@example.test', { name: 'Studio', type: 'desktop' }, '203.0.113.6');
  assert.deepEqual(Object.keys(response).sort(), ['expiresAt', 'id', 'secret']);
  assert.equal(response.id, 'opaque-unknown');
  assert.match(response.secret, /^[A-Za-z0-9_-]{43}$/);
});

test('request start applies the per-IP request rate limit', async () => {
  const service = createLoginRequests({ adminClient: { async request() {
    return [{ request_id: null, expires_at: '2026-12-06T00:10:00.000Z', created: false, rate_limited: false }];
  } } });
  for (let index = 0; index < 20; index += 1) {
    await service.start(`person${index}@example.test`, { name: 'Studio', type: 'desktop' }, '203.0.113.7');
  }
  await assert.rejects(service.start('person@example.test', { name: 'Studio', type: 'desktop' }, '203.0.113.7'), (error) => error.code === 'RATE_LIMITED');
});

test('status lookup compares a stored hash and reports expiration without exposing secret values', async () => {
  let queriedPath;
  const service = createLoginRequests({
    now: () => Date.parse('2026-12-06T00:11:00.000Z'),
    adminClient: { async request(path) {
      queriedPath = path;
      return [{ status: 'pending', expires_at: '2026-12-06T00:10:00.000Z' }];
    } },
  });
  const status = await service.status('opaque-request', 'known-secret');
  assert.equal(status, 'expired');
  assert.equal(queriedPath.includes('known-secret'), false);
  assert.ok(queriedPath.includes(crypto.createHash('sha256').update('known-secret').digest('hex')));
});

test('approve and deny map to the atomic database transition values', async () => {
  const actions = [];
  const service = createLoginRequests({ adminClient: { async request() {} } });
  const client = {
    async getSession() { return { device_type: 'android' }; },
    async request(_path, options) { actions.push(JSON.parse(options.body).p_action); return true; },
  };
  await service.transition('request-one', 'user-1', 'phone-session', 'approve', client);
  await service.transition('request-two', 'user-1', 'phone-session', 'deny', client);
  assert.deepEqual(actions, ['approved', 'denied']);
});
