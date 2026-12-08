package com.nandu.harmonix.harmonix.changelog

import android.content.Context
import android.util.Log
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.R
import com.nandu.harmonix.harmonix.updater.ChangelogSection
import com.nandu.harmonix.ui.component.HarmonixLoadingIndicator
import com.nandu.harmonix.ui.component.HarmonixPullToRefreshIndicator
import com.nandu.harmonix.ui.utils.parseSimpleMarkdown
import com.nandu.harmonix.ui.utils.safeOpenUri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val PRIMARY_RELEASES_REPO = "NandiVardhan2007/Harmonix-Releases"
private const val FALLBACK_RELEASES_REPO = "NandiVardhan2007/Harmonix"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChangelogScreen(
  navController: NavController,
  scrollBehavior: TopAppBarScrollBehavior,
  versionTag: String = "v${BuildConfig.VERSION_NAME}",
) {
  val context = LocalContext.current
  var changelogSections by remember { mutableStateOf<List<ChangelogSection>>(emptyList()) }
  var updateImage by remember { mutableStateOf<String?>(null) }
  var updateDescription by remember { mutableStateOf<String?>(null) }
  var updateWarning by remember { mutableStateOf<String?>(null) }
  var releaseTitle by remember { mutableStateOf<String?>(null) }
  var releaseDate by remember { mutableStateOf<String?>(null) }
  var releaseHtmlUrl by remember { mutableStateOf<String?>(null) }
  var isLoading by remember { mutableStateOf(true) }
  var hasError by remember { mutableStateOf(false) }
  var showingCached by remember { mutableStateOf(false) }
  val coroutineScope = rememberCoroutineScope()

  var currentVersionTag by remember { mutableStateOf(versionTag) }
  var availableReleases by remember {
    mutableStateOf<List<ReleaseMetadata>>(
      listOf(ReleaseMetadata(versionTag, versionTag, context.getString(R.string.current), null)),
    )
  }
  var isFetchingReleases by remember { mutableStateOf(true) }

  val pullToRefreshState = rememberPullToRefreshState()
  val isRefreshing = isLoading || isFetchingReleases

  val scaleFraction = {
    if (isRefreshing) 1f
    else LinearOutSlowInEasing.transform(pullToRefreshState.distanceFraction).coerceIn(0f, 1f)
  }

  suspend fun applyPayload(
    tag: String,
    payload: ParsedChangelogPayload,
    fromCache: Boolean,
    saveCache: Boolean,
  ) {
    if (saveCache) {
      saveChangelogToCache(context, tag, payload)
    }
    withContext(Dispatchers.Main) {
      changelogSections = payload.sections
      updateImage = payload.image
      updateDescription = payload.description
      updateWarning = payload.warning
      releaseTitle = payload.releaseName
      releaseDate = payload.releaseDate
      releaseHtmlUrl = payload.htmlUrl
      isLoading = false
      hasError = false
      showingCached = fromCache
    }
  }

  fun fetchReleasesList() {
    isFetchingReleases = true
    coroutineScope.launch(Dispatchers.IO) {
      val primary = fetchRepoReleases(PRIMARY_RELEASES_REPO)
      val fallback = fetchRepoReleases(FALLBACK_RELEASES_REPO)
      val merged = ChangelogParser.mergeReleases(primary, fallback)

      withContext(Dispatchers.Main) {
        val currentInstalledMeta =
          merged.firstOrNull { ChangelogParser.tagsMatch(it.tagName, versionTag) }
        val currentEntry =
          currentInstalledMeta?.copy(
            date = currentInstalledMeta.date.ifBlank { context.getString(R.string.current) },
          ) ?: ReleaseMetadata(versionTag, versionTag, context.getString(R.string.current), null)

        val remaining = merged.filterNot { ChangelogParser.tagsMatch(it.tagName, versionTag) }
        availableReleases = listOf(currentEntry) + remaining
        if (
          currentInstalledMeta != null &&
            ChangelogParser.tagsMatch(currentVersionTag, versionTag)
        ) {
          currentVersionTag = currentInstalledMeta.tagName
        }
        isFetchingReleases = false
      }
    }
  }

  fun fetchChangelog(tag: String, forceRefresh: Boolean = false) {
    isLoading = true
    hasError = false
    showingCached = false
    coroutineScope.launch(Dispatchers.IO) {
      try {
        if (!forceRefresh) {
          val cachedData = loadChangelogFromCache(context, tag)
          if (cachedData != null) {
            applyPayload(
              tag = tag,
              payload =
                ParsedChangelogPayload(
                  sections = cachedData.sections,
                  image = cachedData.image,
                  description = cachedData.description,
                  warning = cachedData.warning,
                  releaseName = cachedData.releaseName,
                  releaseDate = cachedData.releaseDate,
                  htmlUrl = cachedData.htmlUrl,
                ),
              fromCache = true,
              saveCache = false,
            )
            return@launch
          }
        }

        val knownMeta =
          availableReleases.firstOrNull { ChangelogParser.tagsMatch(it.tagName, tag) }
        if (!forceRefresh && knownMeta != null) {
          val assetUrl = knownMeta.changelogAssetUrl
          if (assetUrl != null) {
            val payload = fetchChangelogJsonPayload(assetUrl, knownMeta)
            if (payload != null) {
              applyPayload(tag, payload, fromCache = false, saveCache = true)
              return@launch
            }
          }
          if (!knownMeta.body.isNullOrBlank()) {
            val payload =
              ChangelogParser.parseReleaseBodyMarkdown(
                body = knownMeta.body,
                releaseName = knownMeta.name,
                releaseDate = knownMeta.date,
                htmlUrl = knownMeta.htmlUrl,
              )
            applyPayload(tag, payload, fromCache = false, saveCache = true)
            return@launch
          }
        }

        val remotePayload = fetchReleaseChangelogByTag(tag)
        if (remotePayload != null) {
          applyPayload(tag, remotePayload, fromCache = false, saveCache = true)
          return@launch
        }

        // Fall back to cache if offline or rate-limited even on refresh
        val staleCache = loadChangelogFromCache(context, tag)
        if (staleCache != null) {
          applyPayload(
            tag = tag,
            payload =
              ParsedChangelogPayload(
                sections = staleCache.sections,
                image = staleCache.image,
                description = staleCache.description,
                warning = staleCache.warning,
                releaseName = staleCache.releaseName,
                releaseDate = staleCache.releaseDate,
                htmlUrl = staleCache.htmlUrl,
              ),
            fromCache = true,
            saveCache = false,
          )
          return@launch
        }

        // If the release metadata exists cleanly without notes (e.g. an empty GitHub release body),
        // present its header cleanly rather than showing a generic network error.
        if (knownMeta != null && (!knownMeta.htmlUrl.isNullOrBlank() || knownMeta.date != context.getString(R.string.current))) {
          applyPayload(
            tag = tag,
            payload =
              ParsedChangelogPayload(
                sections = emptyList(),
                releaseName = knownMeta.name,
                releaseDate = knownMeta.date,
                htmlUrl = knownMeta.htmlUrl,
              ),
            fromCache = false,
            saveCache = false,
          )
          return@launch
        }

        withContext(Dispatchers.Main) {
          changelogSections = emptyList()
          updateImage = null
          updateDescription = null
          updateWarning = null
          isLoading = false
          hasError = true
        }
      } catch (e: Exception) {
        Log.e("ChangelogScreen", "Error fetching changelog: ${e.message}", e)
        val staleCache = loadChangelogFromCache(context, tag)
        if (staleCache != null) {
          applyPayload(
            tag = tag,
            payload =
              ParsedChangelogPayload(
                sections = staleCache.sections,
                image = staleCache.image,
                description = staleCache.description,
                warning = staleCache.warning,
                releaseName = staleCache.releaseName,
                releaseDate = staleCache.releaseDate,
                htmlUrl = staleCache.htmlUrl,
              ),
            fromCache = true,
            saveCache = false,
          )
        } else {
          withContext(Dispatchers.Main) {
            isLoading = false
            hasError = true
          }
        }
      }
    }
  }

  LaunchedEffect(Unit) {
    cleanupOldChangelogCache(context)
    fetchReleasesList()
  }

  LaunchedEffect(currentVersionTag, isFetchingReleases) {
    if (!isFetchingReleases) {
      fetchChangelog(currentVersionTag)
    }
  }

  Scaffold(
    modifier =
      Modifier.pullToRefresh(
        state = pullToRefreshState,
        isRefreshing = isRefreshing,
        onRefresh = {
          fetchReleasesList()
          fetchChangelog(currentVersionTag, forceRefresh = true)
        },
      ),
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.changelog_title)) },
        navigationIcon = {
          IconButton(onClick = navController::navigateUp) {
            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
          }
        },
        actions = {
          IconButton(
            onClick = {
              fetchReleasesList()
              fetchChangelog(currentVersionTag, forceRefresh = true)
            },
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.retry),
            )
          }
        },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { paddingValues ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .padding(paddingValues)
          .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        if (availableReleases.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
              horizontalArrangement =
                Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              availableReleases.forEachIndexed { index, release ->
                ToggleButton(
                  checked = ChangelogParser.tagsMatch(currentVersionTag, release.tagName),
                  onCheckedChange = {
                    if (!ChangelogParser.tagsMatch(currentVersionTag, release.tagName)) {
                      currentVersionTag = release.tagName
                    }
                  },
                  shapes =
                    when {
                      availableReleases.size == 1 ->
                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                      index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                      index == availableReleases.lastIndex ->
                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                      else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                  modifier = Modifier.semantics { role = Role.RadioButton },
                ) {
                  Text(text = release.tagName, style = MaterialTheme.typography.labelLarge)
                }
              }
            }
            if (isFetchingReleases) {
              HarmonixLoadingIndicator(
                modifier = Modifier.padding(start = 8.dp).size(24.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        when {
          isLoading && changelogSections.isEmpty() && updateDescription.isNullOrBlank() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                HarmonixLoadingIndicator(modifier = Modifier.size(44.dp))
                Text(
                  text = stringResource(R.string.loading_changelog),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          hasError && !isLoading -> {
            Box(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              contentAlignment = Alignment.Center,
            ) {
              Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(44.dp),
                  )
                  Text(
                    text = stringResource(R.string.error_loading_changelog),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = stringResource(R.string.check_internet_connection),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(Modifier.height(4.dp))
                  Button(
                    onClick = {
                      fetchReleasesList()
                      fetchChangelog(currentVersionTag, forceRefresh = true)
                    },
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Refresh,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.retry))
                  }
                }
              }
            }
          }
          else -> {
            val selectedMeta =
              remember(availableReleases, currentVersionTag) {
                availableReleases.firstOrNull {
                  ChangelogParser.tagsMatch(it.tagName, currentVersionTag)
                }
              }
            val isInstalledVersion = ChangelogParser.tagsMatch(currentVersionTag, versionTag)
            val displayDate =
              releaseDate?.takeIf { it.isNotBlank() }
                ?: selectedMeta?.date?.takeIf { it.isNotBlank() }
            val displayTitle =
              (releaseTitle ?: selectedMeta?.name)
                ?.takeIf {
                  it.isNotBlank() && !ChangelogParser.tagsMatch(it, currentVersionTag)
                }
            val effectiveHtmlUrl =
              releaseHtmlUrl
                ?: selectedMeta?.htmlUrl
                ?: "https://github.com/$FALLBACK_RELEASES_REPO/releases/tag/$currentVersionTag"

            Column(
              modifier =
                Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 16.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              // Release Header Card
              Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                      ) {
                        Text(
                          text = currentVersionTag,
                          style = MaterialTheme.typography.titleMedium,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.onPrimaryContainer,
                          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                      }
                      if (isInstalledVersion) {
                        Surface(
                          color = MaterialTheme.colorScheme.secondaryContainer,
                          shape = RoundedCornerShape(10.dp),
                        ) {
                          Text(
                            text = stringResource(R.string.current),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                          )
                        }
                      }
                      if (showingCached) {
                        Surface(
                          color = MaterialTheme.colorScheme.tertiaryContainer,
                          shape = RoundedCornerShape(10.dp),
                        ) {
                          Text(
                            text = stringResource(R.string.cached),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                          )
                        }
                      }
                    }

                    FilledTonalIconButton(
                      onClick = { context.safeOpenUri(effectiveHtmlUrl) },
                      modifier = Modifier.size(36.dp),
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }

                  if (!displayTitle.isNullOrBlank() || !displayDate.isNullOrBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      displayTitle?.let { title ->
                        Text(
                          text = title,
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.SemiBold,
                          color = MaterialTheme.colorScheme.onSurface,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      displayDate?.let { date ->
                        Text(
                          text = stringResource(R.string.released, date),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }

              updateImage?.let { imageUrl ->
                AsyncImage(
                  model = imageUrl,
                  contentDescription = null,
                  modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)),
                  contentScale = ContentScale.FillWidth,
                )
              }

              updateDescription?.takeIf { it.isNotBlank() }?.let { desc ->
                Surface(
                  shape = RoundedCornerShape(20.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text =
                      parseSimpleMarkdown(
                        text = desc,
                        primaryColor = MaterialTheme.colorScheme.primary,
                        codeBackgroundColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        onOpenUrl = { url -> context.safeOpenUri(url) },
                      ),
                    style =
                      MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                      ),
                    modifier = Modifier.padding(16.dp),
                  )
                }
              }

              if (changelogSections.isNotEmpty()) {
                changelogSections.forEach { section ->
                  Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(16.dp),
                      verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      if (section.title.isNotBlank()) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                          Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                          ) {
                            Icon(
                              imageVector = iconForSectionTitle(section.title),
                              contentDescription = null,
                              tint = MaterialTheme.colorScheme.primary,
                              modifier = Modifier.padding(6.dp).size(18.dp),
                            )
                          }
                          Text(
                            text =
                              parseSimpleMarkdown(
                                text = section.title,
                                primaryColor = MaterialTheme.colorScheme.primary,
                              ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                          )
                        }
                        HorizontalDivider(
                          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                      }

                      section.items.forEachIndexed { idx, item ->
                        val annotatedText =
                          parseSimpleMarkdown(
                            text = item.trim(),
                            primaryColor = MaterialTheme.colorScheme.primary,
                            codeBackgroundColor =
                              MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            onOpenUrl = { url -> context.safeOpenUri(url) },
                          )
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          verticalAlignment = Alignment.Top,
                          horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                          Box(
                            modifier =
                              Modifier.padding(top = 9.dp)
                                .size(6.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                          )
                          Text(
                            text = annotatedText,
                            style =
                              MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 22.sp,
                              ),
                            modifier = Modifier.weight(1f),
                          )
                        }
                        if (idx != section.items.lastIndex) {
                          Spacer(Modifier.height(2.dp))
                        }
                      }
                    }
                  }
                }
              } else if (updateDescription.isNullOrBlank()) {
                Surface(
                  shape = RoundedCornerShape(22.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = stringResource(R.string.no_changelog_available),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = { context.safeOpenUri(effectiveHtmlUrl) }) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(Modifier.width(8.dp))
                      Text("View on GitHub")
                    }
                  }
                }
              }

              updateWarning?.let { warning ->
                Surface(
                  color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                  shape = RoundedCornerShape(18.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Icon(
                      Icons.Default.Error,
                      null,
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(20.dp),
                    )
                    Text(
                      text = warning,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                  }
                }
              }

              Spacer(Modifier.height(24.dp))
            }
          }
        }
      }

      Box(
        Modifier.align(Alignment.TopCenter).graphicsLayer {
          scaleX = scaleFraction()
          scaleY = scaleFraction()
        },
      ) {
        HarmonixPullToRefreshIndicator(
          state = pullToRefreshState,
          isRefreshing = isRefreshing,
        )
      }
    }
  }
}

