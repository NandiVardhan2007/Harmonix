const test = require('node:test');
const assert = require('node:assert/strict');
const { createApp } = require('../src/app');

async function withServer(app, run) {
  const server = app.listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));
  try { await run(`http://127.0.0.1:${server.address().port}`); }
  finally { await new Promise((resolve) => server.close(resolve)); }
}

function appFor(library) {
  return createApp({
    requireAuth: (req, _res, next) => { req.userId = 'user-1'; req.sessionId = 'session-1'; req.supabase = {}; next(); },
    requireActiveSession: (_req, _res, next) => next(),
    library,
  });
}

test('GET library returns a revisioned document', async () => {
  await withServer(appFor({ read: async () => ({ revision: 4, doc: { likes: [] } }) }), async (base) => {
    const response = await fetch(`${base}/api/v1/library`);
    assert.deepEqual(await response.json(), { revision: 4, doc: { likes: [] } });
  });
});

test('PUT library requires a base revision and returns the new revision', async () => {
  let received;
  await withServer(appFor({ write: async (_userId, _client, baseRevision, doc) => { received = { baseRevision, doc }; return { conflict: false, revision: 5, doc }; } }), async (base) => {
    const response = await fetch(`${base}/api/v1/library`, { method: 'PUT', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ baseRevision: 4, doc: { likes: [] } }) });
    assert.equal(response.status, 200);
    assert.equal(received.baseRevision, 4);
    assert.deepEqual(await response.json(), { revision: 5, doc: { likes: [] } });
  });
});

test('PUT library returns the current cloud document when the revision conflicts', async () => {
  await withServer(appFor({ write: async () => ({ conflict: true, revision: 6, doc: { likes: [{ id: 'cloud' }] } }) }), async (base) => {
    const response = await fetch(`${base}/api/v1/library`, { method: 'PUT', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ baseRevision: 4, doc: {} }) });
    assert.equal(response.status, 409);
    assert.deepEqual(await response.json(), { revision: 6, doc: { likes: [{ id: 'cloud' }] } });
  });
});
