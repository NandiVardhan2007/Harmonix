package com.nandu.harmonix.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.support.SupportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SupportViewModel @Inject constructor(private val repository: SupportRepository) : ViewModel() {
    val diagnosticsSharing: StateFlow<Boolean> = repository.diagnosticsSharing

    fun setDiagnosticsSharing(enabled: Boolean) = viewModelScope.launch {
        repository.setDiagnosticsSharingEnabled(enabled)
    }

    fun retryQueuedReports() = viewModelScope.launch { repository.retryQueuedCrashReports() }

    fun submitFeedback(message: String, onComplete: (Boolean) -> Unit) = viewModelScope.launch {
        onComplete(runCatching { repository.submitFeedback(message) }.isSuccess)
    }

    fun submitContact(name: String, email: String, message: String, onComplete: (Boolean) -> Unit) = viewModelScope.launch {
        onComplete(runCatching { repository.submitContact(name, email, message) }.isSuccess)
    }
}
