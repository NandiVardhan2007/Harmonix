alter table public.device_login_requests
  alter column user_id drop not null,
  alter column session_id drop not null,
  add column secret_hash text,
  add column device_name text,
  add column device_type text,
  add column request_ip_hash text,
  add column approved_by_session_id uuid;

alter table public.device_login_requests
  add constraint device_login_requests_secret_hash_format
    check (secret_hash is null or secret_hash ~ '^[0-9a-f]{64}$'),
  add constraint device_login_requests_approval_session_owner
    foreign key (user_id, approved_by_session_id)
    references public.device_sessions (user_id, id) on delete set null (approved_by_session_id);

create unique index device_login_requests_secret_hash_idx
  on public.device_login_requests (secret_hash) where secret_hash is not null;
create index device_login_requests_user_pending_idx
  on public.device_login_requests (user_id, created_at desc)
  where status = 'pending';
create index device_login_requests_ip_created_idx
  on public.device_login_requests (request_ip_hash, created_at desc)
  where request_ip_hash is not null;
create unique index push_devices_user_token_idx on public.push_devices (user_id, token);

update public.device_sessions
set expires_at = '9999-12-31 23:59:59+00'::timestamptz
where device_type = 'android' and status = 'approved' and revoked_at is null;

create or replace function public.start_device_login_request(
  p_email text,
  p_secret_hash text,
  p_device_name text,
  p_device_type text,
  p_request_ip_hash text
)
returns table (request_id uuid, expires_at timestamptz, created boolean, rate_limited boolean)
language plpgsql
security definer
set search_path = ''
as $$
declare
  target_user uuid;
begin
  if p_secret_hash is null or p_secret_hash !~ '^[0-9a-f]{64}$'
     or p_request_ip_hash is null or p_request_ip_hash !~ '^[0-9a-f]{64}$'
     or p_device_type is distinct from 'desktop' then
    raise exception 'invalid request';
  end if;

  perform pg_advisory_xact_lock(hashtextextended(p_request_ip_hash, 0));

  if (select count(*) from public.device_login_requests r
      where r.request_ip_hash = p_request_ip_hash and r.created_at > now() - interval '15 minutes') >= 20 then
    return query select null::uuid, now() + interval '10 minutes', false, true;
    return;
  end if;

  select u.id into target_user
  from auth.users as u
  where lower(u.email) = lower(trim(p_email))
  limit 1;

  return query
    insert into public.device_login_requests as request
      (user_id, status, expires_at, secret_hash, device_name, device_type, request_ip_hash)
    values
      (target_user, 'pending', now() + interval '10 minutes', p_secret_hash,
       left(trim(p_device_name), 120), p_device_type, p_request_ip_hash)
    returning request.id, request.expires_at, true, false;
end;
$$;

