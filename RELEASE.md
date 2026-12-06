# Harmonix v2.8.1 release

This release ships the Android application and the native Windows and Linux desktop application.

| App | Version | Android version code |
| --- | --- | ---: |
| Android | 2.8.1 | 57 |
| Windows and Linux desktop | 2.8.1 | — |

The public download mirror is [`NandiVardhan2007/Harmonix-Releases`](https://github.com/NandiVardhan2007/Harmonix-Releases). Desktop update checks query the mirror release feed. The Android app no longer contains provider or email-delivery credentials; AI use requires a key entered by the user, and feedback delivery remains unavailable until a server-side relay is configured.

## Release requirements

The tag and version values must match. The Android version code must increase for each Play-compatible APK update.

GitHub Actions needs these repository secrets to sign Android releases:

| Secret | Purpose |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded Android signing keystore |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Signing key password |
| `GH_RELEASE_TOKEN` | Optional token with write access to the public releases mirror |

The Android signing key must be the same key used for the installed public APK. Keep the keystore and passwords in GitHub Secrets; never add them to the repository or release artifacts.

## Release workflow

Pushing a `v*` tag runs [`.github/workflows/release.yml`](.github/workflows/release.yml):

1. Build and sign `Harmonix-Android.apk` with JDK 17 and the configured Android signing secrets.
2. Build the Windows installer using Go and NSIS; publish it as `Harmonix-Setup.exe`.
3. Build the Linux application and package `Harmonix-Linux.AppImage`, `Harmonix-Linux.deb`, and `Harmonix-Linux.rpm`.
4. Upload the installer scripts, verify every expected asset, and publish the source release.
5. If `GH_RELEASE_TOKEN` is configured, mirror assets and synchronize the current README, branding, and one-line installer scripts to the public downloads repository.

The workflow publishes only after all three platform builds and the asset check succeed. `workflow_dispatch` can rebuild an existing tag by entering its exact tag name.

## Create a release

1. Update Android `versionName` and increment `versionCode` in `android-native/app/build.gradle.kts`.
2. Set the desktop app version in `desktop/native/mygo.json` and its updater fallback in `desktop/native/internal/app/updates.go`.
3. Update the version and notes in `README.md`, this document, and `PRIVACY_POLICY.md`.
4. Run Android and desktop checks from the CI workflow, review the complete diff, and run a repository-wide secret scan.
5. Commit the release changes and tag the commit with the matching version, for example `v2.8.1`.
6. Push the commit and tag. Confirm the Actions workflow completed and the public mirror contains the assets and updated installer scripts.

## Installers and update checks

- `install.ps1` reads the latest public mirror release, locates its Windows setup executable, downloads it, and validates the downloaded size when GitHub provides one.
- `install.sh` reads the latest release and installs the AppImage by default. `--deb` selects the Debian package.
- The desktop app compares its running version with the public release tag and opens the mirror's latest-release page when an update is available.
- Android's signed APK and update mechanism remain governed by the app's signing key and Android version code.

## Local builds

Android debug APK:

```bash
cd android-native
./gradlew :app:assembleDebug
```

Desktop tests and build (Go 1.27.3):

```bash
cd desktop/native
node launch.mjs test
node launch.mjs build
```

On Windows, use `gradlew.bat` for Android and ensure Git Bash and NSIS are installed for the native desktop build. Linux package builds additionally need `appimagetool`, `nfpm`, `dpkg-deb`, `rpm`, `rpm2cpio`, `cpio`, and ImageMagick.
