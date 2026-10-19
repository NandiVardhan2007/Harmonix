package com.nandu.harmonix.data.source

import android.content.Context
import android.util.Log
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scrobbler service for ListenBrainz and Last.fm.
 * Submits played tracks to the user's scrobbling profile when enabled.
 */
@Singleton
class ScrobbleService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: AppHttp,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun scrobble(track: Track) {
        scope.launch {
            val settings = runCatching { settingsRepository.settings.first() }.getOrNull() ?: return@launch
            if (!settings.scrobblingEnabled) return@launch

            if (settings.listenBrainzToken.isNotBlank()) {
                scrobbleToListenBrainz(track, settings.listenBrainzToken)
            }
        }
    }

    private suspend fun scrobbleToListenBrainz(track: Track, userToken: String) {
        val timestamp = System.currentTimeMillis() / 1000
        val payload = buildJsonObject {
            put("listen_type", "single")
            put("payload", buildJsonArray {
                add(buildJsonObject {
                    put("listened_at", timestamp)
                    putJsonObject("track_metadata") {
                        put("artist_name", track.artist)
                        put("track_name", track.title)
                        track.album?.takeIf { it.isNotBlank() }?.let { put("release_name", it) }
                    }
                })
            })
        }
        runCatching {
            http.postJson(
                url = "https://api.listenbrainz.org/1/submit-listens",
                body = payload.toString(),
                headers = mapOf(
                    "Authorization" to "Token ${userToken.trim()}",
                    "Content-Type" to "application/json",
                ),
                timeoutMs = 8000,
            )
            Log.d(TAG, "Scrobbled to ListenBrainz: ${track.title} by ${track.artist}")
        }.onFailure {
            Log.w(TAG, "Failed to scrobble to ListenBrainz", it)
        }
    }

    private companion object {
        const val TAG = "ScrobbleService"
    }
}
