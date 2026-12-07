package com.nandu.harmonix.data.backend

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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class DeviceLoginRequest(
  val id: String,
  val device_name: String,
  val device_type: String,
  val created_at: String,
)

@Serializable
data class DeviceSession(
  val id: String,
  val device_name: String,
  val device_type: String,
  val last_seen_at: String? = null,
)

interface DeviceLoginGateway {
  suspend fun listPending(): List<DeviceLoginRequest>

  suspend fun transition(id: String, approve: Boolean)

  suspend fun registerPushToken(token: String)

  suspend fun unregisterPushToken(token: String)

  suspend fun listSessions(): List<DeviceSession>

  suspend fun revokeSession(id: String)

  suspend fun registerSession()
}

@Singleton
class DeviceLoginRepository @Inject constructor(private val gateway: DeviceLoginGateway) {
  private val _pendingRequests = MutableStateFlow<List<DeviceLoginRequest>>(emptyList())
  val pendingRequests: StateFlow<List<DeviceLoginRequest>> = _pendingRequests.asStateFlow()
  private val seenNotifications = LinkedHashSet<String>()

  suspend fun refreshPending() {
    _pendingRequests.value = gateway.listPending()
  }

  suspend fun approve(id: String) {
    gateway.transition(id, true)
    refreshPending()
  }

  suspend fun deny(id: String) {
    gateway.transition(id, false)
    refreshPending()
  }

  suspend fun registerPushToken(token: String) = gateway.registerPushToken(token)

  suspend fun unregisterPushToken(token: String) = gateway.unregisterPushToken(token)

  suspend fun listSessions() = gateway.listSessions()

  suspend fun revokeSession(id: String) = gateway.revokeSession(id)

  suspend fun registerSession() = gateway.registerSession()

  @Synchronized
  fun acceptNotification(requestId: String): Boolean {
    if (requestId.isBlank() || !seenNotifications.add(requestId)) return false
    if (seenNotifications.size > 100) seenNotifications.remove(seenNotifications.first())
    return true
  }
}

@Singleton
class RenderDeviceLoginGateway @Inject constructor(private val auth: AuthRepository) :
  DeviceLoginGateway {
  private val json = Json { ignoreUnknownKeys = true }
  private val http =
    OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
  private val base = BuildConfig.HARMONIX_API_URL.trimEnd('/')

  override suspend fun listPending(): List<DeviceLoginRequest> =
    request("GET", "/api/v1/me/device-login-requests")["requests"]
      ?.jsonArray
      ?.map { json.decodeFromJsonElement<DeviceLoginRequest>(it) }
      .orEmpty()

  override suspend fun transition(id: String, approve: Boolean) {
    request(
      "POST",
      "/api/v1/me/device-login-requests/$id/${if (approve) "approve" else "deny"}",
      "{}",
    )
  }

  override suspend fun registerPushToken(token: String) {
    request(
      "PUT",
      "/api/v1/me/push-devices",
      buildJsonObject {
          put("token", token)
          put("platform", "android")
        }
        .toString(),
    )
  }

  override suspend fun unregisterPushToken(token: String) {
    request(
      "DELETE",
      "/api/v1/me/push-devices",
      buildJsonObject { put("token", token) }.toString(),
    )
  }

  override suspend fun listSessions(): List<DeviceSession> =
    request("GET", "/api/v1/me/sessions")["sessions"]
      ?.jsonArray
      ?.map { el ->
        val obj = el.jsonObject
        DeviceSession(
          id = obj["sessionId"]?.jsonPrimitive?.content ?: obj["id"]?.jsonPrimitive?.content.orEmpty(),
          device_name =
            obj["deviceName"]?.jsonPrimitive?.content
              ?: obj["device_name"]?.jsonPrimitive?.content
              ?: "Harmonix Client",
          device_type =
            obj["platform"]?.jsonPrimitive?.content
              ?: obj["device_type"]?.jsonPrimitive?.content
              ?: "android",
          last_seen_at =
            obj["lastActive"]?.jsonPrimitive?.content
              ?: obj["last_seen_at"]?.jsonPrimitive?.content,
        )
      }
      .orEmpty()

  override suspend fun revokeSession(id: String) {
    request("DELETE", "/api/v1/me/sessions/$id")
  }

  override suspend fun registerSession() {
    val name = android.os.Build.MODEL?.take(80).orEmpty().ifBlank { "Android device" }
    request(
      "POST",
      "/api/v1/me/sessions/register",
      buildJsonObject {
          put("deviceName", name)
          put("platform", "android")
          put("clientVersion", BuildConfig.VERSION_NAME)
        }
        .toString(),
    )
  }

  private suspend fun request(method: String, path: String, body: String? = null): JsonObject =
    withContext(Dispatchers.IO) {
      require(base.startsWith("https://")) { "Harmonix API URL is not configured" }
      val token =
        auth.accessToken() ?: throw IllegalStateException("Sign in to manage trusted devices")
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
      http.newCall(builder.build()).execute().use { response ->
        val raw = response.body.string()
        if (!response.isSuccessful) {
          throw IllegalStateException("Harmonix API request failed (${response.code})")
        }
        if (raw.isBlank()) buildJsonObject {} else json.parseToJsonElement(raw).jsonObject
      }
    }
}
