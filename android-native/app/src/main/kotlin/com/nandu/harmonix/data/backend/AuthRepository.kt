package com.nandu.harmonix.data.backend

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nandu.harmonix.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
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

interface AuthGateway {
  suspend fun signUp(email: String, password: String): AuthSession

  suspend fun verifySignupOtp(email: String, token: String)

  suspend fun resendSignupOtp(email: String)

  suspend fun signInWithPassword(email: String, password: String): AuthSession

  suspend fun signInWithGoogleIdToken(idToken: String): AuthSession

  suspend fun requestPasswordReset(email: String)

  suspend fun confirmPasswordReset(email: String, token: String, newPassword: String)

  suspend fun refresh(session: AuthSession): AuthSession

  suspend fun signOut(session: AuthSession)
}

class AuthRefreshRevokedException(message: String) : IllegalStateException(message)

interface AuthSessionStore {
  fun load(): AuthSession?

  fun save(session: AuthSession)

  fun clear()
}

@Singleton
class AuthRepository
@Inject
constructor(
  private val gateway: AuthGateway,
  private val store: AuthSessionStore,
) {
  private val refreshMutex = Mutex()
  private val _currentUser = MutableStateFlow(store.load()?.user)
  val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

  private var pendingSignupEmail: String? = null
  private var pendingSignupSession: AuthSession? = null

  fun isConfigured(): Boolean =
    BuildConfig.FIREBASE_API_KEY.isNotBlank() &&
      BuildConfig.HARMONIX_API_URL.startsWith("https://", ignoreCase = true)

  suspend fun signUp(email: String, password: String) {
    val normalized = email.trim()
    val session = gateway.signUp(normalized, password)
    pendingSignupEmail = normalized.lowercase()
    pendingSignupSession = session
  }

  suspend fun confirmSignupOtp(email: String, token: String) {
    val normalized = email.trim()
    gateway.verifySignupOtp(normalized, token.trim())
    val pending = pendingSignupSession
    if (pending != null && pendingSignupEmail == normalized.lowercase()) {
      pendingSignupSession = null
      pendingSignupEmail = null
      setSession(pending)
    } else {
      throw IllegalStateException("Email verified! Please sign in with your email and password.")
    }
  }

  suspend fun resendSignupOtp(email: String) {
    gateway.resendSignupOtp(email.trim())
  }

  suspend fun signInWithPassword(email: String, password: String) {
    setSession(gateway.signInWithPassword(email.trim(), password))
  }

  suspend fun signInWithGoogleIdToken(idToken: String) {
    setSession(gateway.signInWithGoogleIdToken(idToken))
  }

  suspend fun requestPasswordReset(email: String) = gateway.requestPasswordReset(email.trim())

  suspend fun confirmPasswordReset(email: String, token: String, newPassword: String) {
    gateway.confirmPasswordReset(email.trim(), token.trim(), newPassword)
  }

  suspend fun accessToken(): String? =
    refreshMutex.withLock {
      val session = store.load() ?: return null
      if (session.expiresAt > System.currentTimeMillis() / 1000 + 60) return session.accessToken
      return try {
        gateway.refresh(session).also(::setSession).accessToken
      } catch (_: AuthRefreshRevokedException) {
        signOutLocal()
        null
      } catch (_: Exception) {
        null
      }
    }

  /** Validates the stored JWT session; refreshes if expired and signs out only if permanently revoked. */
  suspend fun ensureValidSession(): Boolean =
    refreshMutex.withLock {
      val session = store.load() ?: return false
      if (session.expiresAt > System.currentTimeMillis() / 1000 + 60) return true
      return try {
        gateway.refresh(session).also(::setSession)
        true
      } catch (_: AuthRefreshRevokedException) {
        signOutLocal()
        false
      } catch (_: Exception) {
        true // Keep cached session across transient 5xx/429/network errors
      }
    }

  fun currentSessionId(): String? =
    runCatching {
        val token = store.load()?.accessToken ?: return null
        val payload = token.split('.').getOrNull(1) ?: return null
        val decoded =
          Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val obj = Json.parseToJsonElement(String(decoded)).jsonObject
        obj["session_id"]?.jsonPrimitive?.content ?: obj["user_id"]?.jsonPrimitive?.content
      }
      .getOrNull()

  suspend fun signOut() {
    store.load()?.let { runCatching { gateway.signOut(it) } }
    signOutLocal()
  }

  fun signOutLocal() {
    pendingSignupSession = null
    pendingSignupEmail = null
    store.clear()
    _currentUser.value = null
  }

  private fun setSession(session: AuthSession) {
    store.save(session)
    _currentUser.value = session.user
  }
}

