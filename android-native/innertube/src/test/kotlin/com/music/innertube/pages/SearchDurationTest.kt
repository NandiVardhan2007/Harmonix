package com.music.innertube.pages

import com.music.innertube.models.MusicResponsiveListItemRenderer
import com.music.innertube.models.MusicResponsiveListItemRenderer.FlexColumn
import com.music.innertube.models.MusicResponsiveListItemRenderer.FlexColumn.MusicResponsiveListItemFlexColumnRenderer
import com.music.innertube.models.MusicResponsiveListItemRenderer.PlaylistItemData
import com.music.innertube.models.Run
import com.music.innertube.models.Runs
import com.music.innertube.models.SongItem
import com.music.innertube.models.Thumbnail
import com.music.innertube.models.ThumbnailRenderer
import com.music.innertube.models.ThumbnailRenderer.MusicThumbnailRenderer
import com.music.innertube.models.Thumbnails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchDurationTest {
  private fun songRenderer(vararg secondaryRuns: Run) =
    MusicResponsiveListItemRenderer(
      badges = null,
      fixedColumns = null,
      flexColumns =
        listOf(
          FlexColumn(
            MusicResponsiveListItemFlexColumnRenderer(
              Runs(listOf(Run(text = "Track Title", navigationEndpoint = null))),
            ),
          ),
          FlexColumn(
            MusicResponsiveListItemFlexColumnRenderer(Runs(secondaryRuns.toList())),
          ),
        ),
      thumbnail =
        ThumbnailRenderer(
          musicThumbnailRenderer =
            MusicThumbnailRenderer(
              thumbnail = Thumbnails(listOf(Thumbnail("https://example.com/t.jpg", 544, 544))),
              thumbnailCrop = null,
              thumbnailScale = null,
            ),
          musicAnimatedThumbnailRenderer = null,
          croppedSquareThumbnailRenderer = null,
        ),
      menu = null,
      playlistItemData = PlaylistItemData(playlistSetVideoId = null, videoId = "vid123"),
      overlay = null,
      navigationEndpoint = null,
    )

  @Test
  fun searchSummaryDoesNotSurfaceDurationAsArtist() {
    val renderer =
      songRenderer(
        Run(text = "Song", navigationEndpoint = null),
        Run(text = " • ", navigationEndpoint = null),
        Run(text = "3:16", navigationEndpoint = null),
      )

    val item = SearchSummaryPage.fromMusicResponsiveListItemRenderer(renderer) as SongItem

    assertTrue(item.artists.isEmpty())
    assertEquals(196, item.duration)
  }

  @Test
  fun searchPageDoesNotSurfaceDurationAsArtist() {
    val renderer = songRenderer(Run(text = "3:16", navigationEndpoint = null))

    val item = SearchPage.toYTItem(renderer) as SongItem

    assertTrue(item.artists.isEmpty())
    assertEquals(196, item.duration)
  }

  @Test
  fun searchSuggestionDoesNotSurfaceDurationAsArtist() {
    val renderer =
      songRenderer(
        Run(text = "Song", navigationEndpoint = null),
        Run(text = " • ", navigationEndpoint = null),
        Run(text = "3:16", navigationEndpoint = null),
      )

    val item = SearchSuggestionPage.fromMusicResponsiveListItemRenderer(renderer) as SongItem

    assertTrue(item.artists.isEmpty())
  }
}
