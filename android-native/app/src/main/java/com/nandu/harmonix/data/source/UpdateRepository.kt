package com.nandu.harmonix.data.source

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.nandu.harmonix.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** A single categorized line parsed from release notes. Ports `PatchHighlight`. */
data class PatchHighlight(val title: String, val category: String) // feature | patch | performance

/** Latest-release metadata + local-version comparison. Ports `AppUpdateInfo`. */
data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val title: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val fileName: String,
    val htmlUrl: String,
    val publishedAt: String? = null,
    val fileSizeBytes: Long? = null,
) {
    /** e.g. "24.5 MB". Ports `formattedSize`. */
    val formattedSize: String
        get() {
            val b = fileSizeBytes ?: return ""
            if (b <= 0) return ""
            return String.format(java.util.Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
        }

    /** Categorized highlights parsed from markdown release notes. Ports `parsedHighlights`. */
    val parsedHighlights: List<PatchHighlight>
        get() {
            if (releaseNotes.isEmpty()) return emptyList()
            val out = ArrayList<PatchHighlight>()
            for (raw in releaseNotes.split("\n")) {
                var line = raw.trim()
                if (line.isEmpty()) continue
                line = line.replace(BULLET_PREFIX, "").trim()
                if (line.isEmpty()) continue
                val lower = line.lowercase()
                val category = when {
                    PATCH_WORDS.any { lower.contains(it) } -> "patch"
                    PERF_WORDS.any { lower.contains(it) } -> "performance"
                    else -> "feature"
                }
                out.add(PatchHighlight(line, category))
            }
            return out
        }

    private companion object {
        val BULLET_PREFIX = Regex("^[*\\-#\\d.\\s]+")
        val PATCH_WORDS = listOf("fix", "bug", "patch", "repair", "resolve", "crash", "stuck", "error")
        val PERF_WORDS = listOf("perf", "speed", "fast", "optimi", "cache", "lossless", "stream")
    }
}

/**
 * In-app update checker + APK installer. Direct port of `UpdateService`, trimmed to the
 * Android path only (the Flutter service also shipped Windows/Linux self-update, which do
 * not apply to a native Android build). Checks the GitHub releases API of the release repo,
 * compares against [BuildConfig.VERSION_NAME], and can download + hand the APK to the
 * system package installer via [FileProvider].
 */
@Singleton
class UpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: com.nandu.harmonix.data.remote.AppHttp,
) {
    private val prefs = context.getSharedPreferences("harmonix_update", Context.MODE_PRIVATE)

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /** Current version from the build. Ports `getAppVersion`. */
    fun getAppVersion(): String = BuildConfig.VERSION_NAME.ifEmpty { "1.0.0" }

    /** Query the GitHub releases API. Ports `checkForUpdate`. */
    suspend fun checkForUpdate(isManualCheck: Boolean = false): AppUpdateInfo? {
        val currentVer = getAppVersion()
        return runCatching {
            val data = http.getJson(
                API_URL,
                ttlMs = 0,
                timeoutMs = 8000,
            )
            val rawTag = (data["tag_name"]?.strOrNull() ?: "").trim()
            val latestTag = if (rawTag.startsWith("v")) rawTag.substring(1) else rawTag
            val releaseName = data["name"]?.strOrNull() ?: "Harmonix Update"
            val body = data["body"]?.strOrNull() ?: "New improvements and bug fixes."
            val htmlUrl = data["html_url"]?.strOrNull()
                ?: "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
            val publishedAt = data["published_at"]?.strOrNull()
            val hasUpdate = isNewerVersion(latestTag, currentVer)

            if (!isManualCheck && prefs.getString("skipped_update_version", null) == latestTag) {
                return null
            }

            var downloadUrl = ""
            var fileName = ""
            var fileSize: Long? = null
            val assets = data["assets"] as? kotlinx.serialization.json.JsonArray
            if (assets != null) {
                for (a in assets) {
                    val o = a as? kotlinx.serialization.json.JsonObject ?: continue
                    val name = o["name"]?.strOrNull() ?: ""
                    if (name.endsWith(".apk")) {
                        downloadUrl = o["browser_download_url"]?.strOrNull() ?: ""
                        fileName = name
                        fileSize = o["size"]?.strOrNull()?.toLongOrNull()
                        break
                    }
                }
                if (downloadUrl.isEmpty() && assets.isNotEmpty()) {
                    val first = assets.first() as? kotlinx.serialization.json.JsonObject
                    downloadUrl = first?.get("browser_download_url")?.strOrNull() ?: ""
                    fileName = first?.get("name")?.strOrNull() ?: "Harmonix-Update.apk"
                    fileSize = first?.get("size")?.strOrNull()?.toLongOrNull()
                }
            }

            AppUpdateInfo(
                currentVersion = currentVer,
                latestVersion = latestTag,
                hasUpdate = hasUpdate,
                title = releaseName,
                releaseNotes = body,
                downloadUrl = downloadUrl,
                fileName = fileName,
                htmlUrl = htmlUrl,
                publishedAt = publishedAt,
                fileSizeBytes = fileSize,
            )
        }.getOrNull()
    }

    /**
     * Download the APK with streaming progress, then launch the system installer.
     * Ports `downloadAndInstall` (Android branch). [onProgress] receives (0..1, status).
     */
    suspend fun downloadAndInstall(
        updateInfo: AppUpdateInfo,
        onProgress: (Float, String) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        if (updateInfo.downloadUrl.isEmpty()) return@withContext false
        runCatching {
            onProgress(0f, "Connecting to server...")
            val req = Request.Builder()
                .url(updateInfo.downloadUrl)
                .header("User-Agent", "Harmonix-App/${getAppVersion()}")
                .build()
            downloadClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext false
                val bodyStream = res.body ?: return@withContext false
                val total = bodyStream.contentLength()
                val outFile = File(context.cacheDir, updateInfo.fileName.ifEmpty { "harmonix_update.apk" })
                if (outFile.exists()) outFile.delete()

                bodyStream.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var received = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            received += n
                            if (total > 0) {
                                val pct = (received.toFloat() / total).coerceIn(0f, 1f)
                                onProgress(
                                    pct,
                                    "Downloading: ${mb(received)} MB / ${mb(total)} MB",
                                )
                            } else {
                                onProgress(0.5f, "Downloading: ${mb(received)} MB")
                            }
                        }
                    }
                }

                onProgress(0.95f, "Download complete. Launching installer...")
                launchInstaller(outFile)
                onProgress(1f, "Launching installer...")
                true
            }
        }.getOrElse {
            onProgress(0f, "Download failed: ${it.message}")
            false
        }
    }

    /** Remember a version to skip on auto-checks. Ports `skipVersion`. */
    fun skipVersion(version: String) {
        prefs.edit().putString("skipped_update_version", version).apply()
    }

    private fun launchInstaller(apk: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** Semantic-ish version compare on dotted integers. Ports `_isNewerVersion`. */
    private fun isNewerVersion(latest: String, current: String): Boolean {
        if (latest.isEmpty() || current.isEmpty()) return false
        return runCatching {
            val l = latest.split(".").map { it.toIntOrNull() ?: 0 }.toMutableList()
            val c = current.split(".").map { it.toIntOrNull() ?: 0 }.toMutableList()
            while (l.size < 3) l.add(0)
            while (c.size < 3) c.add(0)
            for (i in 0 until 3) {
                if (l[i] > c[i]) return true
                if (l[i] < c[i]) return false
            }
            false
        }.getOrDefault(latest != current)
    }

    private fun mb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024.0))

    private fun kotlinx.serialization.json.JsonElement.strOrNull(): String? =
        (this as? kotlinx.serialization.json.JsonPrimitive)?.let {
            if (it.isString) it.content else it.content.takeIf { c -> c != "null" }
        }

    private companion object {
        const val REPO_OWNER = "NandiVardhan2007"
        const val REPO_NAME = "Harmonix-Releases"
        const val API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    }
}
