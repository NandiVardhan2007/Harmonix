package com.nandu.harmonix.ui.lyrics

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.LyricLine
import com.nandu.harmonix.data.source.HybridTranslator
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.home.Async
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppMotion
import com.nandu.harmonix.ui.theme.HarmonixColors
import kotlinx.coroutines.delay

/**
 * Spotify Encore Full-Screen Live Lyrics UI
 * (Direct port & parity with Spotify's decompiled `lyrics_fullscreen_page_view.xml`,
 * `lyrics_fullscreen_header_ui.xml`, `lyrics_fullscreen_footer_ui.xml`, and
 * `lyrics_share_card_center_align_view.xml`).
 *
 * Features:
 * - Dynamic color-wash gradient backdrop derived from track artwork.
 * - Spotify Top Header: Down-chevron minimize button, centered track title & artist subtitle,
 *   action buttons (Lyrics Card Share, AI Sing-Along / Translation, Timing sync offset).
 * - Real-time auto-scrolling with smooth active line tracking.
 * - Active line: Stark white, heavy bold font, 1.04x scale pop with high contrast.
 * - Inactive lines: Subdued 38% opacity for effortless read-ahead.
 * - Tap-to-seek directly to line timestamp with haptic feedback.
 * - Long-press line or tap Share icon to open Spotify-style Lyrics Card exporter dialog.
 * - Spotify Fullscreen Footer: Track seekbar scrubber, elapsed/total time, Previous, circular Play/Pause disc, Next.
 */
private val SING_ALONG_LANGS = listOf(
    "te" to "Telugu (తెలుగు)",
    "hi" to "Hindi (हिन्दी)",
    "en" to "English",
    "ta" to "Tamil (தமிழ்)",
    "kn" to "Kannada (ಕನ್ನಡ)",
    "ml" to "Malayalam (മലയാളം)",
    "es" to "Spanish (Español)",
    "fr" to "French (Français)",
    "de" to "German (Deutsch)",
    "ja" to "Japanese (日本語)",
    "ko" to "Korean (한국어)",
    "zh" to "Chinese (中文)",
    "bn" to "Bengali (বাংলা)",
    "mr" to "Marathi (मराठी)",
    "gu" to "Gujarati (ગુજરાતી)",
    "pa" to "Punjabi (ਪੰਜਾਬੀ)",
    "ar" to "Arabic (العربية)",
    "pt" to "Portuguese (Português)",
    "it" to "Italian (Italiano)",
    "ru" to "Russian (Русский)",
)

