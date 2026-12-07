package com.nandu.harmonix.ui.screens.ambient

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.nandu.harmonix.LocalPlayerConnection
import com.nandu.harmonix.constants.*
import com.nandu.harmonix.extensions.togglePlayPause
import com.nandu.harmonix.ui.player.InlineLyricsView
import com.nandu.harmonix.utils.rememberPreference
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class AmbientDragAxis {
  NONE,
  HORIZONTAL,
  VERTICAL_LEFT,
  VERTICAL_RIGHT,
}

@Composable
@androidx.compose.material3.ExperimentalMaterial3Api
fun AmbientModeScreen(navController: NavController) {
  val context = LocalContext.current
  val playerConnection = LocalPlayerConnection.current ?: return
  val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
  val currentSong by playerConnection.currentSong.collectAsState(initial = null)

  val artScale by rememberPreference(AmbientArtScaleKey, 0.85f)
  val showArt by rememberPreference(AmbientShowArtKey, true)
  val fullScreenArt by rememberPreference(AmbientFullScreenArtKey, false)

  val showTitle by rememberPreference(AmbientShowTitleKey, false)
  val showArtist by rememberPreference(AmbientShowArtistKey, false)
  val showLyrics by rememberPreference(AmbientShowLyricsKey, true)
  val spacing by rememberPreference(AmbientSpacingKey, 32f)

  val activity = context as? Activity
  val audioManager =
    remember(context) {
      context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
    }

  DisposableEffect(Unit) {
    val originalOrientation =
      activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

    val window = activity?.window
    val originalBrightness =
      window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    var windowInsetsController: WindowInsetsControllerCompat? = null
    if (window != null) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
      windowInsetsController.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    onDispose {
      activity?.requestedOrientation = originalOrientation
      if (window != null) {
        val attrs = window.attributes
        attrs.screenBrightness = originalBrightness
        window.attributes = attrs
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        windowInsetsController?.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  BackHandler { navController.popBackStack() }

  var showSettingsSheet by remember { mutableStateOf(false) }

  var hudIconType by remember { mutableStateOf<String?>(null) } // "brightness" | "volume" | "like"
  var hudPercent by remember { mutableIntStateOf(0) }
  var hudLikedState by remember { mutableStateOf(false) }
  var hudSequence by remember { mutableIntStateOf(0) }

  LaunchedEffect(hudSequence) {
    if (hudSequence > 0) {
      delay(1200L)
      hudIconType = null
    }
  }

  fun triggerLike() {
    val wasLiked = currentSong?.song?.liked == true
    playerConnection.toggleLike()
    hudLikedState = !wasLiked
    hudIconType = "like"
    hudSequence++
  }

  var dragAxis by remember { mutableStateOf(AmbientDragAxis.NONE) }
  var dragTotalX by remember { mutableFloatStateOf(0f) }
  var dragTotalY by remember { mutableFloatStateOf(0f) }
  var startBrightness by remember { mutableFloatStateOf(0.5f) }
  var startVolumeFrac by remember { mutableFloatStateOf(0.5f) }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .pointerInput(Unit) {
          detectTapGestures(onDoubleTap = { triggerLike() })
        }
        .pointerInput(Unit) {
          detectDragGestures(
            onDragStart = { startOffset ->
              dragAxis = AmbientDragAxis.NONE
              dragTotalX = 0f
              dragTotalY = 0f

              val winAttr = activity?.window?.attributes?.screenBrightness ?: -1f
              startBrightness =
                if (winAttr in 0f..1f) {
                  winAttr
                } else {
                  val sys =
                    runCatching {
                        Settings.System.getInt(
                          context.contentResolver,
                          Settings.System.SCREEN_BRIGHTNESS,
                        )
                      }
                      .getOrDefault(128)
                  (sys / 255f).coerceIn(0.05f, 1f)
                }

              val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
              val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
              startVolumeFrac = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
            },
            onDragEnd = {
              if (dragAxis == AmbientDragAxis.HORIZONTAL && abs(dragTotalX) > 120f) {
                if (dragTotalX < 0f) {
                  playerConnection.seekToNext()
                } else {
                  playerConnection.seekToPrevious()
                }
              }
              dragAxis = AmbientDragAxis.NONE
              dragTotalX = 0f
              dragTotalY = 0f
            },
            onDragCancel = {
              dragAxis = AmbientDragAxis.NONE
              dragTotalX = 0f
              dragTotalY = 0f
            },
            onDrag = { change, dragAmount ->
              change.consume()
              dragTotalX += dragAmount.x
              dragTotalY += dragAmount.y

              if (dragAxis == AmbientDragAxis.NONE) {
                val threshold = 18f
                if (abs(dragTotalX) > threshold || abs(dragTotalY) > threshold) {
                  dragAxis =
                    if (abs(dragTotalX) >= abs(dragTotalY)) {
                      AmbientDragAxis.HORIZONTAL
                    } else if (change.position.x < size.width / 2f) {
                      AmbientDragAxis.VERTICAL_LEFT
                    } else {
                      AmbientDragAxis.VERTICAL_RIGHT
                    }
                }
              }

              val fullHeight = size.height.coerceAtLeast(1).toFloat()
              val deltaFrac = -dragTotalY / (fullHeight * 0.7f)

              when (dragAxis) {
                AmbientDragAxis.VERTICAL_LEFT -> {
                  val nextBrightness = (startBrightness + deltaFrac).coerceIn(0.05f, 1f)
                  activity?.window?.let { window ->
                    val attrs = window.attributes
                    attrs.screenBrightness = nextBrightness
                    window.attributes = attrs
                  }
                  hudPercent = (nextBrightness * 100f).roundToInt().coerceIn(5, 100)
                  hudIconType = "brightness"
                  hudSequence++
                }
                AmbientDragAxis.VERTICAL_RIGHT -> {
                  val maxVol =
                    audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                  val nextFrac = (startVolumeFrac + deltaFrac).coerceIn(0f, 1f)
                  val targetVol = (nextFrac * maxVol).roundToInt().coerceIn(0, maxVol)
                  audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                  hudPercent = ((targetVol.toFloat() / maxVol) * 100f).roundToInt()
                  hudIconType = "volume"
                  hudSequence++
                }
                else -> {}
              }
            },
          )
        },
  ) {
    AmbientGlowBackground(mediaMetadata = mediaMetadata, modifier = Modifier.fillMaxSize())
    Row(
      modifier = Modifier.fillMaxSize().safeDrawingPadding(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (showArt) {
        // Left Side: Album Art & Info
        Box(
          modifier =
            Modifier.weight(1f)
              .fillMaxHeight()
              .padding(
                start = if (showLyrics) spacing.dp else 0.dp,
                end = if (showLyrics) (spacing / 2).dp else 0.dp,
                top = 32.dp,
                bottom = 32.dp,
              ),
          contentAlignment = if (showLyrics) Alignment.CenterEnd else Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
              modifier =
                Modifier.fillMaxHeight(artScale)
                  .aspectRatio(1f)
                  .clip(RoundedCornerShape(16.dp))
                  .pointerInput(Unit) {
                    detectTapGestures(
                      onTap = { playerConnection.togglePlayPause() },
                      onDoubleTap = { triggerLike() },
                    )
                  },
            ) {
              AsyncImage(
                model = mediaMetadata?.thumbnailUrl,
                contentDescription = "Album Art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              AmbientCanvasBackground(modifier = Modifier.fillMaxSize())
            }

            if (showTitle || showArtist) {
              Spacer(modifier = Modifier.height(16.dp))
              if (showTitle) {
                Text(
                  text = mediaMetadata?.title ?: "",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (showArtist) {
                Text(
                  text = mediaMetadata?.artists?.joinToString { it.name } ?: "",
                  style = MaterialTheme.typography.bodyLarge,
                  color = Color.White.copy(alpha = 0.7f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Right Side: Lyrics
      if (showLyrics) {
        Box(
          modifier =
            Modifier.weight(1f)
              .fillMaxHeight()
              .padding(
                start = if (showArt) (spacing / 2).dp else 32.dp,
                end = if (showArt) spacing.dp else 32.dp,
                top = 32.dp,
                bottom = 32.dp,
              ),
          contentAlignment = if (showArt) Alignment.CenterStart else Alignment.Center,
        ) {
          InlineLyricsView(
            mediaMetadata = mediaMetadata,
            showLyrics = true,
            modifier = if (showArt) Modifier else Modifier.fillMaxWidth(0.6f),
            positionProvider = { playerConnection.player.currentPosition },
          )
        }
      }
    }

    // Top Left Controls
    Box(
      modifier = Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(16.dp),
    ) {
      var expandedMenu by remember { mutableStateOf(false) }
      IconButton(onClick = { expandedMenu = true }) {
        Icon(
          imageVector = androidx.compose.material.icons.Icons.Rounded.MoreVert,
          contentDescription = "Menu",
          tint = Color.White.copy(alpha = 0.5f),
        )
      }

      androidx.compose.material3.DropdownMenu(
        expanded = expandedMenu,
        onDismissRequest = { expandedMenu = false },
      ) {
        androidx.compose.material3.DropdownMenuItem(
          text = { Text("Settings") },
          leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
          onClick = {
            expandedMenu = false
            showSettingsSheet = true
          },
        )
        androidx.compose.material3.DropdownMenuItem(
          text = { Text("Back") },
          leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null) },
          onClick = {
            expandedMenu = false
            navController.popBackStack()
          },
        )
      }
    }

    AnimatedVisibility(
      visible = hudIconType != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 20.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.65f),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          when (hudIconType) {
            "brightness" -> {
              Icon(
                imageVector = Icons.Rounded.BrightnessHigh,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Brightness $hudPercent%",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
              )
            }
            "volume" -> {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Volume $hudPercent%",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
              )
            }
            "like" -> {
              Icon(
                imageVector =
                  if (hudLikedState) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint = if (hudLikedState) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = if (hudLikedState) "Liked" else "Removed from Liked",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }

    if (showSettingsSheet) {
      androidx.compose.ui.window.Dialog(
        onDismissRequest = { showSettingsSheet = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
      ) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
              ) {
                showSettingsSheet = false
              }
              .padding(16.dp),
          contentAlignment = Alignment.CenterEnd,
        ) {
          androidx.compose.material3.Surface(
            modifier =
              Modifier.fillMaxHeight().fillMaxWidth(0.5f).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
              ) {}, // consume clicks so they don't dismiss
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 3.dp,
          ) {
            com.nandu.harmonix.ui.screens.settings.AmbientSettingsContent(
              modifier = Modifier.padding(8.dp),
            )
          }
        }
      }
    }
  }
}