private fun iconForSectionTitle(title: String): ImageVector {
  val lower = title.lowercase()
  return when {
    "fix" in lower || "bug" in lower -> Icons.Outlined.BugReport
    "security" in lower || "auth" in lower -> Icons.Outlined.Security
    "improve" in lower || "refactor" in lower || "perf" in lower || "update" in lower ->
      Icons.Outlined.Tune
    "feat" in lower || "new" in lower || "add" in lower || "highlight" in lower ->
      Icons.Outlined.AutoAwesome
    else -> Icons.Outlined.NewReleases
  }
}

private fun openGitHubGet(urlString: String): Pair<Int, String?> {
  val connection = URL(urlString).openConnection() as HttpURLConnection
  connection.requestMethod = "GET"
  connection.connectTimeout = 12_000
  connection.readTimeout = 12_000
  connection.setRequestProperty("User-Agent", "Harmonix/${BuildConfig.VERSION_NAME}")
  connection.setRequestProperty("Accept", "application/vnd.github+json")
  return try {
    val code = connection.responseCode
    val body =
      if (code in 200..299) {
        connection.inputStream.bufferedReader().use { it.readText() }
      } else {
        null
      }
    code to body
  } finally {
    connection.disconnect()
  }
}

private fun fetchRepoReleases(repo: String): List<ReleaseMetadata> =
  try {
    val (code, body) = openGitHubGet("https://api.github.com/repos/$repo/releases?per_page=20")
    if (code == 200 && body != null) {
      ChangelogParser.parseReleasesArray(body)
    } else {
      Log.w("ChangelogScreen", "GitHub releases $repo returned HTTP $code")
      emptyList()
    }
  } catch (e: Exception) {
    Log.w("ChangelogScreen", "Failed fetching releases from $repo: ${e.message}")
    emptyList()
  }

