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
    val nimModel: String = "meta/llama-3.1-8b-instruct",
    val spotifyClientId: String = "",
    val spotifyClientSecret: String = "",
    val canvasOn: Boolean = true,
    val customDownloadPath: String = "",
    val downloadQuality: Int = 320,   // 320 | 160 | 96
    val streamingQuality: Int = 96,   // 320 | 160 | 96
    val gaplessPlayback: Boolean = true,
    val userName: String = "",
    val userCountry: String = "India 🇮🇳",
    val dynamicArtworkTheme: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val progressBarGlow: Boolean = true,
    val appAccentIndex: Int = 0,      // 0 YouTube red, 1 Cyan, 2 Emerald, 3 Amber, 4 Rose, 5 Pearl
    val isDarkMode: Boolean = true,
    val crossfadeDuration: Int = 3,   // seconds 0..12
    val lyricsAlignment: String = "center", // 'center' | 'left'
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
    // Cloud-sync backend origin, e.g. "https://harmonix-api.example.com". Empty =
    // sync disabled (the app works fully offline; this is opt-in config, not a secret).
    val syncBaseUrl: String = "",
)
