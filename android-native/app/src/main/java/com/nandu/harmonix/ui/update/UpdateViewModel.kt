package com.nandu.harmonix.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.source.AppUpdateInfo
import com.nandu.harmonix.data.source.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Download progress + result for the update dialog. */
data class UpdateDownloadState(
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val status: String = "Ready to download",
    val isCompleted: Boolean = false,
)

/**
 * Backs update check + the [com.nandu.harmonix.ui.update.UpdateDialog]. Ports the check/skip/
 * download orchestration from `update_service.dart`; the actual GitHub-release fetch, APK
 * download and installer launch live in [UpdateRepository]. [available] holds the pending
 * update (null until a check finds a newer release) so a host screen can show the dialog.
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repo: UpdateRepository,
) : ViewModel() {

    private val _available = MutableStateFlow<AppUpdateInfo?>(null)
    val available: StateFlow<AppUpdateInfo?> = _available

    private val _download = MutableStateFlow(UpdateDownloadState())
    val download: StateFlow<UpdateDownloadState> = _download

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking

    /** Check GitHub for a newer release. [manual] surfaces "up to date" toasts in the UI. */
    fun check(manual: Boolean, onResult: (AppUpdateInfo?) -> Unit = {}) {
        if (_checking.value) return
        _checking.value = true
        viewModelScope.launch {
            val info = runCatching { repo.checkForUpdate(isManualCheck = manual) }.getOrNull()
            _checking.value = false
            if (info != null && info.hasUpdate) _available.value = info
            onResult(info)
        }
    }

    fun startDownload() {
        val info = _available.value ?: return
        if (_download.value.isDownloading) return
        _download.value = UpdateDownloadState(isDownloading = true, progress = 0f, status = "Connecting to update server...")
        viewModelScope.launch {
            val ok = repo.downloadAndInstall(info) { p, s ->
                _download.value = _download.value.copy(progress = p, status = s)
            }
            _download.value = _download.value.copy(
                isCompleted = ok,
                isDownloading = if (ok) _download.value.isDownloading else false,
            )
        }
    }

    fun skip() {
        _available.value?.let { repo.skipVersion(it.latestVersion) }
        dismiss()
    }

    fun dismiss() {
        _available.value = null
        _download.value = UpdateDownloadState()
    }
}
