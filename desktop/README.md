# Harmonix Desktop

The default desktop client uses Go and mygo. Its screens and playback engine are adapted from Echo Music Desktop. Source attribution and the GPL license are in [native](native/README.md).

From the repository root, run `npm run desktop` for development and `npm run desktop:build` to package for the current platform. Windows builds produce the executable and installer in `desktop/native/build/windows-amd64/`. Run the UI and service tests with `npm --prefix desktop run native:test`.

Building requires Go 1.27.3 or newer and Git Bash on Windows. For playback, install ffmpeg, yt-dlp and Node.js on PATH, or prepare bundled media tools using the native scripts. On first launch, the native client imports playlists, likes and listening lists from a supported previous desktop profile. Existing native settings take precedence. Windows and Linux are the supported desktop targets.

## Earlier Tauri and Electron clients

# Harmonix Desktop (Rust & C++ Accelerated Edition)

High-performance native desktop application of **Harmonix**, powered by **Rust (Tauri v2)** and a native **C++20 acceleration library (`harmonix_accel`)**, replicating 1:1 the architecture, features, and user experience of the Harmonix mobile edition with an ~85% reduction in RAM usage and sub-millisecond crypto execution.

## Highlights & Performance Architecture

- **Native Rust Runtime (Tauri v2)**: Replaces the heavyweight Chromium/Node.js runtime with native OS webviews (WebView2 on Windows, WebKitGTK on Linux), slashing memory footprint from 250MB+ down to ~35MB and binary sizes from 150MB+ down to ~12MB.
- **C++20 SIMD Hardware Acceleration (`harmonix_accel`)**:
  - **Zero-Allocation DES-ECB Crypto Engine**: Native C++ implementation of FIPS 46-3 DES in ECB mode with fast Base64 decoding, decrypting JioSaavn audio streaming URLs in sub-microseconds (>25x faster than JS).
  - **Parallel Filesystem Crawler**: Uses C++17 `std::filesystem` and multi-threading to crawl and index 10,000+ local music files in milliseconds.
  - **Digital Biquad Filter DSP**: Computes high-precision peaking, low-shelf, and high-shelf EQ biquad filter coefficients via SSE/AVX floating point.
- **Adheres strictly to `/rust-skills`**: Safe Rust abstractions with explicit `// SAFETY:` invariants, `thiserror` typed error hierarchy, RAII memory deallocation via `CppStringGuard`, and fat LTO release optimization.

## Features

- **Multi-Source HD Streaming**: JioSaavn (up to 320kbps with on-device instant DES-ECB stream decryption and 0ms bitrate switching), YouTube Music, and Audius.
- **Synchronized Live Lyrics**: Auto-scrolling lyrics powered by LRCLib & JioSaavn, with tap-to-seek, live ±ms offset timing calibration, and dynamic timestamp synthesis.
- **Multilingual Phonetic Sing-Along**: Live transliteration into 20 languages (Telugu `తెలుగు`, Hindi `हिन्दी`, Tamil `தமிழ்`, Kannada `ಕನ್ನಡ`, Malayalam `മലയാളം`, etc.) and English Latin romanization via Google Input Tools and AI LLMs.
- **Spotify-Style Lyrics Quote Cards**: Generate, customize, and copy lyric quote cards with album artwork and gradient themes.
- **10-Band Parametric Equalizer**: Hardware-accelerated Web Audio DSP with Bass Boost, Loudness Normalization (Spotify standard -14 LUFS limiter), and genre presets.
- **Discover Screen with Live Songs**: Instantly loads real-time 320kbps trending superhits, popular movie soundtracks, interactive genre cards, and an integrated multi-engine search bar.
- **Horizontal Shelf Smooth Scrolling**: Mouse wheel delta translation (`deltaY` to `scrollLeft`) and sleek floating chevron navigation arrows for smooth horizontal browsing.
- **Authentication & Cloud Library Sync**:
  - **Firebase Authentication**: Email/Password and Google OAuth Sign-In.
  - **Camera QR Code Scanner & Code Pairing**: Pair with your mobile app instantly by scanning the on-screen QR code with your phone or entering a 6-character code (e.g. `HX-842-195`).
  - **Active Session Tracking & Remote Revocation**: Inspect connected sessions and remotely disconnect unrecognized devices.
  - **Bidirectional Library Sync**: Real-time sync for playlists, liked tracks, and listening history with MongoDB Atlas.
- **Built-In GitHub Releases Auto-Updater**:
  - Automatically queries the public mirror repo (`NandiVardhan2007/Harmonix-Releases`) for new updates.
  - In-app download progress indicator with automated installer execution and restart.
- **Live FM Radio Tuner**: Retro-futuristic frequency dial (87.5 - 108.0 MHz) with live streaming station relays (Radio Mirchi, Red FM, Radio City, Big FM, AIR Rainbow, Fever FM).
- **Harmonix Wrapped & Stats**: On-device listening analytics, lifetime play counts, top artists, most replayed songs, and shareable summary cards.
- **Offline Downloads & Local Music**: Download tracks up to 320kbps with LRC lyrics files to disk, or scan and play local MP3/M4A/FLAC audio files from your computer.
- **Desktop Ergonomics**: Frameless sleek window controls, persistent bottom player, full-screen Now Playing mode, dynamic ambient color mesh, and system media keyboard keys.

