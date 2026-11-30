package com.nandu.harmonix.data.settings

/**
 * App settings persisted locally. Ported from `lib/providers/settings_provider.dart`
 * (`SettingsState`). Defaults match the Flutter app's *effective* post-load values.
 *
 * Note: the Flutter build shipped hardcoded Spotify credentials in the constructor,
 * but `_load()` immediately overwrote them with `prefs.getString(...) ?? ''`, so the
 * real default is empty (Spotify Web API tier off; import falls back to embed scrape).
 * We default to empty here and keep no secrets in source.
 */
data class SettingsState(
    val nimKey: String = "",
    val nimModel: String = "meta/llama-3.2-11b-vision-instruct",
    val spotifyClientId: String = "",
    val spotifyClientSecret: String = "",
    val canvasOn: Boolean = true,
    val customDownloadPath: String = "",
    val downloadQuality: Int = 320,   // 320 | 160 | 96
    val streamingQuality: Int = 96,   // 320 | 160 | 96
    val gaplessPlayback: Boolean = true,
    val userName: String = "",
    val userCountry: String = "India",
    val dynamicArtworkTheme: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val shakeToShuffle: Boolean = false,
    val progressBarGlow: Boolean = true,
    val appAccentIndex: Int = 0,      // 0 Harmonix coral; additional curated accents are in Settings
    val fontStyle: String = "default", // default, ubuntu, dynapuff, black_ops_one, creepster, henny_penny
    val isDarkMode: Boolean = true,
    val crossfadeDuration: Int = 3,   // seconds 0..12
    val audioNormalization: Boolean = true, // ReplayGain / Loudness Normalization
    val lyricsAlignment: String = "center", // 'center' | 'left'
    val lyricsTranslateLang: String = "en", // target language for live lyric translation
    val isLiquidGlass: Boolean = false,
    val isSkeuomorphic: Boolean = false,
    val uiDensity: Int = 1,           // 0 Compact, 1 Standard, 2 Cozy
    val albumArtStyle: Int = 0,       // 0 Standard, 1 CurvedGlass, 2 FullCanvas, 3 MinimalistHidden
    val dataSaverMode: Boolean = false,
    val pauseOnMute: Boolean = false,
    val resumeOnBluetooth: Boolean = true,
    val hideVideoSongs: Boolean = false,
    val highRefreshRate: Boolean = true,
    val autoDownloadLikedOnWifi: Boolean = false,
    // User-forced offline mode: skip all network content, play only downloads. Distinct
    // from the auto-detected connectivity state (ConnectivityObserver) — this is a manual
    // switch a user flips to save data or when they know they'll be offline.
    val offlineMode: Boolean = false,
    // Cloud-sync backend origin. Defaults to the deployed Harmonix sync API on Render
    // (a public endpoint, not a secret — the app only reaches it with a Firebase token).
    // Empty would disable sync (app still works fully offline).
    val syncBaseUrl: String = com.nandu.harmonix.data.security.StringShield.BACKEND_URL,
    // AI BYOK Configuration (Groq, OpenRouter, NVIDIA NIM, Custom OpenAI-compatible)
    val aiProvider: String = "groq", // "groq" | "openrouter" | "nvidia" | "custom"
    val openRouterKey: String = "",
    val openRouterModel: String = "nvidia/nemotron-3.5-lightning:free",
    val groqKey: String = "",
    val groqModel: String = "openai/gpt-oss-20b",
    val customAiEndpoint: String = "",
    val customAiKey: String = "",
    val customAiModel: String = "",
    // Scrobbling
    val scrobblingEnabled: Boolean = false,
    val listenBrainzToken: String = "",
    val lastFmSession: String = "",
    val deviceSessionId: String = "",
)
