<div align="center">

<img src="branding/logos/app-icon/harmonix-app-icon-red.svg" width="140" alt="Harmonix Logo" />

# Harmonix

**Multi-Source Music Streaming · Synced Lyrics · AI Translation · Offline Downloads**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Platform](https://img.shields.io/badge/Android_7.0+-3DDC84?style=flat-square&logo=android&logoColor=white)]()
[![CI](https://img.shields.io/github/actions/workflow/status/NandiVardhan2007/Harmonix/ci.yml?style=flat-square&label=CI&logo=github)](https://github.com/NandiVardhan2007/Harmonix/actions)
[![Release](https://img.shields.io/github/v/release/NandiVardhan2007/Harmonix?style=flat-square&color=FF0033)](https://github.com/NandiVardhan2007/Harmonix/releases/latest)
[![License](https://img.shields.io/badge/License-Proprietary-red?style=flat-square)](LICENSE)

<br/>

[**Download**](#-download) · [**Features**](#-features) · [**Tech Stack**](#-tech-stack) · [**Build**](#-build-from-source) · [**License**](#-license)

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

Native Android app — requires **Android 7.0 (API 24)** or newer. Sideload the APK: open it on your device and allow install from unknown sources when prompted. The in-app auto-updater keeps you current after that.

---

## ✨ Features

### 🎵 Core Music Experience

| Feature | Description |
|---------|-------------|
| **Multi-Source Streaming** | Aggregates JioSaavn, Audius, and YouTube Music with intelligent source fallback |
| **Dynamic Album Art Theming** | Player background adapts in real time to the dominant colors of the current artwork |
| **Offline Downloads** | Download tracks to device storage with clean `Title - Artist` naming and quality selection |
| **Smart Queue** | Infinite autoplay with taste-aware recommendations |
| **Crossfade** | Configurable track-to-track audio crossfade |
| **Gapless Playback** | Seamless transitions between consecutive tracks |
| **Equalizer** | Multi-band EQ with presets |

---

### 🎤 Synced Lyrics & AI Translation

- **Multi-Source Fallback** — racing lyric providers for instant, time-synced LRC lyrics
- **AI Transliteration** — phonetic Romanization for Telugu, Tamil, Hindi, Malayalam, Kannada, Punjabi
- **AI Translation** — dual-line display translating lyrics into English or a selected language
- **Live Calibration** — fine-tune sync offset on the fly
- **Tap-to-Seek** — tap any lyric line to jump audio to that exact moment

---

### 📡 More Features

| Feature | Description |
|---------|-------------|
| **Universal Importer** | Import playlists, albums, and tracks from Spotify / YouTube links or a CSV/text list |
| **Local Music Scanner** | Index and play on-device audio files alongside streamed tracks |
| **Cast & Audio Output** | Route playback to available cast/output devices |
| **Sleep Timer** | Auto-stop playback after a set duration or at end of track |
| **Auto-Update** | Detects new GitHub releases on startup with 1-tap self-update |
| **Backup & Restore** | Export/import liked songs, playlists, and settings as JSON; export liked as M3U8 |
| **Universal Share Links** | Share tracks as `song.link` URLs that open in any music app |

---

## 🛠 Tech Stack

```
Language         Kotlin 2.1
UI               Jetpack Compose · Material 3 · Navigation-Compose
State / DI       ViewModel + StateFlow · Hilt
Audio Engine     Media3 (ExoPlayer + MediaSessionService)
YouTube          NewPipeExtractor
Networking       Retrofit · OkHttp · kotlinx.serialization
Images           Coil
Color Extraction AndroidX Palette (dominant artwork colors)
Storage          DataStore (Preferences)
Build            Gradle 8.11 · AGP 8.9 · JDK 17 · minSdk 24 / targetSdk 35
CI/CD            GitHub Actions — Assemble, Lint, Signed Release APK
```

---

## 🏗 Project Structure

```
android-native/
└── app/src/main/java/com/nandu/harmonix/
    ├── data/            # MusicSource interface + JioSaavn / Audius / YouTube sources, repositories
    ├── playback/        # Media3 session service, PlaybackManager, queue/shuffle/repeat
    ├── di/              # Hilt modules
    └── ui/
        ├── home/        # Feed: trending, Telugu shelves, daily mixes
        ├── search/      # Search across sources, albums
        ├── library/     # Liked, playlists, downloads, history
        ├── player/      # Now Playing, mini-player, device picker
        ├── lyrics/      # Synced lyrics + translation
        ├── equalizer/   # Multi-band EQ
        ├── settings/    # Settings, importer, backup, update
        └── theme/       # Design tokens (YouTube-Music palette), motion
```

---

## 🚀 Build from Source

Requires **JDK 17** and the Android SDK (compileSdk 35).

```bash
git clone https://github.com/NandiVardhan2007/Harmonix.git
cd Harmonix/android-native

# Debug build
./gradlew :app:assembleDebug

# Install on a connected device
./gradlew :app:installDebug

# Signed release build (reads keystore from environment)
export KEYSTORE_PATH=/path/to/release.keystore
export KEYSTORE_PASSWORD=... KEY_ALIAS=... KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

Without the keystore environment variables, `assembleRelease` falls back to debug signing so the build still runs.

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

Third-party notice: YouTube extraction uses [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPLv3).

---

<div align="center">

<img src="branding/logos/symbol/harmonix-symbol-white-red.svg" width="48" alt="Harmonix" />

<br/>

Made by **[Nandi Vardhan](https://github.com/NandiVardhan2007)**

<br/>

If you enjoy Harmonix, consider supporting its development:

**UPI** &nbsp;·&nbsp; `7337419275-2@ybl`

<sub>Works with PhonePe · Google Pay · Paytm · BHIM · CRED · any UPI app</sub>

<br/><br/>

<sub>⭐ Star this repo if you find it useful!</sub>

</div>
