package com.nandu.harmonix.data.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** The signed-in user, or null when signed out. Kept UI-agnostic. */
data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
)

/**
 * Thin wrapper over [FirebaseAuth] exposing the reactive auth state and the three
 * sign-in paths the app needs: Google (via a Credential Manager id token), email/password
 * sign-in, and email/password registration.
 *
 * This is the ONLY layer that touches Firebase — ViewModels depend on this, so the auth
 * provider can be swapped or faked in tests. Later cloud sync (backend + MongoDB, keyed by
 * [AuthUser.uid]) will read the current user from here.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
) {
    /** Emits the current user on every auth change (login, logout, token refresh). */
    val authState: Flow<AuthUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { fa ->
            trySend(fa.currentUser?.toAuthUser())
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /** Snapshot of the signed-in user without collecting the flow. */
    val currentUser: AuthUser? get() = auth.currentUser?.toAuthUser()

    /** Sign in with a Google ID token obtained from Credential Manager. */
    suspend fun signInWithGoogle(idToken: String): Result<AuthUser> = runCatching {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = auth.signInWithCredential(credential).await()
        result.user?.toAuthUser() ?: error("Google sign-in returned no user")
    }

    /** Sign in with an existing email/password account. */
    suspend fun signInWithEmail(email: String, password: String): Result<AuthUser> = runCatching {
        val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
        result.user?.toAuthUser() ?: error("Sign-in returned no user")
    }

    /** Create a new email/password account and set its display name. */
    suspend fun registerWithEmail(name: String, email: String, password: String): Result<AuthUser> = runCatching {
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: error("Registration returned no user")
        val cleanName = name.trim()
        if (cleanName.isNotEmpty()) {
            val update = com.google.firebase.auth.userProfileChangeRequest { displayName = cleanName }
            user.updateProfile(update).await()
            user.reload().await()
        }
        (auth.currentUser ?: user).toAuthUser()
    }

    /**
     * Update the current Firebase user's display name profile.
     * Persists to Firebase Auth cloud and reloads the current user so [authState] emits the change.
     */
    suspend fun updateDisplayName(name: String): Result<Unit> = runCatching {
        val user = auth.currentUser ?: return@runCatching
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@runCatching
        val update = com.google.firebase.auth.userProfileChangeRequest { displayName = cleanName }
        user.updateProfile(update).await()
        user.reload().await()
    }

    /** Send a password-reset email. */
    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    fun signOut() = auth.signOut()

    /**
     * Permanently delete the current Firebase auth user. Call the backend `DELETE /me` first
     * (server data + Firebase user via Admin SDK); this then removes the client-side auth
     * record so the local session ends. If the backend already deleted the user, `delete()`
     * fails with user-not-found — treated as success.
     *
     * Firebase requires a recent sign-in for account deletion; if the credential is stale it
     * throws [com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException], surfaced as
     * a distinct [Result] failure so the UI can ask the user to sign in again.
     */
    suspend fun deleteAccount(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: return@runCatching
        try {
            user.delete().await()
        } catch (e: Exception) {
            val msg = e.message?.lowercase().orEmpty()
            if ("user-not-found" in msg || "no user record" in msg) return@runCatching
            throw e
        }
    }

    /**
     * The current user's Firebase ID token (a short-lived JWT), or null if signed out.
     * Sent as `Authorization: Bearer <token>` to the sync backend, which verifies it with
     * the Firebase Admin SDK. Firebase refreshes/caches the token; `forceRefresh` is only
     * needed if the backend reports it expired mid-session.
     */
    suspend fun getIdToken(forceRefresh: Boolean = false): String? =
        auth.currentUser?.getIdToken(forceRefresh)?.await()?.token

    private fun com.google.firebase.auth.FirebaseUser.toAuthUser() = AuthUser(
        uid = uid,
        email = email,
        displayName = displayName,
        photoUrl = photoUrl?.toString(),
    )
}
