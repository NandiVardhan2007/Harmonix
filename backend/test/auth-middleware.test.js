const test = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const { createRequireAuth } = require('../src/middleware/require-auth');
const { createRequireActiveSession } = require('../src/middleware/require-active-session');
const { verifySupabaseToken } = require('../src/supabase');

function response() {
  return {
    statusCode: 200,
    body: null,
    status(code) { this.statusCode = code; return this; },
    json(body) { this.body = body; return this; },
  };
}

test('requireAuth rejects an invalid bearer token', async () => {
  const middleware = createRequireAuth({
    verifyToken: async () => { throw new Error('invalid token'); },
    createClient: () => { throw new Error('client must not be created'); },
  });
  const res = response();
  let nextCalled = false;

  await middleware({ headers: { authorization: 'Bearer bad-token' } }, res, () => { nextCalled = true; });

  assert.equal(res.statusCode, 401);
  assert.deepEqual(res.body, { error: 'unauthorized' });
  assert.equal(nextCalled, false);
});

test('requireAuth attaches only verified identity and a request-scoped client', async () => {
  const client = { from() {} };
  const middleware = createRequireAuth({
    verifyToken: async (token) => {
      assert.equal(token, 'valid-token');
      return { userId: 'user-1', sessionId: 'session-1', authMethods: [{ method: 'otp', timestamp: 123 }] };
    },
    createClient: (token, userId, sessionId) => {
      assert.deepEqual([token, userId, sessionId], ['valid-token', 'user-1', 'session-1']);
      return client;
    },
  });
  const req = { headers: { authorization: 'Bearer valid-token' } };
  let nextCalled = false;

  await middleware(req, response(), () => { nextCalled = true; });

  assert.equal(req.userId, 'user-1');
  assert.equal(req.sessionId, 'session-1');
  assert.deepEqual(req.authMethods, [{ method: 'otp', timestamp: 123 }]);
  assert.equal(req.supabase, client);
  assert.equal(nextCalled, true);
});

test('requireActiveSession rejects a revoked session', async () => {
  const middleware = createRequireActiveSession({
    checkSession: async () => ({ status: 'approved', revoked_at: '2026-12-01T00:00:00Z' }),
  });
  const res = response();
  let nextCalled = false;

  await middleware({ userId: 'user-1', sessionId: 'session-1' }, res, () => { nextCalled = true; });

  assert.equal(res.statusCode, 403);
  assert.deepEqual(res.body, { error: 'inactive_session' });
  assert.equal(nextCalled, false);
});

test('requireActiveSession allows only approved and unrevoked sessions', async () => {
  const middleware = createRequireActiveSession({
    checkSession: async () => ({ status: 'approved', revoked_at: null, expires_at: new Date(Date.now() + 60_000).toISOString() }),
  });
  let nextCalled = false;

  await middleware({ userId: 'user-1', sessionId: 'session-1' }, response(), () => { nextCalled = true; });

  assert.equal(nextCalled, true);
});

test('verifySupabaseToken derives session identity only from a valid signature', async () => {
  const env = {
    SUPABASE_URL: 'https://project.example',
    SUPABASE_ANON_KEY: 'anon-key',
    SUPABASE_JWT_SECRET: 'test-secret',
  };
  const claims = {
    sub: 'user-1',
    session_id: 'session-1',
    iss: 'https://project.example/auth/v1',
    aud: 'authenticated',
    exp: Math.floor(Date.now() / 1000) + 60,
    amr: [{ method: 'otp', timestamp: Math.floor(Date.now() / 1000) }],
  };
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(JSON.stringify(claims)).toString('base64url');
  const signingInput = `${header}.${payload}`;
  const signature = crypto.createHmac('sha256', env.SUPABASE_JWT_SECRET).update(signingInput).digest('base64url');
  let authLookup = false;
  const fetchImpl = async (url, options) => {
    authLookup = url.endsWith('/auth/v1/user') && options.headers.authorization === `Bearer ${signingInput}.${signature}`;
    return { ok: true, json: async () => ({ id: 'user-1' }) };
  };

  assert.deepEqual(await verifySupabaseToken(`${signingInput}.${signature}`, { env, fetchImpl }), {
    userId: 'user-1', sessionId: 'session-1', authMethods: claims.amr,
  });
  assert.equal(authLookup, true);
  await assert.rejects(verifySupabaseToken(`${header}.${Buffer.from(JSON.stringify({ ...claims, session_id: 'session-2' })).toString('base64url')}.${signature}`, { env, fetchImpl }));
});
