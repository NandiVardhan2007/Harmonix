package com.nandu.harmonix.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.ai.AiRepository
import com.nandu.harmonix.data.ai.AiSongInsight
import com.nandu.harmonix.data.ai.AiSongRecommendation
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.LibraryRepository
import com.nandu.harmonix.data.source.MusicRepository
import com.nandu.harmonix.playback.PlaybackManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AiPlaylistUiState(
    val prompt: String = "",
    val isGenerating: Boolean = false,
    val statusMessage: String = "",
    val recommendedSongs: List<AiSongRecommendation> = emptyList(),
    val matchedTracks: List<Track> = emptyList(),
    val error: String? = null,
    val activeProvider: String = "groq",
    val isConfigured: Boolean = false,
)

data class AiSongInsightUiState(
    val track: Track? = null,
    val isLoading: Boolean = false,
    val insight: AiSongInsight? = null,
    val error: String? = null,
)

@HiltViewModel
class AiViewModel @Inject constructor(
    val aiRepo: AiRepository,
    private val musicRepo: MusicRepository,
    private val libraryRepo: LibraryRepository,
    private val playbackManager: PlaybackManager,
    private val settingsRepo: com.nandu.harmonix.data.settings.SettingsRepository,
) : ViewModel() {

    private val _playlistState = MutableStateFlow(AiPlaylistUiState())
    val playlistState: StateFlow<AiPlaylistUiState> = _playlistState.asStateFlow()

    private val _insightState = MutableStateFlow(AiSongInsightUiState())
    val insightState: StateFlow<AiSongInsightUiState> = _insightState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            settingsRepo.settings.collect { s ->
                val (provider, key) = aiRepo.resolveActiveProvider(
                    providerSetting = s.aiProvider,
                    groqKey = s.groqKey,
                    openRouterKey = s.openRouterKey,
                    nimKey = s.nimKey,
                    customKey = s.customAiKey,
                    customEndpoint = s.customAiEndpoint,
                )
                val configured = key.isNotBlank() || (provider == "custom" && s.customAiEndpoint.isNotBlank())
                _playlistState.value = _playlistState.value.copy(
                    activeProvider = provider,
                    isConfigured = configured,
                )
            }
        }
    }

    fun setPrompt(prompt: String) {
        _playlistState.value = _playlistState.value.copy(prompt = prompt, error = null)
    }

    fun generatePlaylist(customPrompt: String? = null) {
        val p = (customPrompt ?: _playlistState.value.prompt).trim()
        if (p.isBlank()) {
            viewModelScope.launch { _events.emit("Please enter a playlist vibe, mood, or idea.") }
            return
        }

        _playlistState.value = _playlistState.value.copy(
            prompt = p,
            isGenerating = true,
            statusMessage = "Curating songs with AI DJ...",
            error = null,
            recommendedSongs = emptyList(),
            matchedTracks = emptyList(),
        )

        viewModelScope.launch {
            val result = aiRepo.generatePlaylist(p)
            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message ?: "Failed to generate playlist"
                _playlistState.value = _playlistState.value.copy(
                    isGenerating = false,
                    error = err,
                )
                _events.emit(err)
                return@launch
            }

            val recommendations = result.getOrNull().orEmpty()
            if (recommendations.isEmpty()) {
                _playlistState.value = _playlistState.value.copy(
                    isGenerating = false,
                    error = "No songs returned. Try a different mood or description.",
                )
                return@launch
            }

            _playlistState.value = _playlistState.value.copy(
                recommendedSongs = recommendations,
                statusMessage = "Matching high-quality audio streams...",
            )

            // Search each song across JioSaavn / YouTube
            val matched = mutableListOf<Track>()
            withContext(Dispatchers.IO) {
                recommendations.forEachIndexed { index, song ->
                    _playlistState.value = _playlistState.value.copy(
                        statusMessage = "Matching: \"${song.title}\" by ${song.artist} (${index + 1}/${recommendations.size})...",
                    )
                    val query = "${song.title} ${song.artist}".trim()
                    val searchResults = runCatching {
                        musicRepo.search(query, filter = "all", enrich = false)
                    }.getOrDefault(emptyList())

                    val match = searchResults.firstOrNull() ?: Track(
                        id = "ai_${System.currentTimeMillis()}_$index",
                        title = song.title,
                        artist = song.artist,
                        album = "AI Generated Mix",
                        source = Track.SOURCE_SAAVN,
                        durationMs = 180_000L,
                    )
                    matched.add(match)
                }
            }

            _playlistState.value = _playlistState.value.copy(
                isGenerating = false,
                statusMessage = "",
                matchedTracks = matched,
            )
            _events.emit("Curated ${matched.size} songs for \"$p\"")
        }
    }

    fun playGeneratedPlaylist() {
        val tracks = _playlistState.value.matchedTracks
        if (tracks.isNotEmpty()) {
            playbackManager.playQueue(tracks, 0)
        }
    }

    fun saveGeneratedPlaylistToLibrary(name: String? = null) {
        val tracks = _playlistState.value.matchedTracks
        if (tracks.isEmpty()) return
        val playlistTitle = name?.trim()?.ifBlank { null }
            ?: "AI: " + _playlistState.value.prompt.take(24).trim().replaceFirstChar { it.uppercase() }
        libraryRepo.createPlaylistWithTracks(playlistTitle, tracks)
        viewModelScope.launch {
            _events.emit("Saved \"$playlistTitle\" to Your Library")
        }
    }

    fun loadSongInsights(track: Track) {
        if (_insightState.value.track?.id == track.id && _insightState.value.insight != null) {
            return
        }
        _insightState.value = AiSongInsightUiState(
            track = track,
            isLoading = true,
            insight = null,
            error = null,
        )

        viewModelScope.launch {
            val res = aiRepo.getSongInsights(track)
            if (res.isSuccess) {
                _insightState.value = _insightState.value.copy(
                    isLoading = false,
                    insight = res.getOrNull(),
                )
            } else {
                _insightState.value = _insightState.value.copy(
                    isLoading = false,
                    error = res.exceptionOrNull()?.message ?: "Failed to generate song insights",
                )
            }
        }
    }
}
