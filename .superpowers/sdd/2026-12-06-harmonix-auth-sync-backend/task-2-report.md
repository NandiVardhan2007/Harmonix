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

## Round 1 pgTAP corrections

- Added `revoked_at` to the `device_sessions` insert column list and supplied an explicit value for all four fixture rows.
- Set the JWT claim to the same approved session before its positive `is_active_session` assertion. Added an assertion that a revoked session ID mismatching the active JWT is rejected, then set the claim to the pending session for its negative assertion. Updated the pgTAP plan from 9 to 10 assertions.

### Static SQL validation

Command:

```powershell
$sql = Get-Content 'supabase/tests/rls.test.sql' -Raw
$insert = [regex]::Match($sql, '(?s)insert into public.device_sessions \(([^)]*)\) values(.*?);')
$columns = $insert.Groups[1].Value -split ','
$rows = [regex]::Matches($insert.Groups[2].Value, '(?m)^\s*\((.*)\),?$')
$arities = @($rows | ForEach-Object { ($_.Groups[1].Value -split ',').Count })
$plan = [int]([regex]::Match($sql, 'select plan\((\d+)\)').Groups[1].Value)
$assertions = [regex]::Matches($sql, '(?m)^\s*select\s+(is|ok|throws_ok)\(').Count
if ($columns.Count -ne 5 -or $rows.Count -ne 4 -or @($arities | Where-Object { $_ -ne 5 }).Count -ne 0 -or $plan -ne $assertions) { throw 'Static SQL check failed' }
"Static SQL check passed: device_sessions columns=$($columns.Count), fixture arities=$($arities -join ','), plan=$plan, assertions=$assertions"
```

Output:

```text
Static SQL check passed: device_sessions columns=5, fixture arities=5,5,5,5, plan=10, assertions=10
```

`supabase test db` was retried but could not execute:

```text
The term 'supabase' is not recognized as a name of a cmdlet, function, script file, or executable program.
```

pgTAP remains unrun because the Supabase CLI and Docker engine are unavailable in this environment.
