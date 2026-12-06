begin;

select plan(10);

insert into auth.users (id, aud, role, email, encrypted_password, created_at, updated_at)
values
  ('00000000-0000-0000-0000-000000000001', 'authenticated', 'authenticated', 'rls-one@example.test', '', now(), now()),
  ('00000000-0000-0000-0000-000000000002', 'authenticated', 'authenticated', 'rls-two@example.test', '', now(), now());

insert into public.profiles (id, display_name) values
  ('00000000-0000-0000-0000-000000000001', 'One'),
  ('00000000-0000-0000-0000-000000000002', 'Two');

insert into public.device_sessions (id, user_id, status, expires_at, revoked_at) values
  ('10000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', 'approved', now() + interval '1 day', null),
  ('10000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', 'pending', now() + interval '1 day', null),
  ('20000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000002', 'approved', now() + interval '1 day', null),
  ('10000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000001', 'approved', now() + interval '1 day', now());

insert into public.libraries (id, user_id, title) values
  ('30000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', 'one-library'),
  ('30000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000002', 'two-library');

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000001","role":"authenticated","session_id":"10000000-0000-0000-0000-000000000001"}', true);

select is((select count(*)::int from public.libraries), 1, 'active session sees only own library');
select is((select count(*)::int from public.libraries where id = '30000000-0000-0000-0000-000000000002'), 0, 'cannot read another user library');
select throws_ok($$insert into public.libraries (user_id, title) values ('00000000-0000-0000-0000-000000000002', 'cross-write')$$, '42501', null, 'cannot write another user library');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000001","role":"authenticated","session_id":"10000000-0000-0000-0000-000000000002"}', true);
select is((select count(*)::int from public.libraries), 0, 'pending session cannot read app data');
select throws_ok($$insert into public.libraries (user_id, title) values ('00000000-0000-0000-0000-000000000001', 'pending-write')$$, '42501', null, 'pending session cannot write app data');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000001","role":"authenticated","session_id":"10000000-0000-0000-0000-000000000003"}', true);
select is((select count(*)::int from public.libraries), 0, 'revoked session cannot read app data');
select throws_ok($$insert into public.libraries (user_id, title) values ('00000000-0000-0000-0000-000000000001', 'revoked-write')$$, '42501', null, 'revoked session cannot write app data');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000001","role":"authenticated","session_id":"10000000-0000-0000-0000-000000000001"}', true);
select ok(public.is_active_session('00000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001'), 'approved unrevoked session matching JWT is active');
select ok(not public.is_active_session('00000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000003'), 'revoked session mismatch is inactive');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000001","role":"authenticated","session_id":"10000000-0000-0000-0000-000000000002"}', true);
select ok(not public.is_active_session('00000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000002'), 'pending session is inactive');

select * from finish();
rollback;
