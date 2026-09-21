# Harmonix Backend

Thin sync API that sits between the Harmonix Android app and MongoDB. It verifies
Firebase ID tokens with the Firebase Admin SDK and persists each user's library
(playlists, liked songs, history, profile) scoped to their Firebase UID.

The app never talks to MongoDB directly — that would leak the database
credentials into the APK. The DB connection string lives only here, on the
server.

```
Android app ──HTTPS + Firebase ID token──▶ this API ──▶ MongoDB Atlas
```

## Stack

- Node 20+, Express 4 (ES modules)
- `firebase-admin` — verifies ID tokens
- `mongodb` official driver
- `helmet` + `cors` for baseline hardening

## Setup

```bash
cd backend
npm install
cp .env.example .env   # then fill in the values
npm run dev            # or: npm start
```

### Required environment (`.env`)

| Var | What |
|-----|------|
| `MONGODB_URI` | Atlas connection string (contains DB user + password) |
| `MONGODB_DB` | Database name (default `harmonix`) |
| `GOOGLE_APPLICATION_CREDENTIALS` **or** `FIREBASE_SERVICE_ACCOUNT_JSON` | Firebase Admin credentials. Project must be `harmonix-d7bf0` |
| `PORT` | Listen port (default 8080) |
| `CORS_ORIGINS` | Only needed if a browser client is added later |

Get the Firebase service account from **Firebase Console → Project settings →
Service accounts → Generate new private key**. Keep the JSON out of git (it is
gitignored); either point `GOOGLE_APPLICATION_CREDENTIALS` at the file or paste
its contents into `FIREBASE_SERVICE_ACCOUNT_JSON` for env-only hosts.

## API

All routes except `/health` require `Authorization: Bearer <firebase-id-token>`.

| Method | Path | Purpose |
|--------|------|---------|
| GET | `/health` | Liveness check (public) |
| GET | `/me` | Current profile (created on first call) |
| PUT | `/me` | Update displayName / country / prefs |
| GET | `/library` | Fetch the user's stored library document |
| PUT | `/library` | Upsert the user's library document |

### Sync model

The Android app stores its library as a **single JSON document** (playlists +
liked songs + history — the same shape `BackupRepository` exports). The server
keeps that document opaque, one per user keyed by Firebase UID, and just tracks
`updatedAt`. Local storage stays the source of truth.

The client reconciles with a **union merge in both directions**: it pulls the
remote document, unions it with local (dedup playlists/liked by track id,
history by `(id, source)`), applies the result locally, then pushes the union
back. This guarantees no data is ever lost — a first login on a device with an
existing library keeps everything and merges the cloud copy in.

**Known limitation:** because the underlying `Track`/playlist models carry no
per-item timestamps or tombstones, **deletions do not propagate** across
devices in this version (an unliked song re-appears from another device's copy).
Adding per-item `updatedAt` + soft-delete flags is the planned upgrade; the
server document shape already reserves room for it.

`GET /library` response:

```json
{ "updatedAt": 0, "doc": null }
```
`doc` is `null` until the first `PUT`, then the full backup document.

`PUT /library` body:

```json
{ "doc": { "_meta": {...}, "playlists": [...], "likedTracks": [...], "history": [...] }, "updatedAt": 0 }
```

## Deploy

Runs on any container/Node host (Cloud Run, Render, Railway, Fly). Set the env
vars in the host's dashboard, allowlist the host's egress IPs in MongoDB Atlas,
and point the app's `SyncRepository` base URL at the deployed HTTPS origin (the
base URL is config, not a secret).

## Security notes

- Every data route is behind `requireAuth`; a request can only read/write its
  own `uid`'s documents.
- Secrets (Mongo URI, service account) are read from the environment and never
  logged or returned to the client.
- The error handler returns generic messages; details stay in server logs.
