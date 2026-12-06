const test = require('node:test');
const assert = require('node:assert/strict');
const { createApp } = require('../src/app');
const { createSessions } = require('../src/services/sessions');

async function withServer(app, run) {
  const server = app.listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));
  try { await run(`http://127.0.0.1:${server.address().port}`); }
  finally { await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve())); }
}

function buildApp({ sessions = {}, pushDevices = {}, userId = 'user-1', sessionId = 'session-current' } = {}) {
  return createApp({
    requireAuth: (req, _res, next) => { req.userId = userId; req.sessionId = sessionId; next(); },
    requireActiveSession: (_req, _res, next) => next(),
    sessions,
    pushDevices,
  });
}

test('register associates device metadata with the authenticated session', async () => {
  let registered;
  const app = buildApp({ sessions: { async register(...args) { registered = args; return { id: 'session-current', status: 'approved' }; } } });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/sessions/register`, {
      method: 'POST', headers: { authorization: 'Bearer valid', 'content-type': 'application/json' },
      body: JSON.stringify({ device_name: 'Pixel', device_type: 'android' }),
    });
    assert.equal(response.status, 200);
    assert.deepEqual(registered, ['user-1', 'session-current', { device_name: 'Pixel', device_type: 'android' }, undefined]);
    assert.deepEqual(await response.json(), { session: { id: 'session-current', status: 'approved' } });
  });
});

test('heartbeat updates presence without extending or changing approval', async () => {
  let called = false;
  const app = buildApp({ sessions: { async heartbeat(userId, sessionId) { called = true; assert.equal(userId, 'user-1'); assert.equal(sessionId, 'session-current'); return true; } } });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/sessions/heartbeat`, { method: 'POST', headers: { authorization: 'Bearer valid' } });
    assert.equal(response.status, 204);
    assert.equal(called, true);
  });
});

test('heartbeat database operation only updates presence and never changes expiry', async () => {
  let call;
  const sessions = createSessions();
  await sessions.heartbeat('user-1', 'session-current', {
    async request(path, options) { call = { path, body: options.body }; return true; },
  });
  assert.deepEqual(call, { path: 'rpc/heartbeat_device_session', body: '{}' });
});

test('lists the caller’s active sessions', async () => {
  const sessions = [{ id: 'session-current', device_name: 'Pixel', status: 'approved' }, { id: 'session-other', device_name: 'Studio', status: 'approved' }];
  const app = buildApp({ sessions: { async list(userId) { assert.equal(userId, 'user-1'); return sessions; } } });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/sessions`, { headers: { authorization: 'Bearer valid' } });
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { sessions });
  });
});

test('revokes a selected session owned by the caller', async () => {
  let args;
  const app = buildApp({ sessions: { async revoke(...values) { args = values; return true; } } });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/sessions/session-other`, { method: 'DELETE', headers: { authorization: 'Bearer valid' } });
    assert.equal(response.status, 204);
    assert.deepEqual(args, ['user-1', 'session-current', 'session-other', undefined]);
  });
});

test('revokes every other session while preserving the caller session', async () => {
  let args;
  const app = buildApp({ sessions: { async revokeOthers(...values) { args = values; return 2; } } });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/sessions?scope=others`, { method: 'DELETE', headers: { authorization: 'Bearer valid' } });
    assert.equal(response.status, 200);
    assert.deepEqual(args, ['user-1', 'session-current', undefined]);
    assert.deepEqual(await response.json(), { revoked: 2 });
  });
});

test('rejects unsupported revocation scope', async () => {
  const app = buildApp({ sessions: { async revokeOthers() { return 0; } } });
  await withServer(app, async (base) => {
    const response = await fetch(`${base}/api/v1/me/sessions?scope=all`, { method: 'DELETE', headers: { authorization: 'Bearer valid' } });
    assert.equal(response.status, 400);
  });
});

test('registers and removes an FCM token bound to the caller session', async () => {
  let added; let removed;
  const app = buildApp({ pushDevices: {
    async register(...args) { added = args; return true; },
    async remove(...args) { removed = args; return true; },
  } });
  await withServer(app, async (base) => {
    const addedResponse = await fetch(`${base}/api/v1/me/push-devices`, {
      method: 'PUT', headers: { authorization: 'Bearer valid', 'content-type': 'application/json' },
      body: JSON.stringify({ token: 'fcm-registration-token', platform: 'android' }),
    });
    assert.equal(addedResponse.status, 204);
    assert.deepEqual(added, ['user-1', 'session-current', { token: 'fcm-registration-token', platform: 'android' }, undefined]);
    const removedResponse = await fetch(`${base}/api/v1/me/push-devices`, {
      method: 'DELETE', headers: { authorization: 'Bearer valid', 'content-type': 'application/json' },
      body: JSON.stringify({ token: 'fcm-registration-token' }),
    });
    assert.equal(removedResponse.status, 204);
    assert.deepEqual(removed, ['user-1', 'session-current', 'fcm-registration-token', undefined]);
  });
});

test('invalid FCM registration tokens are deleted when delivery rejects them', async () => {
  const { sendPushMessage } = require('../src/services/push');
  const removed = [];
  let sentPayload;
  await assert.rejects(sendPushMessage({
    token: 'expired-token', requestId: 'opaque-request', projectId: 'project', accessToken: 'access', fetchImpl: async (_url, options) => {
      sentPayload = JSON.parse(options.body);
      return {
      ok: false, status: 404, async json() { return { error: { details: [{ errorCode: 'UNREGISTERED' }] } }; },
      };
    },
    onInvalidToken: async (token) => removed.push(token),
  }));
  assert.deepEqual(removed, ['expired-token']);
  assert.deepEqual(sentPayload.message.data, { request_id: 'opaque-request' });
  assert.deepEqual(Object.keys(sentPayload.message).sort(), ['data', 'token']);
});
