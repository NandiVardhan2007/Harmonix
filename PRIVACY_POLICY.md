# 🛡️ Harmonix Privacy Policy

**Last Updated**: October 11, 2026
**App Version**: 1.9.3

---

## 1. 🌐 Analytics & Telemetry
Harmonix includes **no third-party analytics or telemetry SDKs** — no Google
Analytics, Mixpanel, Sentry, or crash/behaviour trackers. What you search,
stream, download, and like is never sent to an analytics service.

---

## 2. 🔑 Account & Authentication (Firebase)
Harmonix offers an **optional** account so your library can sync across devices.
Accounts are provided by **Firebase Authentication** (Google Sign-In and
email/password). When you sign in:
* Firebase processes your email address and a Firebase user ID (UID) to
  authenticate you. This is handled by Google under its own privacy terms.
* You can use most of the app **without signing in** — sign-in is required only
  for cross-device cloud sync and the "delete account" flow.

---

## 3. ☁️ Cloud Sync & Server Storage
If you sign in and enable sync, your library document (liked songs, playlists,
and recent history) is stored on the Harmonix sync backend
(`https://harmonix-backend-uvh9.onrender.com`) in a **MongoDB** database, keyed
to your Firebase UID:
* The backend verifies your Firebase ID token on every request, so your data is
  only ever accessible to your own account.
* The stored library is treated as an opaque JSON blob plus a timestamp; it is
  not mined, profiled, or sold.
* **Account & data deletion**: deleting your account from Settings removes your
  profile and library documents from the server and deletes your Firebase auth
  record.

If you do not sign in, no data ever leaves your device through this backend.

---

## 4. 📱 Local Device Storage
Application state is saved locally on your device:
* **Liked Songs, Playlists & History**: stored locally via DataStore /
  SharedPreferences (and synced to the backend only if you enable sync).
* **Offline Audio & Lyrics**: saved to the app's storage directory.
* **Custom API keys & credentials** (e.g. AI translation keys, Spotify import
  client credentials): stored only in local device storage and used solely to
  communicate directly with the respective provider.

---

## 5. 🔍 Network Requests & Public APIs
Harmonix contacts these endpoints on demand to fetch audio, metadata, and lyrics:
* **JioSaavn, Audius & YouTube Music**: public streaming/metadata endpoints used
  to search and stream the songs you request.
* **LRCLib, KuGou, Paxsenix**: lyrics APIs queried for synchronized lyrics.
* **iTunes / Deezer / JioSaavn search**: queried to enrich missing album artwork.
* **GitHub Releases API**: queried when checking for app updates; update APKs are
  downloaded from GitHub and verified (size, checksum, and signing certificate)
  before installation.
* **Harmonix sync backend**: contacted only when you are signed in and sync is
  enabled (see §3).

---

## 6. 📄 License
Harmonix is **proprietary software** — Copyright © 2026 Nandi Vardhan Reddy
Kovvuri. All rights reserved. See [LICENSE](LICENSE). It uses the third-party
[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) library
(GPLv3) for YouTube extraction.

If you have questions regarding this Privacy Policy, please open an issue on GitHub.
