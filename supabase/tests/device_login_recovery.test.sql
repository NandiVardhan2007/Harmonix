begin;

select plan(9);

insert into auth.users (id, aud, role, email, encrypted_password, created_at, updated_at)
values
  ('00000000-0000-0000-0000-000000000041', 'authenticated', 'authenticated', 'recover-one@example.test', '', now(), now()),
  ('00000000-0000-0000-0000-000000000042', 'authenticated', 'authenticated', 'recover-two@example.test', '', now(), now());

insert into public.device_login_requests (id, user_id, status, expires_at, secret_hash, device_name, device_type) values
  ('21000000-0000-0000-0000-000000000041', '00000000-0000-0000-0000-000000000041', 'pending', now() + interval '10 minutes', repeat('a', 64), 'New Desktop', 'desktop'),
  ('21000000-0000-0000-0000-000000000042', '00000000-0000-0000-0000-000000000041', 'pending', now() + interval '10 minutes', repeat('b', 64), 'Other Desktop', 'desktop'),
  ('21000000-0000-0000-0000-000000000043', '00000000-0000-0000-0000-000000000041', 'pending', now() - interval '1 minute', repeat('c', 64), 'Expired Desktop', 'desktop');

set local role service_role;
select ok(public.recover_device_login_request('21000000-0000-0000-0000-000000000041', repeat('a', 64), '00000000-0000-0000-0000-000000000041', '31000000-0000-0000-0000-000000000041'), 'verified account can recover its pending request');
select is((select status from public.device_login_requests where id = '21000000-0000-0000-0000-000000000041'), 'approved', 'recovery marks the request approved for one completion');
select is((select recovery_session_id from public.device_login_requests where id = '21000000-0000-0000-0000-000000000041'), '31000000-0000-0000-0000-000000000041'::uuid, 'recovery binds the exact email-OTP session for completion');
select ok(not public.complete_device_login_request(repeat('a', 64), '00000000-0000-0000-0000-000000000041', '31000000-0000-0000-0000-000000000042'), 'a different session cannot complete recovered approval');
select ok(public.complete_device_login_request(repeat('a', 64), '00000000-0000-0000-0000-000000000041', '31000000-0000-0000-0000-000000000041'), 'the matching verified OTP session can complete recovery');
select is((select session_id from public.device_login_requests where id = '21000000-0000-0000-0000-000000000041'), '31000000-0000-0000-0000-000000000041'::uuid, 'completion binds the approved session');
select ok(not public.recover_device_login_request('21000000-0000-0000-0000-000000000041', repeat('a', 64), '00000000-0000-0000-0000-000000000041', '31000000-0000-0000-0000-000000000041'), 'recovery cannot be replayed');
select ok(not public.recover_device_login_request('21000000-0000-0000-0000-000000000042', repeat('b', 64), '00000000-0000-0000-0000-000000000042', '31000000-0000-0000-0000-000000000042'), 'another account cannot recover the request');
select ok(not public.recover_device_login_request('21000000-0000-0000-0000-000000000043', repeat('c', 64), '00000000-0000-0000-0000-000000000041', '31000000-0000-0000-0000-000000000043'), 'expired request cannot be recovered');

select * from finish();
rollback;
