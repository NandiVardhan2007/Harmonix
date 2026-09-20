package com.nandu.harmonix.ui.collection

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.Collection
import com.nandu.harmonix.data.model.MusicCollections
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.CollectionRepository
import com.nandu.harmonix.ui.home.Async
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Collection detail state. Ports `collection_screen.dart` + `collectionTracksProvider`.
 * The collection id arrives as the `collectionId` nav argument; tracks resolve once via
 * the shared [CollectionRepository] (cached across Home/Search/detail).
 */
@HiltViewModel
class CollectionViewModel @Inject constructor(
    private val collectionRepository: CollectionRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val collectionId: String = savedStateHandle.get<String>("collectionId").orEmpty()

    /** The static metadata (title/description) — resolved synchronously, may be null if unknown. */
    val collection: Collection? = MusicCollections.byId(collectionId)

    private val _tracks = MutableStateFlow<Async<List<Track>>>(Async.Loading)
    val tracks: StateFlow<Async<List<Track>>> = _tracks.asStateFlow()

    init {
        load()
    }

    fun load() {
        _tracks.value = Async.Loading
        viewModelScope.launch {
            val r = runCatching { collectionRepository.tracksFor(collectionId) }
            _tracks.value = r.fold(
                onSuccess = { Async.Data(it) },
                onFailure = { Async.Error(it.message ?: "Could not load tracks") },
            )
        }
    }
}
