package com.nandu.harmonix.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.nandu.harmonix.HarmonixApp
import com.nandu.harmonix.MainActivity
import com.nandu.harmonix.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Media3 [MediaSessionService] — the app's foreground playback service, replacing the
 * Flutter `AudioPlayerHandler` (audio_service). It does NOT own playback state: the
 * queue/resolution brain is [PlaybackManager], whose ExoPlayer we wrap in a
 * [QueueForwardingPlayer] so notification next/prev route through the manager.
 *
 * The service posts its media notification on the app's existing playback channel
 * ([HarmonixApp.PLAYBACK_CHANNEL_ID]) and self-promotes to foreground while playing.
 * Booted by a MediaController connection from [MainActivity].
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject lateinit var playbackManager: PlaybackManager

    private var mediaSession: MediaSession? = null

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
        mediaSession = MediaSession.Builder(this, forwarding)
            .setSessionActivity(contentPendingIntent())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away with playback paused/stopped tears the service down,
        // matching the Flutter behavior where a non-playing handler didn't linger.
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        // Release ONLY the session wrapper — the underlying ExoPlayer is owned by the
        // singleton PlaybackManager and lives for the whole app process.
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private fun contentPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
