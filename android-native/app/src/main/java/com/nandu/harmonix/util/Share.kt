package com.nandu.harmonix.util

import android.content.Context
import androidx.core.app.ShareCompat
import com.nandu.harmonix.data.model.Track

/**
 * Client-side share. The app has no public web URL for a track (streams are resolved
 * per-source at play time), so we share descriptive text rather than a deep link —
 * the pragmatic option agreed for this pass. Opens the system share sheet via
 * [ShareCompat] so the user can send to any app (WhatsApp, messages, notes…).
 */
object Share {
    fun track(context: Context, track: Track) {
        val text = buildString {
            append(track.title)
            if (track.artist.isNotBlank()) append(" by ${track.artist}")
            append(" — shared via Harmonix")
        }
        ShareCompat.IntentBuilder(context)
            .setType("text/plain")
            .setChooserTitle("Share song")
            .setText(text)
            .startChooser()
    }
}