private fun fetchChangelogJsonPayload(
  url: String,
  meta: ReleaseMetadata? = null,
): ParsedChangelogPayload? =
  try {
    val (code, body) = openGitHubGet(url)
    if (code == 200 && body != null) {
      ChangelogParser.parseChangelogJson(
        changelogJson = body,
        releaseName = meta?.name,
        releaseDate = meta?.date,
        htmlUrl = meta?.htmlUrl,
      )
    } else {
      null
    }
  } catch (e: Exception) {
    Log.w("ChangelogScreen", "Failed fetching changelog asset $url: ${e.message}")
    null
  }

private fun fetchReleaseChangelogByTag(tag: String): ParsedChangelogPayload? {
  val repos = listOf(PRIMARY_RELEASES_REPO, FALLBACK_RELEASES_REPO)
  val candidateTags =
    listOf(tag, "v${ChangelogParser.normalizeTag(tag)}", ChangelogParser.normalizeTag(tag)).distinct()

  for (repo in repos) {
    for (candidate in candidateTags) {
      try {
        val (code, body) = openGitHubGet("https://api.github.com/repos/$repo/releases/tags/$candidate")
        if (code == 200 && body != null) {
          val releaseObj = JSONObject(body)
          val assetUrl = ChangelogParser.findChangelogJsonAssetUrl(releaseObj)
          if (assetUrl != null) {
            fetchChangelogJsonPayload(assetUrl)?.let { jsonPayload ->
              return jsonPayload.copy(
                releaseName = releaseObj.optString("name").takeIf { it.isNotBlank() },
                releaseDate = ChangelogParser.formatReleaseDate(releaseObj.optString("published_at")),
                htmlUrl = releaseObj.optString("html_url").takeIf { it.isNotBlank() },
              )
            }
          }
          return ChangelogParser.parseGitHubReleaseObject(releaseObj)
        }
      } catch (e: Exception) {
        Log.w("ChangelogScreen", "Tag lookup failed for $repo/$candidate: ${e.message}")
      }
    }
  }
  return null
}

