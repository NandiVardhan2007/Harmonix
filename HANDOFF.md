# Harmonix backend and auth handoff

Updated: 2026-12-06

## Current continuation status

The prior-session implementation has continued through Task 7. Tasks 4–7 are present in the worktree but remain uncommitted because this checkout already contains broad staged and unstaged v2.8.1 release edits. Preserve those changes and do not stage the full worktree.

- Task 4: desktop Supabase auth, device approval, OTP fallback, linked-device controls, and local session checks.
- Task 5: Android Supabase auth, FCM device approval, linked sessions, and secure local auth state. Client Firebase IDs are still deployment/build configuration.
- Task 6: revisioned opt-in library sync, merge preview/apply, export, and account deletion.
- Task 7: bounded/rate-limited feedback, contact, and consent-gated crash intake; persistence happens before Brevo notification. Android and desktop clients include support forms and opt-in crash queues.
- Verification: backend 68/68 tests; local Supabase pgTAP 43/43; Android `:app:testDebugUnitTest :app:assembleDebug`; desktop React build; native Go desktop test package cross-compiles for Linux. Native Go tests could not run under Windows because an existing third-party dependency uses Linux-only `syscall` fields.

Docker and Supabase CLI were started for local tests only. The default PostgREST image tag was unavailable, so local Supabase was started with `--exclude postgrest`; this was sufficient for migration application and pgTAP. No hosted migration, Render deployment, or uptime monitor change was made.

## Status

Tasks 1–7 have now been implemented in the worktree. Task 4–7 changes are uncommitted because this worktree also contains broad staged and unstaged v2.8.1 release changes; preserve them and do not stage the whole worktree.

No backend was deployed to Render, no Supabase migrations were applied to the hosted project, and no UptimeRobot monitor was configured.

## Confirmed decisions

- Supabase Auth is the only identity provider: Google OAuth and email/password. Firebase Auth is removed.
- Brevo is Supabase Auth's SMTP provider for email OTPs. OTP is required for first email signup confirmation and password recovery; routine password sign-in does not use OTP.
- If no trusted Android device can approve a desktop login, the user may choose email OTP recovery for that single login. The OTP fallback was explicitly allowed.
- Desktop approval starts before Supabase Auth. An approved Android session gets an FCM push; the user can approve or deny. FCM carries only the opaque request ID. Multiple sessions and remote revocation are supported.
- Firebase Cloud Messaging remains only for Android push. Service-account credentials stay on the server.
- Supabase Postgres stores profiles, sessions, opted-in library data, feedback, contact requests, and crash reports. Render hosts the Node API.
- Cloud sync is opt-in and non-destructive. It includes likes, playlists, history, and preferences; it excludes downloads and local files. Local data remains available offline.
- Crash diagnostics send automatically only after the user enables sharing. Brevo support notifications go to `harmonixapplication@gmail.com`.
- Render exposes a DB-free `GET /ping`. Use UptimeRobot to monitor `https://<Render hostname>/ping` every 10 minutes. The Render Cron service was removed at the user's direction.
- Render and client provider credentials are deployment configuration only; no secrets have been committed.

## Implemented commits

- `84a3caa` — Render API foundation, `/ping`, health check, environment configuration, and UptimeRobot handoff.
- `886224f` — initial Supabase schema, RLS, JWT verification, and request-scoped database client.
- `3431735` — correction to pgTAP RLS fixtures/assertions.
- `f3128b0` — desktop login request lifecycle, Android approval APIs, sessions, push registration, and FCM delivery.
- `72edc16` — prevent desktop approval bypass, block revoked-session RPC writes, keep Android sessions active until revoke, serialize rate limiting, and remove revoked push tokens.

The implementation plan and task reports are in `.superpowers/sdd/2026-12-06-harmonix-auth-sync-backend/` (git-ignored local work files).

## Verification and Supabase project

- Latest backend run: `npm --prefix backend test` — 68 passed, 0 failed.
- Local pgTAP: `supabase test db` — 43 assertions passed. Docker/Supabase were started with PostgREST excluded because the CLI's default PostgREST image tag was unavailable. The local stack has since been stopped.
- Android `:app:testDebugUnitTest :app:assembleDebug` and desktop React production build passed. Native Go app test package cross-compiles for Linux; Windows test execution is blocked by an existing third-party dependency using Linux-only `syscall` fields.
- Supabase CLI 3.5.0 and psql 19.0 are installed. The CLI project list confirmed `Harmonix`, project ref `zfflxnborsvwnazgxvvv`, region `ap-northeast-1`, status `ACTIVE_HEALTHY`. This worktree is linked locally to that ref. The hosted project has not been changed.
- The project link lives in ignored `supabase/.temp/`; do not commit it.

## Resume plan

1. Gather deployment values for Render and Android client build properties from `.env.example` and `android-native/AUTH_SETUP.md`.
2. Review the combined release/auth changes, then commit only deliberate task-owned file groups. The worktree contains pre-existing staged and unstaged release changes; do not use `git add -A`.
3. Apply migrations to the hosted Supabase project, configure Render, deploy, and create an UptimeRobot monitor only after explicit deployment approval.

## Worktree caution

This worktree contains many pre-existing staged and unstaged v2.8.1 release changes and deletions. Preserve them. Stage or commit only exact backend task paths when resuming; do not use `git add -A` or clean/reset the worktree.

Task 4’s untracked `desktop/src/services/auth.test.js` was completed and passed. No hosted migrations or deployments have been made. The current local verification does not authorize either deployment action.
