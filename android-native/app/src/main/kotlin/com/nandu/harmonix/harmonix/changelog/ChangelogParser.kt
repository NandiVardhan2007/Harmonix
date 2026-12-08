package com.nandu.harmonix.harmonix.changelog

import com.nandu.harmonix.harmonix.updater.ChangelogSection
import com.nandu.harmonix.ui.utils.parseMarkdownToSections
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class ReleaseMetadata(
  val tagName: String,
  val name: String,
  val date: String,
  val imageUrl: String?,
  val body: String? = null,
  val changelogAssetUrl: String? = null,
  val htmlUrl: String? = null,
)

data class CachedChangelogData(
  val sections: List<ChangelogSection>,
  val image: String?,
  val description: String?,
  val warning: String?,
  val releaseName: String? = null,
  val releaseDate: String? = null,
  val htmlUrl: String? = null,
)

data class ParsedChangelogPayload(
  val sections: List<ChangelogSection>,
  val image: String? = null,
  val description: String? = null,
  val warning: String? = null,
  val releaseName: String? = null,
  val releaseDate: String? = null,
  val htmlUrl: String? = null,
)

internal object ChangelogParser {
  private val dateFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US)
  private val markdownImageRegex = Regex("!\\[(.*?)\\]\\((.*?)\\)")

  fun normalizeTag(tag: String): String =
    tag.trim().removePrefix("v").removePrefix("V").removePrefix("b").removePrefix("B").trim()

  fun tagsMatch(a: String, b: String): Boolean {
    val normA = normalizeTag(a)
    val normB = normalizeTag(b)
    return normA.isNotEmpty() && normA.equals(normB, ignoreCase = true)
  }

  fun formatReleaseDate(publishedAt: String?): String {
    if (publishedAt.isNullOrBlank()) return ""
    return try {
      ZonedDateTime.parse(publishedAt).format(dateFormatter)
    } catch (_: Exception) {
      publishedAt.take(10)
    }
  }

  fun findChangelogJsonAssetUrl(releaseObj: JSONObject): String? {
    val assets = releaseObj.optJSONArray("assets") ?: return null
    for (i in 0 until assets.length()) {
      val asset = assets.optJSONObject(i) ?: continue
      if (asset.optString("name") == "changelog.json") {
        val url = asset.optString("browser_download_url")
        if (url.isNotBlank()) return url
      }
    }
    return null
  }

  fun parseReleasesArray(releasesJson: String): List<ReleaseMetadata> {
    val array = JSONArray(releasesJson)
    val list = mutableListOf<ReleaseMetadata>()
    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      if (obj.optBoolean("draft", false)) continue
      val tagName = obj.optString("tag_name").trim()
      if (tagName.isBlank()) continue
      val name = obj.optString("name", tagName).ifBlank { tagName }
      val formattedDate = formatReleaseDate(obj.optString("published_at"))
      val body = obj.optString("body").takeIf { it.isNotBlank() }
      val changelogUrl = findChangelogJsonAssetUrl(obj)
      val htmlUrl = obj.optString("html_url").takeIf { it.isNotBlank() }
      val heroImage = body?.let { markdownImageRegex.find(it)?.groupValues?.getOrNull(2) }
      list.add(
        ReleaseMetadata(
          tagName = tagName,
          name = name,
          date = formattedDate,
          imageUrl = heroImage,
          body = body,
          changelogAssetUrl = changelogUrl,
          htmlUrl = htmlUrl,
        ),
      )
    }
    return list
  }

  fun mergeReleases(
    primary: List<ReleaseMetadata>,
    fallback: List<ReleaseMetadata>,
  ): List<ReleaseMetadata> {
    if (fallback.isEmpty()) return primary
    if (primary.isEmpty()) return fallback
    val merged = linkedMapOf<String, ReleaseMetadata>()
    primary.forEach { rel -> merged[normalizeTag(rel.tagName).lowercase()] = rel }
    fallback.forEach { rel ->
      val key = normalizeTag(rel.tagName).lowercase()
      val existing = merged[key]
      if (existing == null) {
        merged[key] = rel
      } else if (existing.body.isNullOrBlank() && !rel.body.isNullOrBlank()) {
        merged[key] =
          existing.copy(
            body = rel.body,
            imageUrl = existing.imageUrl ?: rel.imageUrl,
            htmlUrl = existing.htmlUrl ?: rel.htmlUrl,
          )
      }
    }
    return merged.values.toList()
  }

  fun parseChangelogJson(
    changelogJson: String,
    releaseName: String? = null,
    releaseDate: String? = null,
    htmlUrl: String? = null,
  ): ParsedChangelogPayload {
    val changelogData = JSONObject(changelogJson)
    val desc = changelogData.optString("description").takeIf { it.isNotBlank() }
    val imageUrl = changelogData.optString("image").takeIf { it.isNotBlank() }
    val warning = changelogData.optString("warning").takeIf { it.isNotBlank() }
    val changelogArray = changelogData.optJSONArray("changelog")

    val sections = mutableListOf<ChangelogSection>()
    if (changelogArray != null) {
      val genericItems = mutableListOf<String>()
      for (i in 0 until changelogArray.length()) {
        val obj = changelogArray.optJSONObject(i)
        if (obj != null) {
          val sectionTitle = obj.optString("title", "")
          val itemsArray = obj.optJSONArray("items")
          val items = mutableListOf<String>()
          if (itemsArray != null) {
            for (j in 0 until itemsArray.length()) {
              val item = itemsArray.optString(j, "").trim()
              if (item.isNotEmpty()) items.add(item)
            }
          }
          if (items.isNotEmpty()) {
            sections.add(ChangelogSection(sectionTitle, items))
          }
        } else {
          val item = changelogArray.optString(i, "").trim()
          if (item.isNotEmpty()) {
            genericItems.add(item)
          }
        }
      }
      if (genericItems.isNotEmpty()) {
        sections.add(0, ChangelogSection("", genericItems))
      }
    }

    return ParsedChangelogPayload(
      sections = sections,
      image = imageUrl,
      description = desc,
      warning = warning,
      releaseName = releaseName,
      releaseDate = releaseDate,
      htmlUrl = htmlUrl,
    )
  }

  fun parseReleaseBodyMarkdown(
    body: String?,
    releaseName: String? = null,
    releaseDate: String? = null,
    htmlUrl: String? = null,
  ): ParsedChangelogPayload {
    if (body.isNullOrBlank()) {
      return ParsedChangelogPayload(
        sections = emptyList(),
        releaseName = releaseName,
        releaseDate = releaseDate,
        htmlUrl = htmlUrl,
      )
    }

    var workingBody = body
    var heroImage: String? = null
    val match = markdownImageRegex.find(workingBody)
    if (match != null) {
      val url = match.groupValues.getOrNull(2)?.trim()
      if (!url.isNullOrBlank()) {
        heroImage = url
      }
      workingBody = workingBody.replace(match.value, "").trim()
    }

    val (parsedDesc, parsedSections) = parseMarkdownToSections(workingBody)
    val finalDesc = parsedDesc ?: workingBody.takeIf { parsedSections.isEmpty() && it.isNotBlank() }

    return ParsedChangelogPayload(
      sections = parsedSections,
      image = heroImage,
      description = finalDesc,
      warning = null,
      releaseName = releaseName,
      releaseDate = releaseDate,
      htmlUrl = htmlUrl,
    )
  }

  fun parseGitHubReleaseObject(releaseObj: JSONObject): ParsedChangelogPayload {
    val tag = releaseObj.optString("tag_name").trim()
    val name = releaseObj.optString("name", tag).ifBlank { tag }
    val date = formatReleaseDate(releaseObj.optString("published_at"))
    val htmlUrl = releaseObj.optString("html_url").takeIf { it.isNotBlank() }
    val body = releaseObj.optString("body")
    return parseReleaseBodyMarkdown(
      body = body,
      releaseName = name,
      releaseDate = date,
      htmlUrl = htmlUrl,
    )
  }
}
