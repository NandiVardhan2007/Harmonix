package com.nandu.harmonix.data.sync

import android.net.Uri
import android.os.Build
import com.nandu.harmonix.data.auth.AuthRepository
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.source.HistoryRepository
import com.nandu.harmonix.data.source.LibraryRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of a [SyncRepository.sync] attempt, for callers that want to surface it. */
sealed interface SyncResult {
    /** No `syncBaseUrl` configured — sync is off; the app runs fully offline. */
    data object Disabled : SyncResult
    /** No signed-in user, so no Firebase token to authenticate with. */
    data object NotSignedIn : SyncResult
    /** Merge + push succeeded. [merged] is the total item count now in the library. */
    data class Success(val merged: Int) : SyncResult
    /** Network/parse/auth failure. Local data is untouched. */
    data class Failed(val error: Throwable) : SyncResult
}

/** Active device session representation across Mobile & Desktop. */
@Serializable
data class SessionInfo(
    val sessionId: String,
    val deviceName: String = "Harmonix Device",
    val platform: String = "android",
    val ip: String = "127.0.0.1",
    val clientVersion: String = "2.2.1",
    val createdAt: Long = 0L,
    val lastActive: Long = 0L,
    val isCurrent: Boolean = false,
)

/**
 * Cloud sync for the user's library (liked songs, playlists, history) against the Harmonix
 * backend, keyed by Firebase UID. The app stores its library as a single JSON document (the
 * same shape [com.nandu.harmonix.data.source.BackupRepository] exports), so sync is a
 * whole-document exchange, not per-item deltas.
 *
 * ## Reconciliation: union merge, both directions
 * [sync] pulls the remote document, **unions** it with the local state (never replacing,
 * never wiping), applies the union locally, then pushes the union back. This is the safety
 * guarantee: a signed-in user with an existing on-device library keeps everything and gains
 * the cloud copy — matching the "don't disturb current users, don't lose data" requirement.
 *
 * ## Known limitation
 * The [Track]/[CustomPlaylist] models carry no per-item timestamps or tombstones, so
 * **deletions do not propagate** across devices yet (an unliked song re-appears from another
 * device's copy). Adding per-item `updatedAt` + soft-delete flags is the planned upgrade; the
 * backend document already reserves room for it. Union merge is deliberately conservative
 * until then.
 *
 * This is the only app-side seam that talks to the sync backend; it does so through the
 * shared [AppHttp] (uncached authed calls) so no other layer needs to know sync exists.
 */
