package com.nandu.harmonix.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.nandu.harmonix.MainActivity
import com.nandu.harmonix.R
import com.nandu.harmonix.playback.PlaybackManager
import com.nandu.harmonix.playback.PlayerUiState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Home-screen "Now Playing" widget. Mirrors what a Spotify-style player offers on the
 * launcher: current cover + title/artist and prev/play-pause/next controls, all routed
 * through the singleton [PlaybackManager] (the same brain the notification uses).
 *
 * State is pushed live by [PlaybackService] collecting [PlaybackManager.state]; this
 * provider also refreshes itself on the framework's [onUpdate] and after each button tap.
 * Album art is decoded off the main thread via the app's shared Coil loader into a
 * software bitmap (RemoteViews cannot render hardware bitmaps).
 */
@AndroidEntryPoint
class HarmonixWidget : AppWidgetProvider() {

    @Inject lateinit var playbackManager: PlaybackManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        pushState(context, playbackManager.state.value)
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

    private fun pushState(context: Context, state: PlayerUiState) {
        scope.launch { render(context, state) }
    }

    private suspend fun render(context: Context, state: PlayerUiState) {
        val track = state.current
        val views = RemoteViews(context.packageName, R.layout.widget_now_playing)

        views.setTextViewText(
            R.id.widget_title,
            track?.title ?: context.getString(R.string.widget_nothing_playing),
        )
        views.setTextViewText(
            R.id.widget_artist,
            track?.artist ?: context.getString(R.string.widget_tap_to_open),
        )
        views.setImageViewResource(
            R.id.widget_playpause,
            if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )

        // Album art (software bitmap required for RemoteViews); placeholder otherwise.
        val bitmap = track?.imageUrl?.let { loadArt(context, it) }
        if (bitmap != null) {
            views.setImageViewBitmap(R.id.widget_art, bitmap)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_harmonix_symbol)
        }

        views.setOnClickPendingIntent(R.id.widget_prev, command(context, ACTION_PREV))
        views.setOnClickPendingIntent(R.id.widget_playpause, command(context, ACTION_PLAY_PAUSE))
        views.setOnClickPendingIntent(R.id.widget_next, command(context, ACTION_NEXT))
        val open = openAppIntent(context)
        views.setOnClickPendingIntent(R.id.widget_art, open)
        views.setOnClickPendingIntent(R.id.widget_title, open)
        views.setOnClickPendingIntent(R.id.widget_artist, open)

        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, HarmonixWidget::class.java))
        if (ids.isNotEmpty()) mgr.updateAppWidget(ids, views)
    }

    private suspend fun loadArt(context: Context, url: String): Bitmap? = runCatching {
        val request = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .size(256)
            .build()
        val result = context.imageLoader.execute(request).drawable ?: return null
        result.toBitmap()
    }.getOrNull()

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

    companion object {
        private const val ACTION_PLAY_PAUSE = "com.nandu.harmonix.widget.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.nandu.harmonix.widget.NEXT"
        private const val ACTION_PREV = "com.nandu.harmonix.widget.PREV"

        /** Called by [PlaybackService] on every state change to refresh live widgets. */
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
