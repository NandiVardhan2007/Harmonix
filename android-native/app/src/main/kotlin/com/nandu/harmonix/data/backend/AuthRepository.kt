package com.nandu.harmonix.data.backend

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nandu.harmonix.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class AuthUser(val id: String, val email: String)

@Serializable
data class AuthSession(
  val accessToken: String,
  val refreshToken: String,
  val user: AuthUser,
  val expiresAt: Long,
)

interface SupabaseAuthGateway {
  suspend fun signUp(email: String, password: String)

  suspend fun verifySignupOtp(email: String, token: String): AuthSession

  suspend fun signInWithPassword(email: String, password: String): AuthSession

  suspend fun requestPasswordReset(email: String)

  suspend fun verifyRecoveryOtp(email: String, token: String): AuthSession

  suspend fun updatePassword(session: AuthSession, password: String)

  suspend fun refresh(session: AuthSession): AuthSession

  suspend fun exchangeOAuthCode(code: String, verifier: String): AuthSession

  suspend fun signOut(session: AuthSession)

  fun googleOAuthUrl(challenge: String): String
}

interface AuthSessionStore {
  fun load(): AuthSession?

  fun save(session: AuthSession)

  fun clear()

  fun savePkceVerifier(verifier: String) {}

  fun loadPkceVerifier(): String? = null

  fun clearPkceVerifier() {}
}

@Singleton
class AuthRepository
@Inject
constructor(
  private val gateway: SupabaseAuthGateway,
  private val store: AuthSessionStore,
) {
  private val _currentUser = MutableStateFlow(store.load()?.user)
  val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

  fun isConfigured(): Boolean =
    BuildConfig.SUPABASE_URL.startsWith("https://") && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

  suspend fun signUp(email: String, password: String) = gateway.signUp(email.trim(), password)

  suspend fun confirmSignupOtp(email: String, token: String) {
    setSession(gateway.verifySignupOtp(email.trim(), token.trim()))
  }

  suspend fun signInWithPassword(email: String, password: String) {
    setSession(gateway.signInWithPassword(email.trim(), password))
  }

  suspend fun requestPasswordReset(email: String) = gateway.requestPasswordReset(email.trim())

  suspend fun confirmPasswordReset(email: String, token: String, newPassword: String) {
    val temporary = gateway.verifyRecoveryOtp(email.trim(), token.trim())
    try {
      gateway.updatePassword(temporary, newPassword)
    } finally {
      runCatching { gateway.signOut(temporary) }
    }
  }

  suspend fun acceptOAuthCallback(uri: Uri, verifier: String) {
    val fragmentParams =
      uri.fragment
        ?.split("&")
        ?.mapNotNull { part ->
          val idx = part.indexOf('=')
          if (idx > 0) {
            java.net.URLDecoder.decode(part.substring(0, idx), Charsets.UTF_8.name()) to
              java.net.URLDecoder.decode(part.substring(idx + 1), Charsets.UTF_8.name())
          } else null
        }
        ?.toMap()
        .orEmpty()
    val error =
      uri.getQueryParameter("error_description")
        ?: uri.getQueryParameter("error")
        ?: fragmentParams["error_description"]
        ?: fragmentParams["error"]
    require(error.isNullOrBlank()) { error ?: "Google sign-in was cancelled" }
    val code = uri.getQueryParameter("code")
    if (!code.isNullOrBlank()) {
      setSession(gateway.exchangeOAuthCode(code, verifier))
      return
    }
    val accessToken = fragmentParams["access_token"]
    val refreshToken = fragmentParams["refresh_token"]
    if (!accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank()) {
      setSession(
        gateway.refresh(
          AuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            user = AuthUser(id = "", email = ""),
            expiresAt = 0L,
          ),
        ),
      )
      return
    }
    throw IllegalArgumentException("OAuth callback did not contain a code")
  }

  suspend fun googleOAuthUrl(): String {
    val verifierBytes = ByteArray(32).also(SecureRandom()::nextBytes)
    val verifier =
      Base64.encodeToString(
        verifierBytes,
        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
      )
    val challenge =
      Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
      )
    store.savePkceVerifier(verifier)
    return gateway.googleOAuthUrl(challenge)
  }

  suspend fun acceptOAuthCallback(uri: Uri) {
    val verifier =
      store.loadPkceVerifier()
        ?: throw IllegalStateException("Google sign-in expired. Please try again.")
    try {
      acceptOAuthCallback(uri, verifier)
    } finally {
      store.clearPkceVerifier()
    }
  }

  suspend fun accessToken(): String? {
    val session = store.load() ?: return null
    if (session.expiresAt > System.currentTimeMillis() / 1000 + 60) return session.accessToken
    return try {
      gateway.refresh(session).also(::setSession).accessToken
    } catch (e: java.io.IOException) {
      null
    } catch (_: Exception) {
      signOutLocal()
      null
    }
  }

  /** Validates the stored JWT session; refreshes if expired and signs out only if revoked/expired. */
  suspend fun ensureValidSession(): Boolean {
    val session = store.load() ?: return false
    if (session.expiresAt > System.currentTimeMillis() / 1000 + 60) return true
    return try {
      gateway.refresh(session).also(::setSession)
      true
    } catch (_: java.io.IOException) {
      true // Keep cached session when offline
    } catch (_: Exception) {
      signOutLocal()
      false
    }
  }

  fun currentSessionId(): String? =
    runCatching {
        val token = store.load()?.accessToken ?: return null
        val payload = token.split('.').getOrNull(1) ?: return null
        val decoded =
          Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        Json.parseToJsonElement(String(decoded)).jsonObject["session_id"]?.jsonPrimitive?.content
      }
      .getOrNull()

  suspend fun signOut() {
    store.load()?.let { runCatching { gateway.signOut(it) } }
    signOutLocal()
  }

  fun signOutLocal() {
    store.clear()
    store.clearPkceVerifier()
    _currentUser.value = null
  }

  private fun setSession(session: AuthSession) {
    store.save(session)
    _currentUser.value = session.user
  }
}

