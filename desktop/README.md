# Harmonix Desktop

The supported desktop release is the native Go application in [`native/`](native/). It targets Windows and Linux and is built from the same codebase on both platforms.

## Build and test

Requirements: Go 1.27.3, Node.js, Git Bash on Windows, and the platform UI libraries used by MyGo.

From this directory:

```bash
cd native
node launch.mjs test
node launch.mjs build
```

Build a specific platform with `node launch.mjs build windows/amd64` or `node launch.mjs build linux/amd64`. Build output is under `native/build/`.

Linux distribution packages are assembled with [`native/scripts/package-linux.sh`](native/scripts/package-linux.sh). The release pipeline builds the Windows setup executable and Linux AppImage, Debian, and RPM packages.

## Current release

Desktop version **2.8.1** checks for updates through the public [Harmonix Releases](https://github.com/NandiVardhan2007/Harmonix-Releases/releases/latest) repository. The current release workflow is [`.github/workflows/release.yml`](../.github/workflows/release.yml).

The older `src/`, `src-tauri/`, and `electron/` directories are retained for reference and are not used by the supported desktop builds or release pipeline.
