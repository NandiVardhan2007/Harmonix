package com.nandu.harmonix.musicflow

import androidx.datastore.preferences.core.Preferences
import com.nandu.harmonix.constants.CanvasThumbnailAnimationKey
import com.nandu.harmonix.constants.DataSaverEnabledKey
import com.nandu.harmonix.constants.MusicFlowAnimatedBackgroundKey
import com.nandu.harmonix.constants.MusicFlowAutoNextKey
import com.nandu.harmonix.constants.MusicFlowAutoplayKey
import com.nandu.harmonix.constants.MusicFlowCellularPrefetchKey
import com.nandu.harmonix.constants.MusicFlowEnabledKey
import com.nandu.harmonix.constants.MusicFlowHideRecentKey
import com.nandu.harmonix.constants.MusicFlowLyricsKey

data class MusicFlowPreferences(
  val enabled: Boolean = true,
  val autoplay: Boolean = true,
  val autoNext: Boolean = true,
  val animatedBackground: Boolean = false,
  val lyrics: Boolean = true,
  val cellularPrefetch: Boolean = true,
  val hideRecent: Boolean = true,
  val dataSaver: Boolean = false,
) {
  companion object {
    fun from(preferences: Preferences) =
      MusicFlowPreferences(
        enabled = preferences[MusicFlowEnabledKey] ?: true,
        autoplay = preferences[MusicFlowAutoplayKey] ?: true,
        autoNext = preferences[MusicFlowAutoNextKey] ?: true,
        animatedBackground =
          preferences[MusicFlowAnimatedBackgroundKey]
            ?: preferences[CanvasThumbnailAnimationKey]
            ?: false,
        lyrics = preferences[MusicFlowLyricsKey] ?: true,
        cellularPrefetch = preferences[MusicFlowCellularPrefetchKey] ?: true,
        hideRecent = preferences[MusicFlowHideRecentKey] ?: true,
        dataSaver = preferences[DataSaverEnabledKey] ?: false,
      )
  }
}
