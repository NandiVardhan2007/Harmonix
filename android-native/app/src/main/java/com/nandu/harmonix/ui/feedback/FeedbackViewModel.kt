package com.nandu.harmonix.ui.feedback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.feedback.DiagnosticsInfo
import com.nandu.harmonix.data.feedback.FeedbackRepository
import com.nandu.harmonix.data.feedback.FeedbackSubmission
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

data class FeedbackUiState(
    val category: String = "Bug / Glitch",
    val title: String = "",
    val description: String = "",
    val userEmail: String = "",
    val screenshotUris: List<Uri> = emptyList(),
    val screenshotsBase64: List<String> = emptyList(),
    val videoUri: Uri? = null,
    val videoName: String? = null,
    val videoSizeBytes: Long = 0L,
    val videoBase64: String? = null,
    val isSubmitting: Boolean = false,
    val diagnostics: DiagnosticsInfo? = null,
)

@HiltViewModel
class FeedbackViewModel @Inject constructor(
    private val repo: FeedbackRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(FeedbackUiState())
    val state: StateFlow<FeedbackUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val diag = repo.getDiagnostics()
            _state.value = _state.value.copy(diagnostics = diag)
        }
    }

    fun setCategory(category: String) {
        _state.value = _state.value.copy(category = category)
    }

    fun setTitle(title: String) {
        _state.value = _state.value.copy(title = title)
    }

    fun setDescription(desc: String) {
        _state.value = _state.value.copy(description = desc)
    }

    fun setEmail(email: String) {
        _state.value = _state.value.copy(userEmail = email)
    }

    fun addScreenshots(newUris: List<Uri>) {
        if (newUris.isEmpty()) return
        val currentUris = _state.value.screenshotUris
        val currentB64 = _state.value.screenshotsBase64
        val availableSlots = (5 - currentUris.size).coerceAtLeast(0)
        if (availableSlots == 0) {
            viewModelScope.launch { _events.emit("Maximum 5 screenshots allowed.") }
            return
        }
        val toProcess = newUris.filter { it !in currentUris }.take(availableSlots)
        if (toProcess.isEmpty()) return

        viewModelScope.launch {
            val processed = withContext(Dispatchers.IO) {
                toProcess.mapNotNull { uri ->
                    val b64 = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val original = BitmapFactory.decodeStream(stream) ?: return@use null
                            val maxDim = 1280
                            val scaled = if (original.width > maxDim || original.height > maxDim) {
                                val ratio = original.width.toFloat() / original.height.toFloat()
                                val (targetW, targetH) = if (ratio > 1f) {
                                    maxDim to (maxDim / ratio).toInt()
                                } else {
                                    (maxDim * ratio).toInt() to maxDim
                                }
                                Bitmap.createScaledBitmap(original, targetW, targetH, true)
                            } else original

                            val byteStream = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 80, byteStream)
                            Base64.encodeToString(byteStream.toByteArray(), Base64.NO_WRAP)
                        }
                    }.getOrNull()
                    if (b64 != null) uri to b64 else null
                }
            }
            _state.value = _state.value.copy(
                screenshotUris = (currentUris + processed.map { it.first }).take(5),
                screenshotsBase64 = (currentB64 + processed.map { it.second }).take(5),
            )
        }
    }

    fun removeScreenshot(index: Int) {
        val curUris = _state.value.screenshotUris.toMutableList()
        val curB64 = _state.value.screenshotsBase64.toMutableList()
        if (index in curUris.indices) {
            curUris.removeAt(index)
            if (index in curB64.indices) curB64.removeAt(index)
            _state.value = _state.value.copy(screenshotUris = curUris, screenshotsBase64 = curB64)
        }
    }

    fun setScreenRecording(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val (name, size, b64) = withContext(Dispatchers.IO) {
                runCatching {
                    var fileName = "screen_recording.mp4"
                    var fileSize = 0L
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIndex != -1) fileName = cursor.getString(nameIndex) ?: fileName
                            if (sizeIndex != -1) fileSize = cursor.getLong(sizeIndex)
                        }
                    }
                    val maxBytes = 8 * 1024 * 1024L // 8 MB limit for email attachment
                    if (fileSize > maxBytes) {
                        return@runCatching Triple(fileName, fileSize, null)
                    }

                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes != null && bytes.size <= maxBytes) {
                        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        Triple(fileName, bytes.size.toLong(), encoded)
                    } else {
                        Triple(fileName, fileSize, null)
                    }
                }.getOrNull() ?: Triple("screen_recording.mp4", 0L, null)
            }

            if (b64 == null && size > 8 * 1024 * 1024L) {
                _events.emit("Video exceeds 8MB limit for email attachments. Please choose a shorter clip or compress it.")
                return@launch
            }
            if (b64 != null) {
                _state.value = _state.value.copy(
                    videoUri = uri,
                    videoName = name,
                    videoSizeBytes = size,
                    videoBase64 = b64,
                )
            }
        }
    }

    fun removeScreenRecording() {
        _state.value = _state.value.copy(
            videoUri = null,
            videoName = null,
            videoSizeBytes = 0L,
            videoBase64 = null,
        )
    }

    fun submit(onSuccess: () -> Unit) {
        val cur = _state.value
        if (cur.title.isBlank()) {
            viewModelScope.launch { _events.emit("Please enter a short title for your report.") }
            return
        }
        if (cur.description.isBlank()) {
            viewModelScope.launch { _events.emit("Please describe what happened or what could be improved.") }
            return
        }

        _state.value = cur.copy(isSubmitting = true)
        viewModelScope.launch {
            val submission = FeedbackSubmission(
                category = cur.category,
                title = cur.title.trim(),
                description = cur.description.trim(),
                userEmail = cur.userEmail.trim().ifBlank { null },
                screenshotsBase64 = cur.screenshotsBase64,
                videoBase64 = cur.videoBase64,
                videoFileName = cur.videoName,
            )
            val result = repo.sendFeedback(submission)
            _state.value = _state.value.copy(isSubmitting = false)
            if (result.isSuccess) {
                _events.emit("Feedback submitted successfully! Thank you.")
                onSuccess()
            } else {
                val err = result.exceptionOrNull()?.message ?: "Failed to send feedback"
                _events.emit("Failed to send report: $err")
            }
        }
    }
}
