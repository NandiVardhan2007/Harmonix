const test = require('node:test');
const assert = require('node:assert/strict');
const { loadConfig } = require('../src/config');

test('loadConfig defaults to the Render bind address and local port', () => {
  assert.deepEqual(loadConfig({}), {
    port: 3000,
    host: '0.0.0.0',
    supabaseUrl: null,
    supabaseAnonKey: null,
    supabaseServiceRoleKey: null,
    fcmServiceAccountJson: null,
    allowedOrigins: [],
  });
});

test('loadConfig parses Supabase settings and the CORS allowlist', () => {
  assert.deepEqual(loadConfig({
    PORT: '8080',
    SUPABASE_URL: 'https://project.supabase.co/',
    SUPABASE_ANON_KEY: 'placeholder-key',
    SUPABASE_SERVICE_ROLE_KEY: 'server-only-key',
    FCM_SERVICE_ACCOUNT_JSON: '{"project_id":"harmonix"}',
    CORS_ORIGINS: 'https://app.example, https://desktop.example ',
  }), {
    port: 8080,
    host: '0.0.0.0',
    supabaseUrl: 'https://project.supabase.co',
    supabaseAnonKey: 'placeholder-key',
    supabaseServiceRoleKey: 'server-only-key',
    fcmServiceAccountJson: '{"project_id":"harmonix"}',
    allowedOrigins: ['https://app.example', 'https://desktop.example'],
  });
});

test('loadConfig rejects invalid port and non-HTTPS Supabase URLs', () => {
  assert.throws(() => loadConfig({ PORT: '0' }), /PORT must be an integer/);
  assert.throws(() => loadConfig({ SUPABASE_URL: 'http://database.example' }), /SUPABASE_URL must be/);
});
