package com.nandu.harmonix.playback

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player

/**
 * Wraps [PlaybackManager]'s single-item ExoPlayer so the MediaSession / lock-screen
 * notification shows working next/previous controls.
 *
 * The ExoPlayer only ever holds one resolved item (the queue lives in [PlaybackManager]),
 * so its own `hasNextMediaItem`/`seekToNext` would be false/no-ops. We override them to
 * report the manager's queue state and route skips back through the manager, which does
 * the lazy stream resolution for the target track. Play/pause/seek fall through to the
 * real player unchanged.
 */
class QueueForwardingPlayer(
    player: Player,
    private val manager: PlaybackManager,
) : ForwardingPlayer(player) {

    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .build()

    override fun isCommandAvailable(command: Int): Boolean = when (command) {
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        -> true
        else -> super.isCommandAvailable(command)
    }

    override fun hasNextMediaItem(): Boolean = manager.state.value.hasNext
    override fun hasPreviousMediaItem(): Boolean = manager.state.value.hasPrev

    override fun seekToNext() = manager.next()
    override fun seekToNextMediaItem() = manager.next()
    override fun seekToPrevious() = manager.previous()
    override fun seekToPreviousMediaItem() = manager.previous()
}
