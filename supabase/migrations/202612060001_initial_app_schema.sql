create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  display_name text,
  avatar_url text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table public.device_sessions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  status text not null default 'pending' check (status in ('pending', 'approved')),
  device_name text,
  device_type text,
  last_seen_at timestamptz,
  expires_at timestamptz not null,
  revoked_at timestamptz,
  created_at timestamptz not null default now(),
  unique (user_id, id)
);

create table public.libraries (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  title text not null,
  data jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table public.device_login_requests (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  session_id uuid not null,
  status text not null default 'pending' check (status in ('pending', 'approved', 'denied', 'expired')),
  expires_at timestamptz not null,
  created_at timestamptz not null default now(),
  foreign key (user_id, session_id) references public.device_sessions (user_id, id) on delete cascade
);

create table public.push_devices (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  session_id uuid,
  token text not null,
  platform text not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  foreign key (user_id, session_id) references public.device_sessions (user_id, id) on delete cascade
);

create table public.feedback (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  session_id uuid,
  message text not null,
  created_at timestamptz not null default now(),
  foreign key (user_id, session_id) references public.device_sessions (user_id, id) on delete cascade
);

create table public.contact_messages (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  name text,
  email text,
  message text not null,
  created_at timestamptz not null default now()
);

create table public.crash_reports (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  session_id uuid,
  report jsonb not null,
  created_at timestamptz not null default now(),
  foreign key (user_id, session_id) references public.device_sessions (user_id, id) on delete cascade
);

create index device_sessions_user_id_idx on public.device_sessions (user_id);
create index device_sessions_status_idx on public.device_sessions (status);
create index device_sessions_expires_at_idx on public.device_sessions (expires_at);
create index libraries_user_id_idx on public.libraries (user_id);
create index device_login_requests_user_id_idx on public.device_login_requests (user_id);
create index device_login_requests_session_id_idx on public.device_login_requests (session_id);
create index device_login_requests_status_idx on public.device_login_requests (status);
create index device_login_requests_expires_at_idx on public.device_login_requests (expires_at);
create index push_devices_user_id_idx on public.push_devices (user_id);
create index push_devices_session_id_idx on public.push_devices (session_id);
create index feedback_user_id_idx on public.feedback (user_id);
create index feedback_session_id_idx on public.feedback (session_id);
create index contact_messages_user_id_idx on public.contact_messages (user_id);
create index crash_reports_user_id_idx on public.crash_reports (user_id);
create index crash_reports_session_id_idx on public.crash_reports (session_id);

create or replace function public.is_active_session(p_user_id uuid, p_session_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select p_user_id = auth.uid()
    and p_session_id::text = (auth.jwt() ->> 'session_id')
    and exists (
      select 1
      from public.device_sessions as s
      where s.id = p_session_id
        and s.user_id = p_user_id
        and s.status = 'approved'
        and s.revoked_at is null
        and s.expires_at > now()
    );
$$;

revoke all on function public.is_active_session(uuid, uuid) from public, anon;
grant execute on function public.is_active_session(uuid, uuid) to authenticated;

grant select, insert, update, delete on public.profiles, public.libraries, public.device_login_requests,
  public.push_devices, public.feedback, public.contact_messages, public.crash_reports to authenticated;
grant select on public.device_sessions to authenticated;

alter table public.profiles enable row level security;
alter table public.libraries enable row level security;
alter table public.device_sessions enable row level security;
alter table public.device_login_requests enable row level security;
alter table public.push_devices enable row level security;
alter table public.feedback enable row level security;
alter table public.contact_messages enable row level security;
alter table public.crash_reports enable row level security;

create policy profiles_user_access on public.profiles for all to authenticated
  using (id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid))
  with check (id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
create policy libraries_user_access on public.libraries for all to authenticated
  using (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid))
  with check (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
create policy device_sessions_user_read on public.device_sessions for select to authenticated
  using (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
create policy device_login_requests_user_access on public.device_login_requests for all to authenticated
  using (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid))
  with check (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
create policy push_devices_user_access on public.push_devices for all to authenticated
  using (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid))
  with check (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
create policy feedback_user_access on public.feedback for all to authenticated
  using (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid))
  with check (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
create policy contact_messages_user_access on public.contact_messages for all to authenticated
  using (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid))
  with check (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
create policy crash_reports_user_access on public.crash_reports for all to authenticated
  using (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid))
  with check (user_id = auth.uid() and public.is_active_session(auth.uid(), (auth.jwt() ->> 'session_id')::uuid));
