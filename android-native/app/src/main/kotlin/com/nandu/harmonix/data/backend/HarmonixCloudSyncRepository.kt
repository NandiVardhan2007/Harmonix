package com.nandu.harmonix.data.backend

import android.content.Context
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.db.MusicDatabase
import com.nandu.harmonix.db.entities.ArtistEntity
import com.nandu.harmonix.db.entities.PlaylistEntity
import com.nandu.harmonix.db.entities.PlaylistSongMap
import com.nandu.harmonix.db.entities.SongArtistMap
import com.nandu.harmonix.db.entities.SongEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
import timber.log.Timber

data class CloudSyncPreview(val revision: Long, val doc: JsonObject)

class CloudSyncConflictException(message: String) : IllegalStateException(message)

/**
 * Automatically syncs liked songs, local playlists, and play history with the Harmonix cloud backend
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
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()
  private val apiBase = BuildConfig.HARMONIX_API_URL.trimEnd('/')

  private val syncMutex = Mutex()
  @Volatile private var started = false
  private var autoScope: CoroutineScope? = null
  private var initialSyncedUid: String? = null
  private var lastRevision: Long = prefs.getLong("last_revision", 0L)
  private var lastSyncedContentHash: String? = null
  private var lastSyncedLikeIds: Set<String> = prefs.getStringSet("synced_like_ids", emptySet()).orEmpty().toSet()
  private var lastSyncedPlaylistIds: Set<String> = prefs.getStringSet("synced_playlist_ids", emptySet()).orEmpty().toSet()
  private var cachedCloudHistory: List<JsonElement> = emptyList()
  private var cachedCloudPreferences: JsonObject = JsonObject(emptyMap())
  private var cachedCloudTombstones: List<JsonElement> = emptyList()

  fun isConfigured(): Boolean = apiBase.startsWith("https://")

  /** Auto-sync is enabled by default for all signed-in accounts unless explicitly turned off. */
  fun isEnabled(): Boolean = prefs.getBoolean("enabled", true)

  fun setEnabled(value: Boolean) {
    prefs.edit().putBoolean("enabled", value).apply()
    if (value) {
      autoScope?.launch(Dispatchers.IO) {
        val uid = auth.currentUser.value?.id ?: return@launch
        runCatching { syncOnLoginOrStartup(uid) }
          .onFailure { Timber.tag(TAG).w(it, "Sync on enable failed") }
      }
    }
  }

  fun lastSyncMs(): Long = prefs.getLong("last_sync_ms", 0L)

  @OptIn(FlowPreview::class)
  fun startAutoSync(scope: CoroutineScope) {
    if (started) return
    synchronized(this) {
      if (started) return
      started = true
      autoScope = scope
    }

    auth.currentUser
      .map { it?.id }
      .distinctUntilChanged()
      .onEach { uid ->
        if (uid == null) {
          clearSyncTracking()
        } else if (isEnabled() && isConfigured()) {
          runCatching { retryOnIo { syncOnLoginOrStartup(uid) } }
            .onFailure { Timber.tag(TAG).w(it, "Initial cloud sync failed for uid=%s", uid.take(8)) }
        }
      }
      .launchIn(scope)

    combine(
      database.likedSongsByCreateDateAsc(),
      database.playlistsByCreateDateAsc(),
    ) { likes, playlists ->
      likes.map { it.id } to playlists.map { it.playlist.id to it.songCount }
    }
      .distinctUntilChanged()
      .drop(1)
      .debounce(700L)
      .onEach {
        val uid = auth.currentUser.value?.id ?: return@onEach
        if (!isEnabled() || !isConfigured()) return@onEach
        runCatching { retryOnIo { pushLocalMutation(uid) } }
          .onFailure { Timber.tag(TAG).w(it, "Auto cloud push failed") }
      }
      .launchIn(scope)
  }

  private suspend fun <T> retryOnIo(block: suspend () -> T): T {
    var lastErr: Throwable? = null
    val delays = longArrayOf(1500L, 3500L)
    for (attempt in 0..delays.size) {
      try {
        return block()
      } catch (err: IOException) {
        lastErr = err
        if (attempt < delays.size) {
          delay(delays[attempt])
        }
      }
    }
    throw lastErr ?: IOException("Cloud sync I/O failure")
  }

  private suspend fun syncOnLoginOrStartup(uid: String) =
    syncMutex.withLock {
      syncOnLoginOrStartupLocked(uid)
    }

  private suspend fun syncOnLoginOrStartupLocked(uid: String) {
    if (!isEnabled() || !isConfigured()) return
    val savedUid = prefs.getString("synced_uid", null)
    if (savedUid != null && savedUid != uid) {
      resetSyncTrackingLocked()
    }

    val cloudResponse = parseLibraryJson(request("GET", "/api/v1/library"))
    val revision = optLong(cloudResponse["revision"])
    val cloud = optObj(cloudResponse["doc"]) ?: emptyDoc()
    cacheCloudExtras(cloud)

    val local = localDocument()
    val remotelyRemovedLikes =
      if (lastRevision > 0L && revision > lastRevision) lastSyncedLikeIds - extractIds(optArr(cloud["likes"]))
      else emptySet()
    val remotelyRemovedPlaylists =
      if (lastRevision > 0L && revision > lastRevision) lastSyncedPlaylistIds - extractIds(optArr(cloud["playlists"]))
      else emptySet()
    val filteredLocal = buildJsonObject {
      put("version", 1)
      put(
        "likes",
        JsonArray(
          optArr(local["likes"]).filterNot { el ->
            optStr(optObj(el)?.get("id")) in remotelyRemovedLikes
          },
        ),
      )
      put(
        "playlists",
        JsonArray(
          optArr(local["playlists"]).filterNot { el ->
            optStr(optObj(el)?.get("id")) in remotelyRemovedPlaylists
          },
        ),
      )
      put("history", optArr(local["history"]))
      put("preferences", optObj(local["preferences"]) ?: JsonObject(emptyMap()))
      put("tombstones", optArr(local["tombstones"]))
    }
    val localLikeIds = extractIds(optArr(filteredLocal["likes"]))
    val localPlaylistIds = extractIds(optArr(filteredLocal["playlists"]))
    val cloudLikeIds = extractIds(optArr(cloud["likes"]))
    val cloudPlaylistIds = extractIds(optArr(cloud["playlists"]))

    val merged = merge(filteredLocal, cloud)
    val localHasAdditions =
      (localLikeIds - cloudLikeIds).isNotEmpty() ||
        (localPlaylistIds - cloudPlaylistIds).isNotEmpty() ||
        (revision == 0L && (localLikeIds.isNotEmpty() || localPlaylistIds.isNotEmpty()))

    applyLocally(merged)

    val finalRevision =
      if (localHasAdditions) {
        val nextRev = putLibraryWithConflictRetry(revision, merged)
        Timber.tag(TAG).i(
          "Initial merge pushed to cloud: likes=%d playlists=%d rev=%d",
          optArr(merged["likes"]).size,
          optArr(merged["playlists"]).size,
          nextRev,
        )
        nextRev
      } else {
        Timber.tag(TAG).i(
          "Initial pull applied locally: likes=%d playlists=%d rev=%d",
          cloudLikeIds.size,
          cloudPlaylistIds.size,
          revision,
        )
        revision
      }

    val updatedLocal = localDocument()
    recordSyncState(uid, finalRevision, updatedLocal)
  }

  private suspend fun pushLocalMutation(uid: String) =
    syncMutex.withLock {
      if (!isEnabled() || !isConfigured()) return@withLock
      if (initialSyncedUid != uid) {
        syncOnLoginOrStartupLocked(uid)
        return@withLock
      }

      val local = localDocument()
      val contentHash = contentHash(local)
      if (contentHash == lastSyncedContentHash) return@withLock

      val currentLikeIds = extractIds(optArr(local["likes"]))
      val currentPlaylistIds = extractIds(optArr(local["playlists"]))
      val removedLikeIds = lastSyncedLikeIds - currentLikeIds
      val removedPlaylistIds = lastSyncedPlaylistIds - currentPlaylistIds

      val payload = buildJsonObject {
        put("version", 1)
        put("likes", optArr(local["likes"]))
        put("playlists", optArr(local["playlists"]))
        put(
          "history",
          JsonArray(mergeById(optArr(local["history"]), cachedCloudHistory).take(200)),
        )
        put("preferences", cachedCloudPreferences)
        put("tombstones", JsonArray(cachedCloudTombstones))
      }

      val nextRev = putMutationWithConflictRetry(lastRevision, payload, local, removedLikeIds, removedPlaylistIds)
      recordSyncState(uid, nextRev, local)
      Timber.tag(TAG).i(
        "Auto cloud push ok: likes=%d playlists=%d rev=%d",
        currentLikeIds.size,
        currentPlaylistIds.size,
        nextRev,
      )
    }

  private suspend fun putLibraryWithConflictRetry(baseRev: Long, doc: JsonObject): Long {
    val body = buildPutBody(baseRev, doc)
    val (status, raw) = requestRaw("PUT", "/api/v1/library", body)
    if (status == 409) {
      val cloudResponse = parseLibraryJson(request("GET", "/api/v1/library"))
      val latestRev = optLong(cloudResponse["revision"])
      val latestCloud = optObj(cloudResponse["doc"]) ?: emptyDoc()
      val remerged = merge(doc, latestCloud)
      applyLocally(remerged)
      val (retryStatus, retryRaw) = requestRaw("PUT", "/api/v1/library", buildPutBody(latestRev, remerged))
      if (retryStatus !in 200..299) throw IllegalStateException("Cloud sync failed ($retryStatus)")
      return parseRevision(retryRaw, latestRev)
    }
    if (status !in 200..299) throw IllegalStateException("Cloud sync failed ($status)")
    return parseRevision(raw, baseRev)
  }

  private suspend fun putMutationWithConflictRetry(
    baseRev: Long,
    payload: JsonObject,
    local: JsonObject,
    removedLikeIds: Set<String>,
    removedPlaylistIds: Set<String>,
  ): Long {
    val (status, raw) = requestRaw("PUT", "/api/v1/library", buildPutBody(baseRev, payload))
    if (status == 409) {
      val cloudResponse = parseLibraryJson(request("GET", "/api/v1/library"))
      val latestRev = optLong(cloudResponse["revision"])
      val latestCloud = optObj(cloudResponse["doc"]) ?: emptyDoc()
      cacheCloudExtras(latestCloud)

      val filteredRemoteLikes =
        optArr(latestCloud["likes"]).filterNot { el ->
          optStr(optObj(el)?.get("id")) in removedLikeIds
        }
      val filteredRemotePlaylists =
        optArr(latestCloud["playlists"]).filterNot { el ->
          optStr(optObj(el)?.get("id")) in removedPlaylistIds
        }
      val remerged = buildJsonObject {
        put("version", 1)
        put("likes", JsonArray(mergeById(optArr(local["likes"]), filteredRemoteLikes)))
        put("playlists", JsonArray(mergeById(optArr(local["playlists"]), filteredRemotePlaylists)))
        put(
          "history",
          JsonArray(mergeById(optArr(local["history"]), optArr(latestCloud["history"])).take(200)),
        )
        put("preferences", optObj(latestCloud["preferences"]) ?: JsonObject(emptyMap()))
        put("tombstones", optArr(latestCloud["tombstones"]))
      }
      applyLocally(remerged)
      val (retryStatus, retryRaw) = requestRaw("PUT", "/api/v1/library", buildPutBody(latestRev, remerged))
      if (retryStatus !in 200..299) throw IllegalStateException("Cloud sync failed ($retryStatus)")
      return parseRevision(retryRaw, latestRev)
    }
    if (status !in 200..299) throw IllegalStateException("Cloud sync failed ($status)")
    return parseRevision(raw, baseRev)
  }

  suspend fun preview(): CloudSyncPreview {
    require(isEnabled()) { "Enable cloud sync first" }
    val cloudResponse = parseLibraryJson(request("GET", "/api/v1/library"))
    val revision = optLong(cloudResponse["revision"])
    val cloud = optObj(cloudResponse["doc"]) ?: emptyDoc()
    cacheCloudExtras(cloud)
    val local = localDocument()
    return CloudSyncPreview(revision, merge(local, cloud))
  }

  suspend fun apply(preview: CloudSyncPreview) = syncMutex.withLock { applyLocked(preview) }

  private suspend fun applyLocked(preview: CloudSyncPreview) {
    require(isEnabled()) { "Enable cloud sync first" }
    val (status, raw) = requestRaw("PUT", "/api/v1/library", buildPutBody(preview.revision, preview.doc))
    if (status == 409) {
      throw CloudSyncConflictException("Cloud library changed. Preview again before applying.")
    }
    if (status !in 200..299) throw IllegalStateException("Cloud sync failed ($status)")
    applyLocally(preview.doc)
    val nextRev = parseRevision(raw, preview.revision)
    auth.currentUser.value?.id?.let { uid ->
      recordSyncState(uid, nextRev, localDocument())
    } ?: prefs.edit().putLong("last_sync_ms", System.currentTimeMillis()).apply()
  }

  suspend fun syncNow(): CloudSyncPreview =
    syncMutex.withLock {
      val uid = auth.currentUser.value?.id
      if (uid != null && isEnabled() && isConfigured() && initialSyncedUid != uid) {
        syncOnLoginOrStartupLocked(uid)
      }
      val p = preview()
      applyLocked(p)
      p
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
    val mergedLikes = mergeById(optArr(local["likes"]), optArr(cloud["likes"]))
    val mergedPlaylists = mergeById(optArr(local["playlists"]), optArr(cloud["playlists"]))
    val mergedHistory = mergeById(optArr(local["history"]), optArr(cloud["history"])).take(200)
    return buildJsonObject {
      put("version", 1)
      put("likes", JsonArray(mergedLikes))
      put("playlists", JsonArray(mergedPlaylists))
      put("history", JsonArray(mergedHistory))
      put("preferences", optObj(cloud["preferences"]) ?: JsonObject(emptyMap()))
      put("tombstones", optArr(cloud["tombstones"]))
    }
  }

  private fun mergeById(
    local: List<JsonElement>,
    remote: List<JsonElement>,
  ): List<JsonElement> {
    val map = LinkedHashMap<String, JsonElement>()
    for (el in local) {
      val id = optStr(optObj(el)?.get("id"))?.takeIf { it.isNotBlank() } ?: continue
      map[id] = el
    }
    for (el in remote) {
      val id = optStr(optObj(el)?.get("id"))?.takeIf { it.isNotBlank() } ?: continue
      if (!map.containsKey(id)) map[id] = el
    }
    return map.values.toList()
  }

  private suspend fun applyLocally(doc: JsonObject) {
    val likeItems = optArr(doc["likes"])
    val playlistItems = optArr(doc["playlists"])
    val allIds = buildSet {
      likeItems.forEach { el ->
        optStr(optObj(el)?.get("id"))?.takeIf { it.isNotBlank() }?.let(::add)
      }
      playlistItems.forEach { plEl ->
        optArr(optObj(plEl)?.get("tracks")).forEach { trEl ->
          optStr(optObj(trEl)?.get("id"))?.takeIf { it.isNotBlank() }?.let(::add)
        }
      }
    }.toList()

    val existingSongsMap =
      if (allIds.isNotEmpty()) {
        allIds.chunked(500).flatMap { database.getSongsByIds(it) }.associateBy { it.id }.toMutableMap()
      } else {
        mutableMapOf()
      }

    val desiredLikeIds = extractIds(likeItems)
    val unlikedIds = lastSyncedLikeIds - desiredLikeIds

    database.withTransaction {
      unlikedIds.forEach { removedId ->
        updateLikedStatus(removedId, false, null)
      }
      val now = LocalDateTime.now()
      likeItems.forEach { item ->
        val obj = optObj(item) ?: return@forEach
        val id = optStr(obj["id"])?.takeIf { it.isNotBlank() } ?: return@forEach
        val title = optStr(obj["title"])?.takeIf { it.isNotBlank() } ?: "Unknown"
        val artistRaw = optStr(obj["artist"]).orEmpty()
        val thumb = optStr(obj["thumbnailUrl"])?.takeIf { it.isNotBlank() }
        val duration = optInt(obj["durationSec"]) ?: -1
        val likedAt =
          optStr(obj["likedAt"])?.let { iso ->
            runCatching { LocalDateTime.ofInstant(Instant.parse(iso), ZoneOffset.UTC) }.getOrNull()
          } ?: now
        val existing = existingSongsMap[id]
        if (existing == null) {
          val entity =
            SongEntity(
              id = id,
              title = title,
              duration = duration,
              thumbnailUrl = thumb,
              liked = true,
              likedDate = likedAt,
            )
          insert(entity)
          val restoredArtists = linkArtists(id, artistRaw)
          existingSongsMap[id] = com.nandu.harmonix.db.entities.Song(song = entity, artists = restoredArtists, album = null)
        } else {
          if (!existing.song.liked) {
            updateLikedStatus(id, true, likedAt)
          }
          if (existing.artists.isEmpty() && artistRaw.isNotBlank()) {
            val restoredArtists = linkArtists(id, artistRaw)
            existingSongsMap[id] = existing.copy(artists = restoredArtists)
          }
        }
      }

      playlistItems.forEach { item ->
        val obj = optObj(item) ?: return@forEach
        val id = optStr(obj["id"])?.takeIf { it.isNotBlank() } ?: return@forEach
        val name = optStr(obj["name"])?.takeIf { it.isNotBlank() } ?: return@forEach
        val existingPl = playlist(id).first()
        if (existingPl == null) {
          insert(PlaylistEntity(id = id, name = name, isEditable = true, isLocal = true))
        }
        val currentSongs = playlistSongs(id).first().map { it.song.id }.toMutableSet()
        var pos = currentSongs.size
        optArr(obj["tracks"]).forEach { trackEl ->
          val t = optObj(trackEl) ?: return@forEach
          val tid = optStr(t["id"])?.takeIf { it.isNotBlank() } ?: return@forEach
          val title = optStr(t["title"])?.takeIf { it.isNotBlank() } ?: "Unknown"
          val artistRaw = optStr(t["artist"]).orEmpty()
          val thumb = optStr(t["thumbnailUrl"])?.takeIf { it.isNotBlank() }
          val duration = optInt(t["durationSec"]) ?: -1
          val existing = existingSongsMap[tid]
          if (existing == null) {
            val entity = SongEntity(id = tid, title = title, duration = duration, thumbnailUrl = thumb)
            insert(entity)
            val restoredArtists = linkArtists(tid, artistRaw)
            existingSongsMap[tid] = com.nandu.harmonix.db.entities.Song(song = entity, artists = restoredArtists, album = null)
          } else if (existing.artists.isEmpty() && artistRaw.isNotBlank()) {
            val restoredArtists = linkArtists(tid, artistRaw)
            existingSongsMap[tid] = existing.copy(artists = restoredArtists)
          }
          if (currentSongs.add(tid)) {
            insert(PlaylistSongMap(playlistId = id, songId = tid, position = pos++))
          }
        }
      }
    }
  }

  private suspend fun com.nandu.harmonix.db.DatabaseDao.linkArtists(
    songId: String,
    artistRaw: String,
  ): List<ArtistEntity> {
    val names = artistRaw.split(", ").map { it.trim() }.filter { it.isNotBlank() }
    if (names.isEmpty()) return emptyList()
    return names.mapIndexed { pos, singleName ->
      val artist =
        artistByName(singleName)
          ?: ArtistEntity(id = ArtistEntity.generateArtistId(), name = singleName).also(::insert)
      insert(SongArtistMap(songId = songId, artistId = artist.id, position = pos))
      artist
    }
  }

  private fun cacheCloudExtras(cloud: JsonObject) {
    cachedCloudHistory = optArr(cloud["history"])
    cachedCloudPreferences = optObj(cloud["preferences"]) ?: JsonObject(emptyMap())
    cachedCloudTombstones = optArr(cloud["tombstones"])
  }

  private fun extractIds(elements: List<JsonElement>): Set<String> =
    elements.mapNotNull { optStr(optObj(it)?.get("id"))?.takeIf(String::isNotBlank) }.toSet()

  private fun contentHash(doc: JsonObject): String {
    val likes =
      optArr(doc["likes"]).mapNotNull { optStr(optObj(it)?.get("id")) }
    val playlists =
      optArr(doc["playlists"]).mapNotNull { pl ->
        val obj = optObj(pl) ?: return@mapNotNull null
        val id = optStr(obj["id"]) ?: return@mapNotNull null
        val name = optStr(obj["name"]).orEmpty()
        val tracks =
          optArr(obj["tracks"]).mapNotNull { optStr(optObj(it)?.get("id")) }
        "$id:$name:[${tracks.joinToString(",")}]"
      }
    return "${likes.joinToString(",")}|${playlists.joinToString(";")}"
  }

  private fun recordSyncState(uid: String, revision: Long, doc: JsonObject) {
    val likeIds = extractIds(optArr(doc["likes"]))
    val playlistIds = extractIds(optArr(doc["playlists"]))
    initialSyncedUid = uid
    lastRevision = revision
    lastSyncedLikeIds = likeIds
    lastSyncedPlaylistIds = playlistIds
    lastSyncedContentHash = contentHash(doc)
    prefs
      .edit()
      .putString("synced_uid", uid)
      .putLong("last_revision", revision)
      .putLong("last_sync_ms", System.currentTimeMillis())
      .putStringSet("synced_like_ids", likeIds)
      .putStringSet("synced_playlist_ids", playlistIds)
      .apply()
  }

  private suspend fun clearSyncTracking() =
    syncMutex.withLock {
      resetSyncTrackingLocked()
    }

  private fun resetSyncTrackingLocked() {
    initialSyncedUid = null
    lastRevision = 0L
    lastSyncedContentHash = null
    lastSyncedLikeIds = emptySet()
    lastSyncedPlaylistIds = emptySet()
    cachedCloudHistory = emptyList()
    cachedCloudPreferences = JsonObject(emptyMap())
    cachedCloudTombstones = emptyList()
    prefs
      .edit()
      .remove("synced_uid")
      .remove("last_revision")
      .remove("last_sync_ms")
      .remove("synced_like_ids")
      .remove("synced_playlist_ids")
      .apply()
  }

  private fun buildPutBody(revision: Long, doc: JsonObject): String =
    buildJsonObject {
        put("baseRevision", revision)
        put("doc", doc)
      }
      .toString()

  private fun parseRevision(raw: String, fallback: Long): Long =
    runCatching { optLong(optObj(json.parseToJsonElement(raw))?.get("revision"), fallback) }
      .getOrDefault(fallback)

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

  companion object {
    private const val TAG = "CloudSync"
    private val safeJson = Json { ignoreUnknownKeys = true }

    internal fun parseLibraryJson(raw: String): JsonObject =
      optObj(safeJson.parseToJsonElement(raw)) ?: JsonObject(emptyMap())

    internal fun optObj(el: JsonElement?): JsonObject? = el as? JsonObject

    internal fun optArr(el: JsonElement?): JsonArray = el as? JsonArray ?: JsonArray(emptyList())

    internal fun optStr(el: JsonElement?): String? =
      (el as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: (el as? JsonPrimitive)?.contentOrNull

    internal fun optInt(el: JsonElement?): Int? = (el as? JsonPrimitive)?.intOrNull

    internal fun optLong(el: JsonElement?, fallback: Long = 0L): Long =
      (el as? JsonPrimitive)?.longOrNull ?: fallback
  }
}
