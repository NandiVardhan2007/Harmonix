<div align="center">

<img src="branding/logos/app-icon/harmonix-app-icon-red.svg" width="140" alt="Harmonix Logo" />

# Harmonix

**Multi-Source HD Music Streaming · Synced Live Lyrics · AI Sing-Along · Offline Downloads**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Platform](https://img.shields.io/badge/Android_7.0+-3DDC84?style=flat-square&logo=android&logoColor=white)](https://www.android.com)
[![CI](https://img.shields.io/github/actions/workflow/status/NandiVardhan2007/Harmonix/ci.yml?style=flat-square&label=CI&logo=github)](https://github.com/NandiVardhan2007/Harmonix/actions)
[![Release](https://img.shields.io/github/v/release/NandiVardhan2007/Harmonix?style=flat-square&color=FF0033)](https://github.com/NandiVardhan2007/Harmonix/releases/latest)
[![License](https://img.shields.io/badge/License-Proprietary-red?style=flat-square)](LICENSE)

<br/>

[**Download**](#-download) · [**Features**](#-features) · [**Tech Stack**](#-tech-stack) · [**Architecture**](#-architecture--security) · [**Build**](#-build-from-source) · [**License**](#-license)

</div>

<br/>

---

## 📥 Download

<div align="center">

<a href="https://github.com/NandiVardhan2007/Harmonix-Releases/releases/latest/download/Harmonix-Android.apk">
<img src="https://img.shields.io/badge/Android-Download_APK-FF0033?style=for-the-badge&logo=android&logoColor=white" alt="Android APK" height="44"/>
</a>

</div>

<br/>

Native Android application built with **Jetpack Compose** and **Media3**. Requires **Android 7.0 (API 24)** or newer. Sideload the APK on your device and the built-in SHA-256 verified auto-updater will keep you updated seamlessly.

---

## ✨ Features

### 🎵 Core Audio & Playback Engine

| Feature | Description |
|:---|:---|
| **Multi-Source Streaming** | Aggregates JioSaavn, Audius, and YouTube Music with automated, zero-latency fallback |
| **0ms Gapless Prefetching** | High-performance audio engine pre-resolving and caching the next song ahead of time |
| **Dynamic Color Theming** | Ambient UI dynamically extracts artwork palettes and renders smooth gradient meshes |
| **Fluid Swiping Gestures** | Spotify & Apple Music inspired artwork swipe-to-skip and natural spring gesture physics |
| **Bluetooth Audio Routing** | Instant hardware detection for Bluetooth A2DP headsets, SCO, and system audio outputs |
| **Multi-Band Equalizer** | Native parametric EQ with Bass Boost, Virtualizer, Loudness Enhancer, and custom presets |
| **Offline Downloads** | Download tracks up to 320kbps with embedded cover artwork, metadata tags, and LRC lyrics |
| **Smart Infinite Queue** | Taste-aware autoplay algorithm recommending similar tracks when your queue finishes |

---

### 🎤 Synchronized Lyrics & AI Sing-Along

- **Auto-Adjusting Home Widget**: Responsive launcher widget (2x1, 4x1, 2x2, 4x2, 5x2, 4x3) featuring the signature **"Long Wing"** mode with real-time synchronized live lyrics and 1-tap jump to full-screen lyrics.
- **Multilingual Phonetic Sing-Along**: Transliterates songs in 20 languages into authentic native script characters (Telugu `తెలుగు`, Hindi `हिन्दी`, Tamil `தமிழ்`, Kannada `ಕನ್ನಡ`, Malayalam `മലയാളം`, etc.) as well as English Latin romanization.
- **Dynamic Timing Calibration**: Visual live sync offset adjustment (±ms) with local calibration memory per track.
- **Interactive Tap-to-Seek**: Tap any lyric line to jump the audio playback directly to that timestamp.
- **Spotify-Style Lyrics Cards**: Create and export lyric quote cards with custom colors and artwork backgrounds.

---

### 🧠 AI Intelligence & Cloud Sync

| Feature | Description |
|:---|:---|
| **AI Playlist Generator** | Curate custom themed playlists from natural language prompts using Groq, OpenRouter, or NVIDIA NIM |
| **Podcast Live Transcripts** | In-app podcast show and episode streaming with AI-powered synchronized live transcripts |
| **Cloud Library Sync** | Firebase Authentication and encrypted MongoDB cloud sync for playlists, favorites, and history |
| **Universal Importer** | 1-tap import of playlists and albums from Spotify, YouTube links, or plaintext tracklists |
| **In-App Feedback System** | Send bug reports and feature requests directly to `harmonixapp24@gmail.com` with optional screenshots and screen recordings via Brevo SMTP |
| **Universal Share Links** | Share song deep-links with open preview landing pages that resolve on any device or music platform |

---

## 🛡️ Architecture & Security

Harmonix incorporates enterprise-grade app shielding to protect user data and prevent tampering:

- **SecurityGuard Anti-Tamper Shield**:
  - **Anti-Debugging**: Probes Java debuggers (`Debug.isDebuggerConnected()`, `FLAG_DEBUGGABLE`) and inspects `/proc/self/status` for native ptrace debugger attachments (detects GDB, LLDB, and IDA Pro).
  - **Anti-Frida & Memory Hooking**: Scans `/proc/self/maps` for injected dynamic instrumentation libraries (`frida`, `gadget`, `gum-js`, `xposed`, `lsposed`, `substrate`, `pine`) and verifies Frida inspection ports (`27042`, `27043`).
  - **Root & Tamper Detection**: Probes 13 standard binary locations (`/system/bin/su`, `/data/adb/magisk`, etc.) and system `test-keys` build tags.
- **Aggressive Code Obfuscation (R8 Full Mode)**:
  - Enabled `android.enableR8.fullMode=true` with `-repackageclasses ''` flattening all class packages to root single-letter identifiers.
  - Strips logging bytecode (`Log.v`, `Log.d`, `Log.i`) and renames source file attributes.
- **Hardened Backend Sync**:
  - Express backend protected by Helmet security headers (strict frameguard, HSTS preload, MIME protection).
  - Sliding-window progressive lockout rate limiting keyed to Firebase User UID.
  - 512KB strict request body payload clamps against memory exhaustion DoS.

---

## 🛠 Tech Stack

```
Language         Kotlin 2.1
UI Engine        Jetpack Compose · Material 3 · Motion & Navigation Compose
State & DI       ViewModel + StateFlow · Hilt (Dependency Injection)
Audio Engine     Media3 (ExoPlayer + MediaSessionService)
AI Engines       Groq · OpenRouter · NVIDIA NIM · Google Input Tools
Networking       Retrofit 2 · OkHttp 4 · kotlinx.serialization
Image Loading    Coil (Software Bitmaps for RemoteViews & Hardware HW for Compose)
Palette          AndroidX Palette (Dominant artwork color extraction)
Local Storage    DataStore Preferences · Room
Backend API      Node.js 20+ · Express 4 · MongoDB Atlas · Firebase Admin SDK
Email Service    Brevo SMTP API (Feedback reports with attachments)
Build System     Gradle 8.11 · AGP 8.9 · JDK 17 · minSdk 24 / targetSdk 35
CI/CD            GitHub Actions (Automated Assemble, Lint, and Signed APK Release)
```

---

## 🏗 Project Directory Structure

```
android-native/
└── app/src/main/
    ├── java/com/nandu/harmonix/
    │   ├── data/            # Data Layer: MusicSource, JioSaavn, YouTube, Audius, Repositories
    │   │   ├── ai/          # AI Playlist Generator & LLM integrations
    │   │   ├── model/       # Data models: Track, Collection, Lyrics, LyricLine
    │   │   ├── security/    # SecurityGuard: Anti-debug, Anti-Frida, Root detection
    │   │   └── source/      # HybridTranslator, Canvas, Downloads, History, Sync
    │   ├── playback/        # Media3 session service, PlaybackManager, Equalizer, Cast
    │   ├── widget/          # Responsive Home Widget & Real-Time Live Lyrics Engine
    │   ├── di/              # Hilt dependency injection modules
    │   └── ui/              # Jetpack Compose UI Screens & Components
    │       ├── home/        # Dynamic feed: Telugu shelves, trending, daily mixes
    │       ├── search/      # Universal multi-source search
    │       ├── library/     # Playlists, liked songs, history, downloads
    │       ├── player/      # Now Playing, MiniPlayer, Ambient screen
    │       ├── lyrics/      # Synced lyrics, Multilingual Sing-Along, Lyrics Card Share
    │       ├── podcast/     # Podcasts and AI live transcripts
    │       ├── feedback/    # Feedback reporter with screenshot & video attachments
    │       └── settings/    # Audio quality, AI configuration, accounts, updater
    └── res/                 # Responsive widget layouts, vector drawables, strings
backend/
├── src/
│   ├── middleware/          # Rate limiting (progressive lockout), Firebase auth
│   ├── routes/              # /me, /library, /share, /health
│   └── app.js               # Helmet headers, body limits, route routing
```

---

## 🚀 Build from Source

Requires **JDK 17** and the Android SDK (compileSdk 35).

```bash
git clone https://github.com/NandiVardhan2007/Harmonix.git
cd Harmonix/android-native

# Debug build
./gradlew :app:assembleDebug

# Run Android Lint verification
./gradlew :app:lintDebug

# Local release build with debug keystore fallback
./gradlew :app:assembleRelease -PALLOW_DEBUG_SIGNED_RELEASE=true -x test

# Signed production release build
export KEYSTORE_PATH=/path/to/release.keystore
export KEYSTORE_PASSWORD=... KEY_ALIAS=... KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

---

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'feat: add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

---

## 📄 License

Proprietary Software — Copyright © 2026 Nandi Vardhan Reddy Kovvuri. All rights reserved. See [LICENSE](LICENSE) for details.

Third-party notice: YouTube extraction utilizes [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPLv3).

---

<div align="center">

<img src="branding/logos/symbol/harmonix-symbol-white-red.svg" width="48" alt="Harmonix" />

<br/>

Crafted with ❤️ by **[Nandi Vardhan](https://github.com/NandiVardhan2007)**

<br/>

If you enjoy Harmonix, consider supporting its development:

**UPI** &nbsp;·&nbsp; `7337419275-2@ybl`

<sub>Compatible with PhonePe · Google Pay · Paytm · BHIM · CRED · any UPI app</sub>

<br/><br/>

<sub>⭐ Star this repository if you find it useful!</sub>

</div>
