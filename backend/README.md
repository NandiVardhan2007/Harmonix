# Harmonix Backend

Thin, secure sync API and universal deep-linking server that sits between the Harmonix Android app and MongoDB Atlas. It verifies Firebase ID tokens with the Firebase Admin SDK and persists each user's library (playlists, liked songs, history, profile) scoped strictly to their Firebase UID.

The app never talks to MongoDB directly — database credentials live only here, on the server.

```
Android app ──HTTPS + Firebase ID token──▶ this API ──▶ MongoDB Atlas
```

## Stack

- Node 20+, Express 5 (ES modules)
- `firebase-admin` — verifies Firebase ID tokens
- `mongodb` official driver (connection pooling & ping health verification, with in-memory fallback for tests)
- `helmet` — strict HTTP security headers (HSTS, frameguard, XSS filter, MIME sniffing protection)
- `ws` — Harmonix Jam (Listen Together) WebSocket server on `/ws`
- Custom memory-bounded progressive rate limiter with lockout penalties
- Server-side OpenGraph HTML rendering for `/share`, `/track`, `/playlist`, `/album`, and `/artist` universal preview cards

## Setup

```bash
cd backend
npm install
cp .env.example .env   # then fill in the values
npm run dev            # or: npm start
```

### Required environment (`.env`)

| Var | What |
|:---|:---|
| `MONGODB_URI` | Atlas connection string (contains DB user + password) |
| `MONGODB_DB` | Database name (default `harmonix`) |
| `GOOGLE_APPLICATION_CREDENTIALS` **or** `FIREBASE_SERVICE_ACCOUNT_JSON` | Firebase Admin credentials. Project must be `harmonix-e51fd` |
| `PORT` | Listen port (default 8080) |
| `CORS_ORIGINS` | Permitted origins for web clients (e.g. `https://harmonix-music.web.app`) |

Get the Firebase service account from **Firebase Console → Project settings → Service accounts → Generate new private key**. Keep the JSON out of git (it is gitignored); either point `GOOGLE_APPLICATION_CREDENTIALS` at the file or paste its contents into `FIREBASE_SERVICE_ACCOUNT_JSON` for env-only hosts like Render.

## API Endpoints

### Public Routes
| Method | Path | Description | Rate Limit |
|:---|:---|:---|:---|
| GET | `/health` | DB ping & service liveness check | 120 req/min (IP) |
| GET | `/share/track` | OpenGraph preview card & universal deep-link landing | 30 req/min (IP) |
| GET | `/share/playlist` | OpenGraph preview card for shared playlist | 30 req/min (IP) |
| GET | `/share/album` | OpenGraph preview card for shared album | 30 req/min (IP) |
| GET | `/share/artist` | OpenGraph preview card for shared artist | 30 req/min (IP) |
| POST | `/pair/session` | Desktop generates session ID, 6-digit pairing code & QR payload | 120 req/min (IP) |
| GET | `/pair/status` | Desktop polls for authorization token using `sessionId` + `secret` | 120 req/min (IP) |
| POST | `/auth/otp/send` | Sends 6-digit email verification / recovery OTP | 10 req/min (IP) |
| POST | `/auth/otp/verify` | Verifies 6-digit OTP | 10 req/min (IP) |
| WS | `/ws` | Harmonix Jam (Listen Together) real-time rooms | — |

### Authenticated Routes (`Authorization: Bearer <firebase-id-token>`)
| Method | Path | Description | Rate Limit |
|:---|:---|:---|:---|
| GET | `/me` | Current user profile (created on first call) | 60 req/min (UID) |
| PUT | `/me` | Update displayName, country, and preferences | 60 req/min (UID) |
| DELETE | `/me` | Delete account and clear cloud data | 10 req/min (UID) |
| GET | `/library` | Fetch user's encrypted cloud library document | 60 req/min (UID) |
| PUT | `/library` | Upsert user's cloud library document | 60 req/min (UID) |
| GET | `/me/sessions` | List all active sessions/devices for the authenticated user | 60 req/min (UID) |
| POST | `/me/sessions/register` | Register or update current client device session | 60 req/min (UID) |
| POST | `/me/sessions/heartbeat` | Keep-alive heartbeat ping for active device session | 60 req/min (UID) |
| DELETE | `/me/sessions/:sessionId` | Remotely revoke / disconnect a specific device session | 30 req/min (UID) |
| DELETE | `/me/sessions` | Revoke all other device sessions except current | 15 req/min (UID) |
| POST | `/pair/authorize` | Mobile authorizes a desktop session via pairing code or QR scan | 30 req/min (UID) |

