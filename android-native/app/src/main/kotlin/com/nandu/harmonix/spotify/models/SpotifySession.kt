/*
 * Harmonix
 * © NandiVardhan2007
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Harmonix
 * https://github.com/NandiVardhan2007/Harmonix
 */

package com.nandu.harmonix.spotify.models

import kotlinx.serialization.Serializable

@Serializable
data class SpotifySession(
  val spDc: String,
  val spKey: String? = null,
  val accessToken: String? = null,
  val expiresAt: Long = 0L,
  val accountName: String? = null,
  val accountAvatarUrl: String? = null,
) {
  val isAuthenticated: Boolean
    get() = spDc.isNotBlank() && !accessToken.isNullOrBlank()
}
