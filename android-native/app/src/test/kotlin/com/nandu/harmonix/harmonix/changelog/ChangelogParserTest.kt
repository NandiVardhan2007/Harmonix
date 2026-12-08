package com.nandu.harmonix.harmonix.changelog

import androidx.compose.ui.text.LinkAnnotation
import com.nandu.harmonix.ui.utils.parseMarkdownToSections
import com.nandu.harmonix.ui.utils.parseSimpleMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ChangelogParserTest {

  @Test
  fun parseReleasesArrayIncludesReleasesWithoutChangelogJsonAsset() {
    val json =
      """
      [
        {
          "tag_name": "v3.0.1",
          "name": "Harmonix v3.0.1",
          "published_at": "2026-12-08T10:00:00Z",
          "draft": false,
          "html_url": "https://github.com/NandiVardhan2007/Harmonix/releases/tag/v3.0.1",
          "body": "## What's Changed\n* Added Sponsor option by @NandiVardhan2007 in https://github.com/NandiVardhan2007/Harmonix/pull/42\n\n**Full Changelog**: https://github.com/NandiVardhan2007/Harmonix/compare/v3.0.0...v3.0.1",
          "assets": [
            {
              "name": "Harmonix-Android.apk",
              "browser_download_url": "https://example.com/Harmonix-Android.apk"
            }
          ]
        },
        {
          "tag_name": "v3.0.2-draft",
          "name": "Draft",
          "draft": true,
          "body": "Hidden draft",
          "assets": []
        }
      ]
      """
        .trimIndent()

    val releases = ChangelogParser.parseReleasesArray(json)
    assertEquals(1, releases.size)
    assertEquals("v3.0.1", releases[0].tagName)
    assertEquals("Harmonix v3.0.1", releases[0].name)
    assertNull(releases[0].changelogAssetUrl)
    assertTrue(releases[0].body?.contains("Sponsor option") == true)
  }

  @Test
  fun mergeReleasesFillsMissingBodiesFromFallbackRepo() {
    val primary =
      listOf(
        ReleaseMetadata(
          tagName = "v3.0.1",
          name = "v3.0.1",
          date = "Dec 08, 2026",
          imageUrl = null,
          body = null,
        ),
      )
    val fallback =
      listOf(
        ReleaseMetadata(
          tagName = "3.0.1",
          name = "Harmonix v3.0.1",
          date = "Dec 08, 2026",
          imageUrl = null,
          body = "## Fixes\n- Fixed changelog rendering",
          htmlUrl = "https://github.com/NandiVardhan2007/Harmonix/releases/tag/v3.0.1",
        ),
        ReleaseMetadata(
          tagName = "v3.0.0",
          name = "v3.0.0",
          date = "Dec 01, 2026",
          imageUrl = null,
          body = "## Initial Release\n- Launched v3",
        ),
      )

    val merged = ChangelogParser.mergeReleases(primary, fallback)
    assertEquals(2, merged.size)
    assertEquals("## Fixes\n- Fixed changelog rendering", merged[0].body)
    assertEquals("v3.0.0", merged[1].tagName)
  }

  @Test
  fun parseMarkdownStripsHtmlCommentsCheckboxesAndBoldHeadings() {
    val markdown =
      """
      <!-- auto-generated comment -->
      Highlights from the v3.0.1 update.

      ## **New Features**
      - [x] Dedicated **Profile** & **Friends** screens
      > 1. Added Sponsor button in Settings

      ### Bug Fixes
      - Fixed `Download` export folder syncing

      **Full Changelog**: https://github.com/NandiVardhan2007/Harmonix/compare/v3.0.0...v3.0.1
      """
        .trimIndent()

    val (desc, sections) = parseMarkdownToSections(markdown)
    assertEquals("Highlights from the v3.0.1 update.", desc)
    assertEquals(2, sections.size)
    assertEquals("New Features", sections[0].title)
    assertEquals(
      listOf("Dedicated **Profile** & **Friends** screens", "Added Sponsor button in Settings"),
      sections[0].items,
    )
    assertEquals("Bug Fixes", sections[1].title)
    assertEquals(listOf("Fixed `Download` export folder syncing"), sections[1].items)
  }

  @Test
  fun parseSimpleMarkdownFormatsGithubPullUrlsIntoShortLinks() {
    val raw =
      "Improve changelog clarity by @NandiVardhan2007 in https://github.com/NandiVardhan2007/Harmonix/pull/99"
    val annotated = parseSimpleMarkdown(raw)

    assertTrue(annotated.text.contains("Improve changelog clarity — @NandiVardhan2007 (#99)"))
    assertFalse(annotated.text.contains("https://github.com"))

    val links = annotated.getLinkAnnotations(0, annotated.length)
    assertEquals(1, links.size)
    assertEquals(
      "https://github.com/NandiVardhan2007/Harmonix/pull/99",
      (links[0].item as LinkAnnotation.Url).url,
    )
  }

  @Test
  fun parseChangelogJsonSupportsStructuredSectionsAndWarnings() {
    val json =
      """
      {
        "description": "Release summary",
        "warning": "Backup before upgrading",
        "changelog": [
          {
            "title": "Highlights",
            "items": ["Item A", "Item B"]
          }
        ]
      }
      """
        .trimIndent()

    val payload = ChangelogParser.parseChangelogJson(json, releaseName = "v3.0.1")
    assertEquals("Release summary", payload.description)
    assertEquals("Backup before upgrading", payload.warning)
    assertEquals(1, payload.sections.size)
    assertEquals("Highlights", payload.sections[0].title)
    assertEquals(listOf("Item A", "Item B"), payload.sections[0].items)
  }
}
