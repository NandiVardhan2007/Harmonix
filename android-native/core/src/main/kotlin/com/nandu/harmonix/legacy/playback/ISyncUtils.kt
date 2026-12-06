package com.nandu.harmonix.playback

import com.nandu.harmonix.db.entities.SongEntity

interface ISyncUtils {
  fun likeSong(song: SongEntity)
}
