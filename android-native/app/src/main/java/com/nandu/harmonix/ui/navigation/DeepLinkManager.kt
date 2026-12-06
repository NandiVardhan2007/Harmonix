package com.nandu.harmonix.ui.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nandu.harmonix.data.model.ImportItem
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.auth.AuthRepository
import com.nandu.harmonix.data.source.ImportRepository
import com.nandu.harmonix.data.source.MusicRepository
import com.nandu.harmonix.playback.PlaybackManager
import com.nandu.harmonix.ui.album.encodeAlbumArg
import com.nandu.harmonix.ui.artist.encodeArtistArg
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Events dispatched by [DeepLinkManager] to the UI layer (collected in [HarmonixRoot]).
 */
sealed interface DeepLinkEvent {
    /** Open the full-screen Now Playing screen. */
    data object OpenNowPlaying : DeepLinkEvent

    /** Navigate to an in-app route (e.g. online playlist, album, artist). */
    data class NavigateTo(val route: String) : DeepLinkEvent

    /** Display a user-facing toast/snackbar message. */
    data class ShowMessage(val message: String) : DeepLinkEvent
}

/**
 * Universal Deep Link & Music Share Interceptor.
 *
 * Handles:
 * 1. Custom URI Scheme (`harmonix://track?...`, `harmonix://playlist?...`, `harmonix://album?...`, `harmonix://artist?...`)
 * 2. Universal HTTPS App Links (`https://harmonix.app/...`)
 * 3. External music links shared via Android "Open With" or "Share" (`ACTION_SEND` text/plain):
 *    - Spotify (`open.spotify.com/track/...`, `/playlist/...`, `/album/...`, `spotify.link/...`)
 *    - YouTube Music & YouTube (`music.youtube.com/...`, `youtu.be/...`, `youtube.com/watch?v=...`)
 *    - JioSaavn (`jiosaavn.com/song/...`, `jiosaavn.com/album/...`, `jiosaavn.com/featured/...`)
 *
 * Automatically resolves audio tracks to 320kbps studio streams, enqueues them into [PlaybackManager],
 * and dispatches navigation events to reveal the Now Playing view.
 */
