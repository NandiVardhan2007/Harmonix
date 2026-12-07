package com.nandu.harmonix.generate

import com.nandu.harmonix.db.entities.SongPlayStatsEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteMlModelTest {
  @Test
  fun coldStartReturnsNeutralPrior() = runTest {
    val model = TasteMlModel(dataStore = null)
    val score = model.predictAffinity(TasteTrackFeatures(title = "Any Song", artist = "Any Artist"))
    assertEquals(0.5f, score, 0.001f)
  }

  @Test
  fun fitFromHistoryLearnsArtistAndGenreTaste() = runTest {
    val model = TasteMlModel(dataStore = null)
    val now = System.currentTimeMillis()
    val stats =
      listOf(
        SongPlayStatsEntity(
          trackKey = "starboy|the weeknd",
          title = "Starboy",
          artist = "The Weeknd",
          videoId = "v1",
          totalPlayTimeMs = 600_000L,
          playCount = 12,
          skipCount = 0,
          lastPlayedAtMillis = now,
        ),
        SongPlayStatsEntity(
          trackKey = "after hours|the weeknd",
          title = "After Hours",
          artist = "The Weeknd",
          videoId = "v2",
          totalPlayTimeMs = 420_000L,
          playCount = 8,
          skipCount = 0,
          lastPlayedAtMillis = now,
        ),
        SongPlayStatsEntity(
          trackKey = "noise track|obnoxious dj",
          title = "Noise Track",
          artist = "Obnoxious DJ",
          videoId = "v3",
          totalPlayTimeMs = 15_000L,
          playCount = 0,
          skipCount = 6,
          lastPlayedAtMillis = now,
        ),
      )

    model.fitFromHistory(
      stats = stats,
      likedTrackKeys = setOf("starboy|the weeknd", "after hours|the weeknd"),
      excludedTrackKeys = setOf("noise track|obnoxious dj"),
      genresByArtist = mapOf("the weeknd" to listOf("synthwave", "rnb"), "obnoxious dj" to listOf("harsher noise")),
      persist = false,
    )

    val unseenWeeknd =
      model.predictAffinity(
        TasteTrackFeatures(
          title = "Dawn FM",
          artist = "The Weeknd",
          genres = listOf("synthwave"),
        ),
      )
    val unseenExcludedArtist =
      model.predictAffinity(
        TasteTrackFeatures(
          title = "Another Loud Track",
          artist = "Obnoxious DJ",
          genres = listOf("harsher noise"),
        ),
      )

    assertTrue("Expected loved artist unseen track ($unseenWeeknd) > 0.65", unseenWeeknd > 0.65f)
    assertTrue(
      "Expected disliked artist track ($unseenExcludedArtist) < 0.45",
      unseenExcludedArtist < 0.45f,
    )
    assertTrue("Loved artist must outrank disliked artist", unseenWeeknd > unseenExcludedArtist + 0.25f)
  }

  @Test
  fun onlineFeedbackAdjustsAffinityInRealTime() = runTest {
    val model = TasteMlModel(dataStore = null)
    val synthFeatures =
      TasteTrackFeatures(title = "Midnight City", artist = "M83", genres = listOf("synthpop"))
    val polkaFeatures =
      TasteTrackFeatures(title = "Accordion Polka", artist = "Polka Band", genres = listOf("polka"))

    repeat(3) {
      model.recordFeedback(synthFeatures, target = 0.98f, weight = 1.5f, persist = false)
      model.recordFeedback(polkaFeatures, target = 0.02f, weight = 1.5f, persist = false)
    }

    val batch = model.predictAffinities(listOf(synthFeatures, polkaFeatures))
    assertEquals(2, batch.size)
    assertTrue("Positive feedback should lift score (${batch[0]})", batch[0] > 0.6f)
    assertTrue("Negative feedback should lower score (${batch[1]})", batch[1] < 0.4f)
    assertTrue(batch[0] > batch[1])
  }
}
