package com.nandu.harmonix.playback

import android.content.Context
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import coil.imageLoader
import coil.request.ImageRequest
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.settings.SettingsState
import com.nandu.harmonix.data.source.ConnectivityObserver
import com.nandu.harmonix.data.source.DownloadRepository
import com.nandu.harmonix.data.source.HistoryRepository
import com.nandu.harmonix.data.source.MusicRepository
import com.nandu.harmonix.data.source.StatsRepository
import com.nandu.harmonix.data.source.YouTubeFallback
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The playback brain. Direct port of `PlayerNotifier` in
 * `lib/providers/player_provider.dart`.
 *
 * Architecture note: the Flutter app used just_audio's single-item model and kept the
 * queue + lazy stream resolution entirely in Dart, NOT in the audio backend. We mirror
 * that: the ExoPlayer is fed exactly one resolved [androidx.media3.common.MediaItem] at
 * a time, and this manager owns the logical [PlayerUiState.queue], shuffle/repeat, and
 * the resolution chain. [PlaybackService] wraps this same player in a MediaSession for
 * the notification/lock-screen; a ForwardingPlayer there routes next/prev back here.
 *
 * Threading: ExoPlayer is created and mutated on the main thread. Hilt injects this
 * singleton from main-thread entry points (the Activity's VM graph or the service's
 * onCreate), and every player mutation runs inside [scope] (Main.immediate). Network
 * resolution hops to [Dispatchers.IO] and hops back before touching the player.
 */
