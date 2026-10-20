package com.nandu.harmonix.ui.auth

import android.content.Context
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.auth.AuthRepository
import com.nandu.harmonix.data.auth.AuthUser
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.source.DownloadRepository
import com.nandu.harmonix.data.source.HistoryRepository
import com.nandu.harmonix.data.source.LibraryRepository
import com.nandu.harmonix.data.sync.SyncRepository
import com.nandu.harmonix.data.sync.SessionInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which form the auth screen is showing. */
enum class AuthMode { SIGN_IN, SIGN_UP }

/** Transient UI state for the auth screen (form-independent of the session state). */
data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val busy: Boolean = false,
    val error: String? = null,
    val info: String? = null,
)

/**
 * Drives the auth screen and exposes the app-wide session state.
 *
 * [session] is the single source of truth for "is someone signed in" — the app root
 * observes it to gate the tabbed shell behind [com.nandu.harmonix.ui.auth.AuthScreen].
 * All Firebase work goes through [AuthRepository]; this class only validates input,
 * flips busy/error state, and (on success) mirrors the display name into local settings
 * so the existing Settings profile hero shows the real name with no other changes.
 */
@HiltViewModel
class AuthViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val settings: SettingsRepository,
    private val sync: SyncRepository,
    private val library: LibraryRepository,
    private val history: HistoryRepository,
    private val downloads: DownloadRepository,
) : ViewModel() {

    /** null = signed out (show auth), non-null = signed in (show app). */
    val session: StateFlow<AuthUser?> = auth.authState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = auth.currentUser,
    )

    private val _ui = MutableStateFlow(AuthUiState())
    val ui: StateFlow<AuthUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            auth.authState.collectLatest { user ->
                if (user != null) {
                    sync.registerCurrentDeviceSession()
                    while (isActive) {
                        delay(4_000L)
                        val res = sync.sendHeartbeat()
                        if (res.isFailure) {
                            val msg = res.exceptionOrNull()?.message.orEmpty()
                            if ("session_revoked" in msg) {
                                settings.resetSessionId()
                                auth.signOut()
                                activeSessions.value = emptyList()
                                break
                            }
                        }
                    }
                }
            }
        }
    }

    fun switchMode(mode: AuthMode) {
        _ui.value = _ui.value.copy(mode = mode, error = null, info = null)
    }

    fun clearMessages() {
        _ui.value = _ui.value.copy(error = null, info = null)
    }

    fun signInWithEmail(email: String, password: String) {
        val err = validate(email = email, password = password)
        if (err != null) { _ui.value = _ui.value.copy(error = err); return }
        launchBusy {
            settings.resetSessionId()
            auth.signInWithEmail(email, password)
                .onSuccess { syncName(it) }
                .onFailure { fail(it) }
        }
    }

    fun register(name: String, email: String, password: String, confirm: String) {
        val err = validate(name = name, email = email, password = password, confirm = confirm)
        if (err != null) { _ui.value = _ui.value.copy(error = err); return }
        launchBusy {
            settings.resetSessionId()
            auth.registerWithEmail(name, email, password)
                .onSuccess { syncName(it) }
                .onFailure { fail(it) }
        }
    }

    fun signInWithGoogle(context: Context) {
        launchBusy {
            runCatching { GoogleSignInHelper.getIdToken(context) }
                .onFailure {
                    // A dismissed sheet is not an error — just stop the spinner quietly.
                    if (it is GoogleSignInHelper.CancelledException) {
                        _ui.value = _ui.value.copy(busy = false)
                    } else {
                        fail(it, "Google sign-in failed. Please try again.")
                    }
                }
                .onSuccess { token ->
                    settings.resetSessionId()
                    auth.signInWithGoogle(token)
                        .onSuccess { syncName(it) }
                        .onFailure { fail(it) }
                }
        }
    }

    /** Sign out; pushes latest library to cloud before disconnecting session. */
    fun signOut() {
        viewModelScope.launch {
            runCatching {
                kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                    sync.sync()
                }
            }
            settings.resetSessionId()
            auth.signOut()
        }
    }

    /**
     * Permanently delete the account: wipe server data (backend `DELETE /me`), delete the
     * Firebase auth user, then clear all on-device library/history/downloads. On success the
     * session flips to null and the app returns to the auth screen. If Firebase requires a
     * recent login, [onResult] gets a message asking the user to sign in again and retry —
     * nothing local is wiped in that case, so the account stays intact.
     */
    fun deleteAccount(onResult: (success: Boolean, message: String) -> Unit) {
        launchBusy {
            // 1. Best-effort server wipe (also deletes the Firebase user via Admin SDK).
            runCatching { sync.deleteRemote() }
            // 2. Delete the client-side Firebase auth record.
            val result = auth.deleteAccount()
            if (result.isFailure) {
                val msg = result.exceptionOrNull()?.message?.lowercase().orEmpty()
                val needsReauth = "recent" in msg || "requires-recent-login" in msg || "sensitive" in msg
                _ui.value = _ui.value.copy(busy = false)
                onResult(
                    false,
                    if (needsReauth) "For your security, please sign out, sign in again, then delete your account."
                    else "Couldn't delete your account. Check your connection and try again.",
                )
                return@launchBusy
            }
            // 3. Wipe local data so nothing lingers on the device.
            library.restoreCollections(emptyList(), emptyList())
            history.clear()
            runCatching { downloads.clearAllDownloads() }
            runCatching { settings.setUserName("") }
            // 4. Ensure the session ends (delete() already signs out, this is belt-and-braces).
            auth.signOut()
            _ui.value = _ui.value.copy(busy = false)
            onResult(true, "Your account and data have been deleted.")
        }
    }

    fun sendPasswordReset(email: String) {
        if (!email.isValidEmail()) {
            _ui.value = _ui.value.copy(error = "Enter your email above first, then tap reset.")
            return
        }
        launchBusy {
            auth.sendPasswordReset(email)
                .onSuccess { _ui.value = _ui.value.copy(busy = false, info = "Password reset email sent to $email") }
                .onFailure { fail(it) }
        }
    }

    val activeSessions = MutableStateFlow<List<SessionInfo>>(emptyList())
    val loadingSessions = MutableStateFlow(false)

    fun loadSessions() {
        viewModelScope.launch {
            loadingSessions.value = true
            sync.getSessions()
                .onSuccess { activeSessions.value = it }
                .onFailure { activeSessions.value = emptyList() }
            loadingSessions.value = false
        }
    }

    fun revokeSession(sessionId: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            sync.revokeSession(sessionId)
                .onSuccess {
                    activeSessions.value = activeSessions.value.filter { it.sessionId != sessionId }
                    onResult(true, "Device session disconnected.")
                }
                .onFailure {
                    onResult(false, it.message ?: "Failed to disconnect session.")
                }
        }
    }

    /**
     * Links a desktop instance using a 6-character pairing code or QR code payload.
     */
    fun linkDevice(code: String, onResult: (success: Boolean, message: String) -> Unit) {
        viewModelScope.launch {
            val res = sync.linkDevice(code)
            res.onSuccess { msg ->
                loadSessions()
                onResult(true, msg)
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to link device")
            }
        }
    }

    /**
     * On a successful sign-in: synchronize the display name into local settings and Firebase
     * profile without clobbering an already-configured custom name with a stale email-prefix
     * or fallback. Then kicks off background cloud library sync.
     */
    private fun syncName(user: AuthUser) {
        _ui.value = _ui.value.copy(busy = false, error = null)
        viewModelScope.launch {
            val currentConfigured = settings.settings.first().userName.trim()
            val firebaseName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
            val emailPrefix = user.email?.substringBefore("@")?.trim().orEmpty()

            val targetName = when {
                // 1. Firebase Auth has a valid custom name distinct from the synthetic email prefix:
                !firebaseName.isNullOrBlank() && firebaseName != emailPrefix -> firebaseName

                // 2. Local settings already has a custom name configured (and not the fallback prefix):
                currentConfigured.isNotBlank() && currentConfigured != emailPrefix -> {
                    // Backfill to Firebase Auth if Firebase was missing it
                    if (firebaseName.isNullOrBlank()) {
                        runCatching { auth.updateDisplayName(currentConfigured) }
                    }
                    currentConfigured
                }

                // 3. Firebase Auth has a name (even if matching email prefix) and local is empty:
                !firebaseName.isNullOrBlank() && currentConfigured.isBlank() -> firebaseName

                // 4. Local has a configured name:
                currentConfigured.isNotBlank() -> currentConfigured

                // 5. Try pulling custom name from backend /me before falling back to email prefix:
                else -> {
                    val remoteName = runCatching { sync.pullProfileName() }
                        .getOrNull()?.trim()?.takeIf { it.isNotBlank() }
                    if (!remoteName.isNullOrBlank() && remoteName != emailPrefix) {
                        runCatching { auth.updateDisplayName(remoteName) }
                        remoteName
                    } else if (emailPrefix.isNotBlank()) {
                        emailPrefix
                    } else {
                        ""
                    }
                }
            }

            if (targetName.isNotBlank() && targetName != currentConfigured) {
                settings.setUserName(targetName)
            }

            runCatching { sync.sync() }
        }
    }

    private inline fun launchBusy(crossinline block: suspend () -> Unit) {
        _ui.value = _ui.value.copy(busy = true, error = null, info = null)
        viewModelScope.launch { block() }
    }

    private fun fail(t: Throwable, fallback: String = "Something went wrong. Please try again.") {
        _ui.value = _ui.value.copy(busy = false, error = t.friendlyMessage(fallback))
    }

    /** Returns a user-facing error string, or null if the fields are valid. */
    private fun validate(
        name: String? = null,
        email: String,
        password: String,
        confirm: String? = null,
    ): String? = when {
        name != null && name.isBlank() -> "Please enter your name."
        email.isBlank() -> "Please enter your email."
        !email.isValidEmail() -> "That email doesn't look right."
        password.isBlank() -> "Please enter your password."
        password.length < 6 -> "Password must be at least 6 characters."
        confirm != null && password != confirm -> "Passwords don't match."
        else -> null
    }

    private fun String.isValidEmail() =
        isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(trim()).matches()

    private fun Throwable.friendlyMessage(fallback: String): String {
        val m = message?.lowercase() ?: return fallback
        return when {
            "password is invalid" in m || "incorrect" in m || "malformed" in m || "invalid-credential" in m ->
                "Incorrect email or password."
            "no user record" in m || "user-not-found" in m ->
                "No account found with that email."
            "email address is already in use" in m || "already in use" in m ->
                "An account with that email already exists. Try signing in."
            "network" in m ->
                "Network error. Check your connection and try again."
            "blocked all requests" in m || "unusual activity" in m ->
                "Too many attempts. Please wait a moment and try again."
            else -> fallback
        }
    }
}
