-- Support forms are intentionally usable without an account. User and session
-- IDs are still set from a verified, active Supabase session when present.
alter table public.feedback alter column user_id drop not null;
alter table public.contact_messages alter column user_id drop not null;
alter table public.crash_reports alter column user_id drop not null;

create index feedback_created_at_idx on public.feedback (created_at desc);
create index contact_messages_created_at_idx on public.contact_messages (created_at desc);
create index crash_reports_created_at_idx on public.crash_reports (created_at desc);
