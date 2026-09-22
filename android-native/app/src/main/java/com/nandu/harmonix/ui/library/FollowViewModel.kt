package com.nandu.harmonix.ui.library

import androidx.lifecycle.ViewModel
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.source.FollowRepository
import com.nandu.harmonix.data.source.FollowedArtist
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Compose-facing wrapper over [FollowRepository] — followed artists + saved albums. */
@HiltViewModel
class FollowViewModel @Inject constructor(
    private val follow: FollowRepository,
) : ViewModel() {
    val artists: StateFlow<List<FollowedArtist>> = follow.artists
    val albums: StateFlow<List<MovieAlbum>> = follow.albums

    fun isFollowing(name: String) = follow.isFollowing(name)
    fun toggleFollow(name: String, imageUrl: String?) = follow.toggleFollow(name, imageUrl)
    fun isSaved(albumId: String) = follow.isSaved(albumId)
    fun toggleSaveAlbum(album: MovieAlbum) = follow.toggleSaveAlbum(album)
}
