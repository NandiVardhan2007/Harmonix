package com.nandu.harmonix.ui.album

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.source.SaavnSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import android.util.Base64
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Nav-argument name for the album route (`album/{albumJson}`). */
const val ALBUM_ARG = "albumJson"

private val albumJson = Json { ignoreUnknownKeys = true }

/**
 * Serialize a [MovieAlbum] stub into a route-safe token. JSON contains `/`, `&`, spaces
 * etc. that would break Navigation-Compose route matching, so it is URL-safe Base64
 * encoded (no wrap/padding). `android.util.Base64` is used rather than `java.util.Base64`
 * because the latter needs API 26 and our minSdk is 24.
 */
fun encodeAlbumArg(album: MovieAlbum): String {
    val bytes = albumJson.encodeToString(MovieAlbum.serializer(), album).toByteArray(Charsets.UTF_8)
    return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}

/**
 * Album detail state. Ports `album_screen.dart` + `albumDetailsProvider`.
 *
 * The list passes the lightweight [MovieAlbum] search stub (title/art/director) as a
 * Base64 nav argument so the header paints immediately — exactly like Flutter, which
 * received the `MovieAlbum` object directly and showed it while `albumDetailsProvider(id)`
 * resolved the full tracklist in the background.
 */
@HiltViewModel
class AlbumViewModel @Inject constructor(
    private val saavn: SaavnSource,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    /** The stub album from the nav arg (header source). Falls back to an empty album. */
    val stub: MovieAlbum = run {
        val raw = savedStateHandle.get<String>(ALBUM_ARG).orEmpty()
        runCatching {
            val bytes = Base64.decode(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            albumJson.decodeFromString(MovieAlbum.serializer(), String(bytes, Charsets.UTF_8))
        }.getOrElse { MovieAlbum(id = "", title = "Album") }
    }

    /** True while the full tracklist is still resolving. */
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Resolved album — starts as [stub], replaced by full details when they arrive. */
    private val _album = MutableStateFlow(stub)
    val album: StateFlow<MovieAlbum> = _album.asStateFlow()

    init {
        load()
    }

    fun load() {
        _loading.value = true
        viewModelScope.launch {
            val details = runCatching { saavn.getAlbumDetails(stub.id) }.getOrNull()
            if (details != null && details.tracks.isNotEmpty()) {
                _album.value = details
            }
            _loading.value = false
        }
    }
}
