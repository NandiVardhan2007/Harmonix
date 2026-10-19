package com.nandu.harmonix.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.nandu.harmonix.data.auth.AuthRepository
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.settings.SettingsState
import com.nandu.harmonix.data.source.MusicCache
import com.nandu.harmonix.data.sync.SyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Exposes [SettingsState] as a StateFlow and forwards mutations to the repository.
 * Replaces the Flutter `settingsProvider` (StateNotifier). Screens collect
 * [state]; the mutators are added as the settings screen is built out.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val auth: AuthRepository,
    private val musicCache: MusicCache,
    private val sync: SyncRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val state: StateFlow<SettingsState> = repo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsState(),
    )

    fun setDarkMode(v: Boolean) = viewModelScope.launch { repo.setDarkMode(v) }
    fun setAppAccentIndex(v: Int) = viewModelScope.launch { repo.setAppAccentIndex(v) }
    fun setFontStyle(v: String) = viewModelScope.launch { repo.setFontStyle(v) }
    fun setStreamingQuality(v: Int) = viewModelScope.launch { repo.setStreamingQuality(v) }
    fun setDownloadQuality(v: Int) = viewModelScope.launch { repo.setDownloadQuality(v) }
    fun setDataSaverMode(v: Boolean) = viewModelScope.launch { repo.setDataSaverMode(v) }
    fun setHapticsEnabled(v: Boolean) = viewModelScope.launch { repo.setHapticsEnabled(v) }
    fun setShakeToShuffle(v: Boolean) = viewModelScope.launch { repo.setShakeToShuffle(v) }
    fun setUserName(v: String) = viewModelScope.launch {
        val trimmed = v.trim()
        repo.setUserName(trimmed)
        runCatching { auth.updateDisplayName(trimmed) }
        runCatching { sync.pushProfile(trimmed) }
    }

    /** Also push the profile when other synced prefs change (theme, accent, quality). */
    fun pushProfile() = viewModelScope.launch { runCatching { sync.pushProfile() } }
    fun setNimKey(v: String) = viewModelScope.launch { repo.setNimKey(v) }
    fun setSpotifyCredentials(id: String, secret: String) =
        viewModelScope.launch { repo.setSpotifyCredentials(id, secret) }
    fun setUserCountry(v: String) = viewModelScope.launch { repo.setUserCountry(v) }
    fun setGaplessPlayback(v: Boolean) = viewModelScope.launch { repo.setGaplessPlayback(v) }
    fun setCustomDownloadPath(v: String) = viewModelScope.launch { repo.setCustomDownloadPath(v) }
    fun setAutoDownloadLikedOnWifi(v: Boolean) = viewModelScope.launch { repo.setAutoDownloadLikedOnWifi(v) }
    fun setOfflineMode(v: Boolean) = viewModelScope.launch { repo.setOfflineMode(v) }
    fun setCanvas(v: Boolean) = viewModelScope.launch { repo.setCanvas(v) }
    fun setNimModel(v: String) = viewModelScope.launch { repo.setNimModel(v) }
    fun setDynamicArtworkTheme(v: Boolean) = viewModelScope.launch { repo.setDynamicArtworkTheme(v) }
    fun setProgressBarGlow(v: Boolean) = viewModelScope.launch { repo.setProgressBarGlow(v) }
    fun setCrossfadeDuration(v: Int) = viewModelScope.launch { repo.setCrossfadeDuration(v) }
    fun setAudioNormalization(v: Boolean) = viewModelScope.launch { repo.setAudioNormalization(v) }
    fun setLyricsAlignment(v: String) = viewModelScope.launch { repo.setLyricsAlignment(v) }
    fun setLiquidGlass(v: Boolean) = viewModelScope.launch { repo.setLiquidGlass(v) }
    fun setSkeuomorphic(v: Boolean) = viewModelScope.launch { repo.setSkeuomorphic(v) }
    fun setUiDensity(v: Int) = viewModelScope.launch { repo.setUiDensity(v) }
    fun setAlbumArtStyle(v: Int) = viewModelScope.launch { repo.setAlbumArtStyle(v) }
    fun setPauseOnMute(v: Boolean) = viewModelScope.launch { repo.setPauseOnMute(v) }
    fun setResumeOnBluetooth(v: Boolean) = viewModelScope.launch { repo.setResumeOnBluetooth(v) }
    fun setHideVideoSongs(v: Boolean) = viewModelScope.launch { repo.setHideVideoSongs(v) }
    fun setHighRefreshRate(v: Boolean) = viewModelScope.launch { repo.setHighRefreshRate(v) }
    fun setSyncBaseUrl(v: String) = viewModelScope.launch { repo.setSyncBaseUrl(v) }
    fun setAiProvider(v: String) = viewModelScope.launch { repo.setAiProvider(v) }
    fun setOpenRouterKey(v: String) = viewModelScope.launch { repo.setOpenRouterKey(v) }
    fun setOpenRouterModel(v: String) = viewModelScope.launch { repo.setOpenRouterModel(v) }
    fun setGroqKey(v: String) = viewModelScope.launch { repo.setGroqKey(v) }
    fun setGroqModel(v: String) = viewModelScope.launch { repo.setGroqModel(v) }
    fun setCustomAiEndpoint(v: String) = viewModelScope.launch { repo.setCustomAiEndpoint(v) }
    fun setCustomAiKey(v: String) = viewModelScope.launch { repo.setCustomAiKey(v) }
    fun setCustomAiModel(v: String) = viewModelScope.launch { repo.setCustomAiModel(v) }
    fun setScrobblingEnabled(v: Boolean) = viewModelScope.launch { repo.setScrobblingEnabled(v) }
    fun setListenBrainzToken(v: String) = viewModelScope.launch { repo.setListenBrainzToken(v) }
    fun setLastFmSession(v: String) = viewModelScope.launch { repo.setLastFmSession(v) }

    val lastSeenVersionCode: StateFlow<Int> = repo.lastSeenVersionCode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = -1,
    )
    fun setLastSeenVersionCode(code: Int) = viewModelScope.launch { repo.setLastSeenVersionCode(code) }

    /**
     * Clear the app's transient caches: the track-list cache ([MusicCache]) and Coil's
     * image memory + disk cache. Downloaded songs and the user's library are NOT touched —
     * this only frees space used by streamed artwork and cached search/browse results.
     * [onDone] fires on the main thread once cleared.
     */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearCache(onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { musicCache.clearAll() }
                val loader = context.imageLoader
                runCatching { loader.memoryCache?.clear() }
                runCatching { loader.diskCache?.clear() }
            }
            onDone()
        }
    }
}
