# Harmonix Desktop (Electron JS)

Official desktop application of **Harmonix**, replicating 1:1 the architecture, features, and user experience of the Harmonix mobile edition.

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

---

## Architecture

```
desktop/
├── electron/
│   ├── main.cjs         # Electron main process (Local server, window management, auto-updater, IPC)
│   └── preload.cjs      # ContextBridge exposing secure IPC APIs to renderer
├── src/
│   ├── components/      # UI components (TitleBar, Sidebar, TopBar, HorizontalShelf, ShelfCard, TrackRow, MiniPlayer, FullScreenPlayer, LyricsPanel)
│   ├── context/         # React Contexts (PlayerContext, ThemeContext, AuthContext)
│   ├── screens/         # Application screens (HomeScreen, DiscoverScreen, LibraryScreen, AlbumScreen, PlaylistScreen, PodcastScreen, FmRadioScreen, StatsScreen, AiScreen, SettingsScreen)
│   ├── services/        # Business logic & APIs (Saavn, YouTube, Audius, Auth, Sync, Storage, Lyrics, AI, Radio)
│   ├── index.css        # Global Tailwind CSS & Spotify Encore theme tokens
│   ├── App.jsx          # App root container with navigation history stack
│   └── main.jsx         # React DOM entrypoint
├── index.html           # HTML template with Plus Jakarta Sans & JetBrains Mono typography
├── vite.config.js       # Vite configuration with Tailwind CSS v4 & React plugins
└── package.json         # Dependencies and scripts
```
