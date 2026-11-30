# Releasing Harmonix

This document describes how a signed Harmonix release is cut and published. Releases
are **fully automated through GitHub Actions** — you do not build or upload APKs by hand.

- **Current version**: `versionName 2.8.0` / `versionCode 56` ([android-native/app/build.gradle.kts](android-native/app/build.gradle.kts))
- **Application ID**: `com.nandu.harmonix`
- **Source repo**: `NandiVardhan2007/Harmonix`
- **Public download repo (mirror)**: `NandiVardhan2007/Harmonix-Releases`
- **Workflows**: [.github/workflows/ci.yml](.github/workflows/ci.yml), [.github/workflows/release.yml](.github/workflows/release.yml)

---

## 1. One-time setup: GitHub repo secrets

Set these on the **source** repo (`Settings → Secrets and variables → Actions`). Without
the keystore secrets the release build **fails by design** (an unsigned/debug-signed
"release" is forgeable and must never ship):

| Secret | What it is |
|--------|-----------|
| `KEYSTORE_BASE64` | Your release keystore, base64-encoded (see below) |
| `KEYSTORE_PASSWORD` | Keystore store password |
| `KEY_ALIAS` | Key alias inside the keystore |
| `KEY_PASSWORD` | Key password for that alias |
| `GH_RELEASE_TOKEN` | A PAT with `contents: write` on `Harmonix-Releases` (enables the public mirror step). Optional — omit it and only the source-repo release is published. |

Encode the keystore:

```bash
base64 -w0 release.keystore > keystore.b64
```

Paste the contents of `keystore.b64` as the `KEYSTORE_BASE64` secret. **Never commit the
keystore or `keystore.b64`** — both are covered by `.gitignore`.

> If you don't have a keystore yet:
> ```bash
> keytool -genkeypair -v -keystore release.keystore -alias harmonix \
>   -keyalg RSA -keysize 2048 -validity 10000
> ```
> Keep this file and its passwords safe and backed up — losing it means you can no longer
> ship updates that the in-app updater will accept (the updater verifies the signing
> certificate matches the installed app).

---

## 2. Cut a release

1. **Bump the version across platforms** in [android-native/app/build.gradle.kts](android-native/app/build.gradle.kts), `desktop/package.json`, `desktop/src-tauri/Cargo.toml`, and `desktop/src-tauri/tauri.conf.json`:
   - `versionCode` → +1 (must strictly increase for every release; Android rejects a
     lower/equal code on update).
   - `versionName` → the human version, e.g. `2.1.2`.
2. Update `PRIVACY_POLICY.md`'s **App Version** line if it changed.
3. Commit the bump:
   ```bash
   git add -A && git commit -m "chore: release v2.1.2"
   git push origin main
   ```
4. **Tag and push** — this is what triggers the release workflow:
   ```bash
   git tag v2.1.2
   git push origin v2.1.2
   ```
   (The tag name is what the workflow publishes under. It does not have to equal
   `versionName`, but keeping them in sync is strongly recommended.)

You can also run the workflow manually from the Actions tab via **workflow_dispatch**,
supplying the tag name as an input.

---

## 3. What the workflow does

`release.yml` runs on any `v*` tag push (or manual dispatch). Each platform job uploads
its completed installer directly to a draft GitHub Release, so release builds do not rely
on GitHub Actions artifact storage. The release is published only after every platform
build has succeeded.

1. **build-android** — checks out, sets up JDK 17, decodes `KEYSTORE_BASE64` to
   `$RUNNER_TEMP/release.keystore`, and runs `./gradlew :app:assembleRelease` with the
   signing env vars. Output: `app/build/outputs/apk/release/app-release.apk`, renamed to
   `Harmonix-Android.apk`.
2. **publish-release** — attaches the installer scripts, publishes the source-repo release,
   and mirrors the finished release to the public downloads repo when the PAT is configured.
3. **mirror** — if `GH_RELEASE_TOKEN` is set, publishes the same release to the public
   `Harmonix-Releases` repo (the URL the in-app updater and the README download button
   point at).

`ci.yml` runs on every push/PR to `main`/`master`: `lintDebug`, `testDebugUnitTest`,
`assembleDebug`. Keep it green before tagging.

---

## 4. Verify the release

- **Actions tab**: confirm `build-android` → `publish-release` (→ mirror) all succeeded.
- **Releases page**: the new tag is listed with `Harmonix-Android.apk` attached.
- **In-app updater**: on a device running the previous release, the update prompt should
  appear on next launch. The updater verifies the downloaded APK's **size, SHA-256, and
  signing certificate** against the installed app before handing it to the installer, so
  the new APK must be signed with the **same** keystore as the installed build — otherwise
  it is rejected. This is why the keystore must stay stable across releases.

---

## 5. Local release build (testing only)

A local release build also requires the keystore, by design:

```bash
export KEYSTORE_PATH=/abs/path/release.keystore
export KEYSTORE_PASSWORD=... KEY_ALIAS=... KEY_PASSWORD=...
cd android-native && ./gradlew :app:assembleRelease
```

Without those env vars the build **fails** (`assembleRelease`, `bundleRelease`, and the
aggregate `build`/`assemble`/`bundle` tasks). For a throwaway debug-signed release build
on your own device only:

```bash
ALLOW_DEBUG_SIGNED_RELEASE=true ./gradlew :app:assembleRelease
```

A debug-signed APK will **not** be accepted by the in-app updater and must never be
distributed.

---

## 5. Desktop (Linux & Windows) Release Build

Harmonix Desktop is built and packaged using `electron-builder`:

1. **Verify dependencies and build assets**:
   ```bash
   cd desktop
   npm install
   npm run build
   ```

2. **Package Linux distributions (AppImage & deb)**:
   ```bash
   npm run dist:linux
   ```
   Outputs to `desktop/release/`:
   - `Harmonix-Linux.AppImage`: Universal zero-install executable for all Linux distributions.
   - `Harmonix-Linux.deb`: Native Debian/Ubuntu package with desktop menu, icon, and MIME handler integration.
   - `release/linux-unpacked/harmonix`: Unpacked binary for validation.

3. **Package Windows executables**:
   ```bash
   npm run dist:win
   ```
   Outputs to `desktop/release/`:
   - `Harmonix-Setup.exe`: Standard NSIS installer with desktop shortcuts and auto-launch capabilities.
   - `release/win-unpacked/Harmonix.exe`: Unpacked binary for validation.

4. **Attach to GitHub Release**:
   The workflow automatically builds and attaches `Harmonix-Android.apk`, `Harmonix-Setup.exe`, `Harmonix-Linux.AppImage`, `Harmonix-Linux.deb`, and the installer scripts to the GitHub release. The desktop application's built-in updater queries GitHub Releases API, checks the version, downloads the matching OS installer/AppImage, and updates with 1 click.

---

## 6. Pre-release checklist

- [ ] `versionCode` incremented, `versionName` set in `android-native/app/build.gradle.kts`
- [ ] `version` updated in `desktop/package.json`, `desktop/src-tauri/Cargo.toml`, and `desktop/src-tauri/tauri.conf.json`
- [ ] `ci.yml` green on `main`
- [ ] All five release secrets present on the repo
- [ ] `PRIVACY_POLICY.md` version/date current
- [ ] Tag pushed (`vX.Y.Z`)
- [ ] Actions run succeeded end to end
- [ ] APK, Windows Setup EXE, and Linux AppImage/deb attached to the Release and mirrored to `Harmonix-Releases`
