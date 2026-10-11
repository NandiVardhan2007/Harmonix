package com.nandu.harmonix.ui.equalizer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Studio DSP Equalizer. Direct port of `equalizer_screen.dart`: a master DSP A/B toggle,
 * a horizontal preset-pill row, a 10-band vertical fader console, the hardware
 * enhancement sliders (bass boost / loudness gain / spatial virtualizer), and playback
 * speed pills. Repainted in the YouTube-Music monochrome language (the Flutter build's
 * skeuomorphic "mixing desk" chrome is dropped for the flat dark surface the native app
 * uses elsewhere; behaviour and controls are identical).
 */
@Composable
fun EqualizerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EqualizerViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playerState by player.state.collectAsStateWithLifecycle()
    val accent = HarmonixColors.Accent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background),
    ) {
        // Top bar.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressableScale(onTap = onBack, haptic = false) {
                Box(Modifier.padding(10.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = HarmonixColors.White, modifier = Modifier.size(22.dp))
                }
            }
            Text(
                "Studio DSP Equalizer",
                color = HarmonixColors.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.md),
        ) {
            // Master DSP toggle.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = AppSpacing.md)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(
                        if (state.dspActive) accent.copy(alpha = 0.15f) else HarmonixColors.SurfaceAlt,
                    )
                    .then(
                        if (state.dspActive) Modifier.border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(AppRadius.md))
                        else Modifier,
                    )
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (state.dspActive) Icons.Rounded.GraphicEq else Icons.Rounded.MusicOff,
                    null,
                    tint = if (state.dspActive) accent else HarmonixColors.Subtle,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (state.dspActive) "DSP Master Active" else "DSP Bypassed (Flat)",
                        color = HarmonixColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                    Text(
                        if (state.dspActive) "Harmonix acoustic processing enabled"
                        else "Toggle for instant A/B sound comparison",
                        color = HarmonixColors.Subtle,
                        fontSize = 11.sp,
                    )
                }
                Switch(
                    checked = state.dspActive,
                    onCheckedChange = { viewModel.setDspActive(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accent,
                        uncheckedThumbColor = HarmonixColors.Subtle,
                        uncheckedTrackColor = HarmonixColors.Surface,
                    ),
                )
            }

            // Presets.
            SectionHeader("Sound Profile Presets")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                EqualizerViewModel.PRESETS.keys.forEach { name ->
                    PresetPill(name = name, selected = name == state.selectedPreset, accent = accent) {
                        viewModel.applyPreset(name)
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.lg))

            // 10-band faders.
            SectionHeader("10-Band Studio Mixing Desk")
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(HarmonixColors.SurfaceAlt.copy(alpha = 0.5f))
                    .padding(vertical = AppSpacing.md, horizontal = AppSpacing.xs),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    EqualizerViewModel.BAND_LABELS.forEachIndexed { idx, label ->
                        BandFader(
                            label = label,
                            gain = state.bands.getOrElse(idx) { 0f },
                            enabled = state.dspActive,
                            accent = accent,
                            onChange = { viewModel.setBand(idx, it) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.lg))

            // Hardware enhancements.
            SectionHeader("Hardware DSP Enhancements")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(HarmonixColors.SurfaceAlt.copy(alpha = 0.5f))
                    .padding(AppSpacing.md),
            ) {
                EnhancementSlider(
                    icon = Icons.Rounded.Speaker,
                    title = "Bass Boost",
                    valueLabel = "${(state.bassBoost * 100).roundToInt()}%",
                    value = state.bassBoost,
                    valueRange = 0f..1f,
                    enabled = state.dspActive,
                    accent = accent,
                    onChange = { viewModel.setBassBoost(it) },
                )
                HorizontalDivider(color = HarmonixColors.Surface, modifier = Modifier.padding(vertical = AppSpacing.sm))
                EnhancementSlider(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    title = "Loudness Gain",
                    subtitle = "Hardware limiter anti-clipping protection",
                    valueLabel = "+${"%.1f".format(state.loudnessGain)} dB",
                    value = state.loudnessGain,
                    valueRange = 0f..12f,
                    enabled = state.dspActive,
                    accent = accent,
                    onChange = { viewModel.setLoudnessGain(it) },
                )
                HorizontalDivider(color = HarmonixColors.Surface, modifier = Modifier.padding(vertical = AppSpacing.sm))
                EnhancementSlider(
                    icon = Icons.Rounded.SurroundSound,
                    title = "Spatial Virtualizer",
                    valueLabel = "${(state.virtualizer * 100).roundToInt()}%",
                    value = state.virtualizer,
                    valueRange = 0f..1f,
                    enabled = state.dspActive,
                    accent = accent,
                    onChange = { viewModel.setVirtualizer(it) },
                )
            }
            Spacer(Modifier.height(AppSpacing.lg))

            // Playback speed.
            SectionHeader("Playback Speed")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(HarmonixColors.SurfaceAlt.copy(alpha = 0.5f))
                    .padding(AppSpacing.md),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Speed, null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Playback Rate", color = HarmonixColors.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${"%.2f".format(playerState.speed)}x", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Spacer(Modifier.height(AppSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { s ->
                        val sel = abs(playerState.speed - s) < 0.05f
                        PresetPill(name = "${s}x", selected = sel, accent = accent) { player.setSpeed(s) }
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title.uppercase(),
        color = HarmonixColors.Subtle,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun PresetPill(name: String, selected: Boolean, accent: Color, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.92f) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.full))
                .background(if (selected) accent else HarmonixColors.SurfaceHi)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name,
                color = if (selected) Color.White else HarmonixColors.White,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 13.sp,
            )
        }
    }
}