private fun cacheFileName(versionTag: String): String {
  val safeTag = versionTag.replace(Regex("[^a-zA-Z0-9._-]"), "_")
  return "changelog_cache_v2_$safeTag.json"
}

private fun cleanupOldChangelogCache(context: Context) {
  try {
    // Remove legacy v1 cache files
    context.filesDir
      .listFiles { file ->
        file.name.startsWith("changelog_cache_") &&
          !file.name.startsWith("changelog_cache_v2_") &&
          file.name.endsWith(".json")
      }
      ?.forEach { it.delete() }

    // Keep at most 15 most recently modified v2 cache files
    val v2Files =
      context.filesDir
        .listFiles { file -> file.name.startsWith("changelog_cache_v2_") && file.name.endsWith(".json") }
        ?.sortedByDescending { it.lastModified() }
        ?: return
    v2Files.drop(15).forEach { it.delete() }
  } catch (e: Exception) {
    Log.e("ChangelogCache", "Error cleaning up cache", e)
  }
}

private fun saveChangelogToCache(
  context: Context,
  versionTag: String,
  payload: ParsedChangelogPayload,
) {
  try {
    val cacheData =
      JSONObject().apply {
        val sectionsArray = JSONArray()
        payload.sections.forEach { section ->
          val sectionObj =
            JSONObject().apply {
              put("title", section.title)
              val itemsArray = JSONArray()
              section.items.forEach { itemsArray.put(it) }
              put("items", itemsArray)
            }
          sectionsArray.put(sectionObj)
        }
        put("sections", sectionsArray)
        put("image", payload.image ?: "")
        put("description", payload.description ?: "")
        put("warning", payload.warning ?: "")
        put("releaseName", payload.releaseName ?: "")
        put("releaseDate", payload.releaseDate ?: "")
        put("htmlUrl", payload.htmlUrl ?: "")
      }
    context.openFileOutput(cacheFileName(versionTag), Context.MODE_PRIVATE).use {
      it.write(cacheData.toString().toByteArray())
    }
  } catch (e: Exception) {
    Log.e("ChangelogCache", "Error saving cache", e)
  }
}

