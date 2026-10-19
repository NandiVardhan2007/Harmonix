package com.nandu.harmonix.ui.radio

import androidx.compose.animation.AnimatedVisibility
import com.nandu.harmonix.data.radio.FmStationPreset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FmRadioScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FmRadioViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current

    val frequency by viewModel.frequency.collectAsStateWithLifecycle()
    val isAntennaConnected by viewModel.isAntennaConnected.collectAsStateWithLifecycle()
    val hardwarePackage by viewModel.hardwarePackage.collectAsStateWithLifecycle()
    val presets = viewModel.presets

    var showInfoDialog by remember { mutableStateOf(false) }

    val activePreset = presets.firstOrNull { Math.abs(it.frequencyMhz - frequency) < 0.05f }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background)
            .statusBarsPadding(),
    ) {
        // Top app bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = HarmonixColors.White,
                )
            }
            Spacer(Modifier.width(AppSpacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "FM Radio",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                )
                Text(
                    text = "Offline RF Broadcast • 0 Internet Used",
                    color = HarmonixColors.Subtle,
                    fontSize = 12.sp,
                )
            }
            IconButton(onClick = { showInfoDialog = true }) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "About FM Radio",
                    tint = HarmonixColors.Subtle,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        ) {
            // Antenna Status Banner
            item {
                AntennaStatusCard(
                    isConnected = isAntennaConnected,
                    onClickHelp = { showInfoDialog = true },
                )
                Spacer(Modifier.height(AppSpacing.md))
            }

            // Big Tuner Display
            item {
                TunerDisplayCard(
                    frequency = frequency,
                    presetName = activePreset?.name,
                    genre = activePreset?.cityOrGenre,
                    onStepDown = { viewModel.stepDown() },
                    onStepUp = { viewModel.stepUp() },
                    onFrequencyChange = { viewModel.tuneTo(it) },
                )
                Spacer(Modifier.height(AppSpacing.lg))
            }

            // Hardware FM Launcher (if device OEM package detected)
            if (hardwarePackage != null) {
                item {
                    HardwareLaunchCard(
                        packageName = hardwarePackage!!,
                        onLaunch = {
                            val success = viewModel.launchHardwareTuner(context)
                            if (!success) {
                                snackbar("Could not launch device FM tuner.")
                            }
                        },
                    )
                    Spacer(Modifier.height(AppSpacing.lg))
                }
            }

            // Presets Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = null,
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Popular Stations & Presets",
                        color = HarmonixColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                }
                Spacer(Modifier.height(AppSpacing.sm))
            }

            // Presets List
            items(presets, key = { it.frequencyMhz }) { preset ->
                val isSelected = Math.abs(preset.frequencyMhz - frequency) < 0.05f
                PresetItemRow(
                    preset = preset,
                    isSelected = isSelected,
                    onSelect = { viewModel.tuneTo(preset.frequencyMhz) },
                )
                Spacer(Modifier.height(8.dp))
            }

            item {
                Spacer(Modifier.height(AppSpacing.xl))
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = null,
                        tint = HarmonixColors.Accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Over-The-Air FM Radio")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "How does offline FM Radio work?",
                        fontWeight = FontWeight.Bold,
                        color = HarmonixColors.White,
                    )
                    Text(
                        text = "1. Zero Internet Required: FM Radio captures analog radio frequencies broadcast over the airwaves directly from local transmitter towers.\n\n" +
                            "2. Wired Earphones as Antenna: Your phone's internal FM receiver chip uses the physical copper wire inside 3.5mm or USB-C wired earphones as the antenna.\n\n" +
                            "3. Device Chipset Support: Most Qualcomm Snapdragon, MediaTek, and Exynos processors include built-in FM silicon. Plug in your earphones to tune into live local stations anytime, even during complete network blackouts!",
                        color = HarmonixColors.Subtle,
                        fontSize = 14.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Understood", color = HarmonixColors.Accent)
                }
            },
            containerColor = HarmonixColors.Card,
        )
    }
}

