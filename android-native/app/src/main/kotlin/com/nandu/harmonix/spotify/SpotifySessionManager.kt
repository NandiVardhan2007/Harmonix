/*
 * Harmonix
 * © NandiVardhan2007
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Harmonix
 * https://github.com/NandiVardhan2007/Harmonix
 */

package com.nandu.harmonix.spotify

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.nandu.harmonix.constants.SpotifyAccessTokenExpiresAtKey
import com.nandu.harmonix.constants.SpotifyAccessTokenKey
import com.nandu.harmonix.constants.SpotifyAccountAvatarUrlKey
import com.nandu.harmonix.constants.SpotifyAccountNameKey
import com.nandu.harmonix.constants.SpotifySpDcKey
import com.nandu.harmonix.constants.SpotifySpKeyKey
import com.nandu.harmonix.spotify.models.SpotifySession
import com.nandu.harmonix.utils.clearWebAuthSession
import com.nandu.harmonix.utils.dataStore
import com.nandu.harmonix.utils.reportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Manages Spotify authentication session state, persistence, and token refreshes.
 *
 * Preserves Harmonix's individual DataStore preference keys so all downstream settings, library
 * observers, and playback components continue working without disruption.
 */
object SpotifySessionManager {
  private const val TOKEN_EXPIRY_GRACE_MS = 60_000L

  suspend fun getSession(context: Context): SpotifySession? =
    withContext(Dispatchers.IO) {
      val prefs = context.dataStore.data.first()
      val spDc = prefs[SpotifySpDcKey].orEmpty()
      if (spDc.isBlank()) return@withContext null

      SpotifySession(
        spDc = spDc,
        spKey = prefs[SpotifySpKeyKey],
        accessToken = prefs[SpotifyAccessTokenKey],
        expiresAt = prefs[SpotifyAccessTokenExpiresAtKey] ?: 0L,
        accountName = prefs[SpotifyAccountNameKey],
        accountAvatarUrl = prefs[SpotifyAccountAvatarUrlKey],
      )
    }

  suspend fun saveSession(
    context: Context,
    session: SpotifySession,
  ) =
    withContext(Dispatchers.IO) {
      context.dataStore.edit { prefs ->
        prefs[SpotifySpDcKey] = session.spDc
        if (!session.spKey.isNullOrBlank()) {
          prefs[SpotifySpKeyKey] = session.spKey
        } else {
          prefs.remove(SpotifySpKeyKey)
        }
        if (!session.accessToken.isNullOrBlank()) {
          prefs[SpotifyAccessTokenKey] = session.accessToken
          prefs[SpotifyAccessTokenExpiresAtKey] = session.expiresAt
        }
        if (!session.accountName.isNullOrBlank()) {
          prefs[SpotifyAccountNameKey] = session.accountName
        }
        if (!session.accountAvatarUrl.isNullOrBlank()) {
          prefs[SpotifyAccountAvatarUrlKey] = session.accountAvatarUrl
        }
      }
    }

  suspend fun clearSession(context: Context) =
    withContext(Dispatchers.IO) {
      context.dataStore.edit { prefs ->
        prefs.remove(SpotifySpDcKey)
        prefs.remove(SpotifySpKeyKey)
        prefs.remove(SpotifyAccessTokenKey)
        prefs.remove(SpotifyAccessTokenExpiresAtKey)
        prefs.remove(SpotifyAccountNameKey)
        prefs.remove(SpotifyAccountAvatarUrlKey)
      }
      Spotify.accessToken = null
      runCatching { clearWebAuthSession(context) }.onFailure(::reportException)
    }

  /**
   * Retrieves an active, non-expired access token. If the cached token is expired or missing,
   * automatically refreshes it using the persisted `sp_dc` cookie.
   */
  suspend fun getValidAccessToken(context: Context): String? =
    withContext(Dispatchers.IO) {
      val session = getSession(context) ?: return@withContext null

      if (
        !session.accessToken.isNullOrBlank() &&
          session.expiresAt > System.currentTimeMillis() + TOKEN_EXPIRY_GRACE_MS
      ) {
        Spotify.accessToken = session.accessToken
        return@withContext session.accessToken
      }

      try {
        val token = SpotifyAuth.fetchAccessToken(session.spDc, session.spKey.orEmpty()).getOrThrow()
        Spotify.accessToken = token.accessToken

        context.dataStore.edit { prefs ->
          prefs[SpotifyAccessTokenKey] = token.accessToken
          prefs[SpotifyAccessTokenExpiresAtKey] = token.accessTokenExpirationTimestampMs
        }
        return@withContext token.accessToken
      } catch (e: Exception) {
        Timber.e(e, "Failed to refresh Spotify access token")
        if ((e as? Spotify.SpotifyException)?.statusCode == 401) {
          clearSession(context)
        }
        return@withContext null
      }
    }
}