@Composable
fun LyricsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LyricsViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
) {
    val state by player.state.collectAsStateWithLifecycle()
    val positionMs by player.positionMs.collectAsStateWithLifecycle()
    val durationMs by player.durationMs.collectAsStateWithLifecycle()
    val lyricsAsync by viewModel.lyrics.collectAsStateWithLifecycle()
    val offsetMs by viewModel.offsetMs.collectAsStateWithLifecycle()
    val aiOn by viewModel.aiOn.collectAsStateWithLifecycle()
    val targetLang by viewModel.targetLang.collectAsStateWithLifecycle()
    val phonetic by viewModel.phonetic.collectAsStateWithLifecycle()
    val translations by viewModel.translations.collectAsStateWithLifecycle()

    val track = state.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    // Fetch when the playing track changes.
    LaunchedEffect(track?.id) {
        if (track != null) viewModel.load(track)
    }

    var showControls by remember { mutableStateOf(true) }
    var showOffsetControl by remember { mutableStateOf(false) }
    var shareCardLine by remember { mutableStateOf<String?>(null) }
    var interactionTick by remember { mutableStateOf(0) }

    // Auto-hide the chrome controls after 6 seconds of inactivity.
    LaunchedEffect(showControls, interactionTick) {
        if (showControls) {
            delay(6000)
            showControls = false
        }
    }

    val activeIndex = when (val a = lyricsAsync) {
        is Async.Data -> a.value.indexAt(positionMs + offsetMs)
        else -> -1
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                showControls = !showControls
                interactionTick++
            },
    ) {
        // Spotify Blurred Artwork Backdrop + Dynamic Scrim.
        if (track?.imageUrl != null) {
            CoverImage(
                url = track.imageUrl,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(90.dp),
                radius = 0.dp,
            )
        }
        // Gradient color wash: darker at top/bottom, rich glow in middle.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.65f),
                        0.4f to HarmonixColors.Accent.copy(alpha = 0.40f),
                        0.75f to HarmonixColors.Accent.copy(alpha = 0.25f),
                        1f to Color.Black.copy(alpha = 0.85f),
                    )
                ),
        )

        // Center: Lyrics content list or status.
        when (val a = lyricsAsync) {
            is Async.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HarmonixColors.Accent)
            }
            is Async.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp),
                ) {
                    Text(
                        "No lyrics available",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        a.message,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            is Async.Data -> LyricsList(
                lines = a.value.lines,
                activeIndex = activeIndex,
                aiOn = aiOn,
                translations = translations,
                onSeek = { lineMs ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    player.seekTo((lineMs - offsetMs).coerceAtLeast(0))
                    interactionTick++
                },
                onSelectShare = { lineText ->
                    shareCardLine = lineText
                },
                onActiveWindow = { idx -> viewModel.prefetchTranslation(idx, a.value.lines) },
            )
        }

        // Spotify Fullscreen Header UI.
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically(tween(AppMotion.page)) { -it } + fadeIn(),
            exit = slideOutVertically(tween(AppMotion.page)) { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            SpotifyLyricsHeader(
                trackTitle = track?.title ?: "Playing",
                artistName = track?.artist ?: "Harmonix",
                aiOn = aiOn,
                targetLang = targetLang,
                phonetic = phonetic,
                onBack = onBack,
                onShare = {
                    val activeText = when (val a = lyricsAsync) {
                        is Async.Data -> if (activeIndex in a.value.lines.indices) a.value.lines[activeIndex].text else a.value.lines.firstOrNull()?.text
                        else -> null
                    }
                    shareCardLine = activeText ?: track?.title ?: "Harmonix"
                },
                onToggleOffset = {
                    showOffsetControl = !showOffsetControl
                    interactionTick++
                },
                onToggleAi = { viewModel.toggleAi(); interactionTick++ },
                onPickLang = { viewModel.setLang(it); interactionTick++ },
                onSetPhonetic = { viewModel.setPhonetic(it); interactionTick++ },
            )
        }

        // Timing sync-offset bar (when toggled).
        AnimatedVisibility(
            visible = showControls && showOffsetControl,
            enter = slideInVertically(tween(AppMotion.page)) { -it } + fadeIn(),
            exit = slideOutVertically(tween(AppMotion.page)) { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 96.dp),
        ) {
            OffsetControls(
                offsetMs = offsetMs,
                onDec = { viewModel.adjustOffset(-50); interactionTick++ },
                onReset = { viewModel.resetOffset(); interactionTick++ },
                onInc = { viewModel.adjustOffset(50); interactionTick++ },
            )
        }

        // Spotify Fullscreen Footer UI (Seekbar + Playback Transport Controls).
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically(tween(AppMotion.page)) { it } + fadeIn(),
            exit = slideOutVertically(tween(AppMotion.page)) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SpotifyLyricsFooter(
                positionMs = positionMs,
                durationMs = durationMs,
                isPlaying = state.isPlaying,
                hasPrev = state.hasPrev,
                hasNext = state.hasNext,
                onSeek = { player.seekTo(it); interactionTick++ },
                onTogglePlayPause = { player.togglePlay(); interactionTick++ },
                onPrev = { player.previous(); interactionTick++ },
                onNext = { player.next(); interactionTick++ },
            )
        }

        // Spotify Lyrics Share Card Preview Dialog.
        if (shareCardLine != null && track != null) {
            SpotifyLyricsShareDialog(
                trackTitle = track.title,
                artistName = track.artist,
                coverUrl = track.imageUrl,
                lyricQuote = shareCardLine.orEmpty(),
                onDismiss = { shareCardLine = null },
                onShare = { quote ->
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "${track.title} - ${track.artist}")
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "\"$quote\"\n\n— ${track.title} by ${track.artist}\nListening on Harmonix 🎵",
                        )
                    }
                    val chooser = Intent.createChooser(sendIntent, "Share lyrics via")
                    context.startActivity(chooser)
                    shareCardLine = null
                },
            )
        }
    }
}

/**
 * Spotify Lyrics Fullscreen Header (`lyrics_fullscreen_header_ui.xml`).
 */