@Singleton
class DeepLinkManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackManager: PlaybackManager,
    private val musicRepository: MusicRepository,
    private val importRepository: ImportRepository,
    private val authRepository: AuthRepository,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val _events = MutableSharedFlow<DeepLinkEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<DeepLinkEvent> = _events.asSharedFlow()

    private val urlRegex = Regex("""https?://[^\s<>"{}|\\^`]+""")
    private val ytVideoRegex = Regex("""(?:v=|/v/|youtu\.be/|/embed/|/shorts/|/watch\?v=)([a-zA-Z0-9_-]{11})""")

    /**
     * Inspects an incoming activity intent. Returns true if the intent was recognized
     * and a deep-link resolution was dispatched.
     */
    fun handleIntent(intent: Intent?): Boolean {
        if (intent == null) return false

        val action = intent.action
        val data = intent.data

        // 1. ACTION_SEND with shared text/link from another app (Spotify, YouTube, WhatsApp, etc.)
        if (action == Intent.ACTION_SEND) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            if (!sharedText.isNullOrBlank()) {
                handleSharedText(sharedText)
                return true
            }
        }

        // 2. ACTION_VIEW with a URI (custom scheme or HTTPS web link)
        if (action == Intent.ACTION_VIEW && data != null) {
            handleUri(data)
            return true
        }

        return false
    }

    /**
     * Handle raw text shared to Harmonix from any app.
     */
    fun handleSharedText(text: String) {
        val trimmed = text.trim()
        val match = urlRegex.find(trimmed)
        if (match != null) {
            val url = match.value
            handleUrl(url)
        } else if (trimmed.isNotBlank()) {
            // Treat as a song name search
            scope.launch {
                _events.emit(DeepLinkEvent.ShowMessage("Searching \"$trimmed\"..."))
                val tracks = withContext(Dispatchers.IO) {
                    musicRepository.saavn.search(trimmed, limit = 3)
                }
                val best = tracks.firstOrNull()
                if (best != null) {
                    playbackManager.playTrack(best)
                    _events.emit(DeepLinkEvent.OpenNowPlaying)
                    _events.emit(DeepLinkEvent.ShowMessage("Playing ${best.title}"))
                } else {
                    _events.emit(DeepLinkEvent.ShowMessage("No songs found for \"$trimmed\""))
                }
            }
        }
    }

    /**
     * Handle an Android [Uri].
     */
    fun handleUri(uri: Uri) {
        handleUrl(uri.toString())
    }

    /**
     * Parse and route any supported URL string.
     */
    fun handleUrl(urlString: String) {
        val cleanUrl = urlString.trim()
        scope.launch {
            try {
                val uri = Uri.parse(cleanUrl)
                val scheme = uri.scheme?.lowercase() ?: ""
                val host = uri.host?.lowercase() ?: ""

                when {
                    // Custom scheme: harmonix://...
                    scheme == "harmonix" -> handleHarmonixCustomScheme(uri)

                    // Harmonix website links
                    host == "harmonix.app" ->
                        handleHarmonixWebLink(uri)

                    // Spotify Links
                    importRepository.isSpotifyUrl(cleanUrl) || host.contains("spotify.com") || host.contains("spotify.link") ->
                        handleSpotifyLink(cleanUrl)

                    // YouTube / YouTube Music Links
                    importRepository.isYouTubeUrl(cleanUrl) || host.contains("youtube.com") || host.contains("youtu.be") ->
                        handleYouTubeLink(cleanUrl)

                    // JioSaavn Links
                    host.contains("jiosaavn.com") ->
                        handleJioSaavnLink(cleanUrl, uri)

                    else -> {
                        _events.emit(DeepLinkEvent.ShowMessage("Unrecognized link format"))
                    }
                }
            } catch (e: Exception) {
                _events.emit(DeepLinkEvent.ShowMessage("Failed to open link: ${e.message}"))
            }
        }
    }

    // ---- Private Link Handlers ---------------------------------------------

    private suspend fun handleHarmonixCustomScheme(uri: Uri) {
        val hostOrPath = (uri.host ?: uri.pathSegments.firstOrNull() ?: "").lowercase()

        when (hostOrPath) {
            "auth" -> {
                when (uri.pathSegments.firstOrNull()?.lowercase()) {
                    "callback" -> {
                        authRepository.acceptOAuthCallback(uri)
                        _events.emit(DeepLinkEvent.NavigateTo("account"))
                        _events.emit(DeepLinkEvent.ShowMessage("Signed in to Harmonix."))
                    }
                    "approvals" -> _events.emit(DeepLinkEvent.NavigateTo("account"))
                    else -> _events.emit(DeepLinkEvent.ShowMessage("Unknown account link"))
                }
            }
            "track" -> {
                val id = uri.getQueryParameter("id") ?: uri.pathSegments.getOrNull(1) ?: ""
                val title = uri.getQueryParameter("title")
                val artist = uri.getQueryParameter("artist") ?: "Harmonix"
                val album = uri.getQueryParameter("album") ?: "Single"
                val source = uri.getQueryParameter("source") ?: Track.SOURCE_SAAVN
                val img = uri.getQueryParameter("img") ?: uri.getQueryParameter("art") ?: ""

                _events.emit(DeepLinkEvent.ShowMessage("Loading song..."))

                val resolvedTrack = withContext(Dispatchers.IO) {
                    if (source == Track.SOURCE_SAAVN && id.isNotBlank() && !id.startsWith("http")) {
                        musicRepository.saavn.getSongById(id)
                    } else null
                } ?: withContext(Dispatchers.IO) {
                    if (!title.isNullOrBlank()) {
                        musicRepository.search("$title $artist", filter = source).firstOrNull()
                    } else if (id.isNotBlank()) {
                        musicRepository.search(id, filter = source).firstOrNull()
                    } else null
                } ?: if (!title.isNullOrBlank() || id.isNotBlank()) {
                    Track(
                        id = id.ifBlank { "track_${System.currentTimeMillis()}" },
                        title = title ?: "Playing track",
                        artist = artist,
                        album = album,
                        imageUrl = img,
                        source = source,
                    )
                } else null

                if (resolvedTrack != null) {
                    playbackManager.playTrack(resolvedTrack)
                    _events.emit(DeepLinkEvent.OpenNowPlaying)
                    _events.emit(DeepLinkEvent.ShowMessage("Playing ${resolvedTrack.title}"))
                } else {
                    _events.emit(DeepLinkEvent.ShowMessage("Could not load track"))
                }
            }

            "playlist" -> {
                val id = uri.getQueryParameter("id") ?: uri.pathSegments.getOrNull(1)
                if (!id.isNullOrBlank()) {
                    _events.emit(DeepLinkEvent.NavigateTo("online_playlist/${Uri.encode(id)}"))
                }
            }

            "album" -> {
                val id = uri.getQueryParameter("id") ?: uri.pathSegments.getOrNull(1) ?: ""
                val title = uri.getQueryParameter("title") ?: "Album"
                val album = MovieAlbum(id = id, title = title)
                _events.emit(DeepLinkEvent.NavigateTo("album/${encodeAlbumArg(album)}"))
            }

            "artist" -> {
                val name = uri.getQueryParameter("name") ?: uri.pathSegments.getOrNull(1) ?: ""
                if (name.isNotBlank()) {
                    _events.emit(DeepLinkEvent.NavigateTo("artist/${encodeArtistArg(name)}"))
                }
            }

            "search" -> {
                val q = uri.getQueryParameter("q") ?: ""
                if (q.isNotBlank()) {
                    resolveAndPlaySearchQuery(q)
                }
            }

            else -> {
                _events.emit(DeepLinkEvent.ShowMessage("Unknown Harmonix action"))
            }
        }
    }

    private suspend fun handleHarmonixWebLink(uri: Uri) {
        val path = uri.path ?: ""
        when {
            path.contains("/track") || path.contains("/share/track") || path.startsWith("/t/") -> {
                val lastSeg = uri.lastPathSegment.orEmpty()
                val idFromQuery = uri.getQueryParameter("id").orEmpty()
                val id = idFromQuery.ifBlank {
                    if (lastSeg != "track" && lastSeg != "share" && lastSeg != "t") lastSeg else ""
                }
                val title = uri.getQueryParameter("title")
                val artist = uri.getQueryParameter("artist") ?: "Harmonix"
                val album = uri.getQueryParameter("album") ?: "Single"
                val source = uri.getQueryParameter("source") ?: Track.SOURCE_SAAVN
                val img = uri.getQueryParameter("img") ?: ""

                _events.emit(DeepLinkEvent.ShowMessage("Loading song..."))

                val resolvedTrack = withContext(Dispatchers.IO) {
                    if (source == Track.SOURCE_SAAVN && id.isNotBlank() && !id.startsWith("http")) {
                        musicRepository.saavn.getSongById(id)
                    } else null
                } ?: withContext(Dispatchers.IO) {
                    if (!title.isNullOrBlank()) {
                        musicRepository.search("$title $artist", filter = source).firstOrNull()
                    } else if (id.isNotBlank()) {
                        musicRepository.search(id, filter = source).firstOrNull()
                    } else null
                } ?: if (!title.isNullOrBlank() || id.isNotBlank()) {
                    Track(
                        id = id.ifBlank { "track_${System.currentTimeMillis()}" },
                        title = title ?: "Playing track",
                        artist = artist,
                        album = album,
                        imageUrl = img,
                        source = source,
                    )
                } else null

                if (resolvedTrack != null) {
                    playbackManager.playTrack(resolvedTrack)
                    _events.emit(DeepLinkEvent.OpenNowPlaying)
                    _events.emit(DeepLinkEvent.ShowMessage("Playing ${resolvedTrack.title}"))
                } else {
                    _events.emit(DeepLinkEvent.ShowMessage("Could not load track"))
                }
            }

            path.contains("/playlist") || path.contains("/share/playlist") -> {
                val id = uri.getQueryParameter("id") ?: uri.lastPathSegment ?: ""
                if (id.isNotBlank()) {
                    _events.emit(DeepLinkEvent.NavigateTo("online_playlist/${Uri.encode(id)}"))
                }
            }

            path.contains("/album") || path.contains("/share/album") -> {
                val id = uri.getQueryParameter("id") ?: uri.lastPathSegment ?: ""
                val title = uri.getQueryParameter("title") ?: "Album"
                val album = MovieAlbum(id = id, title = title)
                _events.emit(DeepLinkEvent.NavigateTo("album/${encodeAlbumArg(album)}"))
            }

            path.contains("/artist") || path.contains("/share/artist") -> {
                val name = uri.getQueryParameter("name") ?: uri.lastPathSegment ?: ""
                if (name.isNotBlank()) {
                    _events.emit(DeepLinkEvent.NavigateTo("artist/${encodeArtistArg(name)}"))
                }
            }

            else -> {
                _events.emit(DeepLinkEvent.ShowMessage("Opening shared link..."))
            }
        }
    }

    private suspend fun handleSpotifyLink(url: String) {
        _events.emit(DeepLinkEvent.ShowMessage("Importing Spotify link..."))
        val result = withContext(Dispatchers.IO) {
            importRepository.parseSpotifyUrl(url)
        }

        if (result.items.isEmpty()) {
            _events.emit(DeepLinkEvent.ShowMessage("Could not parse Spotify link"))
            return
        }

        if (result.items.size == 1) {
            val item = result.items[0]
            _events.emit(DeepLinkEvent.ShowMessage("Matching \"${item.title}\"..."))
            val track = withContext(Dispatchers.IO) {
                importRepository.matchTrack(item)
            }
            if (track != null) {
                playbackManager.playTrack(track)
                _events.emit(DeepLinkEvent.OpenNowPlaying)
                _events.emit(DeepLinkEvent.ShowMessage("Playing ${track.title}"))
            } else {
                _events.emit(DeepLinkEvent.ShowMessage("No matching stream found for \"${item.title}\""))
            }
        } else {
            // Multi-track playlist / album
            _events.emit(DeepLinkEvent.ShowMessage("Loading ${result.playlistName} (${result.items.size} tracks)..."))
            val firstItem = result.items[0]
            val firstTrack = withContext(Dispatchers.IO) {
                importRepository.matchTrack(firstItem)
            }

            if (firstTrack != null) {
                playbackManager.playTrack(firstTrack)
                _events.emit(DeepLinkEvent.OpenNowPlaying)
                _events.emit(DeepLinkEvent.ShowMessage("Playing ${firstTrack.title}"))

                // Resolve remaining tracks in the background
                scope.launch(Dispatchers.IO) {
                    val batch = result.items.drop(1).take(25).mapNotNull { item ->
                        runCatching { importRepository.matchTrack(item) }.getOrNull()
                    }
                    if (batch.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            val currentQueue = playbackManager.state.value.queue
                            if (currentQueue.isNotEmpty() && currentQueue.first().id == firstTrack.id) {
                                playbackManager.playQueue(listOf(firstTrack) + batch, 0)
                            }
                        }
                    }
                }
            } else {
                _events.emit(DeepLinkEvent.ShowMessage("Failed to match first track in playlist"))
            }
        }
    }

    private suspend fun handleYouTubeLink(url: String) {
        _events.emit(DeepLinkEvent.ShowMessage("Importing YouTube link..."))
        val videoIdMatch = ytVideoRegex.find(url)
        val videoId = videoIdMatch?.groupValues?.get(1)

        if (videoId != null && !url.contains("list=")) {
            // Single video link
            val item = ImportItem(title = "", artist = "", youtubeId = videoId)
            val track = withContext(Dispatchers.IO) {
                importRepository.matchTrack(item)
            }
            if (track != null) {
                playbackManager.playTrack(track)
                _events.emit(DeepLinkEvent.OpenNowPlaying)
                _events.emit(DeepLinkEvent.ShowMessage("Playing ${track.title}"))
            } else {
                _events.emit(DeepLinkEvent.ShowMessage("Could not play YouTube track"))
            }
            return
        }

        // Playlist / Album URL
        val result = withContext(Dispatchers.IO) {
            importRepository.parseYouTubeUrl(url)
        }

        if (result.items.isEmpty()) {
            _events.emit(DeepLinkEvent.ShowMessage("Could not parse YouTube link"))
            return
        }

        val firstItem = result.items[0]
        val firstTrack = withContext(Dispatchers.IO) {
            importRepository.matchTrack(firstItem)
        }

        if (firstTrack != null) {
            playbackManager.playTrack(firstTrack)
            _events.emit(DeepLinkEvent.OpenNowPlaying)
            _events.emit(DeepLinkEvent.ShowMessage("Playing ${firstTrack.title}"))

            scope.launch(Dispatchers.IO) {
                val batch = result.items.drop(1).take(25).mapNotNull { item ->
                    runCatching { importRepository.matchTrack(item) }.getOrNull()
                }
                if (batch.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        val currentQueue = playbackManager.state.value.queue
                        if (currentQueue.isNotEmpty() && currentQueue.first().id == firstTrack.id) {
                            playbackManager.playQueue(listOf(firstTrack) + batch, 0)
                        }
                    }
                }
            }
        } else {
            _events.emit(DeepLinkEvent.ShowMessage("Could not match YouTube playlist"))
        }
    }

    private suspend fun handleJioSaavnLink(url: String, uri: Uri) {
        _events.emit(DeepLinkEvent.ShowMessage("Resolving JioSaavn link..."))
        val pathSegments = uri.pathSegments

        // Patterns: /song/<title-slug>/<token> or /album/<title-slug>/<token> or /featured/<slug>/<token>
        val type = pathSegments.firstOrNull()?.lowercase() ?: ""
        val slug = pathSegments.getOrNull(1)?.replace('-', ' ')?.replace('_', ' ') ?: ""

        when (type) {
            "song", "s" -> {
                val query = if (slug.isNotBlank()) slug else uri.lastPathSegment.orEmpty()
                resolveAndPlaySearchQuery(query)
            }

            "album" -> {
                val query = if (slug.isNotBlank()) slug else uri.lastPathSegment.orEmpty()
                val albums = withContext(Dispatchers.IO) {
                    musicRepository.saavn.searchAlbums(query, limit = 1)
                }
                val album = albums.firstOrNull()
                if (album != null) {
                    _events.emit(DeepLinkEvent.NavigateTo("album/${encodeAlbumArg(album)}"))
                } else {
                    _events.emit(DeepLinkEvent.ShowMessage("Album not found: $query"))
                }
            }

            "featured" -> {
                val query = if (slug.isNotBlank()) slug else uri.lastPathSegment.orEmpty()
                val playlists = withContext(Dispatchers.IO) {
                    musicRepository.saavn.searchPlaylists(query, limit = 1)
                }
                val pl = playlists.firstOrNull()
                if (pl != null) {
                    _events.emit(DeepLinkEvent.NavigateTo("online_playlist/${Uri.encode(pl.id)}"))
                } else {
                    _events.emit(DeepLinkEvent.ShowMessage("Playlist not found: $query"))
                }
            }

            else -> {
                // Generic search from path
                val query = pathSegments.joinToString(" ").replace('-', ' ')
                resolveAndPlaySearchQuery(query)
            }
        }
    }

    private suspend fun resolveAndPlaySearchQuery(query: String) {
        _events.emit(DeepLinkEvent.ShowMessage("Finding \"$query\"..."))
        val tracks = withContext(Dispatchers.IO) {
            musicRepository.saavn.search(query, limit = 3)
        }
        val best = tracks.firstOrNull()
        if (best != null) {
            playbackManager.playTrack(best)
            _events.emit(DeepLinkEvent.OpenNowPlaying)
            _events.emit(DeepLinkEvent.ShowMessage("Playing ${best.title}"))
        } else {
            _events.emit(DeepLinkEvent.ShowMessage("No songs found for \"$query\""))
        }
    }
}
