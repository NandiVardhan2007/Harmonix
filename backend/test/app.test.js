const test = require('node:test');
const assert = require('node:assert/strict');
const { createApp } = require('../src/app');

async function withServer(app, run) {
  const server = app.listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));
  try {
    await run(`http://127.0.0.1:${server.address().port}`);
  } finally {
    await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve()));
  }
}

test('GET /ping returns an OK response without creating a Supabase client', async () => {
  await withServer(createApp({}), async (baseUrl) => {
    const response = await fetch(`${baseUrl}/ping`);
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { ok: true });
  });
});

test('GET /api/v1/health reports reachable Supabase as healthy', async () => {
  await withServer(createApp({ checkSupabase: async () => true }), async (baseUrl) => {
    const response = await fetch(`${baseUrl}/api/v1/health`);
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { ok: true });
  });
});

test('GET /api/v1/health reports unavailable Supabase as unhealthy', async () => {
  await withServer(createApp({ checkSupabase: async () => false }), async (baseUrl) => {
    const response = await fetch(`${baseUrl}/api/v1/health`);
    assert.equal(response.status, 503);
    assert.deepEqual(await response.json(), { ok: false });
  });
});

test('GET /api/v1/health reports a failed connectivity check as unhealthy', async () => {
  await withServer(createApp({ checkSupabase: async () => { throw new Error('offline'); } }), async (baseUrl) => {
    const response = await fetch(`${baseUrl}/api/v1/health`);
    assert.equal(response.status, 503);
    assert.deepEqual(await response.json(), { ok: false });
  });
});
