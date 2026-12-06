begin;

select plan(7);

insert into auth.users (id, aud, role, email, encrypted_password, created_at, updated_at)
values
  ('00000000-0000-0000-0000-000000000011', 'authenticated', 'authenticated', 'device-one@example.test', '', now(), now()),
  ('00000000-0000-0000-0000-000000000012', 'authenticated', 'authenticated', 'device-two@example.test', '', now(), now());

insert into public.device_sessions (id, user_id, status, device_name, device_type, expires_at) values
  ('11000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000011', 'approved', 'Phone One', 'android', now() + interval '1 day'),
  ('12000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000012', 'approved', 'Phone Two', 'android', now() + interval '1 day');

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

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000012","role":"authenticated","session_id":"12000000-0000-0000-0000-000000000012"}', true);
select ok(not public.transition_device_login_request('22000000-0000-0000-0000-000000000012', 'approved'), 'another user cannot approve the request');

select * from finish();
rollback;