@Singleton
class SupabaseRestAuthGateway @Inject constructor() : SupabaseAuthGateway {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }
  private val http =
    OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
  private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
  private val key = BuildConfig.SUPABASE_ANON_KEY

  override suspend fun signUp(email: String, password: String) {
    request("POST", "/auth/v1/signup", body = authBody(email, password))
  }

  override suspend fun verifySignupOtp(email: String, token: String) =
    parseSession(
      request(
        "POST",
        "/auth/v1/verify",
        body =
          buildJsonObject {
              put("type", "signup")
              put("email", email)
              put("token", token)
            }
            .toString(),
      ),
    )

  override suspend fun signInWithPassword(email: String, password: String) =
    parseSession(
      request("POST", "/auth/v1/token?grant_type=password", body = authBody(email, password)),
    )

  override suspend fun requestPasswordReset(email: String) {
    request("POST", "/auth/v1/recover", body = buildJsonObject { put("email", email) }.toString())
  }

  override suspend fun verifyRecoveryOtp(email: String, token: String) =
    parseSession(
      request(
        "POST",
        "/auth/v1/verify",
        body =
          buildJsonObject {
              put("type", "recovery")
              put("email", email)
              put("token", token)
            }
            .toString(),
      ),
    )

  override suspend fun updatePassword(session: AuthSession, password: String) {
    request(
      "PUT",
      "/auth/v1/user",
      bearer = session.accessToken,
      body = buildJsonObject { put("password", password) }.toString(),
    )
  }

  override suspend fun refresh(session: AuthSession) =
    parseSession(
      request(
        "POST",
        "/auth/v1/token?grant_type=refresh_token",
        body = buildJsonObject { put("refresh_token", session.refreshToken) }.toString(),
      ),
    )

  override suspend fun exchangeOAuthCode(code: String, verifier: String) =
    parseSession(
      request(
        "POST",
        "/auth/v1/token?grant_type=pkce",
        body =
          buildJsonObject {
              put("auth_code", code)
              put("code_verifier", verifier)
            }
            .toString(),
      ),
    )

  override suspend fun signOut(session: AuthSession) {
    request("POST", "/auth/v1/logout", bearer = session.accessToken)
  }

  override fun googleOAuthUrl(challenge: String): String {
    require(base.startsWith("https://") && key.isNotBlank()) {
      "Supabase client configuration is missing"
    }
    return "$base/auth/v1/authorize?provider=google&redirect_to=${enc(EncryptedAuthSessionStore.REDIRECT_URI)}&code_challenge=$challenge&code_challenge_method=s256&apikey=${enc(key)}"
  }

  private fun authBody(email: String, password: String) =
    buildJsonObject {
        put("email", email)
        put("password", password)
      }
      .toString()

  private fun enc(value: String) = java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

  private suspend fun request(
    method: String,
    path: String,
    bearer: String? = null,
    body: String? = null,
  ): String =
    withContext(Dispatchers.IO) {
      require(base.startsWith("https://") && key.isNotBlank()) {
        "Supabase client configuration is missing"
      }
      val builder =
        Request.Builder()
          .url(base + path)
          .header("apikey", key)
          .header("Accept", "application/json")
      if (bearer != null) builder.header("Authorization", "Bearer $bearer")
      val requestBody = body?.toRequestBody("application/json".toMediaType())
      when (method) {
        "POST" -> builder.post(requestBody ?: "".toRequestBody(null))
        "PUT" -> builder.put(requestBody ?: "".toRequestBody(null))
        else -> builder.method(method, requestBody)
      }
      http.newCall(builder.build()).execute().use { response ->
        val text = response.body.string()
        if (!response.isSuccessful) {
          val message =
            runCatching { json.parseToJsonElement(text).jsonObject["msg"]?.jsonPrimitive?.content }
              .getOrNull() ?: "Supabase request failed (${response.code})"
          throw IllegalStateException(message)
        }
        text
      }
    }

  private fun parseSession(raw: String): AuthSession {
    val root = json.parseToJsonElement(raw).jsonObject
    val user =
      root["user"]?.jsonObject
        ?: throw IllegalStateException("Auth response did not include a user")
    val access =
      root["access_token"]?.jsonPrimitive?.content
        ?: throw IllegalStateException("Auth response did not include a session")
    return AuthSession(
      accessToken = access,
      refreshToken = root["refresh_token"]?.jsonPrimitive?.content.orEmpty(),
      user =
        AuthUser(
          user["id"]?.jsonPrimitive?.content.orEmpty(),
          user["email"]?.jsonPrimitive?.content.orEmpty(),
        ),
      expiresAt =
        root["expires_at"]?.jsonPrimitive?.longOrNull
          ?: (System.currentTimeMillis() / 1000 +
            (root["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600)),
    )
  }
}

@Singleton
class EncryptedAuthSessionStore @Inject constructor(@ApplicationContext context: Context) :
  AuthSessionStore {
  private val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
  private val json = Json { ignoreUnknownKeys = true }

  override fun load(): AuthSession? =
    runCatching {
        val iv = prefs.getString("iv", null) ?: return null
        val encrypted = prefs.getString("data", null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b64d(iv)))
        json.decodeFromString<AuthSession>(String(cipher.doFinal(b64d(encrypted))))
      }
      .getOrNull()

  override fun save(session: AuthSession) {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key())
    prefs
      .edit()
      .putString("iv", b64e(cipher.iv))
      .putString("data", b64e(cipher.doFinal(json.encodeToString(session).toByteArray())))
      .apply()
  }

  override fun clear() {
    prefs.edit().remove("iv").remove("data").apply()
  }

  override fun savePkceVerifier(verifier: String) {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key())
    prefs
      .edit()
      .putString("pkce_iv", b64e(cipher.iv))
      .putString("pkce_data", b64e(cipher.doFinal(verifier.toByteArray())))
      .apply()
  }

  override fun loadPkceVerifier(): String? =
    runCatching {
        val iv = prefs.getString("pkce_iv", null) ?: return null
        val encrypted = prefs.getString("pkce_data", null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b64d(iv)))
        String(cipher.doFinal(b64d(encrypted)))
      }
      .getOrNull()

  override fun clearPkceVerifier() {
    prefs.edit().remove("pkce_iv").remove("pkce_data").apply()
  }

  private fun key(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .build(),
    )
    return generator.generateKey()
  }

  private fun b64e(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

  private fun b64d(value: String) = Base64.decode(value, Base64.NO_WRAP)

  companion object {
    private const val KEY_ALIAS = "harmonix_supabase_session"
    const val REDIRECT_URI = "harmonix://auth/callback"
  }
}
