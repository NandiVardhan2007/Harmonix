package com.nandu.harmonix.data.source

import android.content.Context
import com.nandu.harmonix.data.model.MovieAlbum
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** A followed artist. Artist pages are name-keyed, so the name is the identity. */
@Serializable
data class FollowedArtist(val name: String, val imageUrl: String? = null)

/** A followed podcast show. Identified by its show ID. */
@Serializable
data class FollowedPodcastShow(
    val id: String,
    val title: String,
    val publisher: String,
    val imageUrl: String? = null,
    val episodeCount: Int = 0,
)

/**
 * Followed artists + saved albums + followed podcasts — the library collections premium
 * apps have that Harmonix was missing. Persisted locally as JSON arrays (same pattern as
 * [LibraryRepository]); most-recent-first. Deliberately independent of the sync document
 * for now (local-only), matching the conservative sync stance.
 */
@Singleton
class FollowRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("harmonix_library", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val json = Json { ignoreUnknownKeys = true }

    private val _artists = MutableStateFlow<List<FollowedArtist>>(emptyList())
    val artists: StateFlow<List<FollowedArtist>> = _artists.asStateFlow()

    private val _albums = MutableStateFlow<List<MovieAlbum>>(emptyList())
    val albums: StateFlow<List<MovieAlbum>> = _albums.asStateFlow()

    private val _podcasts = MutableStateFlow<List<FollowedPodcastShow>>(emptyList())
    val podcasts: StateFlow<List<FollowedPodcastShow>> = _podcasts.asStateFlow()

    init {
        runCatching {
            prefs.getString(KEY_ARTISTS, null)?.let {
                _artists.value = json.decodeFromString(ListSerializer(FollowedArtist.serializer()), it)
            }
        }
        runCatching {
            prefs.getString(KEY_ALBUMS, null)?.let {
                _albums.value = json.decodeFromString(ListSerializer(MovieAlbum.serializer()), it)
            }
        }
        runCatching {
            prefs.getString(KEY_PODCASTS, null)?.let {
                _podcasts.value = json.decodeFromString(ListSerializer(FollowedPodcastShow.serializer()), it)
            }
        }
    }

    // ---- Artists -------------------------------------------------------------------

    fun isFollowing(name: String): Boolean =
        _artists.value.any { it.name.equals(name.trim(), ignoreCase = true) }

    /** Follow (prepend) or unfollow an artist by name. */
    fun toggleFollow(name: String, imageUrl: String?) {
        val n = name.trim()
        if (n.isEmpty()) return
        _artists.value = if (isFollowing(n)) {
            _artists.value.filterNot { it.name.equals(n, ignoreCase = true) }
        } else {
            listOf(FollowedArtist(n, imageUrl)) + _artists.value
        }
        save(KEY_ARTISTS, ListSerializer(FollowedArtist.serializer()), _artists.value)
    }

    // ---- Albums --------------------------------------------------------------------

    fun isSaved(albumId: String): Boolean = _albums.value.any { it.id == albumId }

    /** Save (prepend) or unsave an album by id. */
    fun toggleSaveAlbum(album: MovieAlbum) {
        _albums.value = if (isSaved(album.id)) {
            _albums.value.filterNot { it.id == album.id }
        } else {
            listOf(album) + _albums.value
        }
        save(KEY_ALBUMS, ListSerializer(MovieAlbum.serializer()), _albums.value)
    }

    // ---- Podcasts ------------------------------------------------------------------

    fun isFollowingPodcast(showId: String): Boolean =
        _podcasts.value.any { it.id == showId }

    /** Follow (prepend) or unfollow a podcast show by id. Returns true if newly followed. */
    fun toggleFollowPodcast(show: FollowedPodcastShow): Boolean {
        val exists = isFollowingPodcast(show.id)
        _podcasts.value = if (exists) {
            _podcasts.value.filterNot { it.id == show.id }
        } else {
            listOf(show) + _podcasts.value
        }
        save(KEY_PODCASTS, ListSerializer(FollowedPodcastShow.serializer()), _podcasts.value)
        return !exists
    }

    private fun <T> save(key: String, serializer: kotlinx.serialization.KSerializer<List<T>>, value: List<T>) {
        scope.launch {
            runCatching { prefs.edit().putString(key, json.encodeToString(serializer, value)).apply() }
        }
    }

    private companion object {
        const val KEY_ARTISTS = "followed_artists_v1"
        const val KEY_ALBUMS = "saved_albums_v1"
        const val KEY_PODCASTS = "followed_podcasts_v1"
    }
}
