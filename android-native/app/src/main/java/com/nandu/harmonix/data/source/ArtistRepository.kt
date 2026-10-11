package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Singleton

/**
 * Best-effort artist catalog, aggregated from the existing search sources — the app has no
 * dedicated artist API, so this is the pragmatic stand-in agreed for this pass.
 *
 * [popularTracks] = [MusicRepository.search] on the artist name, kept only where the track's
 * artist string plausibly matches the queried artist (so a search for "Anirudh" doesn't fill
 * the page with unrelated songs that merely mention him). [albums] = [SaavnSource.searchAlbums]
 * on the same name. Results are cached per normalized artist name for the session so repeated
 * opens are instant; the cache is in-memory only (no persistence, matches the transient nature
 * of a browse surface).
 */
@Singleton
class ArtistRepository @Inject constructor(
    private val music: MusicRepository,
    private val saavn: SaavnSource,
) {
    data class ArtistCatalog(
        val name: String,
        val tracks: List<Track>,
        val albums: List<MovieAlbum>,
    )

    private val cache = ConcurrentHashMap<String, ArtistCatalog>()

    suspend fun catalog(artistName: String): ArtistCatalog {
        val name = artistName.trim()
        if (name.isEmpty()) return ArtistCatalog(name, emptyList(), emptyList())
        val key = name.lowercase()
        cache[key]?.let { return it }

        val result = coroutineScope {
            val tracksDeferred = async { runCatching { music.search(name) }.getOrDefault(emptyList()) }
            val albumsDeferred = async { runCatching { saavn.searchAlbums(name, 15) }.getOrDefault(emptyList()) }
            val tracks = tracksDeferred.await().filter { matchesArtist(it.artist, name) }.take(40)
            ArtistCatalog(name = name, tracks = tracks, albums = albumsDeferred.await())
        }
        cache[key] = result
        return result
    }

    /** True when the artist field plausibly names the queried artist (token-subset, case/space-insensitive). */
    private fun matchesArtist(trackArtist: String, query: String): Boolean {
        val a = trackArtist.lowercase()
        val q = query.lowercase()
        if (a.contains(q)) return true
        // Match on the primary query token (handles "A.R. Rahman" vs "AR Rahman", collaborations).
        val qToken = q.replace(Regex("[^a-z0-9 ]"), " ").trim().split(" ").firstOrNull { it.length > 2 }
        return qToken != null && a.replace(Regex("[^a-z0-9 ]"), " ").contains(qToken)
    }
}
