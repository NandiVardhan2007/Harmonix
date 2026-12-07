package com.nandu.harmonix.data.backend

import android.content.Context
import com.nandu.harmonix.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

@Singleton
class SupportRepository @Inject constructor(@ApplicationContext context: Context) {
  private val prefs = context.getSharedPreferences("harmonix_support", Context.MODE_PRIVATE)
  private val http =
    OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
  private val _diagnosticsSharing = MutableStateFlow(prefs.getBoolean(KEY_DIAGNOSTICS, false))
  val diagnosticsSharing = _diagnosticsSharing.asStateFlow()
  private val _userAgreementAccepted = MutableStateFlow(prefs.getBoolean(KEY_USER_AGREEMENT, false))
  val userAgreementAccepted = _userAgreementAccepted.asStateFlow()

  fun isConfigured(): Boolean {
    val base = BuildConfig.HARMONIX_API_URL.trimEnd('/')
    return base.startsWith("https://") || base.startsWith("http://10.0.2.2")
  }

  suspend fun submitFeedback(message: String) =
    post("feedback", JSONObject().put("message", message.trim()))

  suspend fun submitContact(name: String, email: String, message: String) =
    post(
      "contact",
      JSONObject()
        .put("name", name.trim())
        .put("email", email.trim())
        .put("message", message.trim()),
    )

  fun setUserAgreementAccepted(accepted: Boolean) {
    prefs.edit().putBoolean(KEY_USER_AGREEMENT, accepted).apply()
    _userAgreementAccepted.value = accepted
  }

  suspend fun setDiagnosticsSharingEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_DIAGNOSTICS, enabled).apply()
    _diagnosticsSharing.value = enabled
    if (enabled) retryQueuedCrashReports()
  }

  /** Store only allowlisted, bounded diagnostic fields. Upload is always consent-gated. */
  suspend fun submitCrashReport(report: Map<String, String>) {
    val safe = JSONObject()
    listOf("component", "message", "appVersion", "os", "arch").forEach { key ->
      report[key]?.take(1200)?.let { safe.put(key, it) }
    }
    if (!_diagnosticsSharing.value) {
      enqueue(safe)
      return
    }
    runCatching {
        post(
          "crash-reports",
          JSONObject().put("diagnosticsSharingEnabled", true).put("report", safe),
        )
      }
      .onFailure { enqueue(safe) }
  }

  suspend fun retryQueuedCrashReports() {
    if (!_diagnosticsSharing.value) return
    val queued = runCatching { JSONArray(prefs.getString(KEY_QUEUE, "[]")) }.getOrDefault(JSONArray())
    if (queued.length() == 0) return
    val remaining = JSONArray()
    for (index in 0 until queued.length()) {
      val report = queued.optJSONObject(index) ?: continue
      val sent =
        runCatching {
            post(
              "crash-reports",
              JSONObject().put("diagnosticsSharingEnabled", true).put("report", report),
            )
          }
          .isSuccess
      if (!sent) remaining.put(report)
    }
    prefs.edit().putString(KEY_QUEUE, remaining.toString()).apply()
  }

  private fun enqueue(report: JSONObject) {
    val queued = runCatching { JSONArray(prefs.getString(KEY_QUEUE, "[]")) }.getOrDefault(JSONArray())
    queued.put(report)
    val bounded = JSONArray()
    for (i in maxOf(0, queued.length() - 5) until queued.length()) {
      bounded.put(queued.getJSONObject(i))
    }
    prefs.edit().putString(KEY_QUEUE, bounded.toString()).apply()
  }

  private suspend fun post(path: String, body: JSONObject) =
    withContext(Dispatchers.IO) {
      val base = BuildConfig.HARMONIX_API_URL.trimEnd('/')
      require(base.startsWith("https://") || base.startsWith("http://10.0.2.2")) {
        "Harmonix support is not configured"
      }
      val request =
        Request.Builder()
          .url("$base/api/v1/$path")
          .post(body.toString().toRequestBody("application/json".toMediaType()))
          .build()
      http.newCall(request).execute().use { response ->
        check(response.isSuccessful) { "Support request failed (${response.code})" }
      }
    }

  private companion object {
    const val KEY_DIAGNOSTICS = "diagnostics_sharing_enabled"
    const val KEY_USER_AGREEMENT = "user_agreement_accepted"
    const val KEY_QUEUE = "queued_crash_reports"
  }
}
