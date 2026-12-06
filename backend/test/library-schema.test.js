const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const migration = fs.readFileSync(path.join(__dirname, '../../supabase/migrations/202612060004_library_sync_account.sql'), 'utf8');

test('library writes require the active JWT session and compare revisions under a per-user lock', () => {
  assert.match(migration, /create unique index libraries_user_title_unique_idx/);
  assert.match(migration, /pg_advisory_xact_lock\(hashtextextended\(p_user_id::text, 0\)\)/);
  assert.match(migration, /public\.is_active_session\(p_user_id,[\s\S]*?auth\.jwt\(\) ->> 'session_id'/);
  assert.match(migration, /current_revision <> p_base_revision/);
  assert.match(migration, /jsonb_build_object\('conflict', true, 'revision', current_revision, 'doc', current_doc\)/);
  assert.match(migration, /grant execute on function public\.write_library_document\(uuid, bigint, jsonb\) to authenticated/);
  assert.match(migration, /octet_length\(p_doc::text\) > 524288/);
});
