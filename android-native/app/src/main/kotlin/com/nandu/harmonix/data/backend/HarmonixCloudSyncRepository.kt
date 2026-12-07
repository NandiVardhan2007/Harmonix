package com.nandu.harmonix.data.backend

import android.content.Context
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.db.MusicDatabase
import com.nandu.harmonix.db.entities.PlaylistEntity
import com.nandu.harmonix.db.entities.PlaylistSongMap
import com.nandu.harmonix.db.entities.SongEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class CloudSyncPreview(val revision: Long, val doc: JsonObject)

class CloudSyncConflictException(message: String) : IllegalStateException(message)

/**
 * Syncs liked songs, local playlists, and play history with the Harmonix cloud backend
 * (`/api/v1/library`, `/api/v1/me/export`, `/api/v1/me`) using the shared document schema.
 */
@Singleton
class HarmonixCloudSyncRepository
@Inject
constructor(
  @ApplicationContext context: Context,
  private val auth: AuthRepository,
  private val database: MusicDatabase,
) {
  private val prefs = context.getSharedPreferences("harmonix_sync_meta", Context.MODE_PRIVATE)
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }
  private val http =
    OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
  private val apiBase = BuildConfig.HARMONIX_API_URL.trimEnd('/')

  fun isConfigured(): Boolean = apiBase.startsWith("https://")

  fun isEnabled(): Boolean = prefs.getBoolean("enabled", false)

  fun setEnabled(value: Boolean) {
    prefs.edit().putBoolean("enabled", value).apply()
  }

  fun lastSyncMs(): Long = prefs.getLong("last_sync_ms", 0L)

  suspend fun preview(): CloudSyncPreview {
    require(isEnabled()) { "Enable cloud sync first" }
    val cloudResponse = json.parseToJsonElement(request("GET", "/api/v1/library")).jsonObject
    val revision = cloudResponse["revision"]?.jsonPrimitive?.longOrNull ?: 0L
    val cloud = cloudResponse["doc"]?.jsonObject ?: emptyDoc()
    val local = localDocument()
    return CloudSyncPreview(revision, merge(local, cloud))
  }

  suspend fun apply(preview: CloudSyncPreview) {
    require(isEnabled()) { "Enable cloud sync first" }
    val body =
      buildJsonObject {
          put("baseRevision", preview.revision)
          put("doc", preview.doc)
        }
        .toString()
    val (status, _) = requestRaw("PUT", "/api/v1/library", body)
    if (status == 409) {
      throw CloudSyncConflictException("Cloud library changed. Preview again before applying.")
    }
    if (status !in 200..299) throw IllegalStateException("Cloud sync failed ($status)")
    applyLocally(preview.doc)
    prefs.edit().putLong("last_sync_ms", System.currentTimeMillis()).apply()
  }

  suspend fun syncNow(): CloudSyncPreview {
    val p = preview()
    apply(p)
    return p
  }

  suspend fun exportAccount(): String = request("GET", "/api/v1/me/export")

  suspend fun deleteAccount() {
    request("DELETE", "/api/v1/me")
    auth.signOutLocal()
  }

  private suspend fun localDocument(): JsonObject {
    val now = Instant.now().toString()
    val likedSongs = database.likedSongsByCreateDateAsc().first()
    val playlists = database.playlistsByCreateDateAsc().first()
    val events = database.events().first().take(100)

    val likesJson = buildJsonArray {
      likedSongs.forEach { s ->
        add(
          buildJsonObject {
            put("id", s.id)
            put("source", "youtube")
            put("title", s.song.title)
            put("artist", s.artists.joinToString(", ") { it.name })
            put("thumbnailUrl", s.song.thumbnailUrl.orEmpty())
            put("durationSec", s.song.duration)
            put("likedAt", s.song.likedDate?.toInstant(ZoneOffset.UTC)?.toString() ?: now)
          },
        )
      }
    }

    val playlistsJson = buildJsonArray {
      for (pl in playlists) {
        val e = pl.playlist
        if (
          e.id == PlaylistEntity.LIKED_PLAYLIST_ID || e.id == PlaylistEntity.DOWNLOADED_PLAYLIST_ID
        ) {
          continue
        }
        val tracks = database.playlistSongs(e.id).first()
        add(
          buildJsonObject {
            put("id", e.id)
            put("name", e.name)
            put("updatedAt", now)
            put(
              "tracks",
              buildJsonArray {
                tracks.forEach { ps ->
                  add(
                    buildJsonObject {
                      put("id", ps.song.id)
                      put("source", "youtube")
                      put("title", ps.song.song.title)
                      put("artist", ps.song.artists.joinToString(", ") { it.name })
                      put("thumbnailUrl", ps.song.song.thumbnailUrl.orEmpty())
                      put("durationSec", ps.song.song.duration)
                      put("addedAt", now)
                    },
                  )
                }
              },
            )
          },
        )
      }
    }

    val historyJson = buildJsonArray {
      events.forEach { ev ->
        add(
          buildJsonObject {
            put("id", ev.song.id)
            put("source", "youtube")
            put("title", ev.song.song.title)
            put("artist", ev.song.artists.joinToString(", ") { it.name })
            put("thumbnailUrl", ev.song.song.thumbnailUrl.orEmpty())
            put("durationSec", ev.song.song.duration)
            put("playedAt", ev.event.timestamp.toInstant(ZoneOffset.UTC).toString())
          },
        )
      }
    }

    return buildJsonObject {
      put("version", 1)
      put("likes", likesJson)
      put("playlists", playlistsJson)
      put("history", historyJson)
      put("preferences", JsonObject(emptyMap()))
      put("tombstones", JsonArray(emptyList()))
    }
  }

  private fun merge(local: JsonObject, cloud: JsonObject): JsonObject {
    val mergedLikes = mergeById(local["likes"]?.jsonArray.orEmpty(), cloud["likes"]?.jsonArray.orEmpty())
    val mergedPlaylists =
      mergeById(local["playlists"]?.jsonArray.orEmpty(), cloud["playlists"]?.jsonArray.orEmpty())
    val mergedHistory =
      mergeById(local["history"]?.jsonArray.orEmpty(), cloud["history"]?.jsonArray.orEmpty())
        .take(200)
    return buildJsonObject {
      put("version", 1)
      put("likes", JsonArray(mergedLikes))
      put("playlists", JsonArray(mergedPlaylists))
      put("history", JsonArray(mergedHistory))
      put("preferences", cloud["preferences"]?.jsonObject ?: JsonObject(emptyMap()))
      put("tombstones", cloud["tombstones"]?.jsonArray ?: JsonArray(emptyList()))
    }
  }

  private fun mergeById(
    local: List<kotlinx.serialization.json.JsonElement>,
    remote: List<kotlinx.serialization.json.JsonElement>,
  ): List<kotlinx.serialization.json.JsonElement> {
    val map = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>()
    for (el in local) {
      val id = el.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
      map[id] = el
    }
    for (el in remote) {
      val id = el.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
      if (!map.containsKey(id)) map[id] = el
    }
    return map.values.toList()
  }

  private suspend fun applyLocally(doc: JsonObject) {
    val likeItems = doc["likes"]?.jsonArray.orEmpty()
    val playlistItems = doc["playlists"]?.jsonArray.orEmpty()
    val allIds = buildSet {
      likeItems.forEach { el ->
        el.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.let(::add)
      }
      playlistItems.forEach { plEl ->
        plEl.jsonObject["tracks"]?.jsonArray.orEmpty().forEach { trEl ->
          trEl.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.let(::add)
        }
      }
    }.toList()

    val existingSongsMap =
      if (allIds.isNotEmpty()) {
        allIds.chunked(500).flatMap { database.getSongsByIds(it) }.associateBy { it.id }.toMutableMap()
      } else {
        mutableMapOf()
      }

    database.withTransaction {
      val now = LocalDateTime.now()
      likeItems.forEach { item ->
        val obj = item.jsonObject
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
        val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Unknown"
        val thumb = obj["thumbnailUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val duration = obj["durationSec"]?.jsonPrimitive?.intOrNull ?: -1
        val existing = existingSongsMap[id]
        if (existing == null) {
          val entity =
            SongEntity(
              id = id,
              title = title,
              duration = duration,
              thumbnailUrl = thumb,
              liked = true,
              likedDate = now,
            )
          insert(entity)
          existingSongsMap[id] = com.nandu.harmonix.db.entities.Song(song = entity, artists = emptyList(), album = null)
        } else if (!existing.song.liked) {
          updateLikedStatus(id, true, now)
        }
      }

      playlistItems.forEach { item ->
        val obj = item.jsonObject
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@forEach
        val existingPl = playlist(id).first()
        if (existingPl == null) {
          insert(PlaylistEntity(id = id, name = name, isEditable = true, isLocal = true))
        }
        val currentSongs = playlistSongs(id).first().map { it.song.id }.toMutableSet()
        var pos = currentSongs.size
        obj["tracks"]?.jsonArray.orEmpty().forEach { trackEl ->
          val t = trackEl.jsonObject
          val tid = t["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
          val title = t["title"]?.jsonPrimitive?.contentOrNull ?: "Unknown"
          val thumb = t["thumbnailUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
          val duration = t["durationSec"]?.jsonPrimitive?.intOrNull ?: -1
          if (!existingSongsMap.containsKey(tid)) {
            val entity = SongEntity(id = tid, title = title, duration = duration, thumbnailUrl = thumb)
            insert(entity)
            existingSongsMap[tid] = com.nandu.harmonix.db.entities.Song(song = entity, artists = emptyList(), album = null)
          }
          if (currentSongs.add(tid)) {
            insert(PlaylistSongMap(playlistId = id, songId = tid, position = pos++))
          }
        }
      }
    }
  }

  private fun emptyDoc() = buildJsonObject {
    put("version", 1)
    put("likes", JsonArray(emptyList()))
    put("playlists", JsonArray(emptyList()))
    put("history", JsonArray(emptyList()))
    put("preferences", JsonObject(emptyMap()))
    put("tombstones", JsonArray(emptyList()))
  }

  private suspend fun request(method: String, path: String, body: String? = null): String {
    val (status, raw) = requestRaw(method, path, body)
    if (status !in 200..299) throw IllegalStateException("Harmonix API request failed ($status)")
    return raw
  }

  private suspend fun requestRaw(
    method: String,
    path: String,
    body: String? = null,
  ): Pair<Int, String> =
    withContext(Dispatchers.IO) {
      require(apiBase.startsWith("https://")) { "Harmonix API is not configured" }
      val token = auth.accessToken() ?: throw IllegalStateException("Sign in to use cloud sync")
      val builder =
        Request.Builder()
          .url(apiBase + path)
          .header("Authorization", "Bearer $token")
          .header("Accept", "application/json")
      val payload = body?.toRequestBody("application/json".toMediaType())
      when (method) {
        "PUT" -> builder.put(payload ?: "{}".toRequestBody("application/json".toMediaType()))
        "DELETE" -> builder.delete()
        else -> builder.get()
      }
      http.newCall(builder.build()).execute().use { response -> response.code to response.body.string() }
    }
}
