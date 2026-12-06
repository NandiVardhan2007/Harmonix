package com.nandu.harmonix.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.messaging.FirebaseMessaging
import com.nandu.harmonix.data.auth.AuthRepository
import com.nandu.harmonix.data.auth.AuthUser
import com.nandu.harmonix.data.auth.DeviceLoginRepository
import com.nandu.harmonix.data.auth.DeviceLoginRequest
import com.nandu.harmonix.data.auth.DeviceSession
import com.nandu.harmonix.data.sync.SyncPreview
import com.nandu.harmonix.data.sync.SyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

data class AuthUiState(
    val user: AuthUser? = null,
    val email: String = "",
    val password: String = "",
    val otp: String = "",
    val mode: AuthMode = AuthMode.SIGN_IN,
    val loading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val requests: List<DeviceLoginRequest> = emptyList(),
    val sessions: List<DeviceSession> = emptyList(),
    val oauthUrl: String? = null,
    val syncEnabled: Boolean = false,
    val syncPreview: SyncPreview? = null,
    val exportJson: String? = null,
    val confirmDeleteAccount: Boolean = false,
)

enum class AuthMode { SIGN_IN, SIGN_UP, SIGNUP_OTP, RECOVERY_OTP, SET_NEW_PASSWORD }

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val devices: DeviceLoginRepository,
    private val sync: SyncRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState(user = auth.currentUser.value, syncEnabled = sync.isEnabled()))
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            auth.currentUser.collect { user ->
                _state.value = _state.value.copy(user = user)
                if (user != null) {
                    runCatching { devices.registerSession() }
                    registerCurrentPushToken()
                    while (auth.currentUser.value?.id == user.id) {
                        runCatching { refreshDevicesNow() }
                        delay(15_000)
                    }
                }
            }
        }
        viewModelScope.launch { devices.pendingRequests.collect { _state.value = _state.value.copy(requests = it) } }
    }

    fun setEmail(value: String) { _state.value = _state.value.copy(email = value, error = null) }
    fun setPassword(value: String) { _state.value = _state.value.copy(password = value, error = null) }
    fun setOtp(value: String) { _state.value = _state.value.copy(otp = value, error = null) }
    fun setMode(value: AuthMode) { _state.value = _state.value.copy(mode = value, error = null, message = null) }

    fun submit() = runAction {
        val s = state.value
        when (s.mode) {
            AuthMode.SIGN_UP -> { auth.signUp(s.email, s.password); _state.value = state.value.copy(mode = AuthMode.SIGNUP_OTP, password = "", message = "Check your email for the confirmation code.") }
            AuthMode.SIGNUP_OTP -> { auth.confirmSignupOtp(s.email, s.otp); _state.value = state.value.copy(otp = "", message = "Email confirmed.") }
            AuthMode.SIGN_IN -> auth.signInWithPassword(s.email, s.password)
            AuthMode.RECOVERY_OTP -> { auth.confirmPasswordReset(s.email, s.otp, s.password); _state.value = state.value.copy(mode = AuthMode.SIGN_IN, otp = "", password = "", message = "Password updated. Sign in with your new password.") }
            AuthMode.SET_NEW_PASSWORD -> Unit
        }
    }

    fun requestReset() = runAction {
        auth.requestPasswordReset(state.value.email)
        _state.value = state.value.copy(mode = AuthMode.RECOVERY_OTP, message = "Check your email for a password reset code.")
    }

    fun beginGoogleOAuth() = runAction { _state.value = state.value.copy(oauthUrl = auth.googleOAuthUrl()) }
    fun clearOAuthUrl() { _state.value = state.value.copy(oauthUrl = null) }

    fun refreshDevices() = runAction { refreshDevicesNow() }

    private suspend fun refreshDevicesNow() {
        devices.refreshPending()
        _state.value = state.value.copy(sessions = devices.listSessions())
    }

    fun approve(id: String) = runAction { devices.approve(id); _state.value = state.value.copy(message = "Desktop sign-in approved.") }
    fun deny(id: String) = runAction { devices.deny(id); _state.value = state.value.copy(message = "Desktop sign-in denied.") }
    fun revoke(id: String) = runAction {
        devices.revokeSession(id)
        if (id == auth.currentSessionId()) {
            auth.signOut()
            _state.value = AuthUiState()
            return@runAction
        }
        refreshDevicesNow()
    }
    fun setSyncEnabled(enabled: Boolean) { sync.setEnabled(enabled); _state.value = state.value.copy(syncEnabled = enabled, syncPreview = null) }
    fun previewSync() = runAction { _state.value = state.value.copy(syncPreview = sync.preview()) }
    fun applySync() = runAction { state.value.syncPreview?.let { sync.apply(it) }; _state.value = state.value.copy(syncPreview = null, message = "Cloud sync applied.") }
    fun exportAccount() = runAction { _state.value = state.value.copy(exportJson = sync.exportAccount()) }
    fun clearExport() { _state.value = state.value.copy(exportJson = null) }
    fun requestDeleteAccount() { _state.value = state.value.copy(confirmDeleteAccount = true) }
    fun cancelDeleteAccount() { _state.value = state.value.copy(confirmDeleteAccount = false) }
    fun deleteAccount() = runAction {
        sync.deleteAccount()
        sync.setEnabled(false)
        auth.signOut()
        _state.value = AuthUiState(message = "Account deleted. Local music remains on this device.")
    }
    fun signOut() = runAction {
        currentPushToken?.takeIf(String::isNotBlank)?.let { runCatching { devices.unregisterPushToken(it) } }
        auth.currentSessionId()?.let { runCatching { devices.revokeSession(it) } }
        auth.signOut()
        _state.value = AuthUiState()
    }

    private var currentPushToken: String? = null
    private suspend fun registerCurrentPushToken() {
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            currentPushToken = token
            devices.registerPushToken(token)
        }
    }

    private fun runAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            runCatching { block() }
                .onFailure { _state.value = state.value.copy(error = it.message ?: "Something went wrong") }
            _state.value = _state.value.copy(loading = false)
        }
    }
}
