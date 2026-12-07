package com.nandu.harmonix.data.backend

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.nandu.harmonix.BuildConfig

object GoogleSignInHelper {
  suspend fun requestIdToken(context: Context): String {
    val activity =
      context.findActivity()
        ?: throw IllegalStateException("Google Sign-In requires an active screen context.")
    val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
    require(webClientId.isNotBlank()) { "Google Web Client ID is not configured." }

    val credentialManager = CredentialManager.create(activity)
    val googleIdOption =
      GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(webClientId)
        .setAutoSelectEnabled(false)
        .build()

    val result =
      try {
        credentialManager.getCredential(
          context = activity,
          request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build(),
        )
      } catch (_: NoCredentialException) {
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        try {
          credentialManager.getCredential(
            context = activity,
            request =
              GetCredentialRequest.Builder().addCredentialOption(signInWithGoogleOption).build(),
          )
        } catch (e: GetCredentialCancellationException) {
          throw IllegalStateException("Google sign-in was cancelled.", e)
        } catch (e: NoCredentialException) {
          throw IllegalStateException(
            "No Google account available or Google Play Services is not configured for this build's signing key.",
            e,
          )
        } catch (e: GetCredentialException) {
          throw IllegalStateException(e.message ?: "Google sign-in failed.", e)
        }
      } catch (e: GetCredentialCancellationException) {
        throw IllegalStateException("Google sign-in was cancelled.", e)
      } catch (e: GetCredentialException) {
        throw IllegalStateException(e.message ?: "Google sign-in failed.", e)
      }

    val credential = result.credential
    if (
      credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
      return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }
    throw IllegalStateException("Unexpected Google credential response.")
  }

  private tailrec fun Context.findActivity(): Activity? =
    when (this) {
      is Activity -> this
      is ContextWrapper -> baseContext.findActivity()
      else -> null
    }
}