create or replace function public.transition_device_login_request(
  p_request_id uuid,
  p_action text
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_session uuid;
  changed integer;
begin
  if auth.uid() is null or p_action is null or p_action not in ('approved', 'denied') then return false; end if;
  current_session := nullif(auth.jwt() ->> 'session_id', '')::uuid;

  if not exists (
    select 1 from public.device_sessions s
    where s.user_id = auth.uid() and s.id = current_session
      and s.status = 'approved' and s.revoked_at is null
      and s.expires_at > now() and s.device_type = 'android'
  ) then return false; end if;

  update public.device_login_requests r
  set status = p_action,
      approved_by_session_id = current_session
  where r.id = p_request_id and r.user_id = auth.uid()
    and r.status = 'pending' and r.expires_at > now();
  get diagnostics changed = row_count;
  return changed = 1;
end;
$$;

create or replace function public.complete_device_login_request(
  p_secret_hash text,
  p_user_id uuid,
  p_session_id uuid
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  request_row public.device_login_requests%rowtype;
  inserted integer;
begin
  if p_secret_hash is null or p_secret_hash !~ '^[0-9a-f]{64}$'
     or p_user_id is null or p_session_id is null then return false; end if;
  select * into request_row
  from public.device_login_requests r
  where r.secret_hash = p_secret_hash and r.user_id = p_user_id
    and r.status = 'approved' and r.session_id is null
    and r.expires_at > now()
  for update;
  if not found then return false; end if;

  insert into public.device_sessions
    (id, user_id, status, device_name, device_type, last_seen_at, expires_at)
  values
    (p_session_id, p_user_id, 'approved', request_row.device_name, 'desktop', now(), now() + interval '30 days')
  on conflict (id) do nothing;
  get diagnostics inserted = row_count;
  if inserted <> 1 then return false; end if;

  update public.device_login_requests
  set session_id = p_session_id
  where id = request_row.id and session_id is null;
  return found;
end;
$$;

create or replace function public.register_device_session(
  p_session_id uuid,
  p_device_name text,
  p_device_type text
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  changed integer;
begin
  if auth.uid() is null or p_session_id is null
     or p_session_id <> nullif(auth.jwt() ->> 'session_id', '')::uuid
     or p_device_type is null or p_device_type not in ('android', 'desktop') then return false; end if;

  if p_device_type = 'android' then
    insert into public.device_sessions
      (id, user_id, status, device_name, device_type, last_seen_at, expires_at)
    values
      (p_session_id, auth.uid(), 'approved', left(trim(p_device_name), 120), 'android', now(), '9999-12-31 23:59:59+00'::timestamptz)
    on conflict (id) do nothing;
    get diagnostics changed = row_count;
    if changed = 1 then return true; end if;
  end if;

  update public.device_sessions s
  set device_name = left(trim(p_device_name), 120), last_seen_at = now()
  where s.id = p_session_id and s.user_id = auth.uid()
    and s.status = 'approved' and s.revoked_at is null and s.expires_at > now()
    and s.device_type = p_device_type
    and (
      p_device_type = 'android'
      or exists (
        select 1 from public.device_login_requests r
        where r.user_id = s.user_id and r.session_id = s.id and r.status = 'approved'
      )
    );
  get diagnostics changed = row_count;
  return changed = 1;
end;
$$;

create or replace function public.heartbeat_device_session()
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_session uuid;
  changed integer;
begin
  if auth.uid() is null then return false; end if;
  current_session := nullif(auth.jwt() ->> 'session_id', '')::uuid;
  update public.device_sessions s set last_seen_at = now()
  where s.id = current_session and s.user_id = auth.uid()
    and s.status = 'approved' and s.revoked_at is null and s.expires_at > now();
  get diagnostics changed = row_count;
  return changed = 1;
end;
$$;

create or replace function public.revoke_device_session(p_session_id uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare changed integer;
  current_session uuid;
begin
  if auth.uid() is null then return false; end if;
  current_session := nullif(auth.jwt() ->> 'session_id', '')::uuid;
  if not public.is_active_session(auth.uid(), current_session) then return false; end if;
  update public.device_sessions s set revoked_at = now()
  where s.id = p_session_id and s.user_id = auth.uid() and s.revoked_at is null;
  get diagnostics changed = row_count;
  if changed = 1 then
    delete from public.push_devices p where p.user_id = auth.uid() and p.session_id = p_session_id;
  end if;
  return changed = 1;
end;
$$;

create or replace function public.revoke_other_device_sessions()
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_session uuid;
  changed integer;
begin
  if auth.uid() is null then return 0; end if;
  current_session := nullif(auth.jwt() ->> 'session_id', '')::uuid;
  if not public.is_active_session(auth.uid(), current_session) then return 0; end if;
  with revoked_sessions as (
    update public.device_sessions s set revoked_at = now()
    where s.user_id = auth.uid() and s.id <> current_session and s.revoked_at is null
    returning s.id
  ), removed_push_devices as (
    delete from public.push_devices p using revoked_sessions r
    where p.user_id = auth.uid() and p.session_id = r.id
    returning p.id
  )
  select count(*) into changed from revoked_sessions;
  return changed;
end;
$$;

revoke all on function public.start_device_login_request(text, text, text, text, text) from public, anon, authenticated;
grant execute on function public.start_device_login_request(text, text, text, text, text) to service_role;
revoke all on function public.complete_device_login_request(text, uuid, uuid) from public, anon, authenticated;
grant execute on function public.complete_device_login_request(text, uuid, uuid) to service_role;
revoke all on function public.transition_device_login_request(uuid, text) from public, anon;
grant execute on function public.transition_device_login_request(uuid, text) to authenticated;
revoke all on function public.register_device_session(uuid, text, text) from public, anon;
grant execute on function public.register_device_session(uuid, text, text) to authenticated;
revoke all on function public.heartbeat_device_session() from public, anon;
grant execute on function public.heartbeat_device_session() to authenticated;
revoke all on function public.revoke_device_session(uuid) from public, anon;
grant execute on function public.revoke_device_session(uuid) to authenticated;
revoke all on function public.revoke_other_device_sessions() from public, anon;
grant execute on function public.revoke_other_device_sessions() to authenticated;
