# Harmonix Desktop

The Harmonix desktop client is built in Go (`desktop/native/`) with `mygo`. Source attribution and the GPL-3.0 license are in [native/README.md](native/README.md).

From the repository root, run `npm run desktop` for development, `npm run desktop:build` to package for the current platform, and `npm --prefix desktop test` to run tests.

Building requires Go 1.27.3 or newer and Git Bash on Windows. For playback, install `ffmpeg`, `yt-dlp`, and Node.js on `PATH`, or prepare bundled media tools using `desktop/native/scripts/fetch-tools.sh`. Windows and Linux are the supported desktop targets.
