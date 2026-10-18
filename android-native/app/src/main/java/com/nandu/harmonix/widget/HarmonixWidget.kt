package com.nandu.harmonix.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.nandu.harmonix.MainActivity
import com.nandu.harmonix.R
import com.nandu.harmonix.data.model.Lyrics
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.LyricsService
import com.nandu.harmonix.playback.PlaybackManager
import com.nandu.harmonix.playback.PlayerUiState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Responsive home-screen "Now Playing & Live Lyrics" widget.
 *
 * Automatically adapts layout and content according to its size and shape:
 * - Compact (2x1 / narrow): Album art, Title, Artist, Play/Pause.
 * - Standard (4x1 / horizontal bar): Album art, Title, Artist, Previous, Play/Pause, Next.
 * - Expanded "Long Wing" (4x2 / 5x2 / 4x3): Full player on left wing + Real-time Live Lyrics card
 *   on right wing displaying the currently sung synchronized lyric line and upcoming line.
 * - Tall (2x2 / 3x2 / 2x3): Top player with full media controls + Bottom Live Lyrics card.
 *
 * Tapping the Live Lyrics card opens the full-screen synchronized Lyrics screen directly.
 * Tapping the album art or track titles opens the Now Playing screen.
 * Media control taps broadcast directly to this provider to control playback.
 */
@AndroidEntryPoint
class HarmonixWidget : AppWidgetProvider() {

