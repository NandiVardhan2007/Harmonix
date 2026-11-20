package com.nandu.harmonix.playback.jam

import android.util.Log
import com.nandu.harmonix.data.jam.JamProtocolConstants
import com.nandu.harmonix.data.jam.JamRepository
import com.nandu.harmonix.data.jam.JamSessionState
import com.nandu.harmonix.data.jam.RemotePlaybackEvent
import com.nandu.harmonix.data.jam.TrackInfoPayload
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.playback.PlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Service-level synchronization bridge connecting Harmonix's [PlaybackManager]
 * with [JamRepository] for real-time collaborative Listen Together sessions.
 */
@Singleton
class JamPlaybackSync @Inject constructor(
    private val playbackManager: PlaybackManager,
    private val jamRepository: JamRepository,
) {
    companion object {
        private const val TAG = "HarmonixJamSync"
        private const val DRIFT_SEEK_THRESHOLD_MS = 1500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var lastBroadcastTrackId: String? = null
    private var lastBroadcastIsPlaying: Boolean? = null
    private var lastBroadcastPositionMs = 0L

    init {
        start()
    }

    fun start() {
        // 1. Observe session resets
        scope.launch {
            jamRepository.sessionState.collectLatest { session ->
                if (session !is JamSessionState.Active) {
                    lastBroadcastTrackId = null
                    lastBroadcastIsPlaying = null
                    lastBroadcastPositionMs = 0L
                } else {
                    Log.d(TAG, "Active Jam session ${session.roomCode}, isHost=${session.isHost}")
                }
            }
        }

        // 2. Host: broadcast local playback changes to the room
        scope.launch {
            combine(
                playbackManager.state,
                playbackManager.positionMs,
                jamRepository.sessionState,
            ) { playerState, position, session ->
                Triple(playerState, position, session)
            }.collectLatest { (playerState, position, session) ->
                if (session !is JamSessionState.Active || !session.isHost) return@collectLatest

                val track = playerState.current ?: return@collectLatest
                val isPlaying = playerState.isPlaying

                // Detect track change
                if (lastBroadcastTrackId != track.id) {
                    lastBroadcastTrackId = track.id
                    lastBroadcastIsPlaying = isPlaying
                    lastBroadcastPositionMs = position

                    jamRepository.broadcastPlaybackAction(
                        action = JamProtocolConstants.ACTION_CHANGE_TRACK,
                        track = TrackInfoPayload(
                            id = track.id,
                            title = track.title,
                            artist = track.artist,
                            album = track.album,
                            artworkUrl = track.imageUrl,
                            durationMs = track.durationMs,
                            source = track.source,
                        ),
                        positionMs = position,
                        isPlaying = isPlaying,
                    )
                    return@collectLatest
                }

                // Detect play/pause toggle
                if (lastBroadcastIsPlaying != isPlaying) {
                    lastBroadcastIsPlaying = isPlaying
                    lastBroadcastPositionMs = position
                    jamRepository.broadcastPlaybackAction(
                        action = if (isPlaying) JamProtocolConstants.ACTION_PLAY else JamProtocolConstants.ACTION_PAUSE,
                        track = TrackInfoPayload(
                            id = track.id,
                            title = track.title,
                            artist = track.artist,
                            album = track.album,
                            artworkUrl = track.imageUrl,
                            durationMs = track.durationMs,
                            source = track.source,
                        ),
                        positionMs = position,
                        isPlaying = isPlaying,
                    )
                    return@collectLatest
                }

                // Detect manual seek (> 2000ms jump)
                if (abs(position - lastBroadcastPositionMs) > 2000L) {
                    lastBroadcastPositionMs = position
                    jamRepository.broadcastPlaybackAction(
                        action = JamProtocolConstants.ACTION_SEEK,
                        positionMs = position,
                        isPlaying = isPlaying,
                    )
                }
            }
        }

        // 3. Guest: synchronize to remote host playback events
        scope.launch {
            jamRepository.remotePlaybackEvents.collect { event ->
                val session = jamRepository.sessionState.value as? JamSessionState.Active ?: return@collect
                if (session.isHost) return@collect // Hosts ignore remote echoes

                when (event) {
                    is RemotePlaybackEvent.Play -> {
                        val currentPos = playbackManager.positionMs.value
                        val drift = abs(currentPos - event.positionMs)
                        if (drift > DRIFT_SEEK_THRESHOLD_MS) {
                            playbackManager.seekTo(event.positionMs)
                        }
                        playbackManager.play()
                    }

                    is RemotePlaybackEvent.Pause -> {
                        playbackManager.pause()
                        playbackManager.seekTo(event.positionMs)
                    }

                    is RemotePlaybackEvent.Seek -> {
                        playbackManager.seekTo(event.positionMs)
                    }

                    is RemotePlaybackEvent.ChangeTrack -> {
                        val track = Track(
                            id = event.track.id,
                            title = event.track.title,
                            artist = event.track.artist,
                            album = event.track.album,
                            imageUrl = event.track.artworkUrl,
                            source = event.track.source ?: Track.SOURCE_YOUTUBE,
                            durationMs = event.track.durationMs,
                        )
                        playbackManager.playTrack(track)
                        if (event.positionMs > 0) {
                            playbackManager.seekTo(event.positionMs)
                        }
                    }

                    is RemotePlaybackEvent.FullSync -> {
                        val current = event.playback.currentTrack
                        if (current != null && playbackManager.state.value.current?.id != current.id) {
                            val track = Track(
                                id = current.id,
                                title = current.title,
                                artist = current.artist,
                                album = current.album,
                                imageUrl = current.artworkUrl,
                                source = current.source ?: Track.SOURCE_YOUTUBE,
                                durationMs = current.durationMs,
                            )
                            playbackManager.playTrack(track)
                        }
                        playbackManager.seekTo(event.playback.positionMs)
                        if (event.playback.isPlaying) {
                            playbackManager.play()
                        } else {
                            playbackManager.pause()
                        }
                    }
                }
            }
        }
    }
}