@Singleton
class FirebaseRestAuthGateway @Inject constructor() : AuthGateway {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }
  private val http =
    OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
  private val firebaseApiKey = BuildConfig.FIREBASE_API_KEY
  private val backendBase = BuildConfig.HARMONIX_API_URL.trimEnd('/')

  override suspend fun signUp(email: String, password: String): AuthSession {
    val raw =
      firebaseRequest(
        "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$firebaseApiKey",
        buildJsonObject {
            put("email", email)
            put("password", password)
            put("returnSecureToken", true)
          }
          .toString(),
      )
    val session = parseFirebaseAuthResponse(raw, fallbackEmail = email)
    // Send 6-digit email verification OTP via Harmonix backend (MongoDB + Mailer)
    backendPost(
      "/api/v1/auth/otp/send",
      buildJsonObject {
          put("email", email)
          put("purpose", "signup")
        }
        .toString(),
    )
    return session
  }

  override suspend fun verifySignupOtp(email: String, token: String) {
    backendPost(
      "/api/v1/auth/otp/verify",
      buildJsonObject {
          put("email", email)
          put("code", token)
          put("purpose", "signup")
        }
        .toString(),
    )
  }

  override suspend fun resendSignupOtp(email: String) {
    backendPost(
      "/api/v1/auth/otp/send",
      buildJsonObject {
          put("email", email)
          put("purpose", "signup")
        }
        .toString(),
    )
  }

  override suspend fun signInWithPassword(email: String, password: String): AuthSession {
    val raw =
      firebaseRequest(
        "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$firebaseApiKey",
        buildJsonObject {
            put("email", email)
            put("password", password)
            put("returnSecureToken", true)
          }
          .toString(),
      )
    return parseFirebaseAuthResponse(raw, fallbackEmail = email)
  }

  override suspend fun signInWithGoogleIdToken(idToken: String): AuthSession {
    val raw =
      firebaseRequest(
        "https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=$firebaseApiKey",
        buildJsonObject {
            put("postBody", "id_token=$idToken&providerId=google.com")
            put("requestUri", "http://localhost")
            put("returnIdpCredential", true)
            put("returnSecureToken", true)
          }
          .toString(),
      )
    return parseFirebaseAuthResponse(raw, fallbackEmail = "")
  }

  override suspend fun requestPasswordReset(email: String) {
    backendPost(
      "/api/v1/auth/password-reset/send",
      buildJsonObject { put("email", email) }.toString(),
    )
  }

  override suspend fun confirmPasswordReset(email: String, token: String, newPassword: String) {
    backendPost(
      "/api/v1/auth/password-reset/confirm",
      buildJsonObject {
          put("email", email)
          put("code", token)
          put("newPassword", newPassword)
        }
        .toString(),
    )
  }

  override suspend fun refresh(session: AuthSession): AuthSession =
    withContext(Dispatchers.IO) {
      require(firebaseApiKey.isNotBlank()) { "Firebase API key is missing" }
      val form =
        FormBody.Builder()
          .add("grant_type", "refresh_token")
          .add("refresh_token", session.refreshToken)
          .build()
      val request =
        Request.Builder()
          .url("https://securetoken.googleapis.com/v1/token?key=$firebaseApiKey")
          .post(form)
          .build()
      http.newCall(request).execute().use { response ->
        val text = response.body.string()
        if (!response.isSuccessful) {
          val msg = parseFirebaseError(text, response.code)
          if (
            response.code in listOf(400, 401, 403) &&
              (text.contains("INVALID_REFRESH_TOKEN", ignoreCase = true) ||
                text.contains("TOKEN_EXPIRED", ignoreCase = true) ||
                text.contains("USER_DISABLED", ignoreCase = true) ||
                text.contains("USER_NOT_FOUND", ignoreCase = true) ||
                text.contains("INVALID_GRANT", ignoreCase = true))
          ) {
            throw AuthRefreshRevokedException(msg)
          }
          throw IllegalStateException(msg)
        }
        val root = json.parseToJsonElement(text).jsonObject
        val idToken =
          root["id_token"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("Token refresh did not return an ID token")
        val refreshToken =
          root["refresh_token"]?.jsonPrimitive?.content ?: session.refreshToken
        val uid = root["user_id"]?.jsonPrimitive?.content ?: session.user.id
        val expiresIn = root["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
        AuthSession(
          accessToken = idToken,
          refreshToken = refreshToken,
          user = session.user.copy(id = uid),
          expiresAt = System.currentTimeMillis() / 1000 + expiresIn,
        )
      }
    }

  override suspend fun signOut(session: AuthSession) {
    // Firebase ID tokens are stateless JWTs; clearing local session signs out the client.
  }

  private suspend fun firebaseRequest(url: String, body: String): String =
    withContext(Dispatchers.IO) {
      require(firebaseApiKey.isNotBlank()) { "Firebase API key is missing" }
      val request =
        Request.Builder()
          .url(url)
          .header("Accept", "application/json")
          .post(body.toRequestBody("application/json".toMediaType()))
          .build()
      http.newCall(request).execute().use { response ->
        val text = response.body.string()
        if (!response.isSuccessful) {
          val msg = parseFirebaseError(text, response.code)
          if (
            response.code in listOf(400, 401, 403) &&
              (text.contains("INVALID_REFRESH_TOKEN", ignoreCase = true) ||
                text.contains("TOKEN_EXPIRED", ignoreCase = true) ||
                text.contains("USER_DISABLED", ignoreCase = true) ||
                text.contains("USER_NOT_FOUND", ignoreCase = true) ||
                text.contains("INVALID_GRANT", ignoreCase = true))
          ) {
            throw AuthRefreshRevokedException(msg)
          }
          throw IllegalStateException(msg)
        }
        text
      }
    }

  private suspend fun backendPost(path: String, body: String): String =
    withContext(Dispatchers.IO) {
      require(backendBase.startsWith("http")) { "Harmonix backend URL is missing" }
      val request =
        Request.Builder()
          .url(backendBase + path)
          .header("Accept", "application/json")
          .post(body.toRequestBody("application/json".toMediaType()))
          .build()
      http.newCall(request).execute().use { response ->
        val text = response.body.string()
        if (!response.isSuccessful) {
          val message =
            runCatching { json.parseToJsonElement(text).jsonObject["message"]?.jsonPrimitive?.content }
              .getOrNull()
              ?: runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.content }
                .getOrNull()
              ?: "Backend request failed (${response.code})"
          throw IllegalStateException(message)
        }
        text
      }
    }

  private fun parseFirebaseAuthResponse(raw: String, fallbackEmail: String): AuthSession {
    val root = json.parseToJsonElement(raw).jsonObject
    val idToken =
      root["idToken"]?.jsonPrimitive?.content
        ?: throw IllegalStateException("Firebase auth response did not include an idToken")
    val refreshToken = root["refreshToken"]?.jsonPrimitive?.content.orEmpty()
    val uid = root["localId"]?.jsonPrimitive?.content.orEmpty()
    val email = root["email"]?.jsonPrimitive?.content ?: fallbackEmail
    val expiresIn = root["expiresIn"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
    return AuthSession(
      accessToken = idToken,
      refreshToken = refreshToken,
      user = AuthUser(id = uid, email = email),
      expiresAt = System.currentTimeMillis() / 1000 + expiresIn,
    )
  }

  private fun parseFirebaseError(raw: String, code: Int): String {
    val rawMsg =
      runCatching {
          json.parseToJsonElement(raw).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        }
        .getOrNull()
    return when (rawMsg) {
      "EMAIL_EXISTS" -> "An account with this email already exists. Please sign in."
      "EMAIL_NOT_FOUND", "INVALID_PASSWORD", "INVALID_LOGIN_CREDENTIALS" ->
        "Invalid email or password."
      "USER_DISABLED" -> "This account has been disabled."
      "TOO_MANY_ATTEMPTS_TRY_LATER" -> "Too many attempts. Please try again later."
      "WEAK_PASSWORD" -> "Password must be at least 6 characters."
      "INVALID_EMAIL" -> "Please enter a valid email address."
      null -> "Firebase request failed ($code)"
      else -> rawMsg
    }
  }
}

@Singleton
class EncryptedAuthSessionStore @Inject constructor(@ApplicationContext context: Context) :
  AuthSessionStore {
  private val prefs = context.getSharedPreferences("harmonix_auth_session", Context.MODE_PRIVATE)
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
    private const val KEY_ALIAS = "harmonix_firebase_session"
  }
}
