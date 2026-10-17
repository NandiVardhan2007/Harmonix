package com.nandu.harmonix.ui.library

import androidx.lifecycle.ViewModel
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.source.FollowRepository
import com.nandu.harmonix.data.source.FollowedArtist
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

import com.nandu.harmonix.data.source.FollowedPodcastShow

/** Compose-facing wrapper over [FollowRepository] — followed artists + saved albums + followed podcasts. */
@HiltViewModel
class FollowViewModel @Inject constructor(
    private val follow: FollowRepository,
) : ViewModel() {
    val artists: StateFlow<List<FollowedArtist>> = follow.artists
    val albums: StateFlow<List<MovieAlbum>> = follow.albums
    val podcasts: StateFlow<List<FollowedPodcastShow>> = follow.podcasts

    fun isFollowing(name: String) = follow.isFollowing(name)
    fun toggleFollow(name: String, imageUrl: String?) = follow.toggleFollow(name, imageUrl)
    fun isSaved(albumId: String) = follow.isSaved(albumId)
    fun toggleSaveAlbum(album: MovieAlbum) = follow.toggleSaveAlbum(album)
    fun isFollowingPodcast(showId: String) = follow.isFollowingPodcast(showId)
    fun toggleFollowPodcast(show: FollowedPodcastShow): Boolean = follow.toggleFollowPodcast(show)
}
