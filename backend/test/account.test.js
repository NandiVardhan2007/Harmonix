const test = require('node:test');
const assert = require('node:assert/strict');
const { createApp } = require('../src/app');
const { createServiceRoleClient } = require('../src/supabase');

async function withServer(app, run) {
  const server = app.listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));
  try { await run(`http://127.0.0.1:${server.address().port}`); }
  finally { await new Promise((resolve) => server.close(resolve)); }
}

function appFor(account) {
  return createApp({
    requireAuth: (req, _res, next) => { req.userId = 'user-1'; req.sessionId = 'session-1'; req.supabase = {}; next(); },
    requireActiveSession: (_req, _res, next) => next(),
    account,
  });
}

test('GET me export returns only the authenticated account export', async () => {
  await withServer(appFor({ export: async (userId) => ({ userId, library: { revision: 2, doc: {} } }) }), async (base) => {
    const response = await fetch(`${base}/api/v1/me/export`);
    assert.deepEqual(await response.json(), { userId: 'user-1', library: { revision: 2, doc: {} } });
  });
});

test('DELETE me deletes the authenticated Supabase user', async () => {
  let deletedUser;
  await withServer(appFor({ delete: async (userId) => { deletedUser = userId; } }), async (base) => {
    const response = await fetch(`${base}/api/v1/me`, { method: 'DELETE' });
    assert.equal(response.status, 204);
    assert.equal(deletedUser, 'user-1');
  });
});

test('account deletion calls the Supabase Auth admin endpoint with the server service role', async () => {
  let call;
  const admin = createServiceRoleClient({
    env: { SUPABASE_URL: 'https://project.supabase.co', SUPABASE_SERVICE_ROLE_KEY: 'server-only-key' },
    fetchImpl: async (url, options) => { call = { url, options }; return { ok: true }; },
  });

  await admin.deleteAuthUser('user-1');

  assert.equal(call.url, 'https://project.supabase.co/auth/v1/admin/users/user-1');
  assert.equal(call.options.method, 'DELETE');
  assert.equal(call.options.headers.authorization, 'Bearer server-only-key');
});
