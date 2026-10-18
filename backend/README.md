# Harmonix Backend

Thin, secure sync API and universal deep-linking server that sits between the Harmonix Android app and MongoDB Atlas. It verifies Firebase ID tokens with the Firebase Admin SDK and persists each user's library (playlists, liked songs, history, profile) scoped strictly to their Firebase UID.

The app never talks to MongoDB directly — database credentials live only here, on the server.

```
Android app ──HTTPS + Firebase ID token──▶ this API ──▶ MongoDB Atlas
```

## Stack

- Node 20+, Express 4 (ES modules)
- `firebase-admin` — verifies Firebase ID tokens
- `mongodb` official driver (connection pooling & ping health verification)
- `helmet` — strict HTTP security headers (HSTS, frameguard, XSS filter, MIME sniffing protection)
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
| `GOOGLE_APPLICATION_CREDENTIALS` **or** `FIREBASE_SERVICE_ACCOUNT_JSON` | Firebase Admin credentials. Project must be `harmonix-d7bf0` |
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

### Authenticated Routes (`Authorization: Bearer <firebase-id-token>`)
| Method | Path | Description | Rate Limit |
|:---|:---|:---|:---|
| GET | `/me` | Current user profile (created on first call) | 60 req/min (UID) |
| PUT | `/me` | Update displayName, country, and preferences | 60 req/min (UID) |
| GET | `/library` | Fetch user's encrypted cloud library document | 60 req/min (UID) |
| PUT | `/library` | Upsert user's cloud library document | 60 req/min (UID) |

### Sync Model

The Android app stores its library as a **single JSON document** (playlists + liked songs + history — the same shape `BackupRepository` exports). The server keeps that document opaque, one per user keyed by Firebase UID, and tracks `updatedAt`. Local storage remains the source of truth.

The client reconciles with a **bidirectional union merge**: it pulls the remote document, unions it with local (deduplicating playlists and liked tracks by id, history by `(id, source)`), applies the result locally, and pushes the union back. This guarantees no data is lost when signing in on a new device.

## Security Architecture

- **UID-Keyed Data Isolation**: Every data route requires a valid Firebase ID token; queries are hard-keyed to `req.user.uid`, preventing IDOR or privilege escalation.
- **Progressive Rate Limiting**: In-memory sliding-window limiter with exponential lockout penalty on repeat offenders (up to 5x retry delay) and standard headers (`RateLimit-Limit`, `RateLimit-Remaining`, `RateLimit-Reset`, `Retry-After`).
- **Memory Bounds**: The rate-limiter Map auto-evicts oldest entries when reaching capacity, preventing memory exhaustion attacks.
- **Payload Clamping**: Request body size is strictly clamped to `512kb` (`express.json({ limit: '512kb' })`).
- **Hardened Helmet Headers**: Frame embedding denied (`frameguard: { action: 'deny' }`), HSTS with preload enabled (`maxAge: 31536000`), MIME sniffing disabled (`noSniff: true`), and powered-by headers stripped.

## Deployment

Configured for container/Node hosting (Render, Cloud Run, Railway). Set environment variables in the host dashboard, allowlist the host's egress IPs in MongoDB Atlas, and set the app's `SyncRepository` base URL to the deployed origin.
