package com.nandu.harmonix.harmonix.updater.downloadmanager

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.nandu.harmonix.R
import com.nandu.harmonix.harmonix.updater.getDownloadedApksDir
import com.nandu.harmonix.harmonix.updater.isValidUpdateUrl
import com.nandu.harmonix.harmonix.updater.verifyApkSignatureMatchesInstalled
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UpdateDownloadWorker(private val context: Context, workerParams: WorkerParameters) :
  CoroutineWorker(context, workerParams) {

  override suspend fun doWork(): Result =
    withContext(Dispatchers.IO) {
      val apkUrl = inputData.getString("apk_url") ?: return@withContext Result.failure()
      val version = inputData.getString("version") ?: "unknown"
      val fileSize = inputData.getString("file_size") ?: ""
      if (!isValidUpdateUrl(apkUrl)) {
        DownloadNotificationManager.showDownloadFailed(version, "Invalid update URL")
        return@withContext Result.failure()
      }

      try {
        val startingNotification =
          DownloadNotificationManager.getDownloadStartingNotification(version, fileSize)
        val foregroundInfo =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
              DownloadNotificationManager.NOTIFICATION_ID,
              startingNotification,
              ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
          } else {
            ForegroundInfo(DownloadNotificationManager.NOTIFICATION_ID, startingNotification)
          }
        setForeground(foregroundInfo)
      } catch (e: Exception) {}

      try {
        var currentUrl = apkUrl
        var connection: HttpURLConnection? = null
        repeat(6) {
          if (!isValidUpdateUrl(currentUrl)) {
            DownloadNotificationManager.showDownloadFailed(version, "Invalid redirect URL")
            return@withContext Result.failure()
          }
          val conn =
            (URL(currentUrl).openConnection() as HttpURLConnection).apply {
              requestMethod = "GET"
              connectTimeout = 15000
              readTimeout = 30000
              instanceFollowRedirects = false
              setRequestProperty("User-Agent", "Harmonix-Android")
              setRequestProperty("Accept", "*/*")
              setRequestProperty("Accept-Encoding", "identity")
            }
          conn.connect()
          val code = conn.responseCode
          if (code in 300..399) {
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location.isNullOrBlank()) {
              DownloadNotificationManager.showDownloadFailed(version, "Redirect missing location")
              return@withContext Result.failure()
            }
            currentUrl = URL(URL(currentUrl), location).toString()
          } else {
            connection = conn
            return@repeat
          }
        }
        val activeConnection =
          connection
            ?: run {
              DownloadNotificationManager.showDownloadFailed(version, "Too many redirects")
              return@withContext Result.failure()
            }

        if (activeConnection.responseCode != HttpURLConnection.HTTP_OK) {
          val code = activeConnection.responseCode
          activeConnection.disconnect()
          DownloadNotificationManager.showDownloadFailed(
            version,
            context.getString(R.string.server_error, code),
          )
          if (code >= 500) {
            return@withContext Result.retry()
          }
          return@withContext Result.failure()
        }

        val fileLength = activeConnection.contentLength
        val inputStream = activeConnection.inputStream

        val downloadDir = getDownloadedApksDir(context)
        if (!downloadDir.exists()) {
          downloadDir.mkdirs()
        }

        val isZip = apkUrl.contains("nightly.link") || apkUrl.endsWith(".zip")
        val downloadFile =
          if (isZip) File(downloadDir, "harmonix_temp.zip") else File(downloadDir, "harmonix.apk")
        val outputStream = FileOutputStream(downloadFile)

        val buffer = ByteArray(8192)
        var bytesRead: Int
        var totalBytesRead: Long = 0
        var lastProgress = -1
        var lastNotificationTime = 0L

        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
          if (isStopped) {
            outputStream.close()
            inputStream.close()
            activeConnection.disconnect()
            if (downloadFile.exists()) {
              downloadFile.delete()
            }
            return@withContext Result.retry()
          }

          outputStream.write(buffer, 0, bytesRead)
          totalBytesRead += bytesRead

          if (fileLength > 0) {
            val progress = (totalBytesRead.toFloat() / fileLength.toFloat() * 100).toInt()
            val currentTime = System.currentTimeMillis()

            if (progress > lastProgress && currentTime - lastNotificationTime >= 1000) {
              lastProgress = progress
              lastNotificationTime = currentTime

              val progressNotification =
                DownloadNotificationManager.getDownloadProgressNotification(progress, version)
              val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE)
                  as android.app.NotificationManager
              notificationManager.notify(
                DownloadNotificationManager.NOTIFICATION_ID,
                progressNotification,
              )

              setProgress(workDataOf("progress" to progress.toFloat() / 100f))
            }
          }
        }

        outputStream.flush()
        outputStream.close()
        inputStream.close()
        activeConnection.disconnect()

        val finalFile =
          if (isZip) {
            val targetApkFile = File(downloadDir, "harmonix.apk")
            var extracted = false
            try {
              ZipInputStream(downloadFile.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                  if (!entry.isDirectory && entry.name.endsWith(".apk")) {
                    FileOutputStream(targetApkFile).use { fos -> zis.copyTo(fos) }
                    extracted = true
                    break
                  }
                  entry = zis.nextEntry
                }
              }
            } catch (e: Exception) {
              if (downloadFile.exists()) downloadFile.delete()
              DownloadNotificationManager.showDownloadFailed(
                version,
                e.message ?: "Failed to extract zip file",
              )
              return@withContext Result.failure()
            } finally {
              if (downloadFile.exists()) {
                downloadFile.delete()
              }
            }
            if (!extracted) {
              DownloadNotificationManager.showDownloadFailed(version, "Could not find APK in zip")
              return@withContext Result.failure()
            }
            targetApkFile
          } else {
            downloadFile
          }

        if (!verifyApkSignatureMatchesInstalled(context, finalFile)) {
          if (finalFile.exists()) finalFile.delete()
          DownloadNotificationManager.showDownloadFailed(
            version,
            "Downloaded APK signature does not match installed app",
          )
          return@withContext Result.failure()
        }

        if (version.startsWith("nightly-r")) {
          val runNumberString = version.removePrefix("nightly-r")
          val runNumber = runNumberString.toIntOrNull()
          if (runNumber != null) {
            val sharedPreferences =
              context.getSharedPreferences("update_settings", Context.MODE_PRIVATE)
            sharedPreferences.edit().putInt("last_installed_nightly_run", runNumber).apply()
          }
        }

        DownloadNotificationManager.showDownloadComplete(version, finalFile.absolutePath)

        Result.success(workDataOf("file_path" to finalFile.absolutePath))
      } catch (e: IOException) {
        DownloadNotificationManager.showDownloadFailed(
          version,
          e.message ?: context.getString(R.string.download_failed),
        )
        return@withContext Result.retry()
      } catch (e: Exception) {
        DownloadNotificationManager.showDownloadFailed(
          version,
          e.message ?: context.getString(R.string.download_failed),
        )
        Result.failure()
      }
    }
}
