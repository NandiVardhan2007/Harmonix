package com.nandu.harmonix.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.source.CastDevice
import com.nandu.harmonix.data.source.CastDeviceType
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Audio-output / cast device picker. Direct port of `device_picker_sheet.dart`: a master
 * volume scrubber over the current output, then the (simulated) device list — tapping a
 * device switches the "current" flag and, for Bluetooth, opens system Bluetooth settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicePickerSheet(
    onDismiss: () -> Unit,
    cast: CastViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
) {
    val castState by cast.state.collectAsStateWithLifecycle()
    val playerState by player.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val snackbar = LocalSnackbar.current
    val volume = playerState.volume

    androidx.compose.runtime.LaunchedEffect(Unit) {
        cast.refresh()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = HarmonixColors.SurfaceAlt,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            // Header.
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(HarmonixColors.Accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SpeakerGroup, null, tint = HarmonixColors.Accent, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "Audio Output & Devices",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                )
            }

            // Volume scrubber.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(HarmonixColors.Surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = HarmonixColors.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = volume.coerceIn(0f, 1f),
                    onValueChange = { player.setVolume(it) },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = HarmonixColors.White,
                        activeTrackColor = HarmonixColors.Accent,
                        inactiveTrackColor = HarmonixColors.White.copy(alpha = 0.12f),
                    ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${(volume * 100).toInt()}%",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(castState.availableDevices, key = { it.id }) { device ->
                    DeviceRow(device) {
                        if (device.id == "connect_bluetooth") {
                            val intent = android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                            onDismiss()
                        } else {
                            cast.connect(device)
                            onDismiss()
                            val msg = if (device.type == CastDeviceType.BLUETOOTH) {
                                "Active output: ${device.name}"
                            } else {
                                "Switched audio output to ${device.name}"
                            }
                            snackbar(msg)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: CastDevice, onTap: () -> Unit) {
    val isCurrent = device.isCurrent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) HarmonixColors.SurfaceHi else HarmonixColors.Surface)
            .clickable(onClick = onTap)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isCurrent) HarmonixColors.Accent.copy(alpha = 0.2f) else HarmonixColors.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = deviceIcon(device.type),
                contentDescription = null,
                tint = if (isCurrent) HarmonixColors.Accent else HarmonixColors.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                device.name,
                color = if (isCurrent) HarmonixColors.Accent else HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                if (isCurrent) "Active Output • Ready" else device.description,
                color = if (isCurrent) HarmonixColors.Accent.copy(alpha = 0.8f) else HarmonixColors.Subtle,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Icon(Icons.Rounded.CheckCircle, null, tint = HarmonixColors.Accent, modifier = Modifier.size(20.dp))
        }
    }
}

private fun deviceIcon(type: CastDeviceType): ImageVector = when (type) {
    CastDeviceType.PHONE -> Icons.Rounded.Smartphone
    CastDeviceType.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    CastDeviceType.WIRED -> Icons.AutoMirrored.Rounded.VolumeUp
    CastDeviceType.SMART_TV -> Icons.Rounded.Cast
    CastDeviceType.JAM_SURROUND -> Icons.Rounded.SpeakerGroup
}
