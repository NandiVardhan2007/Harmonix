package com.nandu.harmonix.ui.importer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Universal Smart Importer for Spotify, YouTube Music, and bulk text/CSV/M3U. Direct port of
 * `unified_import_sheet.dart`: two tabs (Universal Link / CSV·Text), auto-detected platform
 * pills, a Spotify-API-key expander for 200+ song link imports, and a batched matcher with a
 * progress bar. Orchestration lives in [ImportViewModel]; text fields are local state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedImportSheet(
    onDismiss: () -> Unit,
    vm: ImportViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var url by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var playlistName by remember { mutableStateOf("Imported Playlist") }
    var pickedFileName by remember { mutableStateOf<String?>(null) }
    var showKeyDialog by remember { mutableStateOf(false) }

    // On open, pre-fill URL from clipboard if it's a supported link.
    LaunchedEffect(Unit) {
        val clip = clipboard.getText()?.text?.trim().orEmpty()
        if (clip.isNotEmpty() && isLinkLike(clip)) {
            url = clip
            vm.onUrlChanged(clip)
        }
    }

    // Close + toast when an import finishes.
    LaunchedEffect(state.doneMessage) {
        state.doneMessage?.let {
            vm.consumeDone()
            onDismiss()
            snackbar(it)
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val name = queryFileName(context, uri)
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                pickedFileName = name
                text = content
                vm.onTextChanged(content)
                name?.substringBeforeLast('.')?.replace(Regex("[-_]"), " ")?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    playlistName = it
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = HarmonixColors.SurfaceJet,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            // Header.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .background(HarmonixColors.Accent.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.SwapHoriz, null, tint = HarmonixColors.Accent, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Universal Playlist Importer", color = HarmonixColors.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Import any Spotify/YouTube link or 200+ songs via CSV/Text", color = HarmonixColors.Subtle, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(16.dp))

            // Mode tabs.
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(HarmonixColors.SurfaceAlt, RoundedCornerShape(12.dp))
                    .border(1.dp, HarmonixColors.White40.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TabButton("Universal Link", Icons.Rounded.Link, state.mode == ImportMode.LINK, Modifier.weight(1f), !state.isImporting) { vm.setMode(ImportMode.LINK) }
                TabButton("CSV / Text (200+ Songs)", Icons.Rounded.Description, state.mode == ImportMode.TEXT_FILE, Modifier.weight(1f), !state.isImporting) { vm.setMode(ImportMode.TEXT_FILE) }
            }
            Spacer(Modifier.height(16.dp))

            if (state.mode == ImportMode.LINK) {
                // Platform pills.
                Row {
                    PlatformPill("Spotify", Icons.Rounded.MusicNote, HarmonixColors.Accent, state.platform == DetectedPlatform.SPOTIFY, state.platform == DetectedPlatform.YOUTUBE)
                    Spacer(Modifier.width(8.dp))
                    PlatformPill("YouTube Music", Icons.Rounded.PlayCircle, HarmonixColors.BrandYouTube, state.platform == DetectedPlatform.YOUTUBE, state.platform == DetectedPlatform.SPOTIFY)
                }
                Spacer(Modifier.height(14.dp))

                val borderColor by animateColorAsState(
                    when (state.platform) {
                        DetectedPlatform.SPOTIFY -> HarmonixColors.Accent.copy(alpha = 0.6f)
                        DetectedPlatform.YOUTUBE -> HarmonixColors.BrandYouTube.copy(alpha = 0.6f)
                        else -> HarmonixColors.White40.copy(alpha = 0.12f)
                    },
                    label = "urlBorder",
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; vm.onUrlChanged(it) },
                    enabled = !state.isImporting,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Paste any Spotify or YouTube playlist link...", color = HarmonixColors.Faint, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Link, null, tint = if (state.platform == DetectedPlatform.SPOTIFY) HarmonixColors.Accent else if (state.platform == DetectedPlatform.YOUTUBE) HarmonixColors.BrandYouTube else HarmonixColors.Subtle) },
                    trailingIcon = {
                        if (url.isNotEmpty()) {
                            Icon(Icons.Rounded.Close, "Clear", tint = HarmonixColors.Subtle, modifier = Modifier.size(18.dp).clickable { url = ""; vm.onUrlChanged("") })
                        } else {
                            Icon(Icons.Rounded.ContentPaste, "Paste", tint = HarmonixColors.Accent, modifier = Modifier.size(18.dp).clickable {
                                clipboard.getText()?.text?.trim()?.let { if (it.isNotEmpty()) { url = it; vm.onUrlChanged(it) } }
                            })
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(borderColor),
                )
                Spacer(Modifier.height(10.dp))

                // Spotify API key expander.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (state.hasSpotifyKeys) HarmonixColors.Accent.copy(alpha = 0.1f) else HarmonixColors.White40.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
                        .border(1.dp, if (state.hasSpotifyKeys) HarmonixColors.Accent.copy(alpha = 0.3f) else HarmonixColors.White40.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .clickable(enabled = !state.isImporting) { showKeyDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (state.hasSpotifyKeys) Icons.Rounded.Verified else Icons.Rounded.Key, null, tint = if (state.hasSpotifyKeys) HarmonixColors.Accent else HarmonixColors.Subtle, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.hasSpotifyKeys) "Spotify API Active • Unlimited 200+ song link imports"
                        else "Importing 200+ songs from link? Tap to enter free Spotify API key",
                        color = if (state.hasSpotifyKeys) HarmonixColors.White else HarmonixColors.Subtle,
                        fontSize = 11.sp,
                        fontWeight = if (state.hasSpotifyKeys) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                // File picker + detected count.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .weight(1f)
                            .background(HarmonixColors.Accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                            .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .clickable(enabled = !state.isImporting) { filePicker.launch("*/*") }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, tint = HarmonixColors.Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(pickedFileName ?: "Pick .CSV / .TXT / .M3U", color = HarmonixColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (state.detectedFileTrackCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Row(
                            Modifier
                                .background(HarmonixColors.White40.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, null, tint = HarmonixColors.Accent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("${state.detectedFileTrackCount} Songs", color = HarmonixColors.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    enabled = !state.isImporting,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Playlist Name", color = HarmonixColors.Subtle, fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = HarmonixColors.Subtle) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(HarmonixColors.White40.copy(alpha = 0.12f)),
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; vm.onTextChanged(it) },
                    enabled = !state.isImporting,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
                    placeholder = { Text("Paste Exportify CSV, list of songs (Song - Artist), or M3U content here...", color = HarmonixColors.Faint, fontSize = 11.sp) },
                    textStyle = androidx.compose.ui.text.TextStyle(color = HarmonixColors.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(HarmonixColors.White40.copy(alpha = 0.12f)),
                )
            }

            // Progress + status.
            AnimatedVisibility(state.isImporting) {
                Column {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).background(HarmonixColors.White40.copy(alpha = 0.1f), RoundedCornerShape(6.dp)),
                        color = HarmonixColors.Accent,
                        trackColor = Color.Transparent,
                    )
                }
            }
            if (state.statusMessage.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(state.statusMessage, color = if (state.isImporting) HarmonixColors.Subtle else HarmonixColors.AccentBright, fontSize = 12.sp)
            }

            Spacer(Modifier.height(18.dp))

            // Action button.
            val youtubeMode = state.mode == ImportMode.LINK && state.platform == DetectedPlatform.YOUTUBE
            val btnColor = if (youtubeMode) HarmonixColors.BrandYouTube else HarmonixColors.Accent
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(if (state.isImporting) HarmonixColors.White40.copy(alpha = 0.12f) else btnColor, RoundedCornerShape(14.dp))
                    .clickable(enabled = !state.isImporting) {
                        if (state.mode == ImportMode.LINK) vm.importLink(url) else vm.importText(text, playlistName)
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HarmonixColors.White)
                    Spacer(Modifier.width(10.dp))
                    Text("Importing & Matching Tracks...", color = HarmonixColors.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                } else {
                    Icon(Icons.Rounded.Download, null, tint = HarmonixColors.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(actionLabel(state), color = HarmonixColors.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    if (showKeyDialog) {
        SpotifyKeyDialog(
            onDismiss = { showKeyDialog = false },
            onSave = { id, sec ->
                vm.saveSpotifyCredentials(id, sec)
                showKeyDialog = false
                snackbar("Spotify API credentials saved! Ready for 200+ song link imports.")
            },
        )
    }
}

private fun actionLabel(state: ImportUiState): String = when {
    state.mode == ImportMode.LINK -> when (state.platform) {
        DetectedPlatform.SPOTIFY -> "Import Spotify Playlist"
        DetectedPlatform.YOUTUBE -> "Import YouTube Playlist"
        else -> "Import Playlist"
    }
    state.detectedFileTrackCount > 0 -> "Import All ${state.detectedFileTrackCount} Songs"
    else -> "Import Tracklist"
}

private fun isLinkLike(text: String): Boolean =
    text.contains("spotify", true) || text.contains("youtube", true) || text.contains("youtu.be", true)

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()
}

@Composable
private fun fieldColors(border: Color) = TextFieldDefaults.colors(
    focusedContainerColor = HarmonixColors.SurfaceAlt,
    unfocusedContainerColor = HarmonixColors.SurfaceAlt,
    disabledContainerColor = HarmonixColors.SurfaceAlt,
    focusedTextColor = HarmonixColors.White,
    unfocusedTextColor = HarmonixColors.White,
    cursorColor = HarmonixColors.Accent,
    focusedIndicatorColor = border,
    unfocusedIndicatorColor = border,
    disabledIndicatorColor = border,
)

@Composable
private fun TabButton(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, enabled: Boolean, onTap: () -> Unit) {
    Row(
        modifier
            .background(if (selected) HarmonixColors.Accent.copy(alpha = 0.2f) else Color.Transparent, RoundedCornerShape(10.dp))
            .border(1.dp, if (selected) HarmonixColors.Accent.copy(alpha = 0.4f) else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onTap)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) HarmonixColors.Accent else HarmonixColors.Subtle, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (selected) HarmonixColors.White else HarmonixColors.Subtle, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PlatformPill(label: String, icon: ImageVector, activeColor: Color, isActive: Boolean, isDimmed: Boolean) {
    Row(
        Modifier
            .background(
                when {
                    isActive -> activeColor.copy(alpha = 0.18f)
                    isDimmed -> HarmonixColors.White40.copy(alpha = 0.02f)
                    else -> HarmonixColors.White40.copy(alpha = 0.05f)
                },
                CircleShape,
            )
            .border(1.dp, if (isActive) activeColor.copy(alpha = 0.5f) else HarmonixColors.White40.copy(alpha = 0.1f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (isActive) activeColor else if (isDimmed) HarmonixColors.Faint else HarmonixColors.Subtle, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = if (isActive) HarmonixColors.White else if (isDimmed) HarmonixColors.Faint else HarmonixColors.Subtle, fontSize = 11.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium)
    }
}