/**
 * A vertical −10..+10 dB fader for one band. The Compose [Slider] is horizontal, so we lay
 * it out at its natural (wide) size inside a tall, narrow slot and rotate it −90° with a
 * graphics layer — rotation is visual-only and centred, so a 150dp-wide slider centred in
 * a 44dp box reads as a 150dp-tall vertical fader.
 */
@Composable
private fun BandFader(
    label: String,
    gain: Float,
    enabled: Boolean,
    accent: Color,
    onChange: (Float) -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(48.dp),
    ) {
        // Detent haptics: a light tick each time the fader crosses a 1 dB notch, with a
        // stronger tick at the 0 dB centre, so the control feels physically calibrated.
        val haptics = LocalHapticFeedback.current
        var lastNotch by remember { mutableStateOf(gain.roundToInt()) }
        val onChangeDetented: (Float) -> Unit = { v ->
            val notch = v.roundToInt()
            if (notch != lastNotch) {
                haptics.performHapticFeedback(
                    if (notch == 0) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                )
                lastNotch = notch
            }
            onChange(v)
        }
        Text(
            "${if (gain > 0) "+" else ""}${gain.roundToInt()}",
            color = if (gain != 0f) accent else HarmonixColors.Subtle,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(150.dp),
            contentAlignment = Alignment.Center,
        ) {
            Slider(
                value = gain,
                onValueChange = onChangeDetented,
                valueRange = -10f..10f,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = if (enabled) accent else HarmonixColors.Subtle,
                    activeTrackColor = if (enabled) accent else HarmonixColors.Subtle,
                    inactiveTrackColor = HarmonixColors.Surface,
                    disabledThumbColor = HarmonixColors.Subtle,
                    disabledActiveTrackColor = HarmonixColors.Surface,
                ),
                modifier = Modifier
                    .width(150.dp)
                    .graphicsLayer { rotationZ = -90f },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = HarmonixColors.Subtle,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun EnhancementSlider(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accent: Color,
    onChange: (Float) -> Unit,
    subtitle: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(AppSpacing.xs))
        Column(Modifier.weight(1f)) {
            Text(title, color = HarmonixColors.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (subtitle != null) Text(subtitle, color = HarmonixColors.Subtle, fontSize = 10.sp)
        }
        Text(valueLabel, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent,
            inactiveTrackColor = HarmonixColors.Surface,
            disabledThumbColor = HarmonixColors.Subtle,
            disabledActiveTrackColor = HarmonixColors.Surface,
        ),
    )
}
