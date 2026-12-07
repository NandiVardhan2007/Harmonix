package com.nandu.harmonix.data.backend

import android.util.Base64
import com.nandu.harmonix.BuildConfig
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class ListeningStatusDto(
  val isListening: Boolean = false,
  val trackId: String? = null,
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  val artworkUrl: String? = null,
  val updatedAt: Long? = null,
)

@Serializable
data class UserProfileDto(
  val _id: String = "",
  val email: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String = "",
  val country: String = "",
  val lastActiveAt: Long? = null,
  val listeningStatus: ListeningStatusDto? = null,
)

@Serializable
data class TopStatEntryDto(
  val name: String? = null,
  val trackId: String? = null,
  val title: String? = null,
  val artist: String? = null,
  val count: Int = 0,
)

@Serializable
data class CloudStatsDto(
  val totalPlays: Long = 0L,
  val totalListeningMs: Long = 0L,
  val streakDays: Int = 0,
  val topArtists: List<TopStatEntryDto> = emptyList(),
  val topTracks: List<TopStatEntryDto> = emptyList(),
  val topGenres: List<TopStatEntryDto> = emptyList(),
  val lastPlayedAt: Long? = null,
)

@Serializable
data class UserProfileSummary(
  val user: UserProfileDto = UserProfileDto(),
  val stats: CloudStatsDto = CloudStatsDto(),
  val friendsCount: Int = 0,
  val playlistsCount: Int = 0,
  val likedCount: Int = 0,
)

@Serializable
data class FriendUserCard(
  val uid: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String = "",
  val lastActiveAt: Long? = null,
  val listeningStatus: ListeningStatusDto? = null,
  val since: Long? = null,
)

@Serializable
data class FriendRequestDto(
  val requestId: String = "",
  val from: FriendUserCard? = null,
  val to: FriendUserCard? = null,
  val createdAt: Long? = null,
)

@Serializable
data class FriendsOverview(
  val friends: List<FriendUserCard> = emptyList(),
  val incomingRequests: List<FriendRequestDto> = emptyList(),
  val outgoingRequests: List<FriendRequestDto> = emptyList(),
)

@Serializable
data class UsernameAvailability(
  val available: Boolean = false,
  val username: String = "",
  val reason: String? = null,
)

