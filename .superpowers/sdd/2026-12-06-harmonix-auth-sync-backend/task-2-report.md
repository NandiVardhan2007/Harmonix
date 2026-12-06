# Task 2 report: Supabase schema, RLS, and request-scoped access

## Implemented

- Added the local Supabase project configuration and the initial migration for `profiles`, `libraries`, `device_sessions`, `device_login_requests`, `push_devices`, `feedback`, `contact_messages`, and `crash_reports`.
- Added owner foreign keys, user/session/status/expiry indexes, RLS policies scoped by `auth.uid()`, and `is_active_session`, which requires the JWT `session_id` to belong to the authenticated user and be approved, unrevoked, and unexpired.
- Kept session approval and revocation out of authenticated client writes: authenticated clients can read active sessions but cannot change session status. Service-role access remains absent from this backend path.
- Added Supabase JWT signature verification (HS256 secret or ES256/RS256 JWKS), Auth user validation, and a request-scoped REST client that always sends the caller's bearer token.
- Added auth and active-session middleware and mounted them after the existing `/api/v1/health` endpoint. `/ping` remains database-free.
- Added pgTAP coverage for cross-user access and active, pending, and revoked sessions, plus middleware tests for invalid JWTs and inactive sessions.

## Verification

- TDD red check: before middleware implementation, `node --test backend/test/auth-middleware.test.js` failed because the middleware module did not exist.
- `node --test backend/test/auth-middleware.test.js`: **5 passed**.
- `node --test backend/test/*.test.js`: **13 passed**.
- `node --check` passed for the three changed backend JavaScript implementation files.
- Python `tomllib` parsed `supabase/config.toml` successfully.
- A static migration structure check confirmed all eight tables, all eight policies, ownership checks, and session claim references.

## RLS integration blocker

`supabase test db` could not run because the Supabase CLI is unavailable (`supabase` is not recognized as a command). Docker is installed, but the daemon is unavailable: connection to `npipe:////./pipe/dockerDesktopLinuxEngine` failed because the path was not found. Therefore pgTAP and database integration have **not** been run; the SQL checks above are static only.