@Singleton
@OptIn(UnstableApi::class)
class PlaybackManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MusicRepository,
    private val youtubeFallback: YouTubeFallback,
    private val history: HistoryRepository,
    private val stats: StatsRepository,
    private val downloads: DownloadRepository,
    private val connectivity: ConnectivityObserver,
    private val scrobbler: com.nandu.harmonix.data.source.ScrobbleService,
    settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    /**
     * A fixed audio session id assigned to the player up front, so the equalizer /
     * bass-boost / loudness AudioEffects can bind to a stable session (Flutter got this
     * from just_audio's AndroidAudioEffect pipeline; Media3 lets us set it explicitly).
     */
    val audioSessionId: Int =
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()

    /**
     * Emits once each time a track finishes *naturally* (not on manual skip). The sleep
     * timer's "end of track" mode collects this. Ports the Dart `onTrackCompleted` hook
     * that `SleepTimerNotifier` listened to.
     */
    private val _trackCompletions = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val trackCompletions: SharedFlow<Unit> = _trackCompletions.asSharedFlow()

    /**
     * Resolved playable URLs keyed by "source:id", with an expiry. Source stream URLs are
     * signed and time-limited, so entries carry a TTL and are treated as absent once stale
     * — forcing a fresh resolve *before* the URL fails, which stops the "song skips because
     * its cached URL expired" problem at the source. Ports the Dart `_streamCache`.
     */
    private data class CachedUrl(val url: String, val expiresAt: Long)
    // Read on Main (cachedUrl/remove) and written on IO (cacheUrl), with preloadNext adding
    // a second concurrent resolver — must be concurrency-safe, not a plain HashMap.
    private val streamCache = ConcurrentHashMap<String, CachedUrl>()

    private fun cachedUrl(key: String): String? {
        val e = streamCache[key] ?: return null
        if (System.currentTimeMillis() > e.expiresAt) {
            streamCache.remove(key)
            return null
        }
        return e.url
    }

    private fun cacheUrl(key: String, url: String) {
        streamCache[key] = CachedUrl(url, System.currentTimeMillis() + STREAM_URL_TTL_MS)
    }

    /**
     * Bumped on every [loadAndPlay]. Async resolution captures the value at launch and
     * discards its result if the generation moved on (user skipped meanwhile). Ports
     * the Dart `_resolveGeneration` stale-skip guard.
     */
    private var resolveGeneration = 0

    /** Guards the one-shot YouTube fallback per loaded track (Dart's per-load flag). */
    private var youtubeFallbackAttempted = false

    /** Guards the one-shot bitrate downgrade (320 -> 160 -> 96) on CDN 403/404 playback errors. */
    private var downgradeAttempted = false

    /**
     * Guards the one-shot "re-resolve with a fresh URL" retry per loaded track. Stream URLs
     * from JioSaavn/YouTube are signed and time-limited, so a cached or pre-warmed URL can
     * expire before playback — the classic "song skips instead of playing" cause. On the
     * first playback error we drop the cached URL and re-resolve once before giving up.
     */
    private var freshRetryAttempted = false

    /** True while an autoplay-radio continuation is being fetched (prevents duplicate fans-out). */
    private var radioFetchInFlight = false

    /**
     * The [resolveGeneration] whose media item is actually committed to the player and
     * playing. Player events (error / STATE_ENDED) that arrive while a NEWER load is in
     * flight belong to the outgoing track being torn down — comparing this against
     * [resolveGeneration] lets the listener ignore those stale events instead of letting
     * them drive navigation (the "tapped a new song → it skips through the whole queue"
     * bug). Set the instant an item is committed in [playAtIndex] / the fallback swap.
     */
    @Volatile
    private var playingGeneration = -1

    /** Defensive: stop looping if every track in an all-repeat queue is unplayable. */
    private var consecutiveFailures = 0

    @Volatile
    private var settings: SettingsState = SettingsState()

    /** Effective offline: the user forced offline mode, or there's no validated internet. */
    private val isOffline: Boolean get() = settings.offlineMode || !connectivity.online

    // Declared BEFORE `player`: buildPlayer() reads it via addListener(), and Kotlin
    // initializes properties in textual order — if this sat below `init`, the backing
    // field would still be null when the lazy player is forced. Order matters here.
    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING ->
                    _state.value = _state.value.copy(isBuffering = true)
                Player.STATE_READY -> {
                    _state.value = _state.value.copy(isBuffering = false, isLoading = false)
                    val d = player.duration
                    if (d != C.TIME_UNSET && d > 0) _durationMs.value = d
                }
                Player.STATE_ENDED -> onTrackComplete()
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                val s = _state.value
                val nextIndex = when {
                    s.index < s.queue.lastIndex -> s.index + 1
                    s.repeat == RepeatMode.ALL && s.queue.isNotEmpty() -> 0
                    else -> s.index
                }
                val nextTrack = s.queue.getOrNull(nextIndex)
                if (nextTrack != null) {
                    _trackCompletions.tryEmit(Unit)
                    s.current?.let { scrobbler.scrobble(it) }
                    history.push(nextTrack)
                    stats.record(nextTrack)
                    _state.value = s.copy(
                        current = nextTrack,
                        index = nextIndex,
                        isLoading = false,
                        errorMessage = null,
                    )
                    preloadNext()
                    prefetchUpcomingArtwork()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            onPlaybackError()
        }
    }

    val player: ExoPlayer by lazy { buildPlayer() }

    init {
        // Keep data-saver / quality / crossfade current for the resolution chain.
        scope.launch {
            settingsRepository.settings.collect {
                settings = it
                setCrossfadeSeconds(it.crossfadeDuration)
            }
        }
        // Touch the player so its listener + position loop are live from the start.
        player
        startPositionLoop()
    }

    private fun buildPlayer(): ExoPlayer {
        // Ultra-low latency buffer config: 250ms bufferForPlayback for instant start, 45s maxBuffer for steady playback
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 45_000, 250, 800)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
            AudioCache.buildDataSourceFactory(context)
        )

        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            // handleAudioFocus=true → ExoPlayer ducks on transient-can-duck and
            // pauses/resumes on focus loss/gain, matching the Dart AudioSession handler.
            .setAudioAttributes(audioAttributes, true)
            // Headphone unplug / BT disconnect → pause (Dart `becomingNoisyEventStream`).
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                // Pin the session so AudioEffects (equalizer/bass/loudness) attach to it.
                setAudioSessionId(this@PlaybackManager.audioSessionId)
                addListener(playerListener)
            }
    }

    // ---- Public queue API (ports PlayerNotifier's queue methods) --------------------

    /** Replace the queue and start at [startIndex]. Ports `playQueue`. */
    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val idx = startIndex.coerceIn(0, tracks.lastIndex)
        val shuffled = _state.value.shuffle
        val ordered = if (shuffled) buildShuffled(tracks, idx) else tracks
        val playIdx = if (shuffled) 0 else idx
        // User-initiated play: clear any prior failed-skip run so a fresh tap always gets
        // its full retry budget.
        consecutiveFailures = 0
        _state.value = _state.value.copy(
            queue = ordered,
            originalQueue = tracks,
            index = playIdx,
        )
        playAtIndex(playIdx)
    }

    /** Play a single track as a one-item queue. Ports `playTrack`. */
    fun playTrack(track: Track) = playQueue(listOf(track), 0)

    /**
     * Song Radio: play [seed] immediately, then extend the queue into an endless station
     * built from it (Spotify's "Song Radio"/"Start radio"). The seed starts instantly for
     * responsive feedback; a station continuation is fetched off the main thread and
     * appended, and smart-autoplay is turned on so the radio keeps growing once this batch
     * runs out (via [extendWithRadio]). No backend — [MusicRepository.station] aggregates
     * related tracks locally.
     */
    fun startRadio(seed: Track) {
        consecutiveFailures = 0
        // Turn on autoplay so the station self-extends when the fetched batch is exhausted.
        _state.value = _state.value.copy(isAutoplayEnabled = true)
        playQueue(listOf(seed), 0)
        val seedKey = repository.songKey(seed)
        scope.launch {
            val extra = withContext(Dispatchers.IO) {
                runCatching { repository.station(seed, exclude = hashSetOf(seedKey)) }
                    .getOrDefault(emptyList())
            }
            if (extra.isEmpty()) return@launch
            val s = _state.value
            // Only append if the user is still on this radio (didn't start something else).
            if (s.current?.let { repository.songKey(it) } != seedKey) return@launch
            val newQueue = s.queue + extra
            val newOriginal = if (s.shuffle) s.originalQueue + extra else newQueue
            _state.value = s.copy(queue = newQueue, originalQueue = newOriginal)
            preloadNext()
        }
    }

    /** Append to the end of the queue; auto-start if nothing is playing. Ports `addToQueue`. */
    fun addToQueue(track: Track) {
        val s = _state.value
        val newQueue = s.queue + track
        val newOriginal = if (s.shuffle) s.originalQueue + track else newQueue
        _state.value = s.copy(queue = newQueue, originalQueue = newOriginal)
        if (s.current == null) {
            _state.value = _state.value.copy(index = 0)
            playAtIndex(0)
        }
    }

    /** Insert right after the current track. Ports `playNext`. */
    fun playNext(track: Track) {
        val s = _state.value
        if (s.queue.isEmpty() || s.index < 0) {
            addToQueue(track)
            return
        }
        val insertAt = (s.index + 1).coerceAtMost(s.queue.size)
        val newQueue = s.queue.toMutableList().apply { add(insertAt, track) }
        _state.value = s.copy(queue = newQueue)
    }

    /** Ports `removeFromQueue` including the "removed the current item" skip case. */
    fun removeFromQueue(removeIndex: Int) {
        val s = _state.value
        if (removeIndex !in s.queue.indices) return
        val removed = s.queue[removeIndex]
        val newQueue = s.queue.toMutableList().apply { removeAt(removeIndex) }
        val newOriginal = s.originalQueue.toMutableList().apply { remove(removed) }

        when {
            newQueue.isEmpty() -> {
                _state.value = s.copy(queue = emptyList(), originalQueue = emptyList(), index = -1)
                stop()
            }
            removeIndex == s.index -> {
                val newIndex = s.index.coerceAtMost(newQueue.lastIndex)
                _state.value = s.copy(queue = newQueue, originalQueue = newOriginal, index = newIndex)
                playAtIndex(newIndex)
            }
            else -> {
                val newIndex = if (removeIndex < s.index) s.index - 1 else s.index
                _state.value = s.copy(queue = newQueue, originalQueue = newOriginal, index = newIndex)
            }
        }
    }

    /** Ports `reorderQueue`; keeps the currently-playing index pointing at the same track. */
    fun reorderQueue(from: Int, to: Int) {
        val s = _state.value
        if (from !in s.queue.indices || to !in s.queue.indices || from == to) return
        val newQueue = s.queue.toMutableList().apply { add(to, removeAt(from)) }
        val newIndex = when {
            s.index == from -> to
            from < s.index && to >= s.index -> s.index - 1
            from > s.index && to <= s.index -> s.index + 1
            else -> s.index
        }
        _state.value = s.copy(queue = newQueue, index = newIndex)
    }

    fun jumpToQueueIndex(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        consecutiveFailures = 0 // user-initiated: fresh retry budget.
        _state.value = s.copy(index = index)
        playAtIndex(index)
    }

    // ---- Transport (ports togglePlay/next/prev/seek/etc.) ---------------------------

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun play() = player.play()
    fun pause() = player.pause()

    /**
     * Advance. Ports `next()`: normal advance, else wrap on repeat-all, else stop.
     * repeat-one is handled in the completion listener, not here.
     */
    fun next() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        when {
            s.index < s.queue.lastIndex -> {
                val n = s.index + 1
                _state.value = s.copy(index = n)
                playAtIndex(n)
            }
            s.repeat == RepeatMode.ALL -> {
                _state.value = s.copy(index = 0)
                playAtIndex(0)
            }
            s.isAutoplayEnabled -> {
                // Autoplay radio: queue exhausted + smart-autoplay on. Fetch a station
                // continuation for the last track, append it, and roll straight in.
                extendWithRadio()
            }
            else -> {
                // End of queue, no repeat. Stop at the last track.
                player.pause()
                player.seekTo(0)
            }
        }
    }

    /**
     * Autoplay radio: the queue is exhausted and smart-autoplay is on. Fetch a station
     * continuation for the current (last) track off the main thread, append it to the
     * queue, and advance into the first new track. Buffers under the "Loading" state so
     * the UI shows activity rather than a dead stop. No-op if a fetch is already running
     * or nothing usable comes back (leaves playback paused at the last track).
     */
    private fun extendWithRadio() {
        if (radioFetchInFlight) return
        val s = _state.value
        val seed = s.current ?: run { player.pause(); return }
        radioFetchInFlight = true
        val gen = resolveGeneration
        _state.value = s.copy(isLoading = true)
        scope.launch {
            val exclude = s.queue.map { repository.songKey(it) }.toHashSet()
            val extra = withContext(Dispatchers.IO) {
                runCatching { repository.station(seed, exclude) }.getOrDefault(emptyList())
            }
            radioFetchInFlight = false
            // User moved on (skipped / new queue) while we were fetching — abandon.
            if (gen != resolveGeneration) { _state.value = _state.value.copy(isLoading = false); return@launch }
            val cur = _state.value
            if (extra.isEmpty()) {
                _state.value = cur.copy(isLoading = false)
                player.pause()
                player.seekTo(0)
                return@launch
            }
            val startIndex = cur.queue.size
            val newQueue = cur.queue + extra
            val newOriginal = if (cur.shuffle) cur.originalQueue + extra else newQueue
            _state.value = cur.copy(queue = newQueue, originalQueue = newOriginal, index = startIndex, isLoading = false)
            playAtIndex(startIndex)
        }
    }

    /** Go back. Ports `prev()`: normal step back, wrap on repeat-all, else restart. */
    fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        when {
            s.index > 0 -> {
                val p = s.index - 1
                _state.value = s.copy(index = p)
                playAtIndex(p)
            }
            s.repeat == RepeatMode.ALL -> {
                val last = s.queue.lastIndex
                _state.value = s.copy(index = last)
                playAtIndex(last)
            }
            else -> player.seekTo(0)
        }
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0))
        _positionMs.value = positionMs
    }

    /** Relative seek by offset in milliseconds (positive forward, negative rewind). */
    fun seekRelative(deltaMs: Long) {
        val current = player.currentPosition
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (current + deltaMs).coerceIn(0L, duration)
        seekTo(target)
    }

    fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        _state.value = _state.value.copy(speed = speed)
    }

    fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        player.volume = v
        _state.value = _state.value.copy(volume = v)
    }

    /**
     * Transient volume fade (e.g. the sleep-timer fade-out). Scales [fraction] against the
     * user's chosen [PlayerUiState.volume] and writes only the player — NOT state — so the
     * user's volume setting is preserved and can be restored with [restoreVolume].
     */
    fun fadeVolume(fraction: Float) {
        player.volume = (_state.value.volume * fraction).coerceIn(0f, 1f)
    }

    /** Undo a [fadeVolume], returning the player to the user's chosen volume. */
    fun restoreVolume() {
        player.volume = _state.value.volume.coerceIn(0f, 1f)
    }

    /**
     * Cycles shuffle through 3 states matching Spotify:
     * OFF -> ON (Standard shuffle) -> SMART (Algorithmic recommendations woven in) -> OFF (Restores original queue).
     */
    fun toggleShuffle() {
        val s = _state.value
        val current = s.current
        when (s.shuffleMode) {
            ShuffleMode.OFF -> {
                // OFF -> Standard ON: Keep current track first, shuffle remainder.
                val base = s.queue
                val reordered = if (current != null) buildShuffled(base, base.indexOf(current).coerceAtLeast(0))
                else base.shuffled()
                _state.value = s.copy(
                    shuffleMode = ShuffleMode.ON,
                    originalQueue = base,
                    queue = reordered,
                    index = if (current != null) reordered.indexOf(current).coerceAtLeast(0) else 0,
                    smartInjectedTrackIds = emptySet(),
                )
            }
            ShuffleMode.ON -> {
                // ON -> SMART: Switch mode and inject personalized smart recommendations.
                _state.value = s.copy(shuffleMode = ShuffleMode.SMART)
                if (current != null) {
                    injectSmartRecommendations(current)
                }
            }
            ShuffleMode.SMART -> {
                // SMART -> OFF: Strip all smart-injected tracks and restore pure original order.
                val cleanOriginal = s.originalQueue.ifEmpty {
                    s.queue.filter { it.id !in s.smartInjectedTrackIds }
                }
                val newIndex = if (current != null) cleanOriginal.indexOf(current).coerceAtLeast(0) else s.index
                _state.value = s.copy(
                    shuffleMode = ShuffleMode.OFF,
                    queue = cleanOriginal,
                    index = newIndex,
                    smartInjectedTrackIds = emptySet(),
                )
            }
        }
    }

    /**
     * Fetches dynamic recommendations based on [seed] and seamlessly interweaves them
     * into the upcoming queue every 2 tracks.
     */
    private fun injectSmartRecommendations(seed: Track) {
        scope.launch {
            val queuedKeys = _state.value.queue.map { repository.songKey(it) }.toSet()
            val smartTracks = withContext(Dispatchers.IO) {
                runCatching { repository.station(seed, exclude = queuedKeys, limit = 8) }
                    .getOrDefault(emptyList())
            }
            if (smartTracks.isEmpty()) return@launch
            val s = _state.value
            if (s.shuffleMode != ShuffleMode.SMART) return@launch

            val currentIdx = s.index.coerceAtLeast(0)
            val played = s.queue.take(currentIdx + 1)
            val upcoming = s.queue.drop(currentIdx + 1)

            val mergedUpcoming = ArrayList<Track>()
            var uIdx = 0
            var sIdx = 0
            while (uIdx < upcoming.size || sIdx < smartTracks.size) {
                if (uIdx < upcoming.size) mergedUpcoming.add(upcoming[uIdx++])
                if (uIdx < upcoming.size) mergedUpcoming.add(upcoming[uIdx++])
                if (sIdx < smartTracks.size) mergedUpcoming.add(smartTracks[sIdx++])
            }

            val newQueue = played + mergedUpcoming
            val injectedIds = s.smartInjectedTrackIds + smartTracks.map { it.id }.toSet()
            _state.value = s.copy(
                queue = newQueue,
                smartInjectedTrackIds = injectedIds,
            )
            preloadNext()
        }
    }

    /** off → all → one → off. Ports `cycleRepeat`. */
    fun cycleRepeat() {
        val next = when (_state.value.repeat) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.value = _state.value.copy(repeat = next)
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(isAutoplayEnabled = enabled)
    }

    fun setCrossfadeSeconds(seconds: Int) {
        _state.value = _state.value.copy(crossfadeSeconds = seconds.coerceIn(0, 12))
    }

    /** Full teardown of playback (keeps user prefs: repeat/shuffle/speed/volume). */
    fun stop() {
        player.stop()
        player.clearMediaItems()
        _positionMs.value = 0
        _durationMs.value = 0
        _state.value = _state.value.copy(
            current = null,
            queue = emptyList(),
            originalQueue = emptyList(),
            index = -1,
            isPlaying = false,
            isLoading = false,
            isBuffering = false,
            errorMessage = null,
        )
    }

    fun release() {
        player.release()
    }

    // ---- Resolution chain (ports `_loadAndPlay` + `_resolveStreamUrl`) --------------

    private fun playAtIndex(index: Int, autoPlay: Boolean = true) {
        val s = _state.value
        val track = s.queue.getOrNull(index) ?: return
        val gen = ++resolveGeneration
        youtubeFallbackAttempted = false
        freshRetryAttempted = false
        downgradeAttempted = false

        _state.value = s.copy(current = track, index = index, isLoading = true, errorMessage = null)
        // Recently-played: pushed as the track becomes current, matching the Dart play
        // routine (dedup on id+source, newest-first, cap 20).
        history.push(track)
        stats.record(track)

        scope.launch {
            val url = resolveStreamUrl(track)
            if (gen != resolveGeneration) return@launch // stale — user moved on.

            if (url == null) {
                onResolveFailed(track)
                return@launch
            }

            consecutiveFailures = 0
            val item = MediaItemMapper.toMediaItem(track, url)
            player.setMediaItem(item)
            player.prepare()
            if (autoPlay) player.play()
            // This item is now the committed one — its player events are live from here.
            playingGeneration = gen
            _state.value = _state.value.copy(isLoading = false, errorMessage = null)
            preloadNext()
            prefetchUpcomingArtwork()
        }
    }

    /**
     * Resolution order ported from `_resolveStreamUrl`:
     *   1. downloaded local file        (TODO Stage 7 — downloads/offline store)
     *   2. Wi-Fi precache               (TODO Stage 7 — precache store)
     *   3. in-memory [streamCache]
     *   4. already-carried http(s) [Track.streamUrl]
     *   5. [MusicRepository.resolve]    (network; respects dataSaverMode)
     * Returns null when nothing yields a playable URL.
     */
    private suspend fun resolveStreamUrl(track: Track): String? = withContext(Dispatchers.IO) {
        val key = "${track.source}:${track.id}"

        // 1. Downloaded local file wins — fully offline playback. The existence check hits
        // disk / the ContentResolver (SAF content:// URIs), so it must run off the main
        // thread; the whole resolve is therefore confined to Dispatchers.IO.
        downloads.localAudioPath(track.id)?.let { return@withContext it }

        // On-device local music carries its content:// / file path directly in streamUrl.
        if (track.source == Track.SOURCE_LOCAL) {
            return@withContext track.streamUrl?.takeIf { it.isNotEmpty() }
        }

        cachedUrl(key)?.let { return@withContext it }

        val existing = track.streamUrl
        if (!existing.isNullOrEmpty() && existing.startsWith("http")) {
            cacheUrl(key, existing)
            return@withContext existing
        }

        // Offline and not downloaded/cached: don't hang on a network resolve that can't
        // succeed. Return null fast so the caller surfaces a clear offline message.
        if (isOffline) return@withContext null

        val resolved = runCatching {
            repository.resolve(track, dataSaver = settings.dataSaverMode)
        }.getOrNull()
        val url = resolved?.streamUrl
        if (!url.isNullOrEmpty()) {
            cacheUrl(key, url)
            url
        } else {
            null
        }
    }

    /** Unresolvable track: surface error, then auto-skip forward if there's somewhere to go. */
    private fun onResolveFailed(track: Track) {
        consecutiveFailures++
        val s = _state.value

        // Offline: a network track can't be resolved. Say so plainly and, rather than
        // walking the queue, jump to the next *downloaded* track if one exists.
        if (isOffline) {
            val nextLocal = (s.index + 1..s.queue.lastIndex)
                .firstOrNull { downloads.isDownloaded(s.queue[it].id) }
            if (nextLocal != null) {
                consecutiveFailures = 0
                playAtIndex(nextLocal)
            } else {
                consecutiveFailures = 0
                player.pause()
                _state.value = s.copy(
                    isLoading = false,
                    errorMessage = "You're offline. Only downloaded songs can play.",
                )
            }
            return
        }

        _state.value = s.copy(
            isLoading = false,
            errorMessage = "Couldn't play \"${track.title}\"",
        )
        if (shouldStopSkipping(s.queue.size)) {
            // A run of tracks failed — stop rather than blast linearly through the queue.
            consecutiveFailures = 0
            player.pause()
            _state.value = _state.value.copy(errorMessage = "Couldn't play the next tracks. Tap a song to try again.")
            return
        }
        if (s.index < s.queue.lastIndex || s.repeat == RepeatMode.ALL) next()
    }

    /**
     * Bound the auto-skip cascade. When resolution/playback fails, we advance to the next
     * track — but if several in a row fail we stop instead of walking the whole queue in
     * milliseconds (the visible "skipped every song" symptom). Cap at [MAX_AUTO_SKIPS], or
     * the queue length when it is shorter.
     */
    private fun shouldStopSkipping(queueSize: Int): Boolean {
        if (queueSize <= 0) return true
        return consecutiveFailures >= minOf(MAX_AUTO_SKIPS, queueSize)
    }

    /**
     * On a playback error for a non-YouTube track, try once to find the same song on
     * YouTube and swap in its stream. Ports the Dart "YouTube fallback on playback error".
     */
    private fun onPlaybackError() {
        val s = _state.value
        // Stale-event guard: an error from the outgoing item while a newer load is in
        // flight. The committed generation has moved on; ignore it so the tap-to-play of
        // the new song is not aborted and the queue is not walked linearly.
        if (resolveGeneration != playingGeneration) return
        // Ignore errors that arrive while a newly-tapped track is still resolving. The old
        // media item can throw as it is torn down, but `current` already points at the new
        // track — acting on that would skip the new song before it ever loads (and can
        // cascade through the queue). The in-flight resolve will set the correct item.
        if (s.isLoading) return
        val track = s.current ?: return

        // 0. Bitrate downgrade recovery: if the stream URL failed because 320kbps is not
        // available for this song on the CDN, step down to 160kbps (or 96kbps) before giving up.
        val currentUrl = player.currentMediaItem?.localConfiguration?.uri?.toString()
        val downgraded = currentUrl?.let { com.nandu.harmonix.data.source.SaavnDes.downgradeBitrate(it) }
        if (downgraded != null && !downgradeAttempted) {
            downgradeAttempted = true
            val gen = resolveGeneration
            val key = "${track.source}:${track.id}"
            cacheUrl(key, downgraded)
            player.setMediaItem(MediaItemMapper.toMediaItem(track, downgraded))
            player.prepare()
            player.play()
            playingGeneration = gen
            return
        }

        // First recovery: the cached/pre-warmed stream URL has almost certainly expired.
        // Drop it, re-resolve the SAME song fresh, and reload it before advancing. This is
        // what makes a song actually play instead of skipping on a stale-URL error.
        if (!freshRetryAttempted) {
            freshRetryAttempted = true
            val gen = resolveGeneration
            val key = "${track.source}:${track.id}"
            streamCache.remove(key)
            repository.invalidateStreamCache(track)
            _state.value = s.copy(isLoading = true, errorMessage = null)
            scope.launch {
                val fresh = withContext(Dispatchers.IO) {
                    runCatching { repository.resolve(track.copy(streamUrl = null), dataSaver = true) }.getOrNull()
                }
                if (gen != resolveGeneration) return@launch
                val url = fresh?.streamUrl
                if (!url.isNullOrEmpty() && url.startsWith("http")) {
                    cacheUrl(key, url)
                    player.setMediaItem(MediaItemMapper.toMediaItem(track, url))
                    player.prepare()
                    player.play()
                    playingGeneration = gen
                    _state.value = _state.value.copy(isLoading = false, errorMessage = null)
                } else {
                    // Fresh resolve failed too — fall through to fallback/advance.
                    _state.value = _state.value.copy(isLoading = false)
                    onPlaybackError()
                }
            }
            return
        }

        if (track.source != Track.SOURCE_YOUTUBE && !youtubeFallbackAttempted) {
            youtubeFallbackAttempted = true
            val gen = resolveGeneration
            scope.launch {
                val alt = withContext(Dispatchers.IO) {
                    runCatching { youtubeFallback.searchAndResolve("${track.title} ${track.artist}", track) }
                        .getOrNull()
                }
                if (gen != resolveGeneration) return@launch
                val url = alt?.streamUrl
                if (alt != null && !url.isNullOrEmpty()) {
                    cacheUrl("${alt.source}:${alt.id}", url)
                    // Reflect the swapped-in YouTube track as the current item.
                    val cur = _state.value
                    val newQueue = cur.queue.toMutableList()
                    if (cur.index in newQueue.indices) newQueue[cur.index] = alt
                    _state.value = cur.copy(queue = newQueue, current = alt, errorMessage = null)
                    player.setMediaItem(MediaItemMapper.toMediaItem(alt, url))
                    player.prepare()
                    player.play()
                } else {
                    failCurrentAndAdvance(track)
                }
            }
        } else {
            failCurrentAndAdvance(track)
        }
    }

    private fun failCurrentAndAdvance(track: Track) {
        consecutiveFailures++
        val s = _state.value
        _state.value = s.copy(isLoading = false, errorMessage = "Couldn't play \"${track.title}\"")
        // Same bounded guard as onResolveFailed: never let a run of unplayable tracks skip
        // linearly through the whole queue.
        if (shouldStopSkipping(s.queue.size)) {
            consecutiveFailures = 0
            player.pause()
            _state.value = _state.value.copy(errorMessage = "Couldn't play the next tracks. Tap a song to try again.")
            return
        }
        // Skip a failed track within the existing queue regardless of autoplay (autoplay
        // only governs continuing PAST the end of the queue, handled in next()).
        if (s.index < s.queue.lastIndex || s.repeat == RepeatMode.ALL) next()
    }

    /**
     * Warm the covers of the next few queued tracks into Coil's caches so artwork on Now
     * Playing / the queue appears instantly on skip rather than fetching on display — a
     * perceived-speed win with no extra hot-path network (Coil dedups against its memory/
     * disk cache). Fire-and-forget; failures are irrelevant.
     */
    private fun prefetchUpcomingArtwork() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val end = minOf(s.index + ARTWORK_PREFETCH_AHEAD, s.queue.lastIndex)
        for (i in (s.index + 1)..end) {
            val url = s.queue[i].imageUrl?.takeIf { it.isNotBlank() } ?: continue
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
        }
    }

    /** Warm the next track's stream URL and pre-buffer into ExoPlayer for true 0ms gapless playback. */
    private fun preloadNext() {
        // Honour the "Gapless Preloading" setting — skip warming the next stream when off.
        if (!settings.gaplessPlayback) return
        val s = _state.value
        val nextIndex = when {
            s.index < s.queue.lastIndex -> s.index + 1
            s.repeat == RepeatMode.ALL && s.queue.isNotEmpty() -> 0
            else -> return
        }
        val next = s.queue.getOrNull(nextIndex) ?: return
        scope.launch {
            val url = runCatching { resolveStreamUrl(next) }.getOrNull()
            if (url != null && _state.value.index == s.index) {
                // Pre-buffer next song in ExoPlayer's playlist for instantaneous gapless transition
                withContext(Dispatchers.Main.immediate) {
                    val nextItem = MediaItemMapper.toMediaItem(next, url)
                    while (player.mediaItemCount > 1) {
                        player.removeMediaItem(1)
                    }
                    player.addMediaItem(nextItem)
                }
            }
        }
    }

    // ---- Completion / position ------------------------------------------------------

    /** repeat-one restarts; otherwise advance. Ports `_onComplete`. */
    private fun onTrackComplete() {
        // Stale-event guard: a newer load has started (user tapped another song), so this
        // STATE_ENDED belongs to the outgoing item being torn down. Acting on it would
        // skip the incoming track — and cascade through the queue.
        if (resolveGeneration != playingGeneration) return
        // A newly-tapped track is still resolving: the STATE_ENDED here belongs to the
        // outgoing item, not the incoming one. Advancing now would skip the new track.
        if (_state.value.isLoading) return
        // Notify the sleep timer's end-of-track mode before advancing.
        _trackCompletions.tryEmit(Unit)
        _state.value.current?.let { scrobbler.scrobble(it) }
        if (_state.value.repeat == RepeatMode.ONE) {
            player.seekTo(0)
            player.play()
        } else {
            next()
        }
    }

    private fun startPositionLoop() {
        scope.launch {
            while (isActive) {
                if (player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0)
                    _positionMs.value = pos
                    val d = player.duration
                    if (d != C.TIME_UNSET && d > 0) _durationMs.value = d
                    applyCrossfadeEnvelope(pos, d)
                }
                kotlinx.coroutines.delay(CROSSFADE_TICK_MS)
            }
        }
    }

    /**
     * Volume envelope that makes the "Crossfade" setting audible: ramp the incoming
     * track up over its first [PlayerUiState.crossfadeSeconds] seconds and the outgoing
     * track down over its last [PlayerUiState.crossfadeSeconds] (only when another track
     * follows). This is a single-player fade transition, not a true overlapping crossfade
     * (that needs a swappable session player) — but it removes the abrupt cut and honours
     * the setting. Stateless: the target is recomputed from position each tick, so a
     * pause/seek/volume change self-corrects on the next tick. Fades toward the user's
     * chosen [state.volume], never a hardcoded full scale.
     */
    private fun applyCrossfadeEnvelope(pos: Long, duration: Long) {
        val s = _state.value
        val userVol = s.volume
        val xfadeMs = s.crossfadeSeconds * 1000L
        val target: Float = if (xfadeMs <= 0L) {
            userVol
        } else {
            val fadeIn = if (pos < xfadeMs) (pos.toFloat() / xfadeMs) else 1f
            val willContinue = s.hasNext || s.repeat == RepeatMode.ONE
            val fadeOut = if (willContinue && duration > 0L) {
                val remaining = duration - pos
                if (remaining in 0L..xfadeMs) (remaining.toFloat() / xfadeMs) else 1f
            } else 1f
            userVol * minOf(fadeIn, fadeOut)
        }
        if (kotlin.math.abs(player.volume - target) > 0.001f) player.volume = target
    }

    // ---- Helpers --------------------------------------------------------------------

    private companion object {
        /** Max tracks to auto-skip in a row on failure before stopping (anti-cascade). */
        const val MAX_AUTO_SKIPS = 3

        /** How long a resolved stream URL is trusted before we re-resolve (signed URLs expire). */
        const val STREAM_URL_TTL_MS = 25L * 60 * 1000

        /** How many upcoming covers to warm into Coil on each track commit. */
        const val ARTWORK_PREFETCH_AHEAD = 3

        /** Position-loop tick; also drives the crossfade volume envelope, so kept smooth. */
        const val CROSSFADE_TICK_MS = 250L
    }

    /** Put [keepFirstIndex] first, shuffle the rest. Used by shuffle-on and playQueue. */
    private fun buildShuffled(tracks: List<Track>, keepFirstIndex: Int): List<Track> {
        if (tracks.isEmpty()) return tracks
        val first = tracks[keepFirstIndex.coerceIn(0, tracks.lastIndex)]
        val rest = tracks.toMutableList().apply { removeAt(keepFirstIndex.coerceIn(0, tracks.lastIndex)) }
        rest.shuffle()
        return listOf(first) + rest
    }
}