@Singleton
class SocialProfileRepository
@Inject
constructor(
  private val auth: AuthRepository,
) {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }
  private val http =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .build()
  private val base = BuildConfig.HARMONIX_API_URL.trimEnd('/')

  private val _profile = MutableStateFlow<UserProfileSummary?>(null)
  val profile: StateFlow<UserProfileSummary?> = _profile.asStateFlow()

  private val _friendsOverview = MutableStateFlow(FriendsOverview())
  val friendsOverview: StateFlow<FriendsOverview> = _friendsOverview.asStateFlow()

  suspend fun refreshProfile(): UserProfileSummary {
    val raw = request("GET", "/api/v1/me/profile")
    val summary = json.decodeFromString(UserProfileSummary.serializer(), raw)
    _profile.value = summary
    return summary
  }

  suspend fun checkUsernameAvailable(username: String): UsernameAvailability {
    val encoded = java.net.URLEncoder.encode(username.trim(), "UTF-8")
    val raw = request("GET", "/api/v1/me/username-available?username=$encoded")
    return json.decodeFromString(UsernameAvailability.serializer(), raw)
  }

  suspend fun updateProfile(
    displayName: String? = null,
    username: String? = null,
    avatarUrl: String? = null,
    country: String? = null,
  ): UserProfileDto {
    val body = buildJsonObject {
      if (displayName != null) put("displayName", displayName)
      if (username != null) put("username", username)
      if (avatarUrl != null) put("avatarUrl", avatarUrl)
      if (country != null) put("country", country)
    }
    val raw = request("PUT", "/api/v1/me", body.toString())
    val updatedUser = json.decodeFromString(UserProfileDto.serializer(), raw)
    _profile.value =
      _profile.value?.copy(user = updatedUser) ?: UserProfileSummary(user = updatedUser)
    return updatedUser
  }

  suspend fun uploadAvatarBytes(bytes: ByteArray, contentType: String = "image/jpeg"): String {
    val mime = contentType.trim().lowercase().ifBlank { "image/jpeg" }
    val dataUrl = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    val payload = buildJsonObject {
      put("dataUrl", dataUrl)
      put("contentType", mime)
    }.toString()

    val (status, raw) = requestRaw("POST", "/api/v1/files/avatar", payload)
    if (status in 200..299) {
      val obj = json.parseToJsonElement(raw).jsonObject
      val url = obj["avatarUrl"]?.jsonPrimitive?.content.orEmpty()
      if (url.isNotBlank()) {
        _profile.value =
          _profile.value?.let { it.copy(user = it.user.copy(avatarUrl = url)) }
        return url
      }
    }

    // Fallback when R2 object storage isn't configured: store data URL directly in user doc
    updateProfile(avatarUrl = dataUrl)
    return dataUrl
  }

  suspend fun updateLivePresence(
    isListening: Boolean,
    trackId: String? = null,
    title: String? = null,
    artist: String? = null,
    album: String? = null,
    artworkUrl: String? = null,
    durationMs: Long = 0L,
    positionMs: Long = 0L,
  ) {
    val body = buildJsonObject {
      put("isListening", isListening)
      if (trackId != null) put("trackId", trackId)
      if (title != null) put("title", title)
      if (artist != null) put("artist", artist)
      if (album != null) put("album", album)
      if (artworkUrl != null) put("artworkUrl", artworkUrl)
      put("durationMs", durationMs)
      put("positionMs", positionMs)
    }.toString()

    val (status, raw) = requestRaw("PUT", "/api/v1/me/presence", body)
    if (status in 200..299 && raw.isNotBlank()) {
      runCatching {
        val statusObj = json.parseToJsonElement(raw).jsonObject["listeningStatus"]?.jsonObject
        if (statusObj != null) {
          val parsed = json.decodeFromJsonElement(ListeningStatusDto.serializer(), statusObj)
          _profile.value = _profile.value?.let { it.copy(user = it.user.copy(listeningStatus = parsed)) }
        }
      }
    }
  }

  suspend fun recordPlayEvent(
    trackId: String,
    title: String,
    artist: String,
    genre: String = "",
    durationMs: Long = 0L,
  ) {
    val body = buildJsonObject {
      put("trackId", trackId)
      put("title", title)
      put("artist", artist)
      if (genre.isNotBlank()) put("genre", genre)
      put("durationMs", durationMs)
    }.toString()
    runCatching { requestRaw("POST", "/api/v1/me/stats/play", body) }
  }

  suspend fun pushTasteSignal(
    action: String,
    trackId: String?,
    artist: String,
    genre: String = "",
    weight: Double = 1.0,
  ) {
    if (auth.currentUser.value == null) return
    val body = buildJsonObject {
      put("action", action)
      if (!trackId.isNullOrBlank()) put("trackId", trackId)
      if (artist.isNotBlank()) put("artist", artist)
      if (genre.isNotBlank()) put("genre", genre)
      put("weight", weight)
    }.toString()
    runCatching { requestRaw("POST", "/api/v1/me/taste/signal", body) }
  }

  suspend fun syncTasteProfile(
    genres: Map<String, Double>,
    artists: Map<String, Double>,
  ) {
    if (auth.currentUser.value == null) return
    val body = buildJsonObject {
      put(
        "genres",
        buildJsonObject {
          genres.entries.take(40).forEach { (k, v) -> put(k, v) }
        },
      )
      put(
        "artists",
        buildJsonObject {
          artists.entries.take(60).forEach { (k, v) -> put(k, v) }
        },
      )
    }.toString()
    runCatching { requestRaw("PUT", "/api/v1/me/taste", body) }
  }

  suspend fun syncRecommendations(
    items: List<Triple<String, String, String>>,
    artists: List<String>,
    modelVersion: String = "harmonix-taste-ml-v1",
  ) {
    if (auth.currentUser.value == null || items.isEmpty()) return
    val body = buildJsonObject {
      put(
        "items",
        buildJsonArray {
          items.take(30).forEach { (id, title, artist) ->
            add(
              buildJsonObject {
                put("trackId", id)
                put("title", title)
                put("artist", artist)
              },
            )
          }
        },
      )
      put(
        "artists",
        buildJsonArray {
          artists.distinct().take(20).forEach { add(it) }
        },
      )
      put("modelVersion", modelVersion)
    }.toString()
    runCatching { requestRaw("PUT", "/api/v1/me/recommendations", body) }
  }

  suspend fun refreshFriends(): FriendsOverview {
    val raw = request("GET", "/api/v1/friends")
    val overview = json.decodeFromString(FriendsOverview.serializer(), raw)
    _friendsOverview.value = overview
    return overview
  }

  suspend fun searchUsers(query: String): List<FriendUserCard> {
    val q = query.trim()
    if (q.length < 2) return emptyList()
    val encoded = java.net.URLEncoder.encode(q, "UTF-8")
    val raw = request("GET", "/api/v1/friends/search?q=$encoded")
    val root = json.parseToJsonElement(raw).jsonObject
    val arr = root["users"] ?: return emptyList()
    return json.decodeFromString(
      kotlinx.serialization.builtins.ListSerializer(FriendUserCard.serializer()),
      arr.toString(),
    )
  }

  suspend fun sendFriendRequest(usernameOrUid: String, isUid: Boolean = false): String {
    val body = buildJsonObject {
      if (isUid) put("toUid", usernameOrUid) else put("username", usernameOrUid)
    }.toString()
    val raw = request("POST", "/api/v1/friends/request", body)
    val status =
      runCatching { json.parseToJsonElement(raw).jsonObject["status"]?.jsonPrimitive?.content }
        .getOrNull() ?: "pending"
    runCatching { refreshFriends() }
    return status
  }

  suspend fun respondToFriendRequest(requestId: String, accept: Boolean) {
    val body = buildJsonObject {
      put("requestId", requestId)
      put("action", if (accept) "accept" else "reject")
    }.toString()
    request("POST", "/api/v1/friends/respond", body)
    runCatching { refreshFriends() }
  }

  suspend fun removeFriend(friendUid: String) {
    request("DELETE", "/api/v1/friends/$friendUid")
    runCatching { refreshFriends() }
  }

  fun clearLocal() {
    _profile.value = null
    _friendsOverview.value = FriendsOverview()
  }

  private suspend fun request(method: String, path: String, body: String? = null): String {
    val (status, raw) = requestRaw(method, path, body)
    if (status !in 200..299) {
      val msg =
        runCatching { json.parseToJsonElement(raw).jsonObject["message"]?.jsonPrimitive?.content }
          .getOrNull()
          ?: runCatching { json.parseToJsonElement(raw).jsonObject["error"]?.jsonPrimitive?.content }
            .getOrNull()
          ?: "Request failed ($status)"
      throw IllegalStateException(msg)
    }
    return raw
  }

  private suspend fun requestRaw(
    method: String,
    path: String,
    body: String? = null,
  ): Pair<Int, String> =
    withContext(Dispatchers.IO) {
      require(base.startsWith("http")) { "Harmonix API URL is not configured" }
      val token = auth.accessToken() ?: throw IllegalStateException("Not signed in to Harmonix")
      val builder =
        Request.Builder()
          .url(base + path)
          .header("Authorization", "Bearer $token")
          .header("Accept", "application/json")
      val payload = body?.toRequestBody("application/json".toMediaType())
      when (method) {
        "POST" -> builder.post(payload ?: "{}".toRequestBody("application/json".toMediaType()))
        "PUT" -> builder.put(payload ?: "{}".toRequestBody("application/json".toMediaType()))
        "DELETE" -> if (payload == null) builder.delete() else builder.delete(payload)
        else -> builder.get()
      }
      http.newCall(builder.build()).execute().use { resp ->
        resp.code to resp.body.string()
      }
    }
}
