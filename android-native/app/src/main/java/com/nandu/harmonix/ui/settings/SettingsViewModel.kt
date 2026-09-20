package com.nandu.harmonix.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.settings.SettingsState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Exposes [SettingsState] as a StateFlow and forwards mutations to the repository.
 * Replaces the Flutter `settingsProvider` (StateNotifier). Screens collect
 * [state]; the mutators are added as the settings screen is built out.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
) : ViewModel() {

    val state: StateFlow<SettingsState> = repo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsState(),
    )

    fun setDarkMode(v: Boolean) = viewModelScope.launch { repo.setDarkMode(v) }
    fun setAppAccentIndex(v: Int) = viewModelScope.launch { repo.setAppAccentIndex(v) }
    fun setStreamingQuality(v: Int) = viewModelScope.launch { repo.setStreamingQuality(v) }
    fun setDownloadQuality(v: Int) = viewModelScope.launch { repo.setDownloadQuality(v) }
    fun setDataSaverMode(v: Boolean) = viewModelScope.launch { repo.setDataSaverMode(v) }
    fun setHapticsEnabled(v: Boolean) = viewModelScope.launch { repo.setHapticsEnabled(v) }
    fun setUserName(v: String) = viewModelScope.launch { repo.setUserName(v) }
    fun setNimKey(v: String) = viewModelScope.launch { repo.setNimKey(v) }
    fun setSpotifyCredentials(id: String, secret: String) =
        viewModelScope.launch { repo.setSpotifyCredentials(id, secret) }
    fun setUserCountry(v: String) = viewModelScope.launch { repo.setUserCountry(v) }
    fun setGaplessPlayback(v: Boolean) = viewModelScope.launch { repo.setGaplessPlayback(v) }
    fun setCustomDownloadPath(v: String) = viewModelScope.launch { repo.setCustomDownloadPath(v) }
    fun setAutoDownloadLikedOnWifi(v: Boolean) = viewModelScope.launch { repo.setAutoDownloadLikedOnWifi(v) }
    fun setCanvas(v: Boolean) = viewModelScope.launch { repo.setCanvas(v) }
}
