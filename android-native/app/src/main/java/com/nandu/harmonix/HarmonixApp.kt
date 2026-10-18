package com.nandu.harmonix

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point. Hilt root + playback notification channel + the app-wide Coil
 * [ImageLoader]. Album covers repeat heavily across shelves and lists, so the loader is
 * tuned for fast, sticky caching: a large in-memory cache for instant re-display while
 * scrolling, a big on-disk cache that survives restarts, and — crucially —
 * [CachePolicy] that ignores server cache headers (many cover CDNs send `no-cache`, which
 * would otherwise force a re-download every time and make Discover feel slow).
 */
@HiltAndroidApp
class HarmonixApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        com.nandu.harmonix.data.security.SecurityGuard.verifyEnvironment(this)
        createPlaybackChannel()
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.30) // ~30% of app RAM for decoded covers.
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(512L * 1024 * 1024) // 512 MB of covers on disk.
                .build()
        }
        // Cover CDNs often send no-cache; ignore that so a cover is fetched once, ever.
        .respectCacheHeaders(false)
        .crossfade(true)
        .build()

    /**
     * Public, lock-screen-visible playback channel. Mirrors the channel created in
     * the old Flutter `MainActivity.onCreate` (id "com.nandu.harmonix.audio").
     * Media3's MediaSessionService (Stage 3) will post its notification here.
     */
    private fun createPlaybackChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            PLAYBACK_CHANNEL_ID,
            getString(R.string.notification_channel_playback),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_playback_desc)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
            ?.createNotificationChannel(channel)
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "com.nandu.harmonix.audio"
    }
}
