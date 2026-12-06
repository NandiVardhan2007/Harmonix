package com.nandu.harmonix.harmonix.updater

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File

private val ALLOWED_UPDATE_HOSTS =
  setOf(
    "github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
    "nightly.link",
  )

fun getDownloadedApksDir(context: Context): File {
  return File(context.filesDir, "harmonix_updates")
}

fun isValidUpdateUrl(urlString: String): Boolean {
  val uri = Uri.parse(urlString)
  if (!uri.scheme.equals("https", ignoreCase = true)) return false
  val host = uri.host?.lowercase() ?: return false
  return ALLOWED_UPDATE_HOSTS.any { allowed -> host == allowed || host.endsWith(".$allowed") }
}

@Suppress("DEPRECATION")
fun verifyApkSignatureMatchesInstalled(context: Context, apkFile: File): Boolean {
  if (!apkFile.exists() || !apkFile.isFile) return false
  val pm = context.packageManager
  return try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val installedInfo =
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
      val archiveInfo =
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
          ?: return false
      if (archiveInfo.packageName != context.packageName) return false
      val installedSigs =
        installedInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentHashCode() }?.toSet()
          ?: return false
      val archiveSigs =
        archiveInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentHashCode() }?.toSet()
          ?: return false
      installedSigs.isNotEmpty() && installedSigs == archiveSigs
    } else {
      val installedInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
      val archiveInfo =
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
          ?: return false
      if (archiveInfo.packageName != context.packageName) return false
      val installedSigs =
        installedInfo.signatures?.map { it.toByteArray().contentHashCode() }?.toSet()
          ?: return false
      val archiveSigs =
        archiveInfo.signatures?.map { it.toByteArray().contentHashCode() }?.toSet()
          ?: return false
      installedSigs.isNotEmpty() && installedSigs == archiveSigs
    }
  } catch (_: Exception) {
    false
  }
}

fun getDownloadedApkCount(context: Context): Int {
  val dir = getDownloadedApksDir(context)
  if (!dir.exists() || !dir.isDirectory) return 0
  return dir
    .listFiles { file -> file.isFile && file.name.endsWith(".apk", ignoreCase = true) }
    ?.size ?: 0
}

fun clearDownloadedApks(context: Context): Boolean {
  val dir = getDownloadedApksDir(context)
  if (!dir.exists() || !dir.isDirectory) return true
  var allDeleted = true
  dir
    .listFiles { file -> file.isFile && file.name.endsWith(".apk", ignoreCase = true) }
    ?.forEach { file ->
      if (!file.delete()) {
        allDeleted = false
      }
    }
  return allDeleted
}

fun autoClearOldApks(context: Context) {
  val dir = getDownloadedApksDir(context)
  if (!dir.exists() || !dir.isDirectory) return
  val oneDayAgo = System.currentTimeMillis() - (24 * 60 * 60 * 1000)
  dir
    .listFiles { file ->
      file.isFile &&
        file.name.endsWith(".apk", ignoreCase = true) &&
        file.lastModified() < oneDayAgo
    }
    ?.forEach { it.delete() }
}