### Sync Model

The Android app stores its library as a **single JSON document** (playlists + liked songs + history — the same shape `BackupRepository` exports). The server keeps that document opaque, one per user keyed by Firebase UID, and tracks `updatedAt`. Local storage remains the source of truth.

The client reconciles with a **bidirectional union merge**: it pulls the remote document, unions it with local (deduplicating playlists and liked tracks by id, history by `(id, source)`), applies the result locally, and pushes the union back. This guarantees no data is lost when signing in on a new device.

### WhatsApp-Style Linked Devices Pairing Flow

1. **Desktop requests pairing**:
   - Desktop calls `POST /pair/session` (no auth required).
   - Backend generates a cryptographically secure session ID (`hx_sess_...`), secret, and human-readable 6-digit pairing code (e.g. `HX-842-195`), saving them with a 5-minute TTL.
   - Desktop renders the QR code (encoding `harmonix://pair?session=...&secret=...&code=...`) and displays the code on screen.
   - Desktop polls `GET /pair/status?sessionId=...&secret=...`.

2. **Mobile authorizes connection**:
   - Mobile user opens **Settings → Linked Devices**.
   - User enters the 6-digit code or scans the QR code.
   - Mobile calls `POST /pair/authorize` with its Firebase Bearer ID Token and `sessionId` / `pairingCode`.
   - Backend verifies the Firebase token, extracts the authenticated user profile, and marks the pairing session as authorized.

3. **Desktop establishes authenticated session**:
   - Desktop's next poll to `GET /pair/status` receives `{ status: 'authorized', user, token }`.
   - Desktop sets the current user, registers its active session via `POST /me/sessions/register`, and immediately initiates cloud library synchronization.

### Active Device Sessions & Remote Revocation

- **Multi-Device Tracking**:
  Both mobile and desktop register active sessions via `POST /me/sessions/register` with device name, platform (`android`, `windows`, `macos`, `linux`), client IP address, and version.
- **Session Heartbeat**:
  Clients periodically ping `POST /me/sessions/heartbeat` to update their `lastActive` timestamp.
- **Remote Revocation**:
  Users can view all active sessions from Mobile (**Settings → Linked Devices**) or Desktop (**Settings → Active Sessions**). Calling `DELETE /me/sessions/:sessionId` revokes that remote session immediately, prompting the target device to sign out.

## Security Architecture

- **UID-Keyed Data Isolation**: Every data route requires a valid Firebase ID token; queries are hard-keyed to `req.user.uid`, preventing IDOR or privilege escalation.
- **Progressive Rate Limiting**: In-memory sliding-window limiter with exponential lockout penalty on repeat offenders (up to 5x retry delay) and standard headers (`RateLimit-Limit`, `RateLimit-Remaining`, `RateLimit-Reset`, `Retry-After`).
- **Memory Bounds**: The rate-limiter Map auto-evicts oldest entries when reaching capacity, preventing memory exhaustion attacks.
- **Payload Clamping**: Request body size is strictly clamped to `10mb` (`express.json({ limit: '10mb' })`).
- **Hardened Helmet Headers**: Frame embedding denied (`frameguard: { action: 'deny' }`), HSTS with preload enabled (`maxAge: 31536000`), MIME sniffing disabled (`noSniff: true`), and powered-by headers stripped.

## Deployment

Configured for container/Node hosting (Render, Cloud Run, Railway). Set environment variables in the host dashboard, allowlist the host's egress IPs in MongoDB Atlas, and set the app's `SyncRepository` base URL to the deployed origin.
