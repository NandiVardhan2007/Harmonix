const test = require('node:test');
const assert = require('node:assert/strict');
const { createApp } = require('../src/app');

async function withServer(app, run) {
  const server = app.listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));
  try { await run(`http://127.0.0.1:${server.address().port}`); }
  finally { await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve())); }
}

function makeSupport(overrides = {}) {
  const calls = [];
  return {
    calls,
    service: {
      async submit(type, record) {
        calls.push(['persist', type, record]);
        if (overrides.persist) return overrides.persist(type, record);
        return { id: 'record-1' };
      },
      async notifySupport(record) {
        calls.push(['notify', record]);
        if (overrides.notify) return overrides.notify(record);
        return true;
      },
    },
  };
}

test('feedback persists before sending the support notification', async () => {
  const support = makeSupport();
  await withServer(createApp({ support: support.service, supportRateLimit: { limit: 10, windowMs: 60_000 } }), async (base) => {
    const response = await fetch(`${base}/api/v1/feedback`, {
      method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ message: 'Please add keyboard shortcuts.' }),
    });
    assert.equal(response.status, 201);
    assert.deepEqual(await response.json(), { accepted: true, notificationSent: true });
    assert.deepEqual(support.calls.map(([kind]) => kind), ['persist', 'notify']);
  });
});

test('support intake rejects missing, invalid, and oversized fields', async () => {
  const support = makeSupport();
  await withServer(createApp({ support: support.service }), async (base) => {
    for (const body of [{}, { message: 12 }, { message: 'x'.repeat(10_001) }]) {
      const response = await fetch(`${base}/api/v1/contact`, {
        method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body),
      });
      assert.equal(response.status, 400);
    }
    assert.deepEqual(support.calls, []);
  });
});

test('support intake rate limits repeated submissions per client', async () => {
  const support = makeSupport();
  await withServer(createApp({ support: support.service, supportRateLimit: { limit: 1, windowMs: 60_000 } }), async (base) => {
    const submit = () => fetch(`${base}/api/v1/feedback`, {
      method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ message: 'Feedback' }),
    });
    assert.equal((await submit()).status, 201);
    assert.equal((await submit()).status, 429);
    assert.equal(support.calls.length, 2); // first persistence + notification only
  });
});

test('failed Brevo notification does not discard a persisted support record', async () => {
  const support = makeSupport({ notify: async () => { throw new Error('Brevo offline'); } });
  await withServer(createApp({ support: support.service }), async (base) => {
    const response = await fetch(`${base}/api/v1/contact`, {
      method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ message: 'Need help', email: 'person@example.com' }),
    });
    assert.equal(response.status, 201);
    assert.deepEqual(await response.json(), { accepted: true, notificationSent: false });
    assert.equal(support.calls[0][0], 'persist');
    assert.equal(support.calls[1][0], 'notify');
  });
});

test('crash reports require explicit diagnostics sharing and bounded safe fields', async () => {
  const support = makeSupport();
  await withServer(createApp({ support: support.service }), async (base) => {
    const post = (body) => fetch(`${base}/api/v1/crash-reports`, {
      method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body),
    });
    assert.equal((await post({ diagnosticsSharingEnabled: false, report: { message: 'crash' } })).status, 403);
    assert.equal((await post({ diagnosticsSharingEnabled: true, report: { access_token: 'secret', message: 'crash' } })).status, 400);
    const response = await post({ diagnosticsSharingEnabled: true, report: { component: 'playback', message: 'decoder failed', appVersion: '2.8.1' } });
    assert.equal(response.status, 201);
    assert.deepEqual(support.calls[0][2].report, { component: 'playback', message: 'decoder failed', appVersion: '2.8.1' });
  });
});