@Composable
private fun SpotifyLyricsHeader(
    trackTitle: String,
    artistName: String,
    aiOn: Boolean,
    targetLang: String,
    phonetic: Boolean,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onToggleOffset: () -> Unit,
    onToggleAi: () -> Unit,
    onPickLang: (String) -> Unit,
    onSetPhonetic: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Down Chevron button (button_close).
        PressableScale(onTap = onBack, haptic = false) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Close", tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }

        // Center Track Title and Artist Name.
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                trackTitle,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                artistName,
                color = Color.White.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Right Action Group: Share + Translation/AI + Sync Offset.
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Share lyric card icon button.
            PressableScale(onTap = onShare, haptic = false) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Share, "Share Lyrics", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(8.dp))

            // AI sing-along / Translation menu.
            SingAlongControl(
                aiOn = aiOn,
                targetLang = targetLang,
                phonetic = phonetic,
                onToggleAi = onToggleAi,
                onPickLang = onPickLang,
                onSetPhonetic = onSetPhonetic,
            )
            Spacer(Modifier.width(8.dp))

            // Timing sync-offset toggle button.
            PressableScale(onTap = onToggleOffset, haptic = false) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Timer, "Sync Timing", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Spotify Lyrics Fullscreen Footer (`lyrics_fullscreen_footer_ui.xml`).
 */
@Composable
private fun SpotifyLyricsFooter(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    hasPrev: Boolean,
    hasNext: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPos by remember { mutableFloatStateOf(0f) }

    val effectivePos = if (isScrubbing) scrubPos.toLong() else positionMs
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (effectivePos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.3f to Color.Black.copy(alpha = 0.7f),
                    1f to Color.Black.copy(alpha = 0.95f),
                )
            )
            .padding(horizontal = 24.dp)
            .padding(bottom = 36.dp, top = 12.dp),
    ) {
        // Track seekbar scrubber (track_seekbar).
        Slider(
            value = fraction,
            onValueChange = { f ->
                isScrubbing = true
                scrubPos = f * safeDuration
            },
            onValueChangeFinished = {
                onSeek(scrubPos.toLong())
                isScrubbing = false
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = HarmonixColors.Accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )

        // Elapsed and total duration timestamps.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatTime(effectivePos), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(formatTime(durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }

        Spacer(Modifier.height(10.dp))

        // Transport buttons: Previous, circular Play/Pause disc, Next.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Previous button.
            PressableScale(onTap = onPrev, enabled = hasPrev, haptic = false) {
                Box(Modifier.padding(12.dp)) {
                    Icon(
                        Icons.Rounded.SkipPrevious, "Previous",
                        tint = if (hasPrev) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            Spacer(Modifier.width(20.dp))

            // Play/Pause button disc.
            PressableScale(onTap = onTogglePlayPause, pressedScale = 0.93f) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

            Spacer(Modifier.width(20.dp))

            // Next button.
            PressableScale(onTap = onNext, enabled = hasNext, haptic = false) {
                Box(Modifier.padding(12.dp)) {
                    Icon(
                        Icons.Rounded.SkipNext, "Next",
                        tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}

/**
 * Spotify Lyrics RecyclerView Parity (`lyrics_view` & `lyrics_line.xml`).
 */
@Composable
private fun LyricsList(
    lines: List<LyricLine>,
    activeIndex: Int,
    aiOn: Boolean,
    translations: Map<Int, String>,
    onSeek: (Long) -> Unit,
    onSelectShare: (String) -> Unit,
    onActiveWindow: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    var userScrolling by remember { mutableStateOf(false) }
    var programmatic by remember { mutableStateOf(false) }

    // Treat manual drag as user taking control for ~4 seconds.
    LaunchedEffect(Unit) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !programmatic) {
                userScrolling = true
            } else if (!scrolling && userScrolling) {
                delay(4000)
                userScrolling = false
            }
        }
    }

    // Auto-scroll to center the active line unless user is scrolling.
    LaunchedEffect(activeIndex, userScrolling) {
        if (activeIndex < 0 || userScrolling) return@LaunchedEffect
        onActiveWindow(activeIndex)
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == activeIndex }
        programmatic = true
        if (item != null) {
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            val itemCenter = item.offset + item.size / 2f
            listState.animateScrollBy(itemCenter - viewportCenter)
        } else {
            listState.animateScrollToItem(activeIndex)
        }
        programmatic = false
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Vignette top & bottom fade (Spotify shader mask parity).
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.12f to Color.White,
                        0.85f to Color.White,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 220.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val isActive = index == activeIndex
            LyricRow(
                text = line.text,
                translation = if (aiOn) translations[index] else null,
                isActive = isActive,
                onTap = { onSeek(line.timeMs) },
                onLongPress = { onSelectShare(line.text) },
            )
        }
    }
}

/**
 * Single Spotify Lyric Row (`lyrics_line.xml`).
 */
@Composable
private fun LyricRow(
    text: String,
    translation: String?,
    isActive: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .pointerInput(text) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = if (isActive) 1.04f else 1f
                    scaleY = if (isActive) 1.04f else 1f
                },
        ) {
            Text(
                text = text,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.38f),
                fontSize = if (isActive) 29.sp else 23.sp,
                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                lineHeight = if (isActive) 36.sp else 30.sp,
            )
            if (!translation.isNullOrEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = translation,
                    color = if (isActive) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.28f),
                    fontSize = if (isActive) 17.sp else 14.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 22.sp,
                )
            }
        }
    }
}

