package com.nandu.harmonix.ui.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.OnlinePlaylistDetails
import com.nandu.harmonix.data.source.RecommendationRepository
import com.nandu.harmonix.data.source.SaavnSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.URLDecoder
import javax.inject.Inject

import com.nandu.harmonix.data.source.LibraryRepository

sealed interface PlaylistDetailUiState {
    data object Loading : PlaylistDetailUiState
    data class Success(val details: OnlinePlaylistDetails) : PlaylistDetailUiState
    data class Error(val message: String) : PlaylistDetailUiState
}

/**
 * ViewModel for Online and Curated Playlist Detail views.
 * Scoped to the navigation destination to avoid duplicate fetching.
 */
@HiltViewModel
class OnlinePlaylistViewModel @Inject constructor(
    private val saavn: SaavnSource,
    private val recommendations: RecommendationRepository,
    private val library: LibraryRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val rawPlaylistId: String = savedStateHandle.get<String>("playlistId").orEmpty()
    val playlistId: String = runCatching { URLDecoder.decode(rawPlaylistId, "UTF-8") }.getOrDefault(rawPlaylistId)

    private val _uiState = MutableStateFlow<PlaylistDetailUiState>(PlaylistDetailUiState.Loading)
    val uiState: StateFlow<PlaylistDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        if (playlistId.isBlank()) {
            _uiState.value = PlaylistDetailUiState.Error("Playlist ID is missing")
            return
        }

        // Instant cache-hit from library if already saved
        val saved = library.playlists.value.firstOrNull { it.id == playlistId }
        if (saved != null && saved.tracks.isNotEmpty()) {
            _uiState.value = PlaylistDetailUiState.Success(
                OnlinePlaylistDetails(
                    id = saved.id,
                    title = saved.name,
                    subtitle = saved.description.ifBlank { "${saved.tracks.size} songs" },
                    description = saved.description,
                    imageUrl = saved.coverUrl ?: saved.tracks.firstOrNull()?.imageUrl,
                    tracks = saved.tracks,
                    fanCount = null,
                    source = "saved",
                )
            )
        } else {
            _uiState.value = PlaylistDetailUiState.Loading
        }

        viewModelScope.launch {
            try {
                // 1. If this is a local / personalized Daily Mix
                if (playlistId.startsWith("mix_")) {
                    val mix = recommendations.getMix(playlistId)
                    if (mix != null) {
                        _uiState.value = PlaylistDetailUiState.Success(
                            OnlinePlaylistDetails(
                                id = mix.id,
                                title = mix.title,
                                subtitle = mix.subtitle,
                                description = "Personalised mix generated on-device based on your listening history.",
                                imageUrl = mix.coverUrl,
                                tracks = mix.tracks,
                                fanCount = null,
                                source = "local",
                            )
                        )
                        return@launch
                    }
                }

                // 2. Online JioSaavn Playlist
                val details = saavn.getPlaylistDetails(playlistId)
                if (details != null && details.tracks.isNotEmpty()) {
                    _uiState.value = PlaylistDetailUiState.Success(details)
                    // If this playlist is in user's library, refresh the tracks silently
                    if (library.isPlaylistSaved(playlistId) || library.isPlaylistSaved(details.id)) {
                        library.saveOnlinePlaylist(
                            id = details.id,
                            name = details.title,
                            tracks = details.tracks,
                            coverUrl = details.imageUrl,
                            description = details.subtitle ?: "",
                        )
                    }
                } else if (_uiState.value !is PlaylistDetailUiState.Success) {
                    _uiState.value = PlaylistDetailUiState.Error("Playlist could not be loaded. Please check your network connection.")
                }
            } catch (e: Exception) {
                if (_uiState.value !is PlaylistDetailUiState.Success) {
                    _uiState.value = PlaylistDetailUiState.Error(e.message ?: "Failed to load playlist")
                }
            }
        }
    }
}
