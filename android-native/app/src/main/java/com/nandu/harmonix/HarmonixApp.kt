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
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.json.JSONArray
import org.json.JSONObject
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
        initializeFirebaseMessaging()
        installLocalCrashQueue()
        createPlaybackChannel()
    }

    private fun installLocalCrashQueue() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val prefs = getSharedPreferences("harmonix_support", Context.MODE_PRIVATE)
                val queued = runCatching { JSONArray(prefs.getString("queued_crash_reports", "[]")) }.getOrDefault(JSONArray())
                queued.put(JSONObject()
                    .put("component", thread.name.take(120))
                    .put("message", error.javaClass.simpleName.take(120))
                    .put("appVersion", BuildConfig.VERSION_NAME)
                    .put("os", "Android ${Build.VERSION.SDK_INT}"))
                val bounded = JSONArray()
                for (index in maxOf(0, queued.length() - 5) until queued.length()) bounded.put(queued.getJSONObject(index))
                prefs.edit().putString("queued_crash_reports", bounded.toString()).apply()
            }
            if (previous != null) previous.uncaughtException(thread, error)
            else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    private fun initializeFirebaseMessaging() {
        val configured = listOf(
            BuildConfig.FCM_APPLICATION_ID,
            BuildConfig.FCM_API_KEY,
            BuildConfig.FCM_PROJECT_ID,
            BuildConfig.FCM_SENDER_ID,
        ).all(String::isNotBlank)
        if (!configured || FirebaseApp.getApps(this).isNotEmpty()) return
        val options = FirebaseOptions.Builder()
            .setApplicationId(BuildConfig.FCM_APPLICATION_ID)
            .setApiKey(BuildConfig.FCM_API_KEY)
            .setProjectId(BuildConfig.FCM_PROJECT_ID)
            .setGcmSenderId(BuildConfig.FCM_SENDER_ID)
            .build()
        FirebaseApp.initializeApp(this, options)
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
