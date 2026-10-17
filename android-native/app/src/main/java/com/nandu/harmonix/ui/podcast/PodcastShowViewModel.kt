package com.nandu.harmonix.ui.podcast

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.SaavnSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.URLDecoder
import javax.inject.Inject

sealed interface PodcastShowUiState {
    data object Loading : PodcastShowUiState
    data class Success(val episodes: List<Track>, val showTitle: String, val showArt: String?) : PodcastShowUiState
    data class Error(val message: String) : PodcastShowUiState
}

/**
 * ViewModel for Podcast Show Detail views.
 * Fetches real podcast episodes from JioSaavn's official podcast catalog with DES stream decryption.
 */
@HiltViewModel
class PodcastShowViewModel @Inject constructor(
    private val saavn: SaavnSource,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val rawShowId = savedStateHandle.get<String>("showId").orEmpty()
    val showId: String = runCatching { URLDecoder.decode(rawShowId, "UTF-8") }.getOrDefault(rawShowId)

    private val rawShowTitle = savedStateHandle.get<String>("showTitle").orEmpty()
    val showTitle: String = runCatching { URLDecoder.decode(rawShowTitle, "UTF-8") }.getOrDefault(rawShowTitle)

    private val _uiState = MutableStateFlow<PodcastShowUiState>(PodcastShowUiState.Loading)
    val uiState: StateFlow<PodcastShowUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.value = PodcastShowUiState.Loading
        viewModelScope.launch {
            try {
                val epList = saavn.getPodcastEpisodes(showId, showTitle)
                if (epList.isNotEmpty()) {
                    val topArt = epList.firstOrNull()?.imageUrl
                    _uiState.value = PodcastShowUiState.Success(epList, showTitle.ifBlank { "Podcast" }, topArt)
                } else {
                    _uiState.value = PodcastShowUiState.Error("No episodes could be loaded for this show.")
                }
            } catch (e: Exception) {
                _uiState.value = PodcastShowUiState.Error(e.message ?: "Failed to load episodes")
            }
        }
    }
}
