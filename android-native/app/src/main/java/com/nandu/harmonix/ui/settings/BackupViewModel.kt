package com.nandu.harmonix.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Backs the Backup & Restore sheet. Ports the export/restore actions from `settings_screen.dart`:
 * write a JSON library backup or an M3U8 of the liked songs to app storage, and restore a
 * library from a user-picked JSON file (via the SAF document URI the UI supplies). All results
 * are reported through the [onResult] callback so the UI can surface a snackbar.
 */
@HiltViewModel
class BackupViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val backup: BackupRepository,
) : ViewModel() {

    /** Export a full JSON library backup; reports the saved file path. */
    fun exportJson(onResult: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val json = backup.generateJsonBackup()
                backup.saveBackupToFile(json, extension = "json")
            }.onSuccess { onResult("Backup saved to: ${it.absolutePath}") }
                .onFailure { onResult("Backup failed: ${it.message ?: it}") }
        }
    }

    /** Export the liked songs as an M3U8 playlist; reports the saved file path. */
    fun exportLikedM3u(liked: List<Track>, onResult: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val m3u = backup.exportPlaylistToM3u("Harmonix Liked Songs", liked)
                backup.saveBackupToFile(m3u, extension = "m3u8")
            }.onSuccess { onResult("M3U8 saved to: ${it.absolutePath}") }
                .onFailure { onResult("Export failed: ${it.message ?: it}") }
        }
    }

    /** Restore a library from a JSON backup at [uri] (from the SAF picker). */
    fun restoreJson(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val jsonStr = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                }
                backup.restoreFromJson(jsonStr)
            }.onSuccess { ok ->
                onResult(if (ok) "Library restored successfully!" else "Invalid backup file format")
            }.onFailure { onResult("Failed to restore backup: ${it.message ?: it}") }
        }
    }
}
