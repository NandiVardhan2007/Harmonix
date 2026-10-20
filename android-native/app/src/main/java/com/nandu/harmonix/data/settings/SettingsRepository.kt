package com.nandu.harmonix.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "harmonix_settings")

/**
 * Persists [SettingsState] via Preferences DataStore. Replaces the Flutter
 * `SettingsNotifier` (shared_preferences). Preference key names are kept identical
 * to the Flutter app for parity/readability (DataStore has its own storage file).
 */
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val NIM_KEY = stringPreferencesKey("nim_api_key")
        val NIM_MODEL = stringPreferencesKey("nim_model")
        val CANVAS = booleanPreferencesKey("canvas_on")
        val DOWNLOAD_PATH = stringPreferencesKey("custom_download_path")
        val DOWNLOAD_QUALITY = intPreferencesKey("download_quality")
        val STREAMING_QUALITY = intPreferencesKey("streaming_quality")
        val GAPLESS = booleanPreferencesKey("gapless_playback")
        val USER_NAME = stringPreferencesKey("user_display_name")
        val USER_COUNTRY = stringPreferencesKey("user_country")
        val DYNAMIC_THEME = booleanPreferencesKey("dynamic_artwork_theme")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val SHAKE_TO_SHUFFLE = booleanPreferencesKey("shake_to_shuffle")
        val PROGRESS_GLOW = booleanPreferencesKey("progress_bar_glow")
        val ACCENT_IDX = intPreferencesKey("app_accent_index")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val DARK_MODE = booleanPreferencesKey("is_dark_mode")
        val CROSSFADE = intPreferencesKey("crossfade_duration")
        val AUDIO_NORMALIZATION = booleanPreferencesKey("audio_normalization")
        val LYRICS_ALIGN = stringPreferencesKey("lyrics_alignment")
        val LYRICS_TRANSLATE_LANG = stringPreferencesKey("lyrics_translate_lang")
        val LIQUID_GLASS = booleanPreferencesKey("is_liquid_glass")
        val SKEUOMORPHIC = booleanPreferencesKey("is_skeuomorphic")
        val UI_DENSITY = intPreferencesKey("ui_density")
        val ALBUM_ART_STYLE = intPreferencesKey("album_art_style")
        val DATA_SAVER = booleanPreferencesKey("data_saver_mode")
        val PAUSE_ON_MUTE = booleanPreferencesKey("pause_on_mute")
        val RESUME_BLUETOOTH = booleanPreferencesKey("resume_on_bluetooth")
        val HIDE_VIDEO_SONGS = booleanPreferencesKey("hide_video_songs")
        val HIGH_REFRESH = booleanPreferencesKey("high_refresh_rate")
        val AUTO_DOWNLOAD_LIKED = booleanPreferencesKey("auto_download_liked_wifi")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val SPOTIFY_ID = stringPreferencesKey("spotify_client_id")
        val SPOTIFY_SECRET = stringPreferencesKey("spotify_client_secret")
        val SYNC_BASE_URL = stringPreferencesKey("sync_base_url")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val OPENROUTER_KEY = stringPreferencesKey("ai_openrouter_key")
        val OPENROUTER_MODEL = stringPreferencesKey("ai_openrouter_model")
        val GROQ_KEY = stringPreferencesKey("ai_groq_key")
        val GROQ_MODEL = stringPreferencesKey("ai_groq_model")
        val CUSTOM_AI_ENDPOINT = stringPreferencesKey("ai_custom_endpoint")
        val CUSTOM_AI_KEY = stringPreferencesKey("ai_custom_key")
        val CUSTOM_AI_MODEL = stringPreferencesKey("ai_custom_model")
        val SCROBBLING_ENABLED = booleanPreferencesKey("scrobbling_enabled")
        val LISTENBRAINZ_TOKEN = stringPreferencesKey("listenbrainz_token")
        val LASTFM_SESSION = stringPreferencesKey("lastfm_session")
        val DEVICE_SESSION_ID = stringPreferencesKey("device_session_id")
        val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
    }

    val settings: Flow<SettingsState> = context.dataStore.data.map { p ->
        val d = SettingsState()
        SettingsState(
            nimKey = p[Keys.NIM_KEY] ?: d.nimKey,
            nimModel = p[Keys.NIM_MODEL] ?: d.nimModel,
            spotifyClientId = p[Keys.SPOTIFY_ID] ?: d.spotifyClientId,
            spotifyClientSecret = p[Keys.SPOTIFY_SECRET] ?: d.spotifyClientSecret,
            canvasOn = p[Keys.CANVAS] ?: d.canvasOn,
            customDownloadPath = p[Keys.DOWNLOAD_PATH] ?: d.customDownloadPath,
            downloadQuality = p[Keys.DOWNLOAD_QUALITY] ?: d.downloadQuality,
            streamingQuality = p[Keys.STREAMING_QUALITY] ?: d.streamingQuality,
            gaplessPlayback = p[Keys.GAPLESS] ?: d.gaplessPlayback,
            userName = p[Keys.USER_NAME] ?: d.userName,
            userCountry = p[Keys.USER_COUNTRY] ?: d.userCountry,
            dynamicArtworkTheme = p[Keys.DYNAMIC_THEME] ?: d.dynamicArtworkTheme,
            hapticsEnabled = p[Keys.HAPTICS] ?: d.hapticsEnabled,
            shakeToShuffle = p[Keys.SHAKE_TO_SHUFFLE] ?: d.shakeToShuffle,
            progressBarGlow = p[Keys.PROGRESS_GLOW] ?: d.progressBarGlow,
            appAccentIndex = p[Keys.ACCENT_IDX] ?: d.appAccentIndex,
            fontStyle = p[Keys.FONT_STYLE] ?: d.fontStyle,
            isDarkMode = p[Keys.DARK_MODE] ?: d.isDarkMode,
            crossfadeDuration = p[Keys.CROSSFADE] ?: d.crossfadeDuration,
            audioNormalization = p[Keys.AUDIO_NORMALIZATION] ?: d.audioNormalization,
            lyricsAlignment = p[Keys.LYRICS_ALIGN] ?: d.lyricsAlignment,
            lyricsTranslateLang = p[Keys.LYRICS_TRANSLATE_LANG] ?: d.lyricsTranslateLang,
            isLiquidGlass = p[Keys.LIQUID_GLASS] ?: d.isLiquidGlass,
            isSkeuomorphic = p[Keys.SKEUOMORPHIC] ?: d.isSkeuomorphic,
            uiDensity = p[Keys.UI_DENSITY] ?: d.uiDensity,
            albumArtStyle = p[Keys.ALBUM_ART_STYLE] ?: d.albumArtStyle,
            dataSaverMode = p[Keys.DATA_SAVER] ?: d.dataSaverMode,
            pauseOnMute = p[Keys.PAUSE_ON_MUTE] ?: d.pauseOnMute,
            resumeOnBluetooth = p[Keys.RESUME_BLUETOOTH] ?: d.resumeOnBluetooth,
            hideVideoSongs = p[Keys.HIDE_VIDEO_SONGS] ?: d.hideVideoSongs,
            highRefreshRate = p[Keys.HIGH_REFRESH] ?: d.highRefreshRate,
            autoDownloadLikedOnWifi = p[Keys.AUTO_DOWNLOAD_LIKED] ?: d.autoDownloadLikedOnWifi,
            offlineMode = p[Keys.OFFLINE_MODE] ?: d.offlineMode,
            syncBaseUrl = p[Keys.SYNC_BASE_URL] ?: d.syncBaseUrl,
            aiProvider = p[Keys.AI_PROVIDER] ?: d.aiProvider,
            openRouterKey = p[Keys.OPENROUTER_KEY] ?: d.openRouterKey,
            openRouterModel = p[Keys.OPENROUTER_MODEL] ?: d.openRouterModel,
            groqKey = p[Keys.GROQ_KEY] ?: d.groqKey,
            groqModel = p[Keys.GROQ_MODEL] ?: d.groqModel,
            customAiEndpoint = p[Keys.CUSTOM_AI_ENDPOINT] ?: d.customAiEndpoint,
            customAiKey = p[Keys.CUSTOM_AI_KEY] ?: d.customAiKey,
            customAiModel = p[Keys.CUSTOM_AI_MODEL] ?: d.customAiModel,
            scrobblingEnabled = p[Keys.SCROBBLING_ENABLED] ?: d.scrobblingEnabled,
            listenBrainzToken = p[Keys.LISTENBRAINZ_TOKEN] ?: d.listenBrainzToken,
            lastFmSession = p[Keys.LASTFM_SESSION] ?: d.lastFmSession,
            deviceSessionId = p[Keys.DEVICE_SESSION_ID] ?: d.deviceSessionId,
        )
    }

    suspend fun getOrCreateSessionId(): String {
        val current = settings.first().deviceSessionId
        if (current.isNotBlank()) return current
        val newSid = "hx_and_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.dataStore.edit { it[Keys.DEVICE_SESSION_ID] = newSid }
        return newSid
    }

    suspend fun resetSessionId(): String {
        val newSid = "hx_and_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.dataStore.edit { it[Keys.DEVICE_SESSION_ID] = newSid }
        return newSid
    }

    // Generic setters (mirror the individual set* methods in SettingsNotifier).
    suspend fun setString(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { it[key] = value.trim() }
    }

    suspend fun setInt(key: Preferences.Key<Int>, value: Int) {
        context.dataStore.edit { it[key] = value }
    }

    suspend fun setBool(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { it[key] = value }
    }

    // Named setters used by the settings screen (added incrementally as screens land).
    suspend fun setNimKey(v: String) = setString(Keys.NIM_KEY, v)
    suspend fun setNimModel(v: String) = setString(Keys.NIM_MODEL, v)
    suspend fun setSpotifyCredentials(id: String, secret: String) {
        context.dataStore.edit {
            it[Keys.SPOTIFY_ID] = id.trim()
            it[Keys.SPOTIFY_SECRET] = secret.trim()
        }
    }
    suspend fun setCanvas(v: Boolean) = setBool(Keys.CANVAS, v)
    suspend fun setCustomDownloadPath(v: String) = setString(Keys.DOWNLOAD_PATH, v)
    suspend fun setDownloadQuality(v: Int) = setInt(Keys.DOWNLOAD_QUALITY, v)
    suspend fun setStreamingQuality(v: Int) = setInt(Keys.STREAMING_QUALITY, v)
    suspend fun setGaplessPlayback(v: Boolean) = setBool(Keys.GAPLESS, v)
    suspend fun setUserName(v: String) = setString(Keys.USER_NAME, v)
    suspend fun setUserCountry(v: String) = setString(Keys.USER_COUNTRY, v)
    suspend fun setDynamicArtworkTheme(v: Boolean) = setBool(Keys.DYNAMIC_THEME, v)
    suspend fun setHapticsEnabled(v: Boolean) = setBool(Keys.HAPTICS, v)
    suspend fun setProgressBarGlow(v: Boolean) = setBool(Keys.PROGRESS_GLOW, v)
    suspend fun setAppAccentIndex(v: Int) = setInt(Keys.ACCENT_IDX, v)
    suspend fun setFontStyle(v: String) = setString(Keys.FONT_STYLE, v)
    suspend fun setDarkMode(v: Boolean) = setBool(Keys.DARK_MODE, v)
    suspend fun setCrossfadeDuration(v: Int) = setInt(Keys.CROSSFADE, v)
    suspend fun setAudioNormalization(v: Boolean) = setBool(Keys.AUDIO_NORMALIZATION, v)
    suspend fun setLyricsAlignment(v: String) = setString(Keys.LYRICS_ALIGN, v)
    suspend fun setShakeToShuffle(v: Boolean) = setBool(Keys.SHAKE_TO_SHUFFLE, v)
    suspend fun setLyricsTranslateLang(v: String) = setString(Keys.LYRICS_TRANSLATE_LANG, v)
    suspend fun setLiquidGlass(v: Boolean) = setBool(Keys.LIQUID_GLASS, v)
    suspend fun setSkeuomorphic(v: Boolean) = setBool(Keys.SKEUOMORPHIC, v)
    suspend fun setUiDensity(v: Int) = setInt(Keys.UI_DENSITY, v)
    suspend fun setAlbumArtStyle(v: Int) = setInt(Keys.ALBUM_ART_STYLE, v)
    suspend fun setDataSaverMode(v: Boolean) = setBool(Keys.DATA_SAVER, v)
    suspend fun setPauseOnMute(v: Boolean) = setBool(Keys.PAUSE_ON_MUTE, v)
    suspend fun setResumeOnBluetooth(v: Boolean) = setBool(Keys.RESUME_BLUETOOTH, v)
    suspend fun setHideVideoSongs(v: Boolean) = setBool(Keys.HIDE_VIDEO_SONGS, v)
    suspend fun setHighRefreshRate(v: Boolean) = setBool(Keys.HIGH_REFRESH, v)
    suspend fun setAutoDownloadLikedOnWifi(v: Boolean) = setBool(Keys.AUTO_DOWNLOAD_LIKED, v)
    suspend fun setOfflineMode(v: Boolean) = setBool(Keys.OFFLINE_MODE, v)
    suspend fun setSyncBaseUrl(v: String) = setString(Keys.SYNC_BASE_URL, v)

    // AI BYOK Setters
    suspend fun setAiProvider(v: String) = setString(Keys.AI_PROVIDER, v)
    suspend fun setOpenRouterKey(v: String) = setString(Keys.OPENROUTER_KEY, v)
    suspend fun setOpenRouterModel(v: String) = setString(Keys.OPENROUTER_MODEL, v)
    suspend fun setGroqKey(v: String) = setString(Keys.GROQ_KEY, v)
    suspend fun setGroqModel(v: String) = setString(Keys.GROQ_MODEL, v)
    suspend fun setCustomAiEndpoint(v: String) = setString(Keys.CUSTOM_AI_ENDPOINT, v)
    suspend fun setCustomAiKey(v: String) = setString(Keys.CUSTOM_AI_KEY, v)
    suspend fun setCustomAiModel(v: String) = setString(Keys.CUSTOM_AI_MODEL, v)

    // Scrobbling Setters
    suspend fun setScrobblingEnabled(v: Boolean) = setBool(Keys.SCROBBLING_ENABLED, v)
    suspend fun setListenBrainzToken(v: String) = setString(Keys.LISTENBRAINZ_TOKEN, v)
    suspend fun setLastFmSession(v: String) = setString(Keys.LASTFM_SESSION, v)

    // Version Tracking for What's New post-update prompt
    val lastSeenVersionCode: Flow<Int> = context.dataStore.data.map { p ->
        p[Keys.LAST_SEEN_VERSION_CODE] ?: 0
    }
    suspend fun setLastSeenVersionCode(code: Int) = setInt(Keys.LAST_SEEN_VERSION_CODE, code)
}
