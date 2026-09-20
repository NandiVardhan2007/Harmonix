package com.nandu.harmonix.ui.importer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.ImportRepository
import com.nandu.harmonix.data.source.LibraryRepository
import com.nandu.harmonix.data.source.PlaylistFileParser
import com.nandu.harmonix.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which platform the pasted link resolves to. Ports `DetectedPlatform`. */
enum class DetectedPlatform { NONE, SPOTIFY, YOUTUBE, UNSUPPORTED }

/** Import tab. Ports `ImportMode`. */
enum class ImportMode { LINK, TEXT_FILE }

/** Immutable UI state for the [com.nandu.harmonix.ui.importer.UnifiedImportSheet]. */
data class ImportUiState(
    val mode: ImportMode = ImportMode.LINK,
    val platform: DetectedPlatform = DetectedPlatform.NONE,
    val detectedFileTrackCount: Int = 0,
    val isImporting: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val hasSpotifyKeys: Boolean = false,
    /** Set when an import completes successfully; the sheet observes it to close + toast. */
    val doneMessage: String? = null,
)

/**
 * Backs the universal playlist importer. Ports the orchestration in `unified_import_sheet.dart`
 * (link detection, batched 6-at-a-time track matching with progress, CSV/text bulk import) but
 * keeps the work in [viewModelScope] so it survives sheet re-composition. UI holds text field
 * state locally and drives detection through [onUrlChanged]/[onTextChanged].
 */
@HiltViewModel
class ImportViewModel @Inject constructor(
    private val importer: ImportRepository,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state

    init {
        viewModelScope.launch {
            val s = settings.settings.first()
            _state.value = _state.value.copy(
                hasSpotifyKeys = s.spotifyClientId.isNotBlank() && s.spotifyClientSecret.isNotBlank(),
            )
        }
    }

    fun setMode(mode: ImportMode) {
        if (_state.value.isImporting) return
        _state.value = _state.value.copy(mode = mode)
    }

    fun onUrlChanged(raw: String) {
        val text = raw.trim()
        val platform = when {
            text.isEmpty() -> DetectedPlatform.NONE
            importer.isSpotifyUrl(text) -> DetectedPlatform.SPOTIFY
            importer.isYouTubeUrl(text) -> DetectedPlatform.YOUTUBE
            else -> DetectedPlatform.UNSUPPORTED
        }
        if (platform != _state.value.platform) _state.value = _state.value.copy(platform = platform)
    }

    fun onTextChanged(raw: String) {
        val text = raw.trim()
        val count = if (text.isEmpty()) 0 else PlaylistFileParser.parse(text).size
        if (count != _state.value.detectedFileTrackCount) {
            _state.value = _state.value.copy(detectedFileTrackCount = count)
        }
    }

    fun saveSpotifyCredentials(id: String, secret: String) {
        viewModelScope.launch {
            settings.setSpotifyCredentials(id.trim(), secret.trim())
            val has = id.isNotBlank() && secret.isNotBlank()
            _state.value = _state.value.copy(hasSpotifyKeys = has)
        }
    }

    fun consumeDone() {
        _state.value = _state.value.copy(doneMessage = null)
    }

    /** Import from a Spotify/YouTube link. Mirrors `_handleLinkImport`. */
    fun importLink(url: String) {
        val u = url.trim()
        if (u.isEmpty() || _state.value.isImporting) return
        if (_state.value.platform == DetectedPlatform.UNSUPPORTED) {
            _state.value = _state.value.copy(statusMessage = "Please enter a valid Spotify or YouTube Music link.")
            return
        }
        val isSpotify = _state.value.platform == DetectedPlatform.SPOTIFY
        _state.value = _state.value.copy(
            isImporting = true,
            progress = 0.05f,
            statusMessage = if (isSpotify) "Fetching Spotify playlist metadata..." else "Fetching YouTube Music playlist...",
        )
        viewModelScope.launch {
            try {
                val result = if (isSpotify) importer.parseSpotifyUrl(u) else importer.parseYouTubeUrl(u)
                if (result.items.isEmpty()) {
                    _state.value = _state.value.copy(isImporting = false, statusMessage = "No tracks found in playlist or link is private.")
                    return@launch
                }
                val matched = matchAll(result.items.take(500), progressBase = 0.1f, progressSpan = 0.85f)
                finish(result.playlistName, matched)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isImporting = false, statusMessage = "Import failed: ${e.message ?: e}")
            }
        }
    }

    /** Import from a pasted/loaded tracklist. Mirrors `_handleTextFileImport`. */
    fun importText(rawText: String, playlistNameInput: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _state.value.isImporting) return
        val playlistName = playlistNameInput.trim().ifEmpty { "Imported Playlist" }
        val items = PlaylistFileParser.parse(text, defaultAlbum = playlistName)
        if (items.isEmpty()) {
            _state.value = _state.value.copy(statusMessage = "Could not detect songs in text or file. Check format.")
            return
        }
        _state.value = _state.value.copy(
            isImporting = true,
            progress = 0.05f,
            statusMessage = "Starting import of ${items.size} songs...",
        )
        viewModelScope.launch {
            try {
                val matched = matchAll(items.take(1000), progressBase = 0.05f, progressSpan = 0.90f)
                finish(playlistName, matched)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isImporting = false, statusMessage = "Bulk import failed: ${e.message ?: e}")
            }
        }
    }

    /** Match items in batches of 6 with live progress. Ports the batched `Future.wait` loop. */
    private suspend fun matchAll(
        items: List<com.nandu.harmonix.data.model.ImportItem>,
        progressBase: Float,
        progressSpan: Float,
    ): List<Track> {
        val matched = ArrayList<Track>()
        var i = 0
        while (i < items.size) {
            val batch = items.subList(i, (i + 6).coerceAtMost(items.size))
            _state.value = _state.value.copy(
                progress = progressBase + progressSpan * (i.toFloat() / items.size),
                statusMessage = "Matching track ${i + 1} of ${items.size} (${matched.size} ready)...",
            )
            val results = kotlinx.coroutines.coroutineScope {
                batch.map { item -> async { runCatching { importer.matchTrack(item) }.getOrNull() } }.awaitAll()
            }
            results.forEach { if (it != null) matched.add(it) }
            i += 6
        }
        return matched
    }

    private fun finish(playlistName: String, matched: List<Track>) {
        if (matched.isNotEmpty()) {
            library.createPlaylistWithTracks(playlistName, matched)
            _state.value = _state.value.copy(
                isImporting = false,
                progress = 1f,
                doneMessage = "Successfully imported \"$playlistName\" with ${matched.size} tracks!",
            )
        } else {
            _state.value = _state.value.copy(isImporting = false, statusMessage = "Could not resolve tracks in this playlist.")
        }
    }
}
