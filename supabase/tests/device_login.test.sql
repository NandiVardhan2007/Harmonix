begin;

select plan(20);

insert into auth.users (id, aud, role, email, encrypted_password, created_at, updated_at)
values
  ('00000000-0000-0000-0000-000000000011', 'authenticated', 'authenticated', 'device-one@example.test', '', now(), now()),
  ('00000000-0000-0000-0000-000000000012', 'authenticated', 'authenticated', 'device-two@example.test', '', now(), now());

insert into public.device_sessions (id, user_id, status, device_name, device_type, expires_at) values
  ('11000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000011', 'approved', 'Phone One', 'android', now() + interval '1 day'),
  ('12000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000012', 'approved', 'Phone Two', 'android', now() + interval '1 day'),
  ('32000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000011', 'approved', 'Other Desktop', 'desktop', now() + interval '30 days');
insert into public.device_sessions (id, user_id, status, device_name, device_type, expires_at, revoked_at)
values ('13000000-0000-0000-0000-000000000013', '00000000-0000-0000-0000-000000000011', 'approved', 'Revoked Phone', 'android', now() + interval '1 day', now());

insert into public.device_login_requests (id, user_id, status, expires_at, secret_hash, device_name, device_type) values
  ('21000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000011', 'pending', now() + interval '10 minutes', repeat('a', 64), 'Studio', 'desktop'),
  ('22000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000011', 'pending', now() + interval '10 minutes', repeat('b', 64), 'Laptop', 'desktop');

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000011","role":"authenticated","session_id":"11000000-0000-0000-0000-000000000011"}', true);
select ok(public.transition_device_login_request('21000000-0000-0000-0000-000000000011', 'approved'), 'owner Android session approves a pending request');
select ok(not public.transition_device_login_request('21000000-0000-0000-0000-000000000011', 'denied'), 'an approval cannot be replayed');

set local role service_role;
select ok((select created from public.start_device_login_request('no-such-user@example.test', repeat('c', 64), 'Studio', 'desktop', repeat('d', 64))), 'unknown email gets the same persisted pending request state');
select is((select count(*)::int from public.device_login_requests where secret_hash = repeat('c', 64) and user_id is null), 1, 'unknown-account request has no owner and is hidden by user RLS');
select ok(public.complete_device_login_request(repeat('a', 64), '00000000-0000-0000-0000-000000000011', '31000000-0000-0000-0000-000000000011'), 'approved request creates the bound session once');
select is((select session_id from public.device_login_requests where id = '21000000-0000-0000-0000-000000000011'), '31000000-0000-0000-0000-000000000011'::uuid, 'completion binds the new session atomically');
insert into public.push_devices (user_id, session_id, token, platform) values
  ('00000000-0000-0000-0000-000000000011', '31000000-0000-0000-0000-000000000011', 'desktop-device-token-one', 'android'),
  ('00000000-0000-0000-0000-000000000011', '32000000-0000-0000-0000-000000000011', 'desktop-device-token-two', 'android');

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000011","role":"authenticated","session_id":"31000000-0000-0000-0000-000000000011"}', true);
select ok(public.register_device_session('31000000-0000-0000-0000-000000000011', 'Studio', 'desktop'), 'a completed desktop login can register its existing session');
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000012","role":"authenticated","session_id":"12000000-0000-0000-0000-000000000013"}', true);
select ok(not public.register_device_session('12000000-0000-0000-0000-000000000013', 'Unapproved Desktop', 'desktop'), 'first-time desktop session cannot self-approve');
select is((select count(*)::int from public.device_sessions where id = '12000000-0000-0000-0000-000000000013'), 0, 'failed desktop registration creates no session');
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000012","role":"authenticated","session_id":"12000000-0000-0000-0000-000000000014"}', true);
select ok(public.register_device_session('12000000-0000-0000-0000-000000000014', 'Phone Three', 'android'), 'first-time Android session can register');
select is((select expires_at > now() + interval '50 years' from public.device_sessions where id = '12000000-0000-0000-0000-000000000014'), true, 'approved Android registration does not expire after 30 days');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000011","role":"authenticated","session_id":"13000000-0000-0000-0000-000000000013"}', true);
select ok(not public.revoke_device_session('31000000-0000-0000-0000-000000000011'), 'revoked JWT cannot revoke a session');
set local role service_role;
select ok((select revoked_at is null from public.device_sessions where id = '31000000-0000-0000-0000-000000000011'), 'revoked JWT leaves the target session active');
select ok((select revoked_at is null from public.device_sessions where id = '32000000-0000-0000-0000-000000000011'), 'revoked JWT leaves other sessions active');
set local role authenticated;
select is(public.revoke_other_device_sessions(), 0, 'revoked JWT cannot revoke other sessions');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000011","role":"authenticated","session_id":"11000000-0000-0000-0000-000000000011"}', true);
select ok(public.revoke_device_session('31000000-0000-0000-0000-000000000011'), 'active owner can revoke a desktop session');
select is((select count(*)::int from public.push_devices where session_id = '31000000-0000-0000-0000-000000000011'), 0, 'revoking a session removes its push token');
select is(public.revoke_other_device_sessions(), 1, 'active owner can revoke the remaining remote session');
select is((select count(*)::int from public.push_devices where session_id = '32000000-0000-0000-0000-000000000011'), 0, 'revoke-others removes remote push tokens');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000012","role":"authenticated","session_id":"12000000-0000-0000-0000-000000000012"}', true);
select ok(not public.transition_device_login_request('22000000-0000-0000-0000-000000000012', 'approved'), 'another user cannot approve the request');

select * from finish();
rollback;
