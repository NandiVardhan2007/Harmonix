package com.nandu.harmonix.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.OnlinePlaylist
import com.nandu.harmonix.data.model.Track
import java.net.URLEncoder

/** Shares descriptive text directly; no Harmonix web service is required. */
object Share {
    private val junkKeywords = listOf(
        "calc", "calculator", "convert", "unit", "deskclock", "clock",
        "calendar", "compass", "weather", "recorder", "mishare", "lens",
        "scanner", "tools",
    )

    private fun enc(text: String): String = runCatching {
        URLEncoder.encode(text, "UTF-8")
    }.getOrDefault(text)

    fun getTrackShareText(track: Track): String = buildString {
        append('"').append(track.title).append('"')
        if (track.artist.isNotBlank()) append(" — ").append(track.artist)
        append("\nShared from Harmonix")
    }

    fun openCustomChooser(context: Context, text: String, title: String = "Share") {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val excluded = context.packageManager.queryIntentActivities(sendIntent, 0)
            .mapNotNull { info ->
                val activity = info.activityInfo
                if (junkKeywords.any { activity.packageName.contains(it, true) || activity.name.contains(it, true) }) {
                    ComponentName(activity.packageName, activity.name)
                } else null
            }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && excluded.isNotEmpty()) {
                putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, excluded.toTypedArray())
            }
        }
        runCatching { context.startActivity(chooser) }
    }

    private fun shareToPackage(context: Context, packageName: String, text: String): Boolean =
        runCatching {
            context.startActivity(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(packageName)
                putExtra(Intent.EXTRA_TEXT, text)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            true
        }.getOrDefault(false)

    fun shareToWhatsApp(context: Context, text: String): Boolean =
        shareToPackage(context, "com.whatsapp", text) || runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?text=${enc(text)}")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            true
        }.getOrDefault(false)

    fun shareToTelegram(context: Context, text: String): Boolean =
        shareToPackage(context, "org.telegram.messenger", text) || runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/share/url?text=${enc(text)}")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            true
        }.getOrDefault(false)

    fun shareToInstagram(context: Context, text: String): Boolean =
        shareToPackage(context, "com.instagram.android", text)

    fun shareToTwitter(context: Context, text: String): Boolean =
        shareToPackage(context, "com.twitter.android", text) || runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://twitter.com/intent/tweet?text=${enc(text)}")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            true
        }.getOrDefault(false)

    fun shareToSms(context: Context, text: String): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:")).apply {
            putExtra("sms_body", text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
        true
    }.getOrDefault(false)

    fun copyTextToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Harmonix share", text))
    }

    fun track(context: Context, track: Track) =
        openCustomChooser(context, getTrackShareText(track), "Share \"${track.title}\"")

    fun playlist(context: Context, id: String, title: String) =
        openCustomChooser(context, "Playlist: $title\nShared from Harmonix", "Share playlist \"$title\"")

    fun playlist(context: Context, playlist: OnlinePlaylist) =
        playlist(context, playlist.id, playlist.title)

    fun album(context: Context, id: String, title: String, artist: String = "") {
        val text = buildString {
            append("Album: ").append(title)
            if (artist.isNotBlank()) append(" — ").append(artist)
            append("\nShared from Harmonix")
        }
        openCustomChooser(context, text, "Share album \"$title\"")
    }

    fun album(context: Context, album: MovieAlbum) {
        val artist = album.musicDirector?.ifBlank { album.year.orEmpty() } ?: album.year.orEmpty()
        album(context, album.id, album.title, artist)
    }

    fun artist(context: Context, artistName: String) =
        openCustomChooser(context, "Music by $artistName\nShared from Harmonix", "Share artist $artistName")
}
