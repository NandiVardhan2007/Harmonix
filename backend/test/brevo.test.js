const test = require('node:test');
const assert = require('node:assert/strict');
const { createBrevoService } = require('../src/services/brevo');

test('Brevo sends a server-authenticated notification to the configured support inbox', async () => {
  let request;
  const service = createBrevoService({
    apiKey: 'server-only-key', supportInbox: 'harmonixapplication@gmail.com', senderEmail: 'verified@example.com',
    fetchImpl: async (url, options) => {
      request = { url, options };
      return { ok: true };
    },
  });
  assert.equal(await service.notifySupport({ kind: 'feedback', id: 'r-1', message: 'hello' }), true);
  assert.equal(request.url, 'https://api.brevo.com/v3/smtp/email');
  assert.equal(request.options.headers['api-key'], 'server-only-key');
  const body = JSON.parse(request.options.body);
  assert.deepEqual(body.to, [{ email: 'harmonixapplication@gmail.com' }]);
  assert.equal(body.sender.email, 'verified@example.com');
  assert.match(body.textContent, /hello/);
});

test('Brevo does not send without server credentials and rejects failed delivery', async () => {
  let calls = 0;
  const disabled = createBrevoService({ apiKey: '', fetchImpl: async () => { calls += 1; return { ok: true }; } });
  assert.equal(await disabled.notifySupport({ kind: 'contact' }), false);
  assert.equal(calls, 0);
  const failed = createBrevoService({ apiKey: 'key', fetchImpl: async () => ({ ok: false, status: 500 }) });
  await assert.rejects(() => failed.notifySupport({ kind: 'feedback' }), /Brevo notification failed/);
});
