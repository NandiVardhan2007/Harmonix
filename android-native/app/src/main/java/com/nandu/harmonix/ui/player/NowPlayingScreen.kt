package com.nandu.harmonix.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import com.nandu.harmonix.playback.ShuffleMode
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import com.nandu.harmonix.data.source.CastDeviceType
import com.nandu.harmonix.ui.components.HarmonixShareSheet
import com.nandu.harmonix.ui.ai.AiSongInsightsSheet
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
import com.nandu.harmonix.ui.theme.AppRadius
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
    downloadVm: com.nandu.harmonix.ui.downloads.DownloadViewModel = hiltViewModel(),
    lyricsVm: com.nandu.harmonix.ui.lyrics.LyricsViewModel = hiltViewModel(),
    castVm: CastViewModel = hiltViewModel(),
) {
    val state by player.state.collectAsStateWithLifecycle()
    val positionMs by player.positionMs.collectAsStateWithLifecycle()
    val durationMs by player.durationMs.collectAsStateWithLifecycle()
    val canvasUrl by player.canvasUrl.collectAsStateWithLifecycle()
    val lyricsAsync by lyricsVm.lyrics.collectAsStateWithLifecycle()
    val settingsVm: com.nandu.harmonix.ui.settings.SettingsViewModel = hiltViewModel()
    val settings by settingsVm.state.collectAsStateWithLifecycle()
    val liked by library.liked.collectAsStateWithLifecycle()
    val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
    val activeIds by downloadVm.activeIds.collectAsStateWithLifecycle()
    val castState by castVm.state.collectAsStateWithLifecycle()
    val sheets = LocalTrackSheets.current
    val snackbar = LocalSnackbar.current
    var showSleepSheet by remember { mutableStateOf(false) }
    var showDeviceSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showAiInsightsSheet by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var topDragY by remember { mutableFloatStateOf(0f) }
    val dragThresholdPx = with(density) { 60.dp.toPx() }
    val artworkOffsetX = remember { Animatable(0f) }
    val swipeThresholdPx = with(density) { 90.dp.toPx() }

    val track = state.current
    androidx.compose.runtime.LaunchedEffect(track?.id) {
        if (track != null) {
            lyricsVm.load(track)
        }
    }
    if (track == null) {
        Box(
            modifier = modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Text("Nothing playing right now", color = HarmonixColors.White)
        }
        return
    }

    val isPodcast = track.album.equals("Podcast", ignoreCase = true) ||
        track.source.equals("podcast", ignoreCase = true) ||
        track.artist.contains("Podcast", ignoreCase = true)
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
        if (settings.canvasOn && !canvasUrl.isNullOrBlank()) {
            CanvasArtworkPlayer(
                url = canvasUrl!!,
                isPlaying = state.isPlaying,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Ambient blurred artwork.
            CoverImage(
                url = track.imageUrl,
                modifier = Modifier.fillMaxSize().blur(60.dp),
                radius = 0.dp,
            )
        }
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

        val animTopDragY by animateFloatAsState(
            targetValue = topDragY,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
            label = "topDragAnim",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = animTopDragY.coerceAtLeast(0f)
                    alpha = (1f - (animTopDragY / 2200f)).coerceIn(0.4f, 1f)
                }
                .padding(top = 16.dp, bottom = 20.dp),
        ) {
            // Grab-handle / Top bar with drag-down to collapse gesture
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                if (dragAmount > 0 || topDragY > 0) {
                                    change.consume()
                                    topDragY += dragAmount
                                }
                            },
                            onDragEnd = {
                                if (topDragY > dragThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onBack()
                                }
                                topDragY = 0f
                            },
                            onDragCancel = {
                                topDragY = 0f
                            },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp, bottom = 6.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(Color.White.copy(alpha = 0.25f)),
                )
                // Spotify Context Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PressableScale(onTap = onBack, haptic = false) {
                        Box(Modifier.padding(8.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Collapse",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }

                    // Centered Context Title (e.g. "PLAYING FROM PLAYLIST" / Album name)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = if (isPodcast) "PLAYING FROM PODCAST" else if (!track.album.isNullOrBlank()) "PLAYING FROM ALBUM" else "PLAYING FROM QUEUE",
                            color = HarmonixColors.Gray70,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 1.5.sp,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = track.album?.ifBlank { "Harmonix Autoplay" } ?: "Harmonix Autoplay",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // 3-dots More Options
                    PressableScale(
                        onTap = { sheets.showOptions(track) },
                        haptic = false,
                    ) {
                        Box(Modifier.padding(8.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "More options",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(0.4f))

            // Main Stage: 1:1 Square Artwork with elevation shadow & swipe gestures
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .pointerInput(track.id) {
                        detectDragGestures(
                            onDragEnd = {
                                coroutineScope.launch {
                                    val currentOffset = artworkOffsetX.value
                                    if (topDragY > dragThresholdPx) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onBack()
                                    } else if (currentOffset < -swipeThresholdPx) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        player.next()
                                    } else if (currentOffset > swipeThresholdPx) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        player.previous()
                                    }
                                    artworkOffsetX.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                                    )
                                    topDragY = 0f
                                }
                            },
                            onDragCancel = {
                                coroutineScope.launch {
                                    artworkOffsetX.animateTo(0f)
                                    topDragY = 0f
                                }
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            if (kotlin.math.abs(dragAmount.y) > kotlin.math.abs(dragAmount.x) && (dragAmount.y > 0 || topDragY > 0)) {
                                topDragY = (topDragY + dragAmount.y).coerceAtLeast(0f)
                            } else {
                                coroutineScope.launch {
                                    artworkOffsetX.snapTo(artworkOffsetX.value + dragAmount.x)
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                PressableScale(
                    onTap = { player.togglePlay() },
                    haptic = false,
                    pressedScale = 0.98f,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                                translationX = artworkOffsetX.value
                                rotationZ = (artworkOffsetX.value / 35f).coerceIn(-10f, 10f)
                                alpha = (1f - (kotlin.math.abs(artworkOffsetX.value) / 1200f)).coerceIn(0.6f, 1f)
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(HarmonixColors.Gray20),
                    ) {
                        CoverImage(
                            url = track.imageUrl,
                            modifier = Modifier.fillMaxSize(),
                            radius = 12.dp,
                        )
                        if (settings.canvasOn && !canvasUrl.isNullOrBlank()) {
                            CanvasArtworkPlayer(
                                url = canvasUrl!!,
                                isPlaying = state.isPlaying,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(0.5f))

            // Track metadata row: Title + Artist on left, Download + Heart + Playlist on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (reducedMotion) Modifier else Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 2000,
                            repeatDelayMillis = 1500,
                        ),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = track.artist.ifBlank { "Unknown Artist" },
                        color = HarmonixColors.Gray70,
                        fontWeight = FontWeight.Normal,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = track.artist.isNotBlank()) { onOpenArtist(track.artist) },
                    )
                }

                Spacer(Modifier.width(8.dp))

                // Offline Download Action
                val isDownloaded = downloads.containsKey(track.id)
                val isDownloading = activeIds.contains(track.id)
                PressableScale(
                    onTap = {
                        when {
                            isDownloaded -> {
                                downloadVm.delete(track.id)
                                snackbar("Removed download: \"${track.title}\"")
                            }
                            isDownloading -> {
                                downloadVm.cancel(track.id)
                                snackbar("Cancelled download: \"${track.title}\"")
                            }
                            else -> {
                                downloadVm.download(track)
                                snackbar("Downloading \"${track.title}\"")
                            }
                        }
                    },
                    pressedScale = 0.8f,
                    haptic = false,
                ) {
                    Box(Modifier.padding(6.dp)) {
                        if (isDownloading) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = HarmonixColors.Accent,
                            )
                        } else {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                contentDescription = if (isDownloaded) "Downloaded" else "Download",
                                tint = if (isDownloaded) HarmonixColors.Accent else Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                PressableScale(onTap = { sheets.addToPlaylistTarget = track }, pressedScale = 0.8f, haptic = false) {
                    Box(Modifier.padding(6.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                PressableScale(onTap = { library.toggleLike(track) }, pressedScale = 0.8f) {
                    Box(Modifier.padding(6.dp)) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) HarmonixColors.Accent else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Progress Bar / Scrubber
            ProgressBar(
                positionMs = positionMs,
                durationMs = durationMs,
                isPlaying = state.isPlaying,
                onSeek = { player.seekTo(it) },
            )

            // Crossfade indicator
            val inCrossfade = state.crossfadeSeconds > 0 && state.hasNext && durationMs > 0 &&
                (durationMs - positionMs) in 0..(state.crossfadeSeconds * 1000L)
            AnimatedVisibility(visible = inCrossfade, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "⇄  Crossfading to next",
                        color = HarmonixColors.Accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Spotify Primary Transport Controls:
            // For Podcasts: Speed Pill | 15s Rewind | Play/Pause | 15s Forward | Sleep Timer
            // For Music: Shuffle | SkipPrevious | Play/Pause | SkipNext | Repeat
            if (isPodcast) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Playback speed pill
                    PressableScale(onTap = {
                        val nextSpeed = when (state.speed) {
                            1.0f -> 1.25f
                            1.25f -> 1.5f
                            1.5f -> 2.0f
                            else -> 1.0f
                        }
                        player.setSpeed(nextSpeed)
                    }, pressedScale = 0.92f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.full))
                                .background(HarmonixColors.Gray20)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${state.speed}×",
                                color = HarmonixColors.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    // 15s Rewind
                    PressableScale(onTap = { player.seekRelative(-15_000) }, pressedScale = 0.9f) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Rewind 15 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }

                    // Large 64dp Circular Play/Pause button
                    PressableScale(onTap = { player.togglePlay() }, pressedScale = 0.92f) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            PlayPauseMorph(
                                playing = state.isPlaying,
                                tint = Color.Black,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }

                    // 15s Fast Forward
                    PressableScale(onTap = { player.seekRelative(15_000) }, pressedScale = 0.9f) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Forward 15 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }

                    // Sleep Timer
                    PressableScale(onTap = { showSleepSheet = true }, pressedScale = 0.92f) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Sleep timer",
                                tint = HarmonixColors.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleControl(
                        icon = Icons.Rounded.Shuffle,
                        active = state.shuffle,
                        badgeIcon = if (state.shuffleMode == ShuffleMode.SMART) Icons.Rounded.AutoAwesome else null,
                        accent = HarmonixColors.Accent,
                        size = 22.dp,
                    ) {
                        player.toggleShuffle()
                        when (state.shuffleMode) {
                            ShuffleMode.OFF -> snackbar("Shuffle on")
                            ShuffleMode.ON -> snackbar("✨ Smart Shuffle on: Added personalized recommendations")
                            ShuffleMode.SMART -> snackbar("Shuffle off")
                        }
                    }

                    CircleControl(
                        icon = Icons.Rounded.SkipPrevious,
                        accent = HarmonixColors.Accent,
                        size = 36.dp,
                    ) { player.previous() }

                    // Large 64dp Circular Play/Pause button
                    PressableScale(onTap = { player.togglePlay() }, pressedScale = 0.92f) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            PlayPauseMorph(
                                playing = state.isPlaying,
                                tint = Color.Black,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }

                    CircleControl(
                        icon = Icons.Rounded.SkipNext,
                        accent = HarmonixColors.Accent,
                        size = 36.dp,
                    ) { player.next() }

                    CircleControl(
                        icon = if (state.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        active = state.repeat != RepeatMode.OFF,
                        accent = HarmonixColors.Accent,
                        size = 22.dp,
                    ) { player.cycleRepeat() }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Spotify Footer Utilities Row: Audio Output | Lyrics Pill | Share | Queue
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Connect Audio Device Picker
                PressableScale(onTap = { showDeviceSheet = true }, haptic = false) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        val currentDev = castState.currentDevice
                        val devIcon = when (currentDev.type) {
                            CastDeviceType.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                            CastDeviceType.WIRED -> Icons.AutoMirrored.Rounded.VolumeUp
                            CastDeviceType.PHONE -> Icons.Rounded.Smartphone
                            CastDeviceType.SMART_TV -> Icons.Rounded.Cast
                            CastDeviceType.JAM_SURROUND -> Icons.Rounded.SpeakerGroup
                        }
                        Icon(
                            imageVector = devIcon,
                            contentDescription = "Audio output",
                            tint = HarmonixColors.Accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = currentDev.name,
                            color = HarmonixColors.Accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 160.dp),
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // AI Song Insights deep dive
                    PressableScale(onTap = { showAiInsightsSheet = true }, haptic = false) {
                        Box(Modifier.padding(6.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "AI Song Insights",
                                tint = HarmonixColors.Accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Equalizer shortcut
                    PressableScale(onTap = onOpenEqualizer, haptic = false) {
                        Box(Modifier.padding(6.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Equalizer",
                                tint = HarmonixColors.Gray70,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Curated Share button
                    PressableScale(onTap = { showShareSheet = true }, haptic = false) {
                        Box(Modifier.padding(6.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share",
                                tint = HarmonixColors.Gray70,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Queue drawer button
                    PressableScale(onTap = onOpenQueue, haptic = false) {
                        Box(Modifier.padding(6.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Queue",
                                tint = HarmonixColors.Gray70,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            var expandedNotes by remember { mutableStateOf(false) }
            if (isPodcast) {
                // Spotify Live Transcript Peek Card for Podcasts
                SpotifyLyricsPeekCard(
                    lyricsAsync = lyricsAsync,
                    positionMs = positionMs,
                    cardTint = artTint,
                    track = track,
                    onOpenLyrics = onOpenLyrics,
                    onShare = { showShareSheet = true },
                    isPodcast = true,
                )

                Spacer(Modifier.height(4.dp))

                // Episode Show Notes Peek Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(HarmonixColors.Gray15.copy(alpha = 0.85f))
                            .clickable { expandedNotes = !expandedNotes }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = null,
                                        tint = HarmonixColors.Accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "EPISODE DESCRIPTION",
                                        color = HarmonixColors.Accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.sp,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(Color.White.copy(alpha = 0.15f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = if (expandedNotes) "LESS" else "MORE",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Show: ${track.artist}\nEpisode: ${track.title}\nEnjoy this talk show episode and discussion on Harmonix.",
                                color = HarmonixColors.Gray70,
                                fontSize = 13.sp,
                                maxLines = if (expandedNotes) 8 else 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }
            } else {
                // Spotify Synced Lyrics Peek Card
                SpotifyLyricsPeekCard(
                    lyricsAsync = lyricsAsync,
                    positionMs = positionMs,
                    cardTint = artTint,
                    track = track,
                    onOpenLyrics = onOpenLyrics,
                    onShare = { showShareSheet = true },
                    isPodcast = false,
                )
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
        if (showShareSheet) {
            HarmonixShareSheet(track = track, onDismiss = { showShareSheet = false })
        }
        if (showAiInsightsSheet) {
            AiSongInsightsSheet(
                track = track,
                onDismiss = { showAiInsightsSheet = false },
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
private fun CircleControl(
    icon: ImageVector,
    accent: Color,
    size: androidx.compose.ui.unit.Dp,
    active: Boolean = false,
    badgeIcon: ImageVector? = null,
    onTap: () -> Unit
) {
    PressableScale(onTap = onTap, pressedScale = 0.82f) {
        Box(Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
            Icon(
                icon,
                null,
                tint = if (active) accent else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(size),
            )
            if (badgeIcon != null) {
                Icon(
                    badgeIcon,
                    null,
                    tint = accent,
                    modifier = Modifier
                        .size(10.dp)
                        .align(Alignment.TopEnd)
                )
            }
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

@Composable
fun CanvasArtworkPlayer(
    url: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var hasError by remember(url) { mutableStateOf(false) }
    var isVideoReady by remember(url) { mutableStateOf(false) }
    if (hasError) return

    val exoPlayer = remember(url) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            videoScalingMode = androidx.media3.common.C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            volume = 0f
            addListener(object : androidx.media3.common.Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    android.util.Log.w("HarmonixCanvas", "Canvas playback error: ${error.message}")
                    hasError = true
                }
                override fun onRenderedFirstFrame() {
                    isVideoReady = true
                }
            })
            prepare()
            playWhenReady = isPlaying
        }
    }

    androidx.compose.runtime.LaunchedEffect(isPlaying, exoPlayer) {
        if (exoPlayer.playWhenReady != isPlaying) {
            exoPlayer.playWhenReady = isPlaying
        }
    }

    androidx.compose.runtime.DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    val alpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 350),
        label = "canvasAlpha",
    )

    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            androidx.media3.ui.PlayerView(ctx).apply {
                player = exoPlayer
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        modifier = modifier.graphicsLayer { this.alpha = alpha },
    )
}

@Composable
private fun SpotifyLyricsPeekCard(
    lyricsAsync: com.nandu.harmonix.ui.home.Async<com.nandu.harmonix.data.model.Lyrics>,
    positionMs: Long,
    cardTint: Color,
    track: Track,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
    onShare: () -> Unit = {},
    isPodcast: Boolean = false,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val effectiveTint = remember(cardTint) {
        if (cardTint != Color.Transparent) cardTint else Color(0xFF332066)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        PressableScale(onTap = onOpenLyrics, pressedScale = 0.98f, haptic = false) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(
                                effectiveTint.copy(alpha = 0.95f),
                                effectiveTint.copy(alpha = 0.82f),
                            )
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header Row: Lyrics/Transcript Title + Share & Fullscreen Icons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isPodcast) "Live Transcript" else "Lyrics",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                letterSpacing = (-0.2).sp,
                            )
                            if (isPodcast) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(HarmonixColors.Accent.copy(alpha = 0.25f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "LIVE",
                                        color = HarmonixColors.Accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.5.sp,
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PressableScale(
                                onTap = onShare,
                                pressedScale = 0.85f,
                                haptic = false,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            PressableScale(
                                onTap = onOpenLyrics,
                                pressedScale = 0.85f,
                                haptic = false,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = "Fullscreen",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Dynamic synced preview lines
                    when (lyricsAsync) {
                        is com.nandu.harmonix.ui.home.Async.Data -> {
                            val l = lyricsAsync.value
                            if (l.lines.isNotEmpty()) {
                                if (l.synced) {
                                    val activeIdx = l.indexAt(positionMs)
                                    val startIdx = if (activeIdx >= 0) (activeIdx - 1).coerceAtLeast(0) else 0
                                    val displayLines = l.lines.drop(startIdx).take(3)
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        displayLines.forEachIndexed { i, line ->
                                            val realIdx = startIdx + i
                                            val isCurrent = realIdx == activeIdx
                                            Text(
                                                text = line.text,
                                                color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.45f),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = if (isCurrent) 21.sp else 18.sp,
                                                lineHeight = if (isCurrent) 28.sp else 24.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                } else {
                                    // Plain lyrics: show first 3 lines
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        l.lines.take(3).forEach { line ->
                                            Text(
                                                text = line.text,
                                                color = Color.White.copy(alpha = 0.85f),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                                lineHeight = 24.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = if (isPodcast) "Tap to view live transcript" else "Tap to view lyrics",
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.sp,
                                )
                            }
                        }
                        is com.nandu.harmonix.ui.home.Async.Loading -> {
                            Text(
                                text = if (isPodcast) "Transcribing episode live…" else "Loading lyrics…",
                                color = Color.White.copy(alpha = 0.6f),
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                            )
                        }
                        is com.nandu.harmonix.ui.home.Async.Error -> {
                            Text(
                                text = if (isPodcast) "Tap to open live transcript" else "Tap to open lyrics",
                                color = Color.White.copy(alpha = 0.6f),
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

