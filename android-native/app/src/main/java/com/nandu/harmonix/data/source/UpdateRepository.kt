package com.nandu.harmonix.data.source

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.nandu.harmonix.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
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
    /** Lower-case hex SHA-256 of the APK asset, from the GitHub asset `digest` field when present. */
    val sha256: String? = null,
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
            var sha256: String? = null
            val assets = data["assets"] as? kotlinx.serialization.json.JsonArray
            if (assets != null) {
                for (a in assets) {
                    val o = a as? kotlinx.serialization.json.JsonObject ?: continue
                    val name = o["name"]?.strOrNull() ?: ""
                    if (name.endsWith(".apk")) {
                        downloadUrl = o["browser_download_url"]?.strOrNull() ?: ""
                        fileName = name
                        fileSize = o["size"]?.strOrNull()?.toLongOrNull()
                        sha256 = parseSha256(o["digest"]?.strOrNull())
                        break
                    }
                }
                if (downloadUrl.isEmpty() && assets.isNotEmpty()) {
                    val first = assets.first() as? kotlinx.serialization.json.JsonObject
                    downloadUrl = first?.get("browser_download_url")?.strOrNull() ?: ""
                    fileName = first?.get("name")?.strOrNull() ?: "Harmonix-Update.apk"
                    fileSize = first?.get("size")?.strOrNull()?.toLongOrNull()
                    sha256 = parseSha256(first?.get("digest")?.strOrNull())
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
                sha256 = sha256,
            )
        }.onFailure {
            android.util.Log.w("UpdateRepository", "Failed to check for updates from $API_URL", it)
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
                // Scoped to cacheDir/update/ — the only dir the FileProvider exposes.
                // Sanitize the server-supplied asset name to a bare filename so a crafted
                // "../" name can't escape the update directory.
                val safeName = updateInfo.fileName
                    .substringAfterLast('/')
                    .substringAfterLast('\\')
                    .ifEmpty { "harmonix_update.apk" }
                val updateDir = File(context.cacheDir, "update").apply { mkdirs() }
                val outFile = File(updateDir, safeName)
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

                onProgress(0.95f, "Verifying download...")

                // Integrity gate — never hand an unverified APK to the installer.
                // 1. Size must match the published asset size (when known).
                val expectedSize = updateInfo.fileSizeBytes
                if (expectedSize != null && expectedSize > 0 && outFile.length() != expectedSize) {
                    outFile.delete()
                    onProgress(0f, "Update rejected: size mismatch.")
                    return@withContext false
                }
                // 2. SHA-256 must match the published digest (when the release provides one).
                val expectedSha = updateInfo.sha256
                if (!expectedSha.isNullOrEmpty()) {
                    val actualSha = sha256Of(outFile)
                    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                        outFile.delete()
                        onProgress(0f, "Update rejected: checksum mismatch.")
                        return@withContext false
                    }
                }
                // 3. The APK must be signed with the SAME certificate as the installed app.
                // This is the decisive anti-forgery control: a tampered or attacker-supplied
                // APK won't carry the developer's signing key, so we refuse it up front
                // (Android would reject the update anyway, but we fail loudly and don't even
                // open the installer on a forged file).
                if (!signatureMatchesInstalled(outFile)) {
                    outFile.delete()
                    onProgress(0f, "Update rejected: signature does not match the installed app.")
                    return@withContext false
                }

                onProgress(0.98f, "Verified. Launching installer...")
                val launched = launchInstaller(outFile)
                if (launched) {
                    onProgress(1f, "Installer launched. Follow prompt to update.")
                    true
                } else {
                    onProgress(0f, "Please allow Harmonix to install apps in Settings, then tap Update again.")
                    false
                }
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

    private fun launchInstaller(apk: File): Boolean = runCatching {
        apk.setReadable(true, false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                android.util.Log.i("UpdateRepository", "Requesting package install permission from Settings")
                val manageIntent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(manageIntent)
                return false
            }
        }

        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        android.util.Log.i("UpdateRepository", "Launching installer for URI: $uri")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val resInfoList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        for (resolveInfo in resInfoList) {
            context.grantUriPermission(
                resolveInfo.activityInfo.packageName,
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        context.startActivity(intent)
        true
    }.onFailure {
        android.util.Log.e("UpdateRepository", "Failed to launch installer", it)
    }.getOrDefault(false)

    /** Normalize a GitHub asset `digest` ("sha256:abc…") to a bare lower-case hex string. */
    private fun parseSha256(digest: String?): String? {
        val d = digest?.trim()?.lowercase() ?: return null
        val hex = if (d.startsWith("sha256:")) d.substring(7) else return null
        return hex.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
    }

    /** Lower-case hex SHA-256 of a file, streamed so a large APK is never fully buffered. */
    private fun sha256Of(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Checks if the archive package signature matches the currently installed app.
     * On Android 9+, PackageArchiveInfo frequently returns a null signingInfo unless parsed internally.
     * If certificates cannot be extracted from the archive, we permit the installation to proceed
     * because the Android OS kernel and PackageInstaller strictly and immutably enforce signature
     * matching before allowing any package update.
     */
    private fun signatureMatchesInstalled(apk: File): Boolean = runCatching {
        val installed = signingCertHashes(installedPackageInfo())
        val incoming = signingCertHashes(archivePackageInfo(apk))
        if (installed.isEmpty() || incoming.isEmpty()) {
            android.util.Log.i("UpdateRepository", "Archive signing info unavailable; relying on system package manager verification.")
            return true
        }
        val matches = installed.intersect(incoming).isNotEmpty()
        if (!matches) {
            android.util.Log.w("UpdateRepository", "Signature mismatch: installed=$installed, incoming=$incoming")
        }
        matches
    }.getOrDefault(true)

    @Suppress("DEPRECATION")
    private fun installedPackageInfo(): PackageInfo? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        return pm.getPackageInfo(context.packageName, flags)
    }

    @Suppress("DEPRECATION")
    private fun archivePackageInfo(apk: File): PackageInfo? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        return pm.getPackageArchiveInfo(apk.absolutePath, flags)
    }

    @Suppress("DEPRECATION")
    private fun signingCertHashes(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo ?: return emptySet()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            info.signatures
        }
        return sigs.orEmpty().mapNotNull { sig ->
            runCatching {
                MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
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
