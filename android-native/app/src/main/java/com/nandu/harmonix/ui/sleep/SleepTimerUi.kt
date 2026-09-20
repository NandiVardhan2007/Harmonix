package com.nandu.harmonix.ui.sleep

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Sleep-timer picker sheet + completion dialog. Together they port the Flutter sleep-timer
 * surface: preset durations (15/30/45/60 min), an "End of song" option, a live-remaining
 * readout with cancel while active, and the [SleepTimerCompletionDialog] shown app-wide
 * when a timer finishes (extend +15 / stop now).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    onDismiss: () -> Unit,
    viewModel: SleepTimerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accent = HarmonixColors.Accent

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = HarmonixColors.SurfaceAlt,
    ) {
        Column(Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(AppSpacing.sm))
                Text("Sleep Timer", color = HarmonixColors.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            }
            Spacer(Modifier.height(AppSpacing.sm))

            if (state.isActive) {
                // Active: show remaining + cancel.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.sm)
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(AppRadius.md))
                        .padding(AppSpacing.md),
                ) {
                    Column {
                        Text("Timer running", color = HarmonixColors.Subtle, fontSize = 12.sp)
                        Text(
                            state.formattedRemaining,
                            color = HarmonixColors.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 32.sp,
                        )
                    }
                }
                Spacer(Modifier.height(AppSpacing.sm))
                DurationRow("Cancel timer", Icons.Rounded.TimerOff, accent) {
                    viewModel.cancel(); onDismiss()
                }
            } else {
                listOf(15, 30, 45, 60).forEach { m ->
                    DurationRow("$m minutes", Icons.Rounded.Bedtime, accent) {
                        viewModel.start(m); onDismiss()
                    }
                }
                DurationRow("End of current song", Icons.Rounded.MusicNote, accent) {
                    viewModel.startEndOfTrack(); onDismiss()
                }
            }
            Spacer(Modifier.height(AppSpacing.md))
        }
    }
}

@Composable
private fun DurationRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onTap: () -> Unit,
) {
    PressableScale(onTap = onTap, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(AppSpacing.md))
            Text(label, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
    }
}

/**
 * Shown app-wide when the timer completes (mounted at the root, watches the singleton
 * timer state). Ports `SleepTimerCompletionDialog`: extend +15 min or stop now. The
 * auto-close countdown is surfaced but, unlike Flutter, "closes" by stopping playback
 * rather than killing the process.
 */
@Composable
fun SleepTimerCompletionDialog(
    viewModel: SleepTimerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (!state.isCompleted) return

    val accent = HarmonixColors.Accent
    AlertDialog(
        onDismissRequest = { /* non-dismissable, like Flutter PopScope(canPop:false) */ },
        containerColor = HarmonixColors.SurfaceAlt,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.15f))
                    .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Bedtime, null, tint = accent, modifier = Modifier.size(28.dp))
            }
        },
        title = {
            Text(
                "Sleep Timer Complete",
                color = HarmonixColors.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Text(
                "Music playback has stopped. Need more time, or should Harmonix stop for the night? " +
                    "Auto-stops in ${state.completionCountdown}s.",
                color = HarmonixColors.Subtle,
                textAlign = TextAlign.Center,
                fontSize = 13.5.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = { viewModel.extend(15) }) {
                Text("+15 min", color = accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.stopNow() }) {
                Text("Stop now", color = HarmonixColors.Subtle)
            }
        },
    )
}
