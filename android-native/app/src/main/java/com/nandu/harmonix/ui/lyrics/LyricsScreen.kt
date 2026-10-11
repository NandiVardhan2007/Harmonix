package com.nandu.harmonix.ui.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * Full-screen live lyrics. Port of `lib/widgets/lyrics_sheet.dart` plus the AI sing-along
 * translation from `desktop_right_panel.dart` (the desktop panels are being dropped, so
 * that headline feature moves here for phones).
 *
 * - Blurred artwork backdrop with an accent tint (real Palette dominant colour is a later
 *   pass; uses [HarmonixColors.Accent] for now, matching the deferred-Palette decision).
 * - Auto-scrolls to centre the active line; pauses for ~4s when the user scrolls.
 * - Tap a line to seek; tap empty space to toggle the top bar + sync-offset controls
 *   (which auto-hide after 4s).
 * - AI sing-along: toggles phonetic transliteration under each line, with a language picker.
 */
private val SING_ALONG_LANGS = listOf(
    "en" to "English (Romanized)",
    "te" to "Telugu",
    "hi" to "Hindi",
    "ta" to "Tamil",
    "kn" to "Kannada",
    "ml" to "Malayalam",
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
    val lyricsAsync by viewModel.lyrics.collectAsStateWithLifecycle()
    val offsetMs by viewModel.offsetMs.collectAsStateWithLifecycle()
    val aiOn by viewModel.aiOn.collectAsStateWithLifecycle()
    val targetLang by viewModel.targetLang.collectAsStateWithLifecycle()
    val phonetic by viewModel.phonetic.collectAsStateWithLifecycle()
    val translations by viewModel.translations.collectAsStateWithLifecycle()

    val track = state.current

    // Fetch when the playing track changes.
    LaunchedEffect(track?.id) {
        if (track != null) viewModel.load(track)
    }

    var showControls by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableStateOf(0) }

    // Auto-hide the controls 4s after the last interaction.
    LaunchedEffect(showControls, interactionTick) {
        if (showControls) {
            delay(4000)
            showControls = false
        }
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
        // Blurred artwork backdrop + accent tint (heavy blur, à la the Flutter sheet).
        CoverImage(
            url = track?.imageUrl,
            modifier = Modifier.fillMaxSize().blur(90.dp),
            radius = 0.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HarmonixColors.Accent.copy(alpha = 0.55f)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f)),
        )

        // Lyrics content.
        when (val a = lyricsAsync) {
            is Async.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
            is Async.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    a.message,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 18.sp,
                    modifier = Modifier.padding(horizontal = 32.dp),
                    textAlign = TextAlign.Center,
                )
            }
            is Async.Data -> LyricsList(
                // Active line uses position + user offset; seek subtracts it back out
                // (matches lyrics_sheet.dart's adjustedPosition / seek math).
                lines = a.value.lines,
                activeIndex = a.value.indexAt(positionMs + offsetMs),
                aiOn = aiOn,
                translations = translations,
                onSeek = { lineMs ->
                    player.seekTo((lineMs - offsetMs).coerceAtLeast(0))
                    interactionTick++
                },
                onActiveWindow = { idx -> viewModel.prefetchTranslation(idx, a.value.lines) },
            )
        }

        // Top bar (tap-to-hide).
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically(tween(AppMotion.page)) { -it } + fadeIn(),
            exit = slideOutVertically(tween(AppMotion.page)) { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            TopBar(
                aiOn = aiOn,
                targetLang = targetLang,
                phonetic = phonetic,
                onBack = onBack,
                onToggleAi = { viewModel.toggleAi(); interactionTick++ },
                onPickLang = { viewModel.setLang(it); interactionTick++ },
                onSetPhonetic = { viewModel.setPhonetic(it); interactionTick++ },
            )
        }

        // Sync-offset controls (tap-to-hide).
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically(tween(AppMotion.page)) { it } + fadeIn(),
            exit = slideOutVertically(tween(AppMotion.page)) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            OffsetControls(
                offsetMs = offsetMs,
                onDec = { viewModel.adjustOffset(-50); interactionTick++ },
                onReset = { viewModel.resetOffset(); interactionTick++ },
                onInc = { viewModel.adjustOffset(50); interactionTick++ },
            )
        }
    }
}

