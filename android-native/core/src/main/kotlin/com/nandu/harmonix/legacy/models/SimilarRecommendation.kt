package com.nandu.harmonix.models

import com.music.innertube.models.YTItem
import com.nandu.harmonix.db.entities.LocalItem

data class SimilarRecommendation(
  val title: LocalItem,
  val items: List<YTItem>,
)