---

## Getting Started

### Prerequisites

- **Node.js**: v18+ (tested on Node v20/v24)
- **npm**: v9+

### Installation & Run

1. Navigate to the desktop directory:
   ```bash
   cd desktop
   ```

2. Install dependencies:
   ```bash
   npm install
   ```

3. Build the frontend assets:
   ```bash
   npm run build
   ```

4. Launch the Electron app:
   ```bash
   npm run electron
   ```

### Development Mode

Run Vite dev server with hot reload and Electron concurrently:
```bash
npm run electron:dev
```

---

## Authentication & OAuth Architecture

To comply with Google OAuth and Firebase Auth security requirements without "disallowed_useragent" or "The requested action is invalid" errors:

1. **Embedded Local HTTP Server (`http://localhost:42800`)**:
   - Packaged desktop assets are served via an internal HTTP server in `desktop/electron/main.cjs`.
   - Running under `http://localhost:42800` (an authorized domain by default in Firebase) ensures Firebase popup redirects operate normally without `file:///` rejection.

2. **Child Window OAuth Retention**:
   - `setWindowOpenHandler` intercepts auth URLs (`firebaseapp.com`, `accounts.google.com`, `google.com/o/oauth2`) and opens them in an Electron child popup window with `window.opener` intact so authentication tokens are delivered directly to the app.

3. **User-Agent Spoofing**:
   - Standard Google Chrome User-Agent strings are injected on both the main window and auth popups to prevent Google from blocking embedded webviews.

---

## Auto-Updating Mechanism

The desktop app includes a built-in release checker and updater connected to the public releases repository:

1. **Check for Updates**:
   - Desktop queries `GET https://api.github.com/repos/NandiVardhan2007/Harmonix-Releases/releases/latest`.
   - Compares the release tag against `app.getVersion()` using semantic versioning.
   - On Windows: Searches for `Harmonix-Setup.exe`.
   - On Linux: Searches for `Harmonix-Linux.AppImage` or `Harmonix-Linux.deb`.

2. **Download & Installation**:
   - Streams the installer with real-time download progress reporting (`mainWindow.webContents.send('update:download-progress', { percent })`).
   - On Windows: Executes the installer detached via `child_process.spawn` and terminates the app so the NSIS updater replaces the files cleanly.
   - On Linux: Marks the downloaded AppImage executable (`chmod +x`) and launches it detached, or opens the `.deb` package manager.

---

## Packaging & Distribution

### Linux
```bash
# Build AppImage and .deb distribution packages
npm run dist:linux

# Unpacked directory (ready to test from release/linux-unpacked/harmonix)
npm run package:linux

# All Linux formats (AppImage, deb, rpm)
npm run dist:linux:all
```

Outputs generated in `desktop/release/`:
- **AppImage**: `Harmonix-Linux.AppImage` (Self-contained zero-install executable for all Linux distributions)
- **Debian/Ubuntu**: `Harmonix-Linux.deb` (Native package with system menu, desktop, and icon integration)
- **Unpacked**: `release/linux-unpacked/harmonix`

### Windows
```bash
# NSIS Installer (.exe)
npm run dist:win

# Unpacked directory
npm run package:win
```

Outputs are generated in `desktop/release/`:
- **Installer**: `Harmonix-Setup.exe` (NSIS with desktop & start menu shortcuts)
- **Unpacked**: `release/win-unpacked/Harmonix.exe`

### Tauri (Rust & C++ Accelerated)
```bash
# Development mode with hot-reload
npm run tauri:dev

# Build production bundle (Windows NSIS .exe / Linux AppImage & .deb)
npm run tauri:build
```

---

## Architecture

```
desktop/
├── src-tauri/
│   ├── src/
│   │   ├── cpp/
│   │   │   ├── harmonix_accel.h   # C++20 acceleration header
│   │   │   └── harmonix_accel.cpp # SIMD DES-ECB crypto, parallel filesystem, biquad DSP
│   │   ├── commands/              # Native Tauri IPC commands (window, auth, download, crypto, local, update)
│   │   ├── accel.rs               # Safe Rust FFI abstractions with RAII deallocation
│   │   ├── error.rs               # thiserror typed error domain
│   │   ├── lib.rs                 # Core application runtime and plugin configuration
│   │   └── main.rs                # Minimal Windows subsystem entrypoint
│   ├── Cargo.toml                 # Rust dependencies & fat LTO profile
│   ├── tauri.conf.json            # Tauri v2 window and bundle configuration
│   └── build.rs                   # C++ compilation and Tauri build script
├── src/
│   ├── components/                # UI components (TitleBar, Sidebar, MiniPlayer, LyricsPanel, etc.)
│   ├── context/                   # React Contexts (PlayerContext, ThemeContext, AuthContext)
│   ├── screens/                   # Application screens (HomeScreen, Discover, Library, etc.)
│   ├── services/
│   │   ├── desktopBridge.js       # Native Tauri & C++ accelerated desktop bridge
│   │   ├── saavn.js               # JioSaavn API with native C++ SIMD DES decryption
│   │   └── ...                    # Audio, lyrics, auth, and cloud sync services
│   ├── App.jsx                    # App root container
│   └── main.jsx                   # React entrypoint
└── package.json                   # Dependencies and scripts
```
