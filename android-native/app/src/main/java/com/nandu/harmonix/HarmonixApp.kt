package com.nandu.harmonix

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import dagger.hilt.android.HiltAndroidApp

/** Application entry point. Hilt root + playback notification channel setup. */
@HiltAndroidApp
class HarmonixApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createPlaybackChannel()
    }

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
