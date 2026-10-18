package com.nandu.harmonix.util

import android.content.Context
import androidx.core.app.ShareCompat
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.OnlinePlaylist
import com.nandu.harmonix.data.model.Track
import java.net.URLEncoder

/**
 * Universal Link Sharing for Harmonix.
 *
 * Generates rich HTTPS share links pointing to the Harmonix backend OpenGraph service.
 * When received by messaging apps (WhatsApp, Telegram, Discord, Twitter), rich media
 * preview cards (album art, title, artist) are displayed. When clicked on a device with
 * Harmonix installed, Android App Links / custom deep links open the content directly in-app!
 */
object Share {

    private const val BASE_SHARE_URL = "https://harmonix-backend-uvh9.onrender.com/share"

    private fun enc(s: String): String = runCatching {
        URLEncoder.encode(s, "UTF-8")
    }.getOrDefault(s)

    fun track(context: Context, track: Track) {
        val query = buildString {
            append("id=").append(enc(track.id))
            append("&title=").append(enc(track.title))
            if (track.artist.isNotBlank()) append("&artist=").append(enc(track.artist))
            if (!track.album.isNullOrBlank()) append("&album=").append(enc(track.album.orEmpty()))
            append("&source=").append(enc(track.source))
            if (!track.imageUrl.isNullOrBlank()) append("&img=").append(enc(track.imageUrl.orEmpty()))
        }

        val webUrl = "$BASE_SHARE_URL/track?$query"
        val shareBody = buildString {
            append("🎵 Listen to \"").append(track.title).append("\"")
            if (track.artist.isNotBlank()) append(" by ").append(track.artist)
            append(" on Harmonix:\n").append(webUrl)
        }

        ShareCompat.IntentBuilder(context)
            .setType("text/plain")
            .setChooserTitle("Share song")
            .setText(shareBody)
            .startChooser()
    }

    fun playlist(context: Context, id: String, title: String) {
        val webUrl = "$BASE_SHARE_URL/playlist?id=${enc(id)}&title=${enc(title)}"
        val shareBody = "🎶 Check out the playlist \"$title\" on Harmonix:\n$webUrl"

        ShareCompat.IntentBuilder(context)
            .setType("text/plain")
            .setChooserTitle("Share playlist")
            .setText(shareBody)
            .startChooser()
    }

    fun playlist(context: Context, playlist: OnlinePlaylist) {
        playlist(context, playlist.id, playlist.title)
    }

    fun album(context: Context, id: String, title: String, artist: String = "") {
        val webUrl = "$BASE_SHARE_URL/album?id=${enc(id)}&title=${enc(title)}&artist=${enc(artist)}"
        val shareBody = buildString {
            append("💿 Check out the album \"").append(title).append("\"")
            if (artist.isNotBlank()) append(" by ").append(artist)
            append(" on Harmonix:\n").append(webUrl)
        }

        ShareCompat.IntentBuilder(context)
            .setType("text/plain")
            .setChooserTitle("Share album")
            .setText(shareBody)
            .startChooser()
    }

    fun album(context: Context, album: MovieAlbum) {
        val artist = album.musicDirector?.ifBlank { album.year.orEmpty() } ?: album.year.orEmpty()
        album(context, album.id, album.title, artist)
    }

    fun artist(context: Context, artistName: String) {
        val webUrl = "$BASE_SHARE_URL/artist?name=${enc(artistName)}"
        val shareBody = "🎙️ Explore music by $artistName on Harmonix:\n$webUrl"

        ShareCompat.IntentBuilder(context)
            .setType("text/plain")
            .setChooserTitle("Share artist")
            .setText(shareBody)
            .startChooser()
    }
}
