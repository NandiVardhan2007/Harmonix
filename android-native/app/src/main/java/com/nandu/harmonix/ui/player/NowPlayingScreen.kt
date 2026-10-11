package com.nandu.harmonix.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.DpSize
import com.nandu.harmonix.ui.components.LocalReducedMotion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.sin
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.playback.RepeatMode
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.LocalTrackSheets
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.sleep.SleepTimerSheet
import com.nandu.harmonix.ui.theme.AppMotion
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Full-screen Now Playing. Direct port of `now_playing_screen.dart`.
 *
 * Ambient blurred-artwork backdrop + black gradient scrim; a grab-handle top bar
 * (dismiss / "NOW PLAYING" / options); the signature artwork that shrinks to 0.82 when
 * paused and springs back on resume; title/artist + like; a thin white progress slider
 * with elapsed/-remaining; and the shuffle / prev / play-pause / next / repeat transport
 * row, then the LYRICS glass pill.
 *
 * The Flutter screen tinted shadows/active controls with an extracted dominant colour;
 * that Palette pass is deferred (Stage 5 uses the fixed accent). The LYRICS pill opens
 * the lyrics sheet in Flutter — that sheet is Stage 6, so for now it surfaces a short note.
 */
@Composable
fun NowPlayingScreen(
    onBack: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenAmbient: () -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
    player: PlayerViewModel = hiltViewModel(),
    library: LibraryViewModel = hiltViewModel(),
) {
    val state by player.state.collectAsStateWithLifecycle()
    val positionMs by player.positionMs.collectAsStateWithLifecycle()
    val durationMs by player.durationMs.collectAsStateWithLifecycle()
    val liked by library.liked.collectAsStateWithLifecycle()
    val sheets = LocalTrackSheets.current
    var showSleepSheet by remember { mutableStateOf(false) }
    var showDeviceSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    val track = state.current
    if (track == null) {
        Box(
            modifier = modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Text("Nothing playing right now", color = HarmonixColors.White)
        }
        return
    }

    val accent = HarmonixColors.Accent
    val isLiked = liked.any { it.id == track.id }
    val reducedMotion = com.nandu.harmonix.ui.components.LocalReducedMotion.current
    // Artwork springs between full size (playing) and 0.82 (paused) with a soft bounce.
    // Reduced motion holds it at full size (no pulse).
    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying || reducedMotion) 1f else 0.82f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "artScale",
    )

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        // Ambient blurred artwork.
        CoverImage(
            url = track.imageUrl,
            modifier = Modifier.fillMaxSize().blur(60.dp),
            radius = 0.dp,
        )
        // Per-artwork colour wash (monochrome UI preserved — this only tints the backdrop).
        val artTint = com.nandu.harmonix.ui.components.rememberArtworkTint(track.imageUrl)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to artTint.copy(alpha = 0.45f),
                        0.55f to artTint.copy(alpha = 0.14f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        // Gradient scrim.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.32f),
                        0.5f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )

        Column(modifier = Modifier.fillMaxSize().padding(top = 24.dp, bottom = 32.dp)) {
            // Top bar.
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 8.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(Color.White.copy(alpha = 0.3f)),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PressableScale(onTap = onBack, haptic = false) {
                        Box(Modifier.padding(10.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Close", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                    Text(
                        "NOW PLAYING",
                        color = Color.White.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 2.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PressableScale(onTap = onOpenQueue, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        PressableScale(onTap = { showDeviceSheet = true }, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(Icons.Rounded.Cast, "Audio output & devices", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        PressableScale(onTap = onOpenEqualizer, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(Icons.Rounded.GraphicEq, "Equalizer", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        PressableScale(onTap = onOpenAmbient, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(Icons.Rounded.Fullscreen, "Ambient mode", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        PressableScale(onTap = { showSpeedSheet = true }, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(Icons.Rounded.Speed, "Playback speed", tint = if (state.speed != 1f) accent else Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        PressableScale(onTap = { showSleepSheet = true }, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(Icons.Rounded.Bedtime, "Sleep timer", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        PressableScale(onTap = { sheets.showOptions(track) }, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(Icons.Rounded.MoreHoriz, "Options", tint = Color.White)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // Artwork.
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                PressableScale(
                    onTap = { player.togglePlay() },
                    haptic = false,
                    pressedScale = 0.97f,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                            },
                    ) {
                        CoverImage(
                            url = track.imageUrl,
                            modifier = Modifier.fillMaxSize(),
                            radius = 24.dp,
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // Title + artist + like.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp,
                        letterSpacing = (-0.6).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // Long titles scroll gently instead of truncating (off under reduced motion).
                        modifier = if (reducedMotion) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        track.artist,
                        color = Color.White.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = track.artist.isNotBlank()) { onOpenArtist(track.artist) },
                    )
                }
                PressableScale(onTap = { sheets.addToPlaylistTarget = track }, pressedScale = 0.8f, haptic = false) {
                    Box(Modifier.padding(8.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                PressableScale(onTap = { library.toggleLike(track) }, pressedScale = 0.8f) {
                    Box(Modifier.padding(8.dp)) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) accent else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // Progress.
            ProgressBar(
                positionMs = positionMs,
                durationMs = durationMs,
                isPlaying = state.isPlaying,
                onSeek = { player.seekTo(it) },
            )

            // Crossfade indicator — appears only in the final crossfadeSeconds while the next
            // track fades in, so the feature reads visually, not just audibly.
            val inCrossfade = state.crossfadeSeconds > 0 && state.hasNext && durationMs > 0 &&
                (durationMs - positionMs) in 0..(state.crossfadeSeconds * 1000L)
            AnimatedVisibility(visible = inCrossfade, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "⇄  Crossfading to next",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Transport.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleControl(Icons.Rounded.Shuffle, active = state.shuffle, accent = accent, size = 24.dp) { player.toggleShuffle() }
                CircleControl(Icons.Rounded.SkipPrevious, accent = accent, size = 38.dp) { player.previous() }
                // Play/pause disc.
                PressableScale(onTap = { player.togglePlay() }, pressedScale = 0.9f) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Play↔pause as a true shape morph (triangle ↔ two bars), spring-driven.
                        PlayPauseMorph(
                            playing = state.isPlaying,
                            tint = Color.Black,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                CircleControl(Icons.Rounded.SkipNext, accent = accent, size = 38.dp) { player.next() }
                CircleControl(
                    icon = if (state.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    active = state.repeat != RepeatMode.OFF,
                    accent = accent,
                    size = 24.dp,
                ) { player.cycleRepeat() }
            }

            Spacer(Modifier.height(24.dp))

            // Lyrics pill → full-screen live lyrics.
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PressableScale(onTap = onOpenLyrics, haptic = false) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Lyrics, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "LYRICS",
                            color = Color.White.copy(alpha = 0.8f),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 2.sp,
                        )
                    }
                }
            }
        }

        if (showSleepSheet) {
            SleepTimerSheet(onDismiss = { showSleepSheet = false })
        }
        if (showDeviceSheet) {
            DevicePickerSheet(onDismiss = { showDeviceSheet = false })
        }
        if (showSpeedSheet) {
            PlaybackSpeedSheet(
                current = state.speed,
                onSelect = { player.setSpeed(it) },
                onDismiss = { showSpeedSheet = false },
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ProgressBar(positionMs: Long, durationMs: Long, isPlaying: Boolean, onSeek: (Long) -> Unit) {
    val max = durationMs.coerceAtLeast(0L).toFloat()
    val haptics = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val d = LocalDensity.current
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    var barWidthPx by remember { mutableIntStateOf(0) }
    val posFrac = if (max > 0f) (positionMs.toFloat() / max).coerceIn(0f, 1f) else 0f
    val smoothed by animateFloatAsState(posFrac, tween(500, easing = LinearEasing), label = "pos")
    val frac = (dragFrac ?: smoothed).coerceIn(0f, 1f)
    // Wave animates only while actually playing; flattens on pause / scrub / reduced-motion.
    val waveOn = isPlaying && dragFrac == null && !reducedMotion && max > 0f
    val amp by animateFloatAsState(if (waveOn) 1f else 0f, tween(450), label = "amp")
    val phase by rememberInfiniteTransition(label = "w").animateFloat(0f, (2f * PI).toFloat(), infiniteRepeatable(tween(1100, easing = LinearEasing), androidx.compose.animation.core.RepeatMode.Restart), label = "ph")
    val dotR by animateFloatAsState(if (dragFrac != null) 7f else 5f, label = "dot")
    val ampPx = with(d) { 3.dp.toPx() }
    val waveLen = with(d) { 18.dp.toPx() }
    val strokePx = with(d) { 3.dp.toPx() }
    val dotPx = with(d) { dotR.dp.toPx() }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier.fillMaxWidth().height(28.dp)
                    .onSizeChanged { barWidthPx = it.width }
                    .pointerInput(max) {
                        if (max <= 0f) return@pointerInput
                        detectTapGestures { off -> onSeek(((off.x / size.width).coerceIn(0f, 1f) * max).toLong()) }
                    }
                    .pointerInput(max) {
                        if (max <= 0f) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { off ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragFrac = (off.x / size.width).coerceIn(0f, 1f)
                            },
                            onHorizontalDrag = { c, _ -> dragFrac = (c.position.x / size.width).coerceIn(0f, 1f) },
                            onDragEnd = { dragFrac?.let { onSeek((it * max).toLong()); dragFrac = null } },
                            onDragCancel = { dragFrac = null },
                        )
                    },
            ) {
                drawWave(frac, phase, amp, ampPx, waveLen, strokePx, dotPx)
            }
            // Scrub preview bubble — floats above the bar and tracks the finger while dragging.
            if (dragFrac != null && barWidthPx > 0) {
                val half = 24.dp
                val maxX = (with(d) { barWidthPx.toDp() } - half * 2).coerceAtLeast(0.dp)
                val bubbleX = (with(d) { (frac * barWidthPx).toDp() } - half).coerceIn(0.dp, maxX)
                Box(
                    modifier = Modifier
                        .offset(x = bubbleX, y = (-32).dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        formatMs((frac * max).toLong()),
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatMs((frac * max).toLong()), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            Text("-${formatMs((max - frac * max).toLong())}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
}

/** Play/pause button content that morphs between a play triangle and two pause bars. */
@Composable
private fun PlayPauseMorph(playing: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    val p by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "playPauseMorph",
    )
    Canvas(modifier) {
        val s = size.minDimension
        val pad = s * 0.14f
        val left = pad
        val right = s - pad
        val top = pad
        val bottom = s - pad
        val w = right - left
        val midY = (top + bottom) / 2f
        val midX = left + w * 0.5f
        val barW = w * 0.32f
        // Triangle edge y-values at the vertical split (x = midX).
        val triTopAtMid = (top + midY) / 2f
        val triBotAtMid = (bottom + midY) / 2f

        // Left shape: pause left bar (p=1) ↔ left half of the play triangle (p=0).
        val lRightX = lerp(midX, left + barW, p)
        val leftPath = Path().apply {
            moveTo(left, top)
            lineTo(lRightX, lerp(triTopAtMid, top, p))
            lineTo(lRightX, lerp(triBotAtMid, bottom, p))
            lineTo(left, bottom)
            close()
        }
        drawPath(leftPath, tint)

        // Right shape: pause right bar (p=1) ↔ right triangle tip (p=0).
        val rLeftX = lerp(midX, right - barW, p)
        val rightPath = Path().apply {
            moveTo(rLeftX, lerp(triTopAtMid, top, p))
            lineTo(right, lerp(midY, top, p))
            lineTo(right, lerp(midY, bottom, p))
            lineTo(rLeftX, lerp(triBotAtMid, bottom, p))
            close()
        }
        drawPath(rightPath, tint)
    }
}

/** Draws the wavy active segment + flat remainder + playhead for [ProgressBar]. */
private fun DrawScope.drawWave(
    frac: Float, phase: Float, amp: Float,
    ampPx: Float, waveLen: Float, strokePx: Float, dotPx: Float,
) {
    val cy = size.height / 2f
    val headX = (frac * size.width).coerceIn(0f, size.width)
    if (headX > 1f) {
        val path = Path().apply {
            moveTo(0f, cy)
            var x = 0f
            while (x <= headX) {
                lineTo(x, cy + sin((x / waveLen) * 2f * PI.toFloat() + phase) * ampPx * amp)
                x += 2f
            }
        }
        drawPath(path, Color.White, style = Stroke(width = strokePx, cap = StrokeCap.Round))
    }
    drawLine(
        Color.White.copy(alpha = 0.24f),
        Offset(headX, cy), Offset(size.width, cy),
        strokeWidth = strokePx, cap = StrokeCap.Round,
    )
    drawCircle(Color.White, radius = dotPx, center = Offset(headX, cy))
}

@Composable
private fun CircleControl(icon: ImageVector, accent: Color, size: androidx.compose.ui.unit.Dp, active: Boolean = false, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.82f) {
        Box(Modifier.padding(8.dp)) {
            Icon(
                icon,
                null,
                tint = if (active) accent else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(size),
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000
    return "${totalSec / 60}:${(totalSec % 60).toString().padStart(2, '0')}"
}

/** Playback-speed picker. Presets match common music-player steps; drives [PlayerViewModel.setSpeed]. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackSpeedSheet(current: Float, onSelect: (Float) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(),
        containerColor = HarmonixColors.SurfaceAlt,
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Speed, null, tint = HarmonixColors.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(16.dp))
                Text("Playback Speed", color = HarmonixColors.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            }
            Spacer(Modifier.height(16.dp))
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { s ->
                val selected = kotlin.math.abs(s - current) < 0.01f
                PressableScale(onTap = { onSelect(s); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (s == 1.0f) "Normal (1.0×)" else "${s}×",
                            color = if (selected) HarmonixColors.Accent else HarmonixColors.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, null, tint = HarmonixColors.Accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