@Composable
private fun LyricsList(
    lines: List<LyricLine>,
    activeIndex: Int,
    aiOn: Boolean,
    translations: Map<Int, String>,
    onSeek: (Long) -> Unit,
    onActiveWindow: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    var userScrolling by remember { mutableStateOf(false) }
    var programmatic by remember { mutableStateOf(false) }

    // Treat an in-progress scroll we didn't start as the user taking over for ~4s.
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

    // Centre the active line (unless the user is scrolling) + prefetch translations around it.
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
                // Fade the top and bottom edges (ShaderMask dstIn equivalent).
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.15f to Color.White,
                        0.85f to Color.White,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 260.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val isActive = index == activeIndex
            LyricRow(
                text = line.text,
                translation = if (aiOn) translations[index] else null,
                isActive = isActive,
                onTap = { onSeek(line.timeMs) },
            )
        }
    }
}

@Composable
private fun LyricRow(
    text: String,
    translation: String?,
    isActive: Boolean,
    onTap: () -> Unit,
) {
    PressableScale(onTap = onTap, pressedScale = 0.98f, haptic = false, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text(
                text = text,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.4f),
                fontSize = if (isActive) 32.sp else 23.sp,
                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                lineHeight = if (isActive) 38.sp else 29.sp,
            )
            if (!translation.isNullOrEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = translation,
                    color = (if (isActive) Color.White else Color.White.copy(alpha = 0.4f))
                        .copy(alpha = if (isActive) 0.85f else 0.35f),
                    fontSize = if (isActive) 18.sp else 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun TopBar(
    aiOn: Boolean,
    targetLang: String,
    phonetic: Boolean,
    onBack: () -> Unit,
    onToggleAi: () -> Unit,
    onPickLang: (String) -> Unit,
    onSetPhonetic: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(top = 28.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PressableScale(onTap = onBack, haptic = false) {
            Box(Modifier.padding(8.dp)) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Close", tint = Color.White, modifier = Modifier.size(34.dp))
            }
        }
        Text(
            "LYRICS",
            color = Color.White.copy(alpha = 0.7f),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 2.sp,
        )
        SingAlongControl(
            aiOn = aiOn,
            targetLang = targetLang,
            phonetic = phonetic,
            onToggleAi = onToggleAi,
            onPickLang = onPickLang,
            onSetPhonetic = onSetPhonetic,
        )
    }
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
        // Tap = toggle sing-along on/off. Long-press = open options (mode + language).
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(
                    if (aiOn) HarmonixColors.Accent.copy(alpha = 0.85f)
                    else Color.White.copy(alpha = 0.14f),
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onToggleAi() },
                        onLongPress = { menuOpen = true },
                    )
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Translate, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (aiOn) (HybridTranslator.LANG_NAMES[targetLang] ?: targetLang) else "AI",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            // Mode: phonetic sing-along (default) vs meaning translation.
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

@Composable
private fun OffsetControls(
    offsetMs: Int,
    onDec: () -> Unit,
    onReset: () -> Unit,
    onInc: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(40.dp))
                .background(Color.White.copy(alpha = 0.15f))
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .wrapContentHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressableScale(onTap = onDec, haptic = false) {
                Box(Modifier.padding(8.dp)) {
                    Icon(Icons.Rounded.RemoveCircle, "Earlier", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
            PressableScale(onTap = onReset, haptic = false) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        "${if (offsetMs > 0) "+" else ""}${offsetMs}ms",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Text(
                        "TAP TO RESET",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    )
                }
            }
            PressableScale(onTap = onInc, haptic = false) {
                Box(Modifier.padding(8.dp)) {
                    Icon(Icons.Rounded.AddCircle, "Later", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}