private fun loadChangelogFromCache(context: Context, versionTag: String): CachedChangelogData? {
  return try {
    val name = cacheFileName(versionTag)
    val cacheFile = File(context.filesDir, name)
    if (!cacheFile.exists()) return null
    val cacheData =
      JSONObject(
        context.openFileInput(name).use { it.bufferedReader().readText() },
      )

    val sectionsArray = cacheData.optJSONArray("sections")
    val sections = mutableListOf<ChangelogSection>()
    if (sectionsArray != null) {
      for (i in 0 until sectionsArray.length()) {
        val sectionObj = sectionsArray.getJSONObject(i)
        val title = sectionObj.getString("title")
        val itemsArray = sectionObj.getJSONArray("items")
        val items = mutableListOf<String>()
        for (j in 0 until itemsArray.length()) {
          items.add(itemsArray.getString(j))
        }
        sections.add(ChangelogSection(title, items))
      }
    }

    CachedChangelogData(
      sections = sections,
      image = cacheData.optString("image").takeIf { it.isNotBlank() },
      description = cacheData.optString("description").takeIf { it.isNotBlank() },
      warning = cacheData.optString("warning").takeIf { it.isNotBlank() },
      releaseName = cacheData.optString("releaseName").takeIf { it.isNotBlank() },
      releaseDate = cacheData.optString("releaseDate").takeIf { it.isNotBlank() },
      htmlUrl = cacheData.optString("htmlUrl").takeIf { it.isNotBlank() },
    )
  } catch (_: Exception) {
    null
  }
}