@Singleton
class SyncRepository @Inject constructor(
    private val auth: AuthRepository,
    private val library: LibraryRepository,
    private val history: HistoryRepository,
    private val settings: SettingsRepository,
    private val http: AppHttp,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    /** True once a base URL is configured — cheap gate for callers before scheduling a sync. */
    suspend fun isEnabled(): Boolean = settings.settings.first().syncBaseUrl.isNotBlank()

    /**
     * Delete the signed-in user's server-side data (profile + library documents) via the
     * backend `DELETE /me`, which also removes the Firebase auth user. Best-effort: returns
     * true on success, false when sync is disabled, no token, or the call fails — the caller
     * (delete-account flow) still proceeds to clear local data and sign out either way.
     */
    suspend fun deleteRemote(): Boolean {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return false
        val token = runCatching { auth.getIdToken() }.getOrNull() ?: return false
        return runCatching {
            http.deleteJsonAuthed("$base/me", token, timeoutMs = 15_000)
            true
        }.getOrDefault(false)
    }

    /**
     * Pull → union-merge → apply → push. Safe to call on every sign-in and on app foreground;
     * it is idempotent (a no-op union re-uploads the same document). Never throws — failures
     * come back as [SyncResult.Failed] and leave local data intact.
     */
    suspend fun sync(): SyncResult {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return SyncResult.Disabled
        val token = runCatching { auth.getIdToken() }.getOrNull()
            ?: return SyncResult.NotSignedIn

        val sid = settings.getOrCreateSessionId()
        val authHeaders = mapOf("Authorization" to "Bearer $token", "x-session-id" to sid)

        return runCatching {
            val url = "$base/library"

            // 1. Pull remote document (may be empty on first ever sync).
            val remote = http.getJsonAuthed(url, token, headers = authHeaders, timeoutMs = 15_000)
            val remoteDoc = remote["doc"] as? JsonObject
            val remoteUpdatedAt = (remote["updatedAt"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L

            val remoteLiked = remoteDoc.tracks("likedTracks")
            val remotePlaylists = remoteDoc.playlists()
            val remoteHistory = remoteDoc.tracks("history")

            // 2. Union with local state (local kept first so newest-first order survives).
            val mergedLiked = mergeTracks(library.liked.value, remoteLiked)
            val mergedPlaylists = mergePlaylists(library.playlists.value, remotePlaylists)
            val mergedHistory = mergeTracks(history.history.value, remoteHistory).take(HISTORY_CAP)

            // 3. Apply locally (persists to SharedPreferences + updates live StateFlows).
            val safePlaylists = if (mergedPlaylists.isEmpty() && library.playlists.value.isNotEmpty()) {
                library.playlists.value
            } else {
                mergedPlaylists
            }
            library.restoreCollections(mergedLiked, safePlaylists)
            history.restore(mergedHistory)

            // 4. Push the union back so other devices converge.
            val doc = buildJsonObject {
                put("likedTracks", json.encodeToJsonElement(ListSerializer(Track.serializer()), mergedLiked))
                put("playlists", json.encodeToJsonElement(ListSerializer(CustomPlaylist.serializer()), safePlaylists))
                put("history", json.encodeToJsonElement(ListSerializer(Track.serializer()), mergedHistory))
            }
            val stamp = maxOf(System.currentTimeMillis(), remoteUpdatedAt + 1000L)
            val body = buildJsonObject {
                put("doc", doc)
                put("updatedAt", JsonPrimitive(stamp))
            }
            http.putJson(url, body.toString(), headers = authHeaders, timeoutMs = 15_000)

            // Restore profile if local is blank, otherwise push local profile to /me
            val localName = settings.settings.first().userName.trim()
            if (localName.isBlank()) {
                val remoteName = runCatching { pullProfileName() }.getOrNull()?.trim()
                if (!remoteName.isNullOrBlank()) {
                    settings.setUserName(remoteName)
                    runCatching { auth.updateDisplayName(remoteName) }
                } else {
                    runCatching { pushProfile(base, token) }
                }
            } else {
                runCatching { pushProfile(base, token) }
            }

            // Register/refresh this device session in backend
            runCatching { registerCurrentDeviceSession() }

            SyncResult.Success(mergedLiked.size + safePlaylists.size + mergedHistory.size)
        }.getOrElse { SyncResult.Failed(it) }
    }

    /**
     * Push the user's profile to backend `PUT /me`.
     * If [overrideDisplayName] is provided, it is sent; otherwise the local setting is used.
     * Never sends an empty displayName so remote custom names are not wiped out.
     */
    suspend fun pushProfile(overrideDisplayName: String? = null): Boolean {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return false
        val token = runCatching { auth.getIdToken() }.getOrNull() ?: return false
        return runCatching { pushProfile(base, token, overrideDisplayName); true }.getOrDefault(false)
    }

    private suspend fun pushProfile(base: String, token: String, overrideDisplayName: String? = null) {
        val s = settings.settings.first()
        val candidate = overrideDisplayName?.trim()?.takeIf { it.isNotBlank() }
            ?: s.userName.trim().takeIf { it.isNotBlank() }
            ?: auth.currentUser?.displayName?.trim()?.takeIf { it.isNotBlank() }

        val body = buildJsonObject {
            // Only include displayName if non-blank, preventing wiping cloud name with an empty local string
            if (!candidate.isNullOrBlank()) {
                put("displayName", candidate)
            }
            put("prefs", buildJsonObject {
                put("darkMode", s.isDarkMode)
                put("accentIndex", s.appAccentIndex)
                put("downloadQuality", s.downloadQuality)
                put("dataSaver", s.dataSaverMode)
            })
        }
        http.putJson(
            "$base/me",
            body.toString(),
            headers = mapOf("Authorization" to "Bearer $token"),
            timeoutMs = 15_000,
        )
    }

    /**
     * Pull remote profile from `GET /me` to recover displayName across devices/sessions.
     * Returns null if sync is disabled, no token, or call fails.
     */
    suspend fun pullProfileName(): String? {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return null
        val token = runCatching { auth.getIdToken() }.getOrNull() ?: return null
        return runCatching {
            val doc = http.getJsonAuthed("$base/me", token, timeoutMs = 15_000)
            val el = doc["displayName"]
            if (el is JsonPrimitive) el.content.trim().takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    /* ── merge helpers ─────────────────────────────────────────────────── */

    /** Union by id — matching desktop dedup and preserving newest-first order. */
    private fun mergeTracks(primary: List<Track>, secondary: List<Track>): List<Track> {
        val seen = HashSet<String>()
        val out = ArrayList<Track>(primary.size + secondary.size)
        for (t in primary + secondary) {
            val key = t.id.trim()
            if (seen.add(key)) out.add(t)
        }
        return out
    }

    /** Union playlists by id; guarantees existing non-empty playlists/tracks are never overwritten with empty lists. */
    private fun mergePlaylists(primary: List<CustomPlaylist>, secondary: List<CustomPlaylist>): List<CustomPlaylist> {
        if (primary.isNotEmpty() && secondary.isEmpty()) return primary
        if (primary.isEmpty() && secondary.isNotEmpty()) return secondary

        val byId = LinkedHashMap<String, CustomPlaylist>()
        for (p in primary) byId[p.id] = p
        for (p in secondary) {
            val existing = byId[p.id]
            if (existing == null) {
                byId[p.id] = p
            } else {
                val mergedTracks = when {
                    existing.tracks.isNotEmpty() && p.tracks.isEmpty() -> existing.tracks
                    existing.tracks.isEmpty() && p.tracks.isNotEmpty() -> p.tracks
                    else -> unionTracksById(existing.tracks, p.tracks)
                }
                byId[p.id] = existing.copy(
                    name = existing.name.ifBlank { p.name },
                    description = existing.description.ifBlank { p.description },
                    coverUrl = existing.coverUrl ?: p.coverUrl,
                    folderId = existing.folderId ?: p.folderId,
                    createdAt = if (existing.createdAt > 0L) existing.createdAt else p.createdAt,
                    isOnline = existing.isOnline || p.isOnline,
                    tracks = mergedTracks,
                )
            }
        }
        val result = byId.values.toList()
        return if (result.isEmpty() && primary.isNotEmpty()) primary else result
    }

    /** Playlist track dedup is on id only (matches [LibraryRepository.addTrackToPlaylist]). */
    private fun unionTracksById(a: List<Track>, b: List<Track>): List<Track> {
        val seen = HashSet<String>()
        val out = ArrayList<Track>(a.size + b.size)
        for (t in a + b) if (seen.add(t.id)) out.add(t)
        return out
    }

    /* ── JSON extraction (backup document shape) ───────────────────────── */

    private fun parseTrackDefensively(obj: JsonObject): Track? {
        val fast = runCatching { json.decodeFromJsonElement(Track.serializer(), obj) }.getOrNull()
        if (fast != null) return fast

        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["title"] as? JsonPrimitive)?.contentOrNull
            ?: return null

        val title = (obj["title"] as? JsonPrimitive)?.contentOrNull ?: "Unknown Title"
        val artist = (obj["artist"] as? JsonPrimitive)?.contentOrNull ?: "Unknown Artist"
        val album = (obj["album"] as? JsonPrimitive)?.contentOrNull
        val imageUrl = (obj["imageUrl"] as? JsonPrimitive)?.contentOrNull
        val streamUrl = (obj["streamUrl"] as? JsonPrimitive)?.contentOrNull
        val source = (obj["source"] as? JsonPrimitive)?.contentOrNull ?: Track.SOURCE_SAAVN

        val durPrimitive = obj["durationMs"] as? JsonPrimitive
        val durationMs = durPrimitive?.longOrNull
            ?: durPrimitive?.doubleOrNull?.toLong()
            ?: durPrimitive?.contentOrNull?.toLongOrNull()

        val year = (obj["year"] as? JsonPrimitive)?.contentOrNull
        val singers = (obj["singers"] as? JsonPrimitive)?.contentOrNull
        val composers = (obj["composers"] as? JsonPrimitive)?.contentOrNull
        val lyricists = (obj["lyricists"] as? JsonPrimitive)?.contentOrNull
        val label = (obj["label"] as? JsonPrimitive)?.contentOrNull
        val copyright = (obj["copyright"] as? JsonPrimitive)?.contentOrNull

        return Track(
            id = id.trim(),
            title = title.trim(),
            artist = artist.trim(),
            album = album,
            imageUrl = imageUrl,
            streamUrl = streamUrl,
            source = source,
            durationMs = durationMs,
            year = year,
            singers = singers,
            composers = composers,
            lyricists = lyricists,
            label = label,
            copyright = copyright,
        )
    }

    private fun JsonObject?.tracks(key: String): List<Track> {
        val arr = this?.get(key) as? JsonArray ?: return emptyList()
        val list = ArrayList<Track>(arr.size)
        for (item in arr) {
            val obj = item as? JsonObject ?: continue
            val t = parseTrackDefensively(obj)
            if (t != null) list.add(t)
        }
        return list
    }

    private fun JsonObject?.playlists(): List<CustomPlaylist> {
        val arr = this?.get("playlists") as? JsonArray ?: return emptyList()
        val list = ArrayList<CustomPlaylist>(arr.size)
        for (item in arr) {
            val obj = item as? JsonObject ?: continue
            val fast = runCatching { json.decodeFromJsonElement(CustomPlaylist.serializer(), obj) }.getOrNull()
            if (fast != null) {
                list.add(fast)
                continue
            }
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: continue
            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull ?: "Playlist"
            val description = (obj["description"] as? JsonPrimitive)?.contentOrNull ?: ""
            val coverUrl = (obj["coverUrl"] as? JsonPrimitive)?.contentOrNull
            val folderId = (obj["folderId"] as? JsonPrimitive)?.contentOrNull
            val createdAt = (obj["createdAt"] as? JsonPrimitive)?.longOrNull
                ?: (obj["createdAt"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
            val isOnline = (obj["isOnline"] as? JsonPrimitive)?.booleanOrNull ?: false
            val playlistTracks = obj.tracks("tracks")
            list.add(
                CustomPlaylist(
                    id = id,
                    name = name,
                    description = description,
                    coverUrl = coverUrl,
                    folderId = folderId,
                    createdAt = createdAt,
                    isOnline = isOnline,
                    tracks = playlistTracks,
                )
            )
        }
        return list
    }


    /**
     * Authorizes a desktop pairing session via QR code payload or 6-character pairing code.
     * Called when the mobile user scans Desktop's QR code or types the pairing code shown on screen.
     */
    suspend fun linkDevice(pairingCodeOrPayload: String): Result<String> {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return Result.failure(IllegalStateException("No sync backend URL configured"))
        val token = runCatching { auth.getIdToken() }.getOrNull()
            ?: return Result.failure(IllegalStateException("You must be signed in to link a device"))

        val cleanInput = pairingCodeOrPayload.trim()
        var sessionId: String? = null
        var pairingCode: String? = null

        if (cleanInput.startsWith("harmonix://pair")) {
            val uri = Uri.parse(cleanInput)
            sessionId = uri.getQueryParameter("session")
            pairingCode = uri.getQueryParameter("code")
        } else {
            pairingCode = cleanInput.uppercase()
        }

        val body = buildJsonObject {
            if (!sessionId.isNullOrBlank()) put("sessionId", sessionId)
            if (!pairingCode.isNullOrBlank()) put("pairingCode", pairingCode)
            put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        }

        return runCatching {
            val res = http.postJson(
                "$base/pair/authorize",
                body.toString(),
                headers = mapOf("Authorization" to "Bearer $token"),
                timeoutMs = 15_000
            )
            val msg = (res["message"] as? JsonPrimitive)?.content ?: "Device linked successfully!"
            msg
        }
    }

    /**
     * Lists all active device sessions for the authenticated user from MongoDB.
     */
    suspend fun getSessions(): Result<List<SessionInfo>> {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return Result.failure(IllegalStateException("No sync backend URL configured"))
        val token = runCatching { auth.getIdToken() }.getOrNull()
            ?: return Result.failure(IllegalStateException("You must be signed in to view sessions"))

        val sid = settings.getOrCreateSessionId()
        val authHeaders = mapOf("Authorization" to "Bearer $token", "x-session-id" to sid)

        return runCatching {
            val res = http.getJsonAuthed("$base/me/sessions", token, headers = authHeaders)
            val arr = res["sessions"] as? JsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement(SessionInfo.serializer(), el) }.getOrNull()
            }
        }
    }

    /**
     * Remotely revokes/disconnects a specific session (e.g. logging out a remote desktop session).
     */
    suspend fun revokeSession(sessionId: String): Result<Boolean> {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return Result.failure(IllegalStateException("No sync backend URL configured"))
        val token = runCatching { auth.getIdToken() }.getOrNull()
            ?: return Result.failure(IllegalStateException("You must be signed in to revoke a session"))
        val sid = settings.getOrCreateSessionId()
        val authHeaders = mapOf("Authorization" to "Bearer $token", "x-session-id" to sid)

        return runCatching {
            http.deleteJsonAuthed("$base/me/sessions/$sessionId", token, headers = authHeaders)
            true
        }
    }

    /**
     * Registers this Android client's session in the backend so it appears in active sessions.
     * Uses a stable persistent sessionId so app updates or launches do not create duplicate sessions.
     */
    suspend fun registerCurrentDeviceSession(): Result<Unit> {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return Result.success(Unit)
        val token = runCatching { auth.getIdToken() }.getOrNull() ?: return Result.success(Unit)
        val sid = settings.getOrCreateSessionId()

        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val body = buildJsonObject {
            put("sessionId", sid)
            put("deviceName", if (deviceName.isNotBlank()) deviceName else "Android Phone")
            put("platform", "android")
            put("clientVersion", com.nandu.harmonix.BuildConfig.VERSION_NAME)
        }

        return runCatching {
            http.postJson(
                "$base/me/sessions/register",
                body.toString(),
                headers = mapOf(
                    "Authorization" to "Bearer $token",
                    "x-session-id" to sid,
                )
            )
            Unit
        }
    }

    /**
     * Pings the server heartbeat for this device session.
     * If the session was revoked remotely from another device (e.g. Desktop),
     * the backend responds with HTTP 401 and `session_revoked`, which signals
     * the caller to immediately sign out.
     */
    suspend fun sendHeartbeat(): Result<Boolean> {
        val base = settings.settings.first().syncBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return Result.success(true)
        val token = runCatching { auth.getIdToken() }.getOrNull() ?: return Result.success(true)
        val sid = settings.getOrCreateSessionId()

        return runCatching {
            http.postJson(
                "$base/me/sessions/heartbeat",
                buildJsonObject { put("sessionId", sid) }.toString(),
                headers = mapOf(
                    "Authorization" to "Bearer $token",
                    "x-session-id" to sid,
                )
            )
            true
        }
    }

    private companion object {
        const val HISTORY_CAP = 20 // mirrors HistoryRepository.MAX
    }
}
