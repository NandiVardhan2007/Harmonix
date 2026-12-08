package com.nandu.harmonix.utils

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.File

object ExportDirectoryUtils {
  fun parseIdSet(raw: String): Set<String> =
    raw
      .split(',')
      .asSequence()
      .map { it.trim() }
      .filter { it.isNotBlank() }
      .toSet()

  fun removeIdFromCsv(raw: String, targetId: String): String =
    raw
      .split(',')
      .asSequence()
      .map { it.trim() }
      .filter { it.isNotBlank() && it != targetId }
      .joinToString(",")

  /**
   * Turns an Android SAF tree document ID (e.g. `primary:Music/Harmonix` or `home:Downloads`)
   * into a human-readable folder path.
   */
  fun parseDocumentTreeDisplayName(treeDocId: String?): String? {
    if (treeDocId.isNullOrBlank()) return null
    val colonIdx = treeDocId.indexOf(':')
    return if (colonIdx >= 0) {
      val root = treeDocId.substring(0, colonIdx)
      val relative = treeDocId.substring(colonIdx + 1).trim('/').replace('/', File.separatorChar)
      val prefix =
        when {
          root.equals("primary", ignoreCase = true) -> "Internal storage"
          root.equals("home", ignoreCase = true) -> "Documents"
          root.isNotBlank() -> root
          else -> ""
        }
      when {
        prefix.isNotBlank() && relative.isNotBlank() -> "$prefix / ${relative.replace(File.separator, " / ")}"
        prefix.isNotBlank() -> prefix
        relative.isNotBlank() -> relative.replace(File.separator, " / ")
        else -> null
      }
    } else {
      treeDocId.trim('/').replace("/", " / ").takeIf { it.isNotBlank() }
    }
  }

  fun formatExportDirectoryDisplay(context: Context, uriString: String): String {
    if (uriString.isBlank()) return ""
    val uri = Uri.parse(uriString)
    if (uri.scheme == "file") {
      val path = uri.path.orEmpty()
      val extDir = context.getExternalFilesDir(null)?.absolutePath
      if (extDir != null && path.startsWith(extDir)) {
        val rel = path.removePrefix(extDir).trimStart('/')
        return if (rel.isBlank()) "App files folder" else "App files / ${rel.replace("/", " / ")}"
      }
      return File(path).name.ifBlank { path }
    }

    runCatching {
      val treeDocId = DocumentsContract.getTreeDocumentId(uri)
      parseDocumentTreeDisplayName(treeDocId)?.let { return it }
    }

    runCatching {
      DocumentFile.fromTreeUri(context, uri)?.name?.takeIf { it.isNotBlank() }?.let { return it }
    }

    return Uri.decode(uriString)
  }

  fun hasValidExportDirectoryAccess(context: Context, uriString: String): Boolean {
    if (uriString.isBlank()) return false
    val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
    return if (uri.scheme == "file") {
      val path = uri.path ?: return false
      val dir = File(path)
      (dir.exists() && dir.isDirectory && dir.canWrite()) || (!dir.exists() && dir.mkdirs())
    } else {
      runCatching {
        val dir = DocumentFile.fromTreeUri(context, uri)
        dir != null && dir.exists() && dir.isDirectory && dir.canWrite()
      }.getOrDefault(false)
    }
  }
}
