package com.nandu.harmonix.ui.artist

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.source.ArtistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Nav-argument name for the artist route (`artist/{artistName}`). */
const val ARTIST_ARG = "artistName"

/** Encode an artist name for the route (path segment must be URL-encoded). */
fun encodeArtistArg(name: String): String = Uri.encode(name)

/**
 * Artist detail state. Best-effort — resolves [ArtistRepository.catalog] (popular tracks +
 * albums aggregated from search) for the artist name passed in the nav arg.
 */
@HiltViewModel
class ArtistViewModel @Inject constructor(
    private val artists: ArtistRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    // Navigation-Compose already URL-decodes path arguments when populating SavedStateHandle,
    // so read the value as-is. A second Uri.decode here double-decoded names containing
    // '%' or '+' (and broke the follow/isFollowing match on the screen).
    val artistName: String = savedStateHandle.get<String>(ARTIST_ARG).orEmpty()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _catalog = MutableStateFlow(ArtistRepository.ArtistCatalog(artistName, emptyList(), emptyList()))
    val catalog: StateFlow<ArtistRepository.ArtistCatalog> = _catalog.asStateFlow()

    init { load() }

    fun load() {
        _loading.value = true
        viewModelScope.launch {
            _catalog.value = artists.catalog(artistName)
            _loading.value = false
        }
    }
}
