package com.nandu.harmonix.ui.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.nandu.harmonix.R

/**
 * Wraps AndroidX Credential Manager to obtain a Google ID token for Firebase Auth.
 *
 * Uses the `default_web_client_id` string resource the google-services Gradle plugin
 * generates from `google-services.json` (the Web OAuth client), so the server client id is
 * never hardcoded. Returns the raw ID token; [AuthViewModel.signInWithGoogle] exchanges it
 * with Firebase.
 */
object GoogleSignInHelper {

    /** Thrown to signal the user simply dismissed the Google sheet (not a real error). */
    class CancelledException : Exception("Sign-in cancelled")

    suspend fun getIdToken(context: Context): String {
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false) // show all accounts, not just previously used
            .setServerClientId(context.getString(R.string.default_web_client_id))
            .setAutoSelectEnabled(false)
            .build()

        val request = GetGoogleIdOption.let {
            GetCredentialRequest.Builder().addCredentialOption(option).build()
        }

        try {
            val response = CredentialManager.create(context).getCredential(context, request)
            val credential = response.credential
            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            return googleCredential.idToken
        } catch (e: GetCredentialCancellationException) {
            throw CancelledException()
        }
    }
}