@Composable
private fun AntennaStatusCard(
    isConnected: Boolean,
    onClickHelp: () -> Unit,
) {
    val bgColor = if (isConnected) Color(0xFF1E3A24) else Color(0xFF3E2D12)
    val borderColor = if (isConnected) Color(0xFF2E7D32) else Color(0xFFF57C00)
    val icon = if (isConnected) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber
    val iconTint = if (isConnected) Color(0xFF81C784) else Color(0xFFFFB74D)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.md))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(AppRadius.md))
            .clickable(onClick = onClickHelp)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isConnected) "Antenna Connected" else "Antenna Needed (Wired Earphones)",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Text(
                    text = if (isConnected) {
                        "Wired headset detected as RF antenna. Ready for broadcast reception."
                    } else {
                        "Plug in 3.5mm or USB-C wired earphones to receive radio signals without internet."
                    },
                    color = HarmonixColors.Subtle,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun TunerDisplayCard(
    frequency: Float,
    presetName: String?,
    genre: String?,
    onStepDown: () -> Unit,
    onStepUp: () -> Unit,
    onFrequencyChange: (Float) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.lg))
            .background(HarmonixColors.Card)
            .border(1.dp, HarmonixColors.CardBorder, RoundedCornerShape(AppRadius.lg))
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Station identifier badge
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(HarmonixColors.Accent.copy(alpha = 0.15f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = presetName ?: "Manual Tuning",
                    color = HarmonixColors.Accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }

            Spacer(Modifier.height(14.dp))

            // Big digital dial readout
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f", frequency),
                    color = HarmonixColors.White,
                    fontSize = 58.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "MHz",
                    color = HarmonixColors.Subtle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }

            if (!genre.isNullOrEmpty()) {
                Text(
                    text = genre,
                    color = HarmonixColors.Subtle,
                    fontSize = 13.sp,
                )
            }

            Spacer(Modifier.height(16.dp))

            // Frequency Slider
            Slider(
                value = frequency,
                onValueChange = onFrequencyChange,
                valueRange = 87.5f..108.0f,
                steps = 204, // 0.1 MHz increments between 87.5 and 108.0
                colors = SliderDefaults.colors(
                    thumbColor = HarmonixColors.Accent,
                    activeTrackColor = HarmonixColors.Accent,
                    inactiveTrackColor = HarmonixColors.CardBorder,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("87.5 MHz", color = HarmonixColors.Faint, fontSize = 11.sp)
                Text("98.0 MHz", color = HarmonixColors.Faint, fontSize = 11.sp)
                Text("108.0 MHz", color = HarmonixColors.Faint, fontSize = 11.sp)
            }

            Spacer(Modifier.height(16.dp))

            // Step controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onStepDown,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HarmonixColors.CardBorder,
                        contentColor = HarmonixColors.White,
                    ),
                    shape = RoundedCornerShape(AppRadius.md),
                ) {
                    Text("- 0.1 MHz", fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(HarmonixColors.Accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Tuning",
                        tint = HarmonixColors.Accent,
                    )
                }

                Button(
                    onClick = onStepUp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HarmonixColors.CardBorder,
                        contentColor = HarmonixColors.White,
                    ),
                    shape = RoundedCornerShape(AppRadius.md),
                ) {
                    Text("+ 0.1 MHz", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HardwareLaunchCard(
    packageName: String,
    onLaunch: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.md))
            .background(HarmonixColors.Card)
            .border(1.dp, HarmonixColors.CardBorder, RoundedCornerShape(AppRadius.md))
            .clickable(onClick = onLaunch)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(HarmonixColors.Accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = HarmonixColors.Accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Launch Device Hardware FM Tuner",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Text(
                    text = "Built-in low-level analog tuner detected ($packageName)",
                    color = HarmonixColors.Subtle,
                    fontSize = 12.sp,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Launch",
                tint = HarmonixColors.Accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun PresetItemRow(
    preset: FmStationPreset,
    isSelected: Boolean,
    onSelect: () -> Unit,
) {
    PressableScale(onTap = onSelect) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadius.md))
                .background(if (isSelected) HarmonixColors.Accent.copy(alpha = 0.15f) else HarmonixColors.Card)
                .border(
                    width = 1.dp,
                    color = if (isSelected) HarmonixColors.Accent else HarmonixColors.CardBorder,
                    shape = RoundedCornerShape(AppRadius.md),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) HarmonixColors.Accent else HarmonixColors.CardBorder),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f", preset.frequencyMhz),
                    color = if (isSelected) HarmonixColors.White else HarmonixColors.Subtle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.name,
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                Text(
                    text = "${String.format(Locale.US, "%.1f", preset.frequencyMhz)} MHz • ${preset.cityOrGenre}",
                    color = HarmonixColors.Subtle,
                    fontSize = 12.sp,
                )
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(HarmonixColors.Accent)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "TUNED",
                        color = HarmonixColors.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