/**
 * Spotify Lyrics Share Preview Dialog (`lyrics_share_preview_view.xml` & `lyrics_share_card_center_align_view.xml`).
 */
@Composable
private fun SpotifyLyricsShareDialog(
    trackTitle: String,
    artistName: String,
    coverUrl: String?,
    lyricQuote: String,
    onDismiss: () -> Unit,
    onShare: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.Gray10,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Share Lyric Card", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                PressableScale(onTap = onDismiss, haptic = false) {
                    Icon(Icons.Rounded.Close, "Close", tint = HarmonixColors.Subtle, modifier = Modifier.size(20.dp))
                }
            }
        },
        text = {
            // Spotify Lyrics Share Card Preview.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                HarmonixColors.Accent.copy(alpha = 0.85f),
                                Color(0xFF191414),
                            )
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                    .padding(20.dp),
            ) {
                // Lyric quote in large bold text.
                Text(
                    "“$lyricQuote”",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                )

                Spacer(Modifier.height(24.dp))

                // Bottom row with track info + Harmonix pill.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(url = coverUrl, modifier = Modifier.size(38.dp), radius = 6.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(trackTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(artistName, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.4f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("HARMONIX", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onShare(lyricQuote) },
                colors = ButtonDefaults.buttonColors(containerColor = HarmonixColors.Accent),
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(Icons.Rounded.Share, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Card", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
    )
}

/** AI sing-along toggle + language dropdown. */
@Composable
private fun SingAlongControl(
    aiOn: Boolean,
    targetLang: String,
    phonetic: Boolean,
    onToggleAi: () -> Unit,
    onPickLang: (String) -> Unit,
    onSetPhonetic: (Boolean) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(
                    if (aiOn) HarmonixColors.Accent.copy(alpha = 0.9f)
                    else Color.White.copy(alpha = 0.14f),
                )
                .clickable { menuOpen = true }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Translate, null, tint = if (aiOn) Color.Black else Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                if (aiOn) (HybridTranslator.LANG_NAMES[targetLang] ?: targetLang) else "Translate",
                color = if (aiOn) Color.Black else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Phonetic (sing-along)") },
                trailingIcon = { if (phonetic) Icon(Icons.Rounded.Check, null, tint = HarmonixColors.Accent) },
                onClick = { menuOpen = false; onSetPhonetic(true); if (!aiOn) onToggleAi() },
            )
            DropdownMenuItem(
                text = { Text("Translate meaning") },
                trailingIcon = { if (!phonetic) Icon(Icons.Rounded.Check, null, tint = HarmonixColors.Accent) },
                onClick = { menuOpen = false; onSetPhonetic(false); if (!aiOn) onToggleAi() },
            )
            HorizontalDivider()
            SING_ALONG_LANGS.forEach { (code, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = {
                        if (code == targetLang) Icon(Icons.Rounded.Check, null, tint = HarmonixColors.Accent)
                    },
                    onClick = { menuOpen = false; onPickLang(code); if (!aiOn) onToggleAi() },
                )
            }
            if (aiOn) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Turn off") },
                    onClick = { menuOpen = false; onToggleAi() },
                )
            }
        }
    }
}

/** Timing sync offset pill controls. */
@Composable
private fun OffsetControls(
    offsetMs: Int,
    onDec: () -> Unit,
    onReset: () -> Unit,
    onInc: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(30.dp))
                .background(Color.Black.copy(alpha = 0.75f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(30.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .wrapContentHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressableScale(onTap = onDec, haptic = false) {
                Box(Modifier.padding(6.dp)) {
                    Icon(Icons.Rounded.RemoveCircle, "Earlier", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
            PressableScale(onTap = onReset, haptic = false) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                ) {
                    Text(
                        "${if (offsetMs > 0) "+" else ""}${offsetMs}ms",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    Text(
                        "TAP TO RESET",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    )
                }
            }
            PressableScale(onTap = onInc, haptic = false) {
                Box(Modifier.padding(6.dp)) {
                    Icon(Icons.Rounded.AddCircle, "Later", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return "%d:%02d".format(minutes, seconds)
}
