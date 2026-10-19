@file:Suppress("DEPRECATION")

package com.nandu.harmonix.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.nandu.harmonix.HarmonixApp
import com.nandu.harmonix.MainActivity
import com.nandu.harmonix.R
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.DownloadRepository
import com.nandu.harmonix.data.source.HistoryRepository
import com.nandu.harmonix.data.source.LibraryRepository
import com.nandu.harmonix.data.source.LyricsService
import com.nandu.harmonix.widget.HarmonixWidget
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Media3 [MediaLibraryService] — the app's foreground playback and library browsing service,
 * fully supporting Android Auto, Wear OS, and system media controllers.
 *
 * It wraps [PlaybackManager] in a [QueueForwardingPlayer] for playback controls and provides
 * a hierarchical media browse tree for in-car dashboards (Liked Songs, Playlists, Downloads,
 * Recently Played).
 */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject lateinit var playbackManager: PlaybackManager
    @Inject lateinit var lyricsService: LyricsService
    @Inject lateinit var libraryRepository: LibraryRepository
    @Inject lateinit var historyRepository: HistoryRepository
    @Inject lateinit var downloadRepository: DownloadRepository

    private var mediaLibrarySession: MediaLibrarySession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val librarySessionCallback = object : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Harmonix")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items: List<MediaItem> = when (parentId) {
                ROOT_ID -> listOf(
                    buildFolderItem(LIKED_ID, "Liked Songs", MediaMetadata.FOLDER_TYPE_PLAYLISTS),
                    buildFolderItem(PLAYLISTS_ID, "Playlists", MediaMetadata.FOLDER_TYPE_PLAYLISTS),
                    buildFolderItem(DOWNLOADS_ID, "Downloaded Music", MediaMetadata.FOLDER_TYPE_PLAYLISTS),
                    buildFolderItem(HISTORY_ID, "Recently Played", MediaMetadata.FOLDER_TYPE_PLAYLISTS),
                )
                LIKED_ID -> libraryRepository.liked.value.map { trackToPlayableItem(it) }
                PLAYLISTS_ID -> libraryRepository.playlists.value.map { p ->
                    buildFolderItem("$PLAYLISTS_PREFIX${p.id}", p.name, MediaMetadata.FOLDER_TYPE_PLAYLISTS)
                }
                DOWNLOADS_ID -> downloadRepository.downloads.value.values.map { dt ->
                    trackToPlayableItem(dt.track)
                }
                HISTORY_ID -> historyRepository.history.value.map { trackToPlayableItem(it) }
                else -> {
                    if (parentId.startsWith(PLAYLISTS_PREFIX)) {
                        val pId = parentId.removePrefix(PLAYLISTS_PREFIX)
                        val playlist = libraryRepository.playlists.value.find { it.id == pId }
                        playlist?.tracks?.map { trackToPlayableItem(it) } ?: emptyList()
                    } else {
                        emptyList()
                    }
                }
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val track = findTrackByMediaId(mediaId)
            return if (track != null) {
                Futures.immediateFuture(LibraryResult.ofItem(trackToPlayableItem(track), null))
            } else {
                Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
            }
        }

        override fun onSetMediaItems(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val item = mediaItems.getOrNull(startIndex)
            if (item != null) {
                val track = findTrackByMediaId(item.mediaId)
                if (track != null) {
                    playbackManager.playTrack(track)
                }
            }
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs),
            )
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        // Route the media notification through the channel HarmonixApp already created.
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(HarmonixApp.PLAYBACK_CHANNEL_ID)
                .setChannelName(R.string.notification_channel_playback)
                .build(),
        )

        val forwarding = QueueForwardingPlayer(playbackManager.player, playbackManager)
        mediaLibrarySession = MediaLibrarySession.Builder(this, forwarding, librarySessionCallback)
            .setSessionActivity(contentPendingIntent())
            .build()

        // 1. Keep widget lyrics & metadata updated when track changes
        serviceScope.launch {
            playbackManager.state
                .map { it.current }
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .collect { track ->
                    if (track != null) {
                        launch(Dispatchers.IO) {
                            val lyrics = runCatching {
                                lyricsService.fetch(track.artist, track.title, track.album)
                            }.getOrNull()
                            HarmonixWidget.setTrackLyrics(track.id, lyrics)
                            HarmonixWidget.requestUpdate(applicationContext)
                        }
                    } else {
                        HarmonixWidget.setTrackLyrics(null, null)
                        HarmonixWidget.requestUpdate(applicationContext)
                    }
                }
        }

        // 2. Keep widget playback controls state (play/pause) in sync
        serviceScope.launch {
            playbackManager.state
                .map { it.isPlaying }
                .distinctUntilChanged()
                .collect {
                    HarmonixWidget.requestUpdate(applicationContext)
                }
        }

        // 3. Real-time Live Lyrics: updates widget when the synced lyric line changes
        serviceScope.launch {
            playbackManager.positionMs.collect { pos ->
                if (playbackManager.state.value.isPlaying) {
                    HarmonixWidget.onPlaybackPosition(applicationContext, pos)
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        super.onDestroy()
    }

    private fun contentPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun buildFolderItem(id: String, title: String, folderType: Int): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setFolderType(folderType)
                    .build(),
            )
            .build()
    }

    private fun trackToPlayableItem(track: Track): MediaItem {
        val extras = Bundle().apply {
            putString(MediaItemMapper.EXTRA_SOURCE, track.source)
            putString(MediaItemMapper.EXTRA_TRACK_ID, track.id)
        }
        return MediaItem.Builder()
            .setMediaId("${track.source}:${track.id}")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setExtras(extras)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .apply {
                        val art = track.imageUrl
                        if (!art.isNullOrEmpty() && (art.startsWith("http") || art.startsWith("file"))) {
                            setArtworkUri(Uri.parse(art))
                        }
                    }
                    .build(),
            )
            .build()
    }

    private fun findTrackByMediaId(mediaId: String): Track? {
        // 1. Search liked songs
        libraryRepository.liked.value.find { "${it.source}:${it.id}" == mediaId || it.id == mediaId }?.let { return it }
        // 2. Search history / recently played
        historyRepository.history.value.find { "${it.source}:${it.id}" == mediaId || it.id == mediaId }?.let { return it }
        // 3. Search downloaded tracks
        downloadRepository.downloads.value.values.find { "${it.track.source}:${it.track.id}" == mediaId || it.track.id == mediaId }?.track?.let { return it }
        // 4. Search custom playlists
        for (p in libraryRepository.playlists.value) {
            p.tracks.find { "${it.source}:${it.id}" == mediaId || it.id == mediaId }?.let { return it }
        }
        return null
    }

    private companion object {
        const val ROOT_ID = "root"
        const val LIKED_ID = "root/liked"
        const val PLAYLISTS_ID = "root/playlists"
        const val PLAYLISTS_PREFIX = "root/playlists/"
        const val DOWNLOADS_ID = "root/downloads"
        const val HISTORY_ID = "root/history"
    }
}
