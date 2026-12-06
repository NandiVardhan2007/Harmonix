begin;
select plan(4);

insert into auth.users (id, aud, role, email, encrypted_password, created_at, updated_at)
values ('00000000-0000-0000-0000-000000000061', 'authenticated', 'authenticated', 'sync-one@example.test', '', now(), now());
insert into public.device_sessions (id, user_id, status, device_type, expires_at)
values ('41000000-0000-0000-0000-000000000061', '00000000-0000-0000-0000-000000000061', 'approved', 'android', now() + interval '1 day');

set local role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-000000000061', true);
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-000000000061","session_id":"41000000-0000-0000-0000-000000000061","role":"authenticated","aud":"authenticated"}', true);

select is((public.write_library_document('00000000-0000-0000-0000-000000000061', 0, '{"version":1,"likes":[{"id":"track-a"}]}'::jsonb)->>'conflict'), 'false', 'first write creates a sync document');
select is((public.write_library_document('00000000-0000-0000-0000-000000000061', 1, '{"version":1,"likes":[{"id":"track-b"}]}'::jsonb)->>'revision'), '2', 'matching revision advances atomically');
select is((public.write_library_document('00000000-0000-0000-0000-000000000061', 1, '{"version":1,"likes":[{"id":"stale"}]}'::jsonb)->>'conflict'), 'true', 'stale writer receives a conflict');
select is((select data->'likes'->0->>'id' from public.libraries where title = 'harmonix-cloud-sync-v1'), 'track-b', 'conflict does not overwrite the current cloud document');

select * from finish();
rollback;