    @Inject lateinit var playbackManager: PlaybackManager
    @Inject lateinit var lyricsService: LyricsService

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val state = playbackManager.state.value
        pushState(context, state, ids)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, mgr, appWidgetId, newOptions)
        val state = playbackManager.state.value
        pushState(context, state, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE -> playbackManager.togglePlay()
            ACTION_NEXT -> playbackManager.next()
            ACTION_PREV -> playbackManager.previous()
            else -> return
        }
        pushState(context, playbackManager.state.value)
    }

    private fun pushState(context: Context, state: PlayerUiState, specificIds: IntArray? = null) {
        scope.launch { render(context, state, specificIds) }
    }

    private suspend fun render(context: Context, state: PlayerUiState, specificIds: IntArray? = null) {
        val track = state.current
        val isPlaying = state.isPlaying
        var lyrics = currentLyrics

        // If lyrics are not cached for current track, kick off an async fetch
        if (track != null && (lyrics == null || currentLyricsTrackId != track.id)) {
            currentLyricsTrackId = track.id
            scope.launch(Dispatchers.IO) {
                val fetched = runCatching {
                    lyricsService.fetch(track.artist, track.title, track.album)
                }.getOrNull()
                setTrackLyrics(track.id, fetched)
                withContext(Dispatchers.Main) {
                    requestUpdate(context)
                }
            }
        }

        val pos = playbackManager.positionMs.value
        val (curLine, nextLine) = extractLyricsDisplay(context, track, lyrics, pos)

        // Decode album art as software bitmap (required for RemoteViews) with rounded corners
        val bitmap = track?.imageUrl?.let { loadArt(context, it) }

        val openApp = openAppIntent(context)
        val openLyrics = openLyricsIntent(context)
        val prevIntent = command(context, ACTION_PREV)
        val playPauseIntent = command(context, ACTION_PLAY_PAUSE)
        val nextIntent = command(context, ACTION_NEXT)

        // Build responsive layouts for all size buckets
        val compactViews = buildCompactViews(context, track, isPlaying, bitmap, openApp, playPauseIntent)
        val standardViews = buildStandardViews(context, track, isPlaying, bitmap, openApp, prevIntent, playPauseIntent, nextIntent)
        val expandedViews = buildExpandedViews(context, track, isPlaying, bitmap, curLine, nextLine, openApp, openLyrics, prevIntent, playPauseIntent, nextIntent)
        val tallViews = buildTallViews(context, track, isPlaying, bitmap, curLine, nextLine, openApp, openLyrics, prevIntent, playPauseIntent, nextIntent)

        val mgr = AppWidgetManager.getInstance(context)
        val ids = specificIds ?: mgr.getAppWidgetIds(ComponentName(context, HarmonixWidget::class.java))
        if (ids.isEmpty()) return

        for (id in ids) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val viewsMap = mapOf(
                    SizeF(120f, 50f) to compactViews,
                    SizeF(240f, 50f) to standardViews,
                    SizeF(120f, 100f) to tallViews,
                    SizeF(250f, 100f) to expandedViews,
                )
                mgr.updateAppWidget(id, RemoteViews(viewsMap))
            } else {
                val options = mgr.getAppWidgetOptions(id)
                val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                val chosenViews = when {
                    minW >= 250 && minH >= 100 -> expandedViews
                    minH >= 100 -> tallViews
                    minW >= 240 -> standardViews
                    else -> compactViews
                }
                mgr.updateAppWidget(id, chosenViews)
            }
        }
    }

    private fun extractLyricsDisplay(
        context: Context,
        track: Track?,
        lyrics: Lyrics?,
        posMs: Long,
    ): Pair<String, String> {
        if (track == null) {
            return context.getString(R.string.widget_nothing_playing) to context.getString(R.string.widget_tap_to_open)
        }
        if (lyrics == null || lyrics.lines.isEmpty()) {
            return context.getString(R.string.widget_lyrics_tap_to_view) to ""
        }
        return if (lyrics.synced) {
            val idx = lyrics.indexAt(posMs)
            if (idx >= 0 && idx < lyrics.lines.size) {
                val cur = lyrics.lines[idx].text
                val nxt = lyrics.lines.getOrNull(idx + 1)?.text ?: ""
                cur to nxt
            } else {
                val first = lyrics.lines.firstOrNull()?.text ?: context.getString(R.string.widget_lyrics_instrumental)
                val second = lyrics.lines.getOrNull(1)?.text ?: ""
                first to second
            }
        } else {
            val first = lyrics.lines.firstOrNull()?.text ?: context.getString(R.string.widget_lyrics_tap_to_view)
            val second = lyrics.lines.getOrNull(1)?.text ?: ""
            first to second
        }
    }

    private fun buildCompactViews(
        context: Context,
        track: Track?,
        isPlaying: Boolean,
        bitmap: Bitmap?,
        openApp: PendingIntent,
        playPause: PendingIntent,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_now_playing_compact)
        views.setTextViewText(R.id.widget_title, track?.title ?: context.getString(R.string.widget_nothing_playing))
        views.setTextViewText(R.id.widget_artist, track?.artist ?: context.getString(R.string.widget_tap_to_open))
        views.setImageViewResource(
            R.id.widget_playpause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        if (bitmap != null) {
            views.setImageViewBitmap(R.id.widget_art, bitmap)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_harmonix_symbol)
        }
        views.setOnClickPendingIntent(R.id.widget_art, openApp)
        views.setOnClickPendingIntent(R.id.widget_title, openApp)
        views.setOnClickPendingIntent(R.id.widget_artist, openApp)
        views.setOnClickPendingIntent(R.id.widget_playpause, playPause)
        return views
    }

    private fun buildStandardViews(
        context: Context,
        track: Track?,
        isPlaying: Boolean,
        bitmap: Bitmap?,
        openApp: PendingIntent,
        prev: PendingIntent,
        playPause: PendingIntent,
        next: PendingIntent,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_now_playing_standard)
        views.setTextViewText(R.id.widget_title, track?.title ?: context.getString(R.string.widget_nothing_playing))
        views.setTextViewText(R.id.widget_artist, track?.artist ?: context.getString(R.string.widget_tap_to_open))
        views.setImageViewResource(
            R.id.widget_playpause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        if (bitmap != null) {
            views.setImageViewBitmap(R.id.widget_art, bitmap)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_harmonix_symbol)
        }
        views.setOnClickPendingIntent(R.id.widget_art, openApp)
        views.setOnClickPendingIntent(R.id.widget_title, openApp)
        views.setOnClickPendingIntent(R.id.widget_artist, openApp)
        views.setOnClickPendingIntent(R.id.widget_prev, prev)
        views.setOnClickPendingIntent(R.id.widget_playpause, playPause)
        views.setOnClickPendingIntent(R.id.widget_next, next)
        return views
    }

    private fun buildExpandedViews(
        context: Context,
        track: Track?,
        isPlaying: Boolean,
        bitmap: Bitmap?,
        curLine: String,
        nextLine: String,
        openApp: PendingIntent,
        openLyrics: PendingIntent,
        prev: PendingIntent,
        playPause: PendingIntent,
        next: PendingIntent,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_now_playing_expanded)
        views.setTextViewText(R.id.widget_title, track?.title ?: context.getString(R.string.widget_nothing_playing))
        views.setTextViewText(R.id.widget_artist, track?.artist ?: context.getString(R.string.widget_tap_to_open))
        views.setImageViewResource(
            R.id.widget_playpause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        if (bitmap != null) {
            views.setImageViewBitmap(R.id.widget_art, bitmap)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_harmonix_symbol)
        }

        views.setTextViewText(R.id.widget_lyric_current, curLine)
        if (nextLine.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_lyric_next, View.VISIBLE)
            views.setTextViewText(R.id.widget_lyric_next, nextLine)
        } else {
            views.setViewVisibility(R.id.widget_lyric_next, View.GONE)
        }

        views.setOnClickPendingIntent(R.id.widget_art, openApp)
        views.setOnClickPendingIntent(R.id.widget_title, openApp)
        views.setOnClickPendingIntent(R.id.widget_artist, openApp)
        views.setOnClickPendingIntent(R.id.widget_prev, prev)
        views.setOnClickPendingIntent(R.id.widget_playpause, playPause)
        views.setOnClickPendingIntent(R.id.widget_next, next)

        views.setOnClickPendingIntent(R.id.widget_lyrics_container, openLyrics)
        views.setOnClickPendingIntent(R.id.widget_lyric_current, openLyrics)
        views.setOnClickPendingIntent(R.id.widget_lyric_next, openLyrics)
        return views
    }

    private fun buildTallViews(
        context: Context,
        track: Track?,
        isPlaying: Boolean,
        bitmap: Bitmap?,
        curLine: String,
        nextLine: String,
        openApp: PendingIntent,
        openLyrics: PendingIntent,
        prev: PendingIntent,
        playPause: PendingIntent,
        next: PendingIntent,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_now_playing_tall)
        views.setTextViewText(R.id.widget_title, track?.title ?: context.getString(R.string.widget_nothing_playing))
        views.setTextViewText(R.id.widget_artist, track?.artist ?: context.getString(R.string.widget_tap_to_open))
        views.setImageViewResource(
            R.id.widget_playpause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        if (bitmap != null) {
            views.setImageViewBitmap(R.id.widget_art, bitmap)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_harmonix_symbol)
        }

        views.setTextViewText(R.id.widget_lyric_current, curLine)
        if (nextLine.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_lyric_next, View.VISIBLE)
            views.setTextViewText(R.id.widget_lyric_next, nextLine)
        } else {
            views.setViewVisibility(R.id.widget_lyric_next, View.GONE)
        }

        views.setOnClickPendingIntent(R.id.widget_art, openApp)
        views.setOnClickPendingIntent(R.id.widget_title, openApp)
        views.setOnClickPendingIntent(R.id.widget_artist, openApp)
        views.setOnClickPendingIntent(R.id.widget_prev, prev)
        views.setOnClickPendingIntent(R.id.widget_playpause, playPause)
        views.setOnClickPendingIntent(R.id.widget_next, next)

        views.setOnClickPendingIntent(R.id.widget_lyrics_container, openLyrics)
        views.setOnClickPendingIntent(R.id.widget_lyric_current, openLyrics)
        views.setOnClickPendingIntent(R.id.widget_lyric_next, openLyrics)
        return views
    }

    private suspend fun loadArt(context: Context, url: String): Bitmap? = runCatching {
        val request = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .size(256)
            .build()
        val result = context.imageLoader.execute(request).drawable ?: return null
        val original = result.toBitmap()
        roundBitmap(original, 24f)
    }.getOrNull()

    private fun roundBitmap(bitmap: Bitmap, radiusPx: Float): Bitmap {
        val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        paint.shader = shader
        val rect = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
        return output
    }

    private fun command(context: Context, action: String): PendingIntent {
        val intent = Intent(context, HarmonixWidget::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, action.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openLyricsIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_LYRICS, true)
        return PendingIntent.getActivity(
            context, 1, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        private const val ACTION_PLAY_PAUSE = "com.nandu.harmonix.widget.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.nandu.harmonix.widget.NEXT"
        private const val ACTION_PREV = "com.nandu.harmonix.widget.PREV"

        @Volatile private var currentLyricsTrackId: String? = null
        @Volatile private var currentLyrics: Lyrics? = null
        @Volatile private var lastRenderedLyricIndex: Int = -1

        /** Sets or caches the current track's fetched lyrics. */
        fun setTrackLyrics(trackId: String?, lyrics: Lyrics?) {
            currentLyricsTrackId = trackId
            currentLyrics = lyrics
            lastRenderedLyricIndex = -1
        }

        /**
         * Called by [PlaybackService] on each position tick while playing.
         * Only triggers a widget refresh when the active lyric line index changes.
         */
        fun onPlaybackPosition(context: Context, positionMs: Long) {
            val lyrics = currentLyrics ?: return
            if (!lyrics.synced || lyrics.lines.isEmpty()) return
            val idx = lyrics.indexAt(positionMs)
            if (idx != lastRenderedLyricIndex) {
                lastRenderedLyricIndex = idx
                requestUpdate(context)
            }
        }

        /** Called by [PlaybackService] on state change to refresh live widgets. */
        fun requestUpdate(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, HarmonixWidget::class.java))
            if (ids.isEmpty()) return
            val intent = Intent(context, HarmonixWidget::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            context.sendBroadcast(intent)
        }
    }
}
