alter table public.device_login_requests add column recovery_session_id uuid;

create or replace function public.recover_device_login_request(
  p_request_id uuid,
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
  changed integer;
begin
  if p_request_id is null or p_user_id is null or p_session_id is null
     or p_secret_hash is null or p_secret_hash !~ '^[0-9a-f]{64}$' then
    return false;
  end if;

  update public.device_login_requests r
  set status = 'approved',
      recovery_session_id = p_session_id
  where r.id = p_request_id
    and r.secret_hash = p_secret_hash
    and r.user_id = p_user_id
    and r.status in ('pending', 'approved')
    and r.session_id is null
    and r.expires_at > now();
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
    and r.status = 'approved'
    and r.session_id is null
    and (r.recovery_session_id is null or r.recovery_session_id = p_session_id)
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
  set session_id = p_session_id,
      recovery_session_id = null
  where id = request_row.id and session_id is null
    and (recovery_session_id is null or recovery_session_id = p_session_id);
  return found;
end;
$$;

revoke all on function public.recover_device_login_request(uuid, text, uuid, uuid) from public, anon, authenticated;
grant execute on function public.recover_device_login_request(uuid, text, uuid, uuid) to service_role;
