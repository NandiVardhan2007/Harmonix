alter table public.libraries
  add column revision bigint not null default 0 check (revision >= 0);

create unique index libraries_user_title_unique_idx on public.libraries (user_id, title);

create or replace function public.write_library_document(
  p_user_id uuid,
  p_base_revision bigint,
  p_doc jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_revision bigint;
  current_doc jsonb;
  next_revision bigint;
  sync_title constant text := 'harmonix-cloud-sync-v1';
begin
  if p_user_id is null or p_base_revision is null or p_base_revision < 0
     or p_doc is null or jsonb_typeof(p_doc) <> 'object'
     or octet_length(p_doc::text) > 524288 then
    raise exception 'invalid library document' using errcode = '22023';
  end if;
  if not public.is_active_session(p_user_id, nullif(auth.jwt() ->> 'session_id', '')::uuid) then
    raise exception 'active session required' using errcode = '42501';
  end if;

  perform pg_advisory_xact_lock(hashtextextended(p_user_id::text, 0));
  select l.revision, l.data into current_revision, current_doc
  from public.libraries l
  where l.user_id = p_user_id and l.title = sync_title
  for update;

  if not found then
    if p_base_revision <> 0 then
      return jsonb_build_object('conflict', true, 'revision', 0, 'doc', '{}'::jsonb);
    end if;
    insert into public.libraries (user_id, title, data, revision)
    values (p_user_id, sync_title, p_doc, 1)
    returning revision, data into next_revision, current_doc;
    return jsonb_build_object('conflict', false, 'revision', next_revision, 'doc', current_doc);
  end if;

  if current_revision <> p_base_revision then
    return jsonb_build_object('conflict', true, 'revision', current_revision, 'doc', current_doc);
  end if;

  update public.libraries l
  set data = p_doc, revision = current_revision + 1, updated_at = now()
  where l.user_id = p_user_id and l.title = sync_title
  returning revision, data into next_revision, current_doc;
  return jsonb_build_object('conflict', false, 'revision', next_revision, 'doc', current_doc);
end;
$$;

revoke all on function public.write_library_document(uuid, bigint, jsonb) from public, anon;
grant execute on function public.write_library_document(uuid, bigint, jsonb) to authenticated;
