package com.nandu.harmonix.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.source.AppUpdateInfo
import com.nandu.harmonix.data.source.PatchHighlight
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * "New Update Available" dialog. Direct port of `update_dialog.dart`: version-transition
 * header + size badge, a Patches/Features vs Full-Notes tab switcher, a download progress
 * bar, and Later/Update-Now (→ Done) actions. Android-only, so there is no restart branch.
 * Non-dismissible while checking matches Flutter's `barrierDismissible: false`.
 */
@Composable
fun UpdateDialog(
    info: AppUpdateInfo,
    vm: UpdateViewModel = hiltViewModel(),
) {
    val download by vm.download.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    val highlights = info.parsedHighlights

    Dialog(
        onDismissRequest = { if (!download.isDownloading && !download.isCompleted) vm.skip() },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(HarmonixColors.SurfaceJet, RoundedCornerShape(24.dp))
                .border(1.5.dp, HarmonixColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                .padding(22.dp),
        ) {
            // Header.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(HarmonixColors.Accent.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                        .border(1.2.dp, HarmonixColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.AutoAwesome, null, tint = HarmonixColors.Accent, modifier = Modifier.size(26.dp)) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("New Update Available!", color = HarmonixColors.White, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.3).sp)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VersionChip("v${info.currentVersion}", HarmonixColors.White40.copy(alpha = 0.1f), HarmonixColors.White70, null)
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = HarmonixColors.Accent, modifier = Modifier.size(14.dp).padding(horizontal = 0.dp))
                        VersionChip("v${info.latestVersion}", HarmonixColors.Accent.copy(alpha = 0.2f), HarmonixColors.Accent, HarmonixColors.Accent.copy(alpha = 0.4f))
                        if (info.formattedSize.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            VersionChip(info.formattedSize, HarmonixColors.White40.copy(alpha = 0.08f), HarmonixColors.White70, null)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            Text(info.title, color = HarmonixColors.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))

            // Tab switcher.
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(HarmonixColors.SurfaceObsidian, RoundedCornerShape(12.dp))
                    .border(1.dp, HarmonixColors.White40.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                UpdateTab("Patches & Features", Icons.Rounded.Checklist, tab == 0, Modifier.weight(1f)) { tab = 0 }
                UpdateTab("Full Notes", Icons.AutoMirrored.Rounded.Article, tab == 1, Modifier.weight(1f)) { tab = 1 }
            }
            Spacer(Modifier.height(14.dp))

            // Tab content.
            Box(Modifier.heightIn(max = 220.dp)) {
                if (tab == 0 && highlights.isNotEmpty()) PatchesView(highlights) else RawNotesView(info)
            }
            Spacer(Modifier.height(18.dp))

            // Progress or status message.
            if (download.isDownloading) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(download.status, color = HarmonixColors.White70, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${(download.progress * 100).toInt()}%", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { download.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = HarmonixColors.Accent,
                    trackColor = HarmonixColors.White40.copy(alpha = 0.1f),
                )
                Spacer(Modifier.height(18.dp))
            } else if (download.status.isNotEmpty() && download.status != "Ready to download") {
                Text(
                    download.status,
                    color = if (download.isCompleted) HarmonixColors.Accent else HarmonixColors.Amber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            // Actions.
            when {
                download.isCompleted -> {
                    ActionButton("Done", HarmonixColors.Accent, Modifier.fillMaxWidth()) { vm.dismiss() }
                }
                !download.isDownloading -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clickable { vm.skip() }
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Later", color = HarmonixColors.White70, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
                        ActionButton("Update Now", HarmonixColors.Accent, Modifier.weight(2f), icon = Icons.Rounded.Download) { vm.startDownload() }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionChip(text: String, bg: Color, fg: Color, border: Color?) {
    Box(
        Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(6.dp)) else Modifier)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) { Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun ActionButton(label: String, color: Color, modifier: Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier
            .background(color, RoundedCornerShape(30.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = Color.Black, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(label, color = Color.Black, fontWeight = FontWeight.Black, fontSize = 14.sp)
    }
}

@Composable
private fun UpdateTab(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onTap: () -> Unit) {
    Row(
        modifier
            .background(if (selected) HarmonixColors.SurfaceAlt else Color.Transparent, RoundedCornerShape(9.dp))
            .clickable(onClick = onTap)
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) HarmonixColors.Accent else HarmonixColors.White40, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = if (selected) HarmonixColors.White else HarmonixColors.White40, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PatchesView(highlights: List<PatchHighlight>) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(HarmonixColors.SurfaceObsidian, RoundedCornerShape(14.dp))
            .border(1.dp, HarmonixColors.White40.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        highlights.forEach { item ->
            val isPatch = item.category == "patch"
            val isPerf = item.category == "performance"
            val badgeColor = if (isPatch) HarmonixColors.Cyan else if (isPerf) HarmonixColors.Amber else HarmonixColors.Accent
            val badgeLabel = if (isPatch) "PATCH / FIX" else if (isPerf) "PERF" else "FEATURE"
            val icon = if (isPatch) Icons.Rounded.BuildCircle else if (isPerf) Icons.Rounded.Bolt else Icons.Rounded.AutoAwesome
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(HarmonixColors.Surface, RoundedCornerShape(10.dp))
                    .border(1.dp, badgeColor.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    Modifier
                        .background(badgeColor.copy(alpha = 0.15f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = badgeColor, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(badgeLabel, color = badgeColor, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                }
                Spacer(Modifier.width(10.dp))
                Text(item.title, color = HarmonixColors.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RawNotesView(info: AppUpdateInfo) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(HarmonixColors.SurfaceObsidian, RoundedCornerShape(14.dp))
            .border(1.dp, HarmonixColors.White40.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            info.releaseNotes.ifEmpty { "• New improvements and bug fixes." },
            color = HarmonixColors.White70,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}
