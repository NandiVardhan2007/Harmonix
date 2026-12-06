const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const migration = fs.readFileSync(path.join(__dirname, '../../supabase/migrations/202612060002_device_login_sessions.sql'), 'utf8').toLowerCase();
const recoveryMigration = fs.readFileSync(path.join(__dirname, '../../supabase/migrations/202612060003_email_otp_device_recovery.sql'), 'utf8').toLowerCase();

function functionSql(name) {
  const match = migration.match(new RegExp(`create or replace function public\\.${name}\\([\\s\\S]*?\\n\\$\\$;`, 'i'));
  assert.ok(match, `missing SQL function ${name}`);
  return match[0];
}

test('session registration allows first-time Android trust but cannot create or retype desktop sessions', () => {
  const sql = functionSql('register_device_session');
  assert.match(sql, /if\s+p_device_type\s*=\s*'android'\s+then[\s\S]*?insert into public\.device_sessions/);
  assert.match(sql, /and\s+s\.device_type\s*=\s*p_device_type/);
  const updateSet = sql.match(/update public\.device_sessions\s+s\s+set([\s\S]*?)where/)[1];
  assert.doesNotMatch(updateSet, /device_type\s*=/);
  assert.match(sql, /and\s+s\.device_type\s*=\s*p_device_type[\s\S]*?return changed = 1/);
  assert.match(sql, /exists\s*\([\s\S]*?from public\.device_login_requests r[\s\S]*?r\.session_id\s*=\s*s\.id[\s\S]*?r\.status\s*=\s*'approved'/);
});

test('both revocation RPCs verify the current JWT session remains active before writes', () => {
  for (const name of ['revoke_device_session', 'revoke_other_device_sessions']) {
    const sql = functionSql(name);
    const activeCheck = sql.indexOf('public.is_active_session(auth.uid(), current_session)');
    const write = sql.indexOf('update public.device_sessions');
    assert.ok(activeCheck >= 0 && activeCheck < write, `${name} must check current session before update`);
  }
});

test('approved Android session registration does not impose the 30-day desktop expiry', () => {
  const sql = functionSql('register_device_session');
  assert.match(sql, /9999-12-31/);
  assert.match(migration, /update public\.device_sessions\s+set expires_at\s*=\s*'9999-12-31/);
  assert.match(migration, /where device_type\s*=\s*'android' and status\s*=\s*'approved'/);
});

test('device login rate limiting serializes an IP before count and insert', () => {
  const sql = functionSql('start_device_login_request');
  const lock = sql.indexOf('pg_advisory_xact_lock');
  const count = sql.indexOf('count(*)');
  const insert = sql.indexOf('insert into public.device_login_requests');
  assert.ok(lock >= 0 && lock < count && count < insert);
});

test('revoking one or all sessions removes their push tokens in the same transaction', () => {
  for (const name of ['revoke_device_session', 'revoke_other_device_sessions']) {
    assert.match(functionSql(name), /delete from public\.push_devices/);
  }
});

test('email recovery approval is one-time, secret-bound, owner-bound, and request-expiry limited', () => {
  assert.match(recoveryMigration, /create or replace function public\.recover_device_login_request/);
  assert.match(recoveryMigration, /r\.secret_hash\s*=\s*p_secret_hash/);
  assert.match(recoveryMigration, /r\.user_id\s*=\s*p_user_id/);
  assert.match(recoveryMigration, /r\.status\s+in\s*\('pending',\s*'approved'\)/);
  assert.match(recoveryMigration, /r\.session_id\s+is null/);
  assert.match(recoveryMigration, /r\.expires_at\s*>\s*now\(\)/);
  assert.match(recoveryMigration, /p_session_id\s+uuid/);
  assert.match(recoveryMigration, /set status = 'approved',[\s\S]*?recovery_session_id = p_session_id/);
  assert.match(recoveryMigration, /r\.recovery_session_id\s+is null or r\.recovery_session_id\s*=\s*p_session_id/);
  assert.match(recoveryMigration, /revoke all on function[\s\S]*?from public, anon, authenticated/);
  assert.match(recoveryMigration, /grant execute on function[\s\S]*?to service_role/);
});
