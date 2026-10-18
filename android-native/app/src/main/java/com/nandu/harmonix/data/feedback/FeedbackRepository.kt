package com.nandu.harmonix.data.feedback

import android.content.Context
import android.os.Build
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.source.CastController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

data class FeedbackSubmission(
    val category: String, // Bug/Glitch, Feature Idea, UI/Design Flaw, Audio, Other
    val title: String,
    val description: String,
    val userEmail: String? = null,
    val screenshotBase64: String? = null,
)

data class DiagnosticsInfo(
    val appVersion: String,
    val buildNumber: Int,
    val deviceModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val audioOutput: String,
)

@Singleton
class FeedbackRepository @Inject constructor(
    private val http: AppHttp,
    private val castController: CastController,
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val BREVO_API_URL = "https://api.brevo.com/v3/smtp/email"
        // Brevo API key provided by user for bug reporting & user feedback
        private const val BREVO_KEY =
            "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"
        private const val TARGET_EMAIL = "nandivardhan.dev@gmail.com"
        private const val SENDER_EMAIL = "harmonixapp24@gmail.com"
        private const val SENDER_NAME = "Harmonix"
    }

    suspend fun getDiagnostics(): DiagnosticsInfo = withContext(Dispatchers.IO) {
        val currentCast = runCatching { castController.state.first().currentDevice.name }.getOrDefault("Unknown")
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        val device = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"

        DiagnosticsInfo(
            appVersion = BuildConfig.VERSION_NAME,
            buildNumber = BuildConfig.VERSION_CODE,
            deviceModel = device,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            audioOutput = currentCast,
        )
    }

    suspend fun sendFeedback(submission: FeedbackSubmission): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val diag = getDiagnostics()

            val replyEmail = submission.userEmail?.trim()?.ifBlank { null } ?: TARGET_EMAIL
            val replyName = submission.userEmail?.substringBefore("@") ?: "Harmonix User"

            val htmlBody = """
                <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #111; max-width: 600px; padding: 20px;">
                    <div style="border-bottom: 2px solid #FF0055; padding-bottom: 12px; margin-bottom: 20px;">
                        <h2 style="margin: 0; color: #FF0055;">Harmonix App Feedback & Report</h2>
                        <span style="font-size: 13px; color: #666;">Category: <strong>${submission.category}</strong></span>
                    </div>

                    <h3 style="margin-top: 0; color: #222;">${submission.title}</h3>
                    <p style="white-space: pre-wrap; line-height: 1.6; font-size: 15px; background: #f8f8f8; padding: 14px; border-radius: 8px;">${submission.description}</p>

                    <div style="margin-top: 25px; padding: 16px; background: #f0f3f6; border-radius: 8px; font-size: 13px; color: #333;">
                        <strong style="color: #000; display: block; margin-bottom: 8px;">📱 Device Diagnostics & Telemetry</strong>
                        <ul style="margin: 0; padding-left: 20px; line-height: 1.7;">
                            <li><strong>App Version:</strong> v${diag.appVersion} (Build ${diag.buildNumber})</li>
                            <li><strong>Device:</strong> ${diag.deviceModel}</li>
                            <li><strong>OS:</strong> Android ${diag.androidVersion} (API ${diag.sdkInt})</li>
                            <li><strong>Active Audio Route:</strong> ${diag.audioOutput}</li>
                            <li><strong>User Contact Email:</strong> ${submission.userEmail ?: "Not provided"}</li>
                        </ul>
                    </div>
                </div>
            """.trimIndent()

            val payload = buildJsonObject {
                put("sender", buildJsonObject {
                    put("name", SENDER_NAME)
                    put("email", SENDER_EMAIL)
                })
                put("to", buildJsonArray {
                    add(buildJsonObject {
                        put("email", TARGET_EMAIL)
                        put("name", "Harmonix Developer")
                    })
                })
                put("replyTo", buildJsonObject {
                    put("email", replyEmail)
                    put("name", replyName)
                })
                put("subject", "[Harmonix ${submission.category}] ${submission.title}")
                put("htmlContent", htmlBody)

                if (!submission.screenshotBase64.isNullOrBlank()) {
                    put("attachment", buildJsonArray {
                        add(buildJsonObject {
                            put("name", "screenshot.jpg")
                            put("content", submission.screenshotBase64)
                        })
                    })
                }
            }.toString()

            val headers = mapOf(
                "api-key" to BREVO_KEY,
                "Content-Type" to "application/json",
                "Accept" to "application/json",
            )

            http.postJson(
                url = BREVO_API_URL,
                body = payload,
                headers = headers,
                timeoutMs = 25_000L,
            )
            Unit
        }
    }
}
