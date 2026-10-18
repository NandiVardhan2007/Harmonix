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

/**
 * Universal Link Sharing for Harmonix.
 *
 * Generates rich HTTPS share links pointing to the Harmonix backend OpenGraph service.
 * Filters out incompatible/system junk targets (like calculators, unit converters, clocks)
 * when opening the system share sheet, and provides 1-tap direct sharing to social apps.
 */
object Share {

    private const val BASE_SHARE_URL = "https://harmonix-backend-uvh9.onrender.com/share"

    private val JUNK_KEYWORDS = listOf(
        "calc", "calculator", "convert", "unit", "deskclock", "clock",
        "calendar", "compass", "weather", "recorder", "mishare", "lens",
        "scanner", "tools",
    )

    private fun enc(s: String): String = runCatching {
        URLEncoder.encode(s, "UTF-8")
    }.getOrDefault(s)

    fun getTrackShareUrl(track: Track): String {
        return if (track.source == Track.SOURCE_SAAVN && track.id.isNotBlank() && !track.id.startsWith("http")) {
            // Clean, short Spotify-style URL
            "https://harmonix-backend-uvh9.onrender.com/track/${enc(track.id)}"
        } else {
            // Concise query parameters without huge encoded CDN image URLs
            val query = buildString {
                append("id=").append(enc(track.id))
                append("&title=").append(enc(track.title))
                if (track.artist.isNotBlank()) append("&artist=").append(enc(track.artist))
                if (track.source != Track.SOURCE_SAAVN) append("&source=").append(enc(track.source))
            }
            "https://harmonix-backend-uvh9.onrender.com/track?$query"
        }
    }

    fun getTrackShareText(track: Track): String {
        val webUrl = getTrackShareUrl(track)
        return buildString {
            append("🎵 Listen to \"").append(track.title).append("\"")
            if (track.artist.isNotBlank()) append(" by ").append(track.artist)
            append(" on Harmonix:\n").append(webUrl)
        }
    }

    /**
     * Launch filtered system share chooser that excludes non-compatible apps like calculators.
     */
    fun openCustomChooser(context: Context, text: String, title: String = "Share song") {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }

        val excluded = mutableListOf<ComponentName>()
        val pm = context.packageManager
        val resolved = runCatching { pm.queryIntentActivities(sendIntent, 0) }.getOrDefault(emptyList())

        for (info in resolved) {
            val pkg = info.activityInfo.packageName.lowercase()
            val cls = info.activityInfo.name.lowercase()
            if (JUNK_KEYWORDS.any { pkg.contains(it) || cls.contains(it) }) {
                excluded.add(ComponentName(info.activityInfo.packageName, info.activityInfo.name))
            }
        }

        val chooser = Intent.createChooser(sendIntent, title).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && excluded.isNotEmpty()) {
                putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, excluded.toTypedArray())
            }
        }
        try {
            context.startActivity(chooser)
        } catch (_: Exception) {}
    }

    fun shareToWhatsApp(context: Context, text: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_TEXT, text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            // Fallback to web WhatsApp URL if app is not installed
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://api.whatsapp.com/send?text=${enc(text)}"),
            ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            runCatching { context.startActivity(webIntent); true }.getOrDefault(false)
        }
    }

    fun shareToTelegram(context: Context, text: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("org.telegram.messenger")
            putExtra(Intent.EXTRA_TEXT, text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://t.me/share/url?url=&text=${enc(text)}"),
            ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            runCatching { context.startActivity(webIntent); true }.getOrDefault(false)
        }
    }

    fun shareToInstagram(context: Context, text: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.instagram.android")
            putExtra(Intent.EXTRA_TEXT, text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareToTwitter(context: Context, text: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.twitter.android")
            putExtra(Intent.EXTRA_TEXT, text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://twitter.com/intent/tweet?text=${enc(text)}"),
            ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            runCatching { context.startActivity(webIntent); true }.getOrDefault(false)
        }
    }

    fun shareToSms(context: Context, text: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("sms:")
            putExtra("sms_body", text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun copyLinkToClipboard(context: Context, url: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = ClipData.newPlainText("Harmonix Link", url)
        clipboard?.setPrimaryClip(clip)
    }

    fun track(context: Context, track: Track) {
        openCustomChooser(context, getTrackShareText(track), "Share \"${track.title}\"")
    }

    fun playlist(context: Context, id: String, title: String) {
        val webUrl = "https://harmonix-backend-uvh9.onrender.com/playlist/${enc(id)}"
        val shareBody = "🎶 Check out the playlist \"$title\" on Harmonix:\n$webUrl"
        openCustomChooser(context, shareBody, "Share playlist \"$title\"")
    }

    fun playlist(context: Context, playlist: OnlinePlaylist) {
        playlist(context, playlist.id, playlist.title)
    }

    fun album(context: Context, id: String, title: String, artist: String = "") {
        val webUrl = "https://harmonix-backend-uvh9.onrender.com/album/${enc(id)}?title=${enc(title)}"
        val shareBody = buildString {
            append("💿 Check out the album \"").append(title).append("\"")
            if (artist.isNotBlank()) append(" by ").append(artist)
            append(" on Harmonix:\n").append(webUrl)
        }
        openCustomChooser(context, shareBody, "Share album \"$title\"")
    }

    fun album(context: Context, album: MovieAlbum) {
        val artist = album.musicDirector?.ifBlank { album.year.orEmpty() } ?: album.year.orEmpty()
        album(context, album.id, album.title, artist)
    }

    fun artist(context: Context, artistName: String) {
        val webUrl = "https://harmonix-backend-uvh9.onrender.com/artist/${enc(artistName)}"
        val shareBody = "🎙️ Explore music by $artistName on Harmonix:\n$webUrl"
        openCustomChooser(context, shareBody, "Share artist $artistName")
    }
}
