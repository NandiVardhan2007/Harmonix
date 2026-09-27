package com.nandu.harmonix.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.source.ConnectivityObserver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Online/offline state for Compose, folding in the user's forced offline-mode switch. */
@HiltViewModel
class ConnectivityViewModel @Inject constructor(
    connectivity: ConnectivityObserver,
    settings: SettingsRepository,
) : ViewModel() {
    /** True only when there's validated internet AND the user hasn't forced offline mode. */
    val isOnline: StateFlow<Boolean> =
        combine(connectivity.isOnline, settings.settings.map { it.offlineMode }) { online, forced ->
            online && !forced
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), connectivity.online)

    /** True when offline is a deliberate user choice (changes the banner wording). */
    val forcedOffline: StateFlow<Boolean> =
        settings.settings.map { it.offlineMode }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
}
