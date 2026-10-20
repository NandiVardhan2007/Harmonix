package com.nandu.harmonix.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.PhonelinkRing
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TextFormat
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.downloads.DownloadViewModel
import com.nandu.harmonix.ui.importer.UnifiedImportSheet
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.local.LocalMusicViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.ui.update.UpdateDialog
import com.nandu.harmonix.ui.update.UpdateViewModel

/**
 * Account & Settings. Direct port of `settings_screen.dart`, adapted for native Android:
 * profile hero + stats, Streaming & Audio Engine, Downloads & Offline Storage, Universal
 * Importer & Backup, and About. Onboarding was removed per the migration brief, so the
 * "Replay Welcome Tour" row and the hostile `exit(0)` row are dropped. Triggers the Stage-8
 * UnifiedImportSheet, UpdateDialog and the Backup sheet built here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenStats: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onOpenFmRadio: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    onOpenDonate: () -> Unit = {},
    settingsVm: SettingsViewModel = hiltViewModel(),
    playerVm: PlayerViewModel = hiltViewModel(),
    libraryVm: LibraryViewModel = hiltViewModel(),
    downloadVm: DownloadViewModel = hiltViewModel(),
    localVm: LocalMusicViewModel = hiltViewModel(),
    backupVm: BackupViewModel = hiltViewModel(),
    updateVm: UpdateViewModel = hiltViewModel(),
    authVm: com.nandu.harmonix.ui.auth.AuthViewModel = hiltViewModel(),
) {
    val settings by settingsVm.state.collectAsStateWithLifecycle()
    val session by authVm.session.collectAsStateWithLifecycle()
    val player by playerVm.state.collectAsStateWithLifecycle()
    val liked by libraryVm.liked.collectAsStateWithLifecycle()
    val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
    val localTracks by localVm.tracks.collectAsStateWithLifecycle()
    val localScanning by localVm.isScanning.collectAsStateWithLifecycle()
    val pendingUpdate by updateVm.available.collectAsStateWithLifecycle()
    val checkingUpdate by updateVm.checking.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current

    var showImport by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showAccentDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showBackup by remember { mutableStateOf(false) }
    var showSignOut by remember { mutableStateOf(false) }
    var showLinkedDevices by remember { mutableStateOf(false) }
    var showDeleteAccount by remember { mutableStateOf(false) }
    var showEditName by remember { mutableStateOf(false) }
    var deletingAccount by remember { mutableStateOf(false) }
    var showListenBrainzDialog by remember { mutableStateOf(false) }
    var showLastFmDialog by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = remember {
        listOf("All", "Appearance", "Audio", "Downloads", "AI & Scrobble", "Backup", "About", "Account")
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    // System folder picker for the download location. On pick we persist read/write access
    // across reboots and store the tree URI as the custom download path.
    val folderPicker = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            settingsVm.setCustomDownloadPath(uri.toString())
            snackbar("Downloads will save to ${downloadLocationLabel(uri.toString())}")
        }
    }

    val totalSongs = downloads.size
    val totalBytes = downloadVm.totalSizeBytes
    val displayName = settings.userName.ifEmpty { "Harmonix Listener" }
    val userInitial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "H"
    val userEmail = session?.email.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        // Top bar.
        item {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack, "Back",
                        tint = HarmonixColors.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text("Account & Settings", color = HarmonixColors.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
            }
            Spacer(Modifier.size(8.dp))
        }

        // Profile hero.
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(HarmonixColors.Surface)
                    .border(1.dp, HarmonixColors.White40.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(HarmonixColors.SurfaceHi)
                            .border(2.dp, HarmonixColors.Accent.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(userInitial, color = HarmonixColors.White, fontSize = 24.sp, fontWeight = FontWeight.Black) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displayName, color = HarmonixColors.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.Verified, null, tint = HarmonixColors.Accent, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { showEditName = true },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Edit, "Edit name", tint = HarmonixColors.Subtle, modifier = Modifier.size(16.dp)) }
                        }
                        Spacer(Modifier.size(6.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(HarmonixColors.White40.copy(alpha = 0.06f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) { Text(settings.userCountry.ifEmpty { "India" }, color = HarmonixColors.Subtle, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp) }
                        if (userEmail.isNotEmpty()) {
                            Spacer(Modifier.size(5.dp))
                            Text(userEmail, color = HarmonixColors.Faint, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.size(16.dp))
                HorizontalDivider(color = HarmonixColors.White40.copy(alpha = 0.06f))
                Spacer(Modifier.size(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    AccountStat("Liked Songs", "${liked.size}", Icons.Rounded.Favorite, Color(0xFFFF4B72))
                    AccountStat("Downloads", "$totalSongs", Icons.Rounded.DownloadDone, HarmonixColors.Accent)
                    AccountStat("Storage", formatBytes(totalBytes), Icons.Rounded.CloudDone, HarmonixColors.Cyan)
                }
            }
            Spacer(Modifier.size(24.dp))
        }

        // Settings search — filters the sections below by name/keyword.
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = { Text("Search settings") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = HarmonixColors.White,
                    unfocusedTextColor = HarmonixColors.White,
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.Border,
                    cursorColor = HarmonixColors.Accent,
                    focusedLeadingIconColor = HarmonixColors.Subtle,
                    unfocusedLeadingIconColor = HarmonixColors.Subtle,
                    focusedPlaceholderColor = HarmonixColors.Faint,
                    unfocusedPlaceholderColor = HarmonixColors.Faint,
                ),
            )
        }

        // Category Filter Chips
        item {
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories.size) { idx ->
                    val cat = categories[idx]
                    val isSelected = selectedCategory == cat && searchQuery.isBlank()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) HarmonixColors.Accent
                                else HarmonixColors.Surface
                            )
                            .border(
                                1.dp,
                                if (isSelected) HarmonixColors.Accent
                                else HarmonixColors.White40.copy(alpha = 0.12f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                selectedCategory = cat
                                searchQuery = ""
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = cat,
                            color = if (isSelected) HarmonixColors.White else HarmonixColors.Subtle,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // Appearance & Customization.
        if ((selectedCategory == "All" || selectedCategory == "Appearance") && settingsSectionVisible(searchQuery, "Appearance & Interface", "font", "typography", "theme", "accent", "color", "look", "interface", "style")) {
        item { SectionHeader("Appearance & Customization") }
        item {
            SettingsCard {
                RowScaffold(
                    icon = Icons.Rounded.TextFormat,
                    title = "Font Style",
                    subtitle = fontLabel(settings.fontStyle),
                    trailing = {
                        Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(22.dp))
                    },
                    onClick = { showFontDialog = true },
                )
                RowDivider()
                RowScaffold(
                    icon = Icons.Rounded.Palette,
                    title = "Accent Theme Color",
                    subtitle = accentLabel(settings.appAccentIndex),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(com.nandu.harmonix.ui.theme.accentFor(settings.appAccentIndex))
                                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(22.dp))
                        }
                    },
                    onClick = { showAccentDialog = true },
                )
            }
            Spacer(Modifier.size(20.dp))
        }
        }

        // Streaming & Audio Engine.
        if ((selectedCategory == "All" || selectedCategory == "Audio") && settingsSectionVisible(searchQuery, "Streaming & Audio Engine", "quality", "equalizer", "gapless", "data saver", "autoplay", "shuffle", "audio", "canvas", "crossfade", "normalization")) {
        item { SectionHeader("Streaming & Audio Engine") }
        item {
            SettingsCard {
                MenuRow(
                    Icons.Rounded.GraphicEq, "Streaming Quality",
                    "${settings.streamingQuality} kbps (${qualityLabel(settings.streamingQuality)})",
                    options = QUALITY_OPTIONS, selected = settings.streamingQuality,
                ) { settingsVm.setStreamingQuality(it) }
                RowDivider()
                SwitchRow(
                    Icons.AutoMirrored.Rounded.VolumeUp, "Audio Normalization",
                    "Set the same volume level for all songs",
                    settings.audioNormalization,
                ) { settingsVm.setAudioNormalization(it) }
                RowDivider()
                MenuRow(
                    Icons.Rounded.Sync, "Crossfade Duration",
                    if (settings.crossfadeDuration == 0) "Off" else "${settings.crossfadeDuration} seconds",
                    options = listOf(0 to "Off", 2 to "2 seconds", 3 to "3 seconds", 5 to "5 seconds", 8 to "8 seconds", 12 to "12 seconds"),
                    selected = settings.crossfadeDuration,
                ) {
                    settingsVm.setCrossfadeDuration(it)
                    playerVm.setCrossfadeSeconds(it)
                }
                RowDivider()
                SwitchRow(
                    Icons.Rounded.PlayCircle, "Spotify Canvas Video Loops",
                    "Display looping visualizer videos behind Now Playing controls",
                    settings.canvasOn,
                ) { settingsVm.setCanvas(it) }
                RowDivider()
                NavRow(Icons.Rounded.Tune, "Studio Parametric Equalizer", "Multi-band frequency curves, bass boost & rotary dials", onClick = onOpenEqualizer)
                RowDivider()
                NavRow(Icons.Rounded.BarChart, "Your Listening Stats", "Most-played songs & artists — counted on-device, never uploaded", onClick = onOpenStats)
                RowDivider()
                NavRow(Icons.Rounded.Radio, "Offline FM Radio", "Over-the-air RF broadcast receiver • 0 internet or data used", onClick = onOpenFmRadio)
                RowDivider()
                SwitchRow(Icons.Rounded.Sync, "Gapless Preloading", "Pre-buffers the next track for instantaneous transitions", settings.gaplessPlayback) { settingsVm.setGaplessPlayback(it) }
                RowDivider()
                SwitchRow(Icons.Rounded.DataSaverOn, "Data Saver", "Streams a lower bitrate to use less mobile data", settings.dataSaverMode) { settingsVm.setDataSaverMode(it) }
                RowDivider()
                SwitchRow(Icons.Rounded.AutoMode, "Smart Infinite Autoplay", "Auto-queues recommendations when your queue ends", player.isAutoplayEnabled) { playerVm.setAutoplayEnabled(it) }
                RowDivider()
                SwitchRow(Icons.Rounded.Vibration, "Shake to Shuffle", "Give your phone a shake to toggle shuffle", settings.shakeToShuffle) { settingsVm.setShakeToShuffle(it) }
            }
            Spacer(Modifier.size(20.dp))
        }

        }
        // AI Intelligence & BYOK
        if ((selectedCategory == "All" || selectedCategory == "AI & Scrobble") && settingsSectionVisible(searchQuery, "AI Intelligence & BYOK", "ai", "groq", "openrouter", "nvidia", "nim", "key", "model", "playlist")) {
        item { SectionHeader("AI Intelligence & BYOK") }
        item {
            SettingsCard {
                NavRow(
                    Icons.Rounded.AutoAwesome,
                    "AI Providers & API Keys",
                    "Configure Groq, OpenRouter, NVIDIA NIM, or Custom endpoints for AI Playlists & Song Insights",
                    onClick = onOpenAiSettings,
                )
            }
            Spacer(Modifier.size(20.dp))
        }
        }

        // Scrobbling & Tracking (ListenBrainz & Last.fm)
        if ((selectedCategory == "All" || selectedCategory == "AI & Scrobble") && settingsSectionVisible(searchQuery, "Scrobbling & Tracking", "scrobble", "lastfm", "last.fm", "listenbrainz", "tracking")) {
        item { SectionHeader("Scrobbling & Tracking") }
        item {
            SettingsCard {
                SwitchRow(
                    Icons.Rounded.CloudDone,
                    "Scrobble Played Tracks",
                    "Automatically log played songs to ListenBrainz & Last.fm",
                    settings.scrobblingEnabled,
                ) { settingsVm.setScrobblingEnabled(it) }
                if (settings.scrobblingEnabled) {
                    RowDivider()
                    NavRow(
                        Icons.Rounded.Edit,
                        "ListenBrainz User Token",
                        if (settings.listenBrainzToken.isEmpty()) "Tap to set ListenBrainz API token" else "Token configured (••••••••)",
                    ) { showListenBrainzDialog = true }
                    RowDivider()
                    NavRow(
                        Icons.Rounded.Edit,
                        "Last.fm Session Key",
                        if (settings.lastFmSession.isEmpty()) "Tap to set Last.fm 32-char session key" else "Session key configured (••••••••)",
                    ) { showLastFmDialog = true }
                }
            }
            Spacer(Modifier.size(20.dp))
        }
        }
        // Downloads & Offline Storage.
        if ((selectedCategory == "All" || selectedCategory == "Downloads") && settingsSectionVisible(searchQuery, "Downloads & Offline Storage", "download", "offline", "storage", "wifi", "cache", "scan", "location")) {
        item { SectionHeader("Downloads & Offline Storage") }
        item {
            SettingsCard {
                MenuRow(
                    Icons.Rounded.HighQuality, "Download Audio Quality",
                    "${settings.downloadQuality} kbps (${qualityLabel(settings.downloadQuality)})",
                    options = QUALITY_OPTIONS, selected = settings.downloadQuality,
                ) { settingsVm.setDownloadQuality(it) }
                RowDivider()
                ActionRow(
                    Icons.Rounded.FolderOpen, "Download Location",
                    downloadLocationLabel(settings.customDownloadPath),
                    actionLabel = "Change",
                    actionColor = HarmonixColors.Accent,
                ) {
                    folderPicker.launch(null)
                }
                if (settings.customDownloadPath.isNotBlank()) {
                    RowDivider()
                    ActionRow(
                        Icons.Rounded.RestartAlt, "Reset Download Location",
                        "Save downloads to the default Music/Harmonix folder",
                        actionLabel = "Reset",
                        actionColor = HarmonixColors.AccentBright,
                    ) {
                        settingsVm.setCustomDownloadPath("")
                        snackbar("Download location reset to default")
                    }
                }
                RowDivider()
                SwitchRow(Icons.Rounded.Wifi, "Auto-Download Liked Songs on Wi-Fi", "Automatically saves your liked songs for offline listening", settings.autoDownloadLikedOnWifi) { settingsVm.setAutoDownloadLikedOnWifi(it) }
                RowDivider()
                SwitchRow(Icons.Rounded.CloudOff, "Offline Mode", "Skip the network and play only downloaded songs", settings.offlineMode) { settingsVm.setOfflineMode(it) }
                RowDivider()
                ActionRow(
                    Icons.Rounded.Storage, "Offline Storage Used",
                    "$totalSongs songs (${formatBytes(totalBytes)})",
                    actionLabel = if (totalSongs > 0) "Clear" else null,
                    actionColor = HarmonixColors.AccentBright,
                ) {
                    downloadVm.clearAll()
                    snackbar("All downloads cleared")
                }
                RowDivider()
                ActionRow(
                    Icons.Rounded.PhonelinkRing, "Device Music Scanner",
                    "${localTracks.size} local device songs discovered",
                    actionLabel = if (localScanning) null else "Rescan",
                    actionColor = HarmonixColors.Accent,
                    trailingBusy = localScanning,
                ) {
                    localVm.scan()
                    snackbar("Scanning device for music…")
                }
                RowDivider()
                ActionRow(
                    Icons.Rounded.CleaningServices, "Clear Cache",
                    "Frees streamed artwork & browse data — downloads & library are kept",
                    actionLabel = "Clear",
                    actionColor = HarmonixColors.AccentBright,
                ) {
                    settingsVm.clearCache { snackbar("Cache cleared") }
                }
            }
            Spacer(Modifier.size(20.dp))
        }

        }
        // Universal Importer & Backup.
        if ((selectedCategory == "All" || selectedCategory == "Backup") && settingsSectionVisible(searchQuery, "Universal Importer & Backup", "import", "backup", "restore", "spotify", "youtube", "playlist", "export")) {
        item { SectionHeader("Universal Importer & Backup") }
        item {
            SettingsCard {
                NavRow(Icons.Rounded.SwapHoriz, "Universal Playlist Importer", "Auto-detects Spotify & YouTube Music playlist links") { showImport = true }
                RowDivider()
                NavRow(Icons.Rounded.Backup, "Backup & Restore Library", "Export/Import playlists, history & favorites to JSON or M3U") { showBackup = true }
            }
            Spacer(Modifier.size(20.dp))
        }

        }
        // About.
        if ((selectedCategory == "All" || selectedCategory == "About") && settingsSectionVisible(searchQuery, "About & Community", "about", "version", "update", "privacy", "terms", "licenses", "community", "github")) {
        item { SectionHeader("About & Community") }
        item {
            SettingsCard {
                NavRow(
                    if (checkingUpdate) null else Icons.Rounded.SystemUpdateAlt,
                    "Check for Updates",
                    "Check GitHub releases for the latest app features & fixes",
                    trailingBusy = checkingUpdate,
                ) {
                    updateVm.check(manual = true) { info ->
                        when {
                            info == null -> snackbar("Unable to check for updates. Check your connection.")
                            !info.hasUpdate -> snackbar("Harmonix v${info.currentVersion} is up to date!")
                            else -> {} // dialog shown via pendingUpdate
                        }
                    }
                }
                RowDivider()
                ActionRow(Icons.Rounded.Info, "Harmonix Music", "320kbps HD Audio & Real-Time Synced Lyrics Engine", actionLabel = "v${BuildConfig.VERSION_NAME}", actionColor = HarmonixColors.Faint) {}
                RowDivider()
                NavRow(
                    Icons.Rounded.AutoAwesome,
                    "What's New in this Version",
                    "Release notes, added features & improvements in v${BuildConfig.VERSION_NAME}",
                    onClick = onOpenWhatsNew,
                )
                RowDivider()
                NavRow(
                    Icons.Rounded.Favorite,
                    "Buy Me a Coffee / Support via UPI",
                    "Keep Harmonix open-source, ad-free & privacy-respecting",
                    onClick = onOpenDonate,
                )
                RowDivider()
                NavRow(Icons.Rounded.Shield, "Privacy Policy", "Zero telemetry, local storage only", onClick = onOpenPrivacy)
                RowDivider()
                NavRow(Icons.Rounded.Description, "Terms of Use", "Personal use, content ownership & GPLv3 license", onClick = onOpenTerms)
                RowDivider()
                NavRow(Icons.Rounded.Code, "Open-Source Licenses", "The libraries that power Harmonix", onClick = onOpenLicenses)
                RowDivider()
                NavRow(
                    Icons.Rounded.BugReport,
                    "Help, Feedback & Bug Report",
                    "Send bug reports or improvement ideas with screenshot directly via Brevo",
                    onClick = onOpenFeedback,
                )
            }
            Spacer(Modifier.size(20.dp))
        }

        }
        // Account.
        if ((selectedCategory == "All" || selectedCategory == "Account") && settingsSectionVisible(searchQuery, "Account", "account", "sign out", "logout", "delete", "device", "desktop", "linked")) {
        item { SectionHeader("Account") }
        item {
            SettingsCard {
                if (session != null) {
                    NavRow(
                        Icons.Rounded.Devices,
                        "Linked Devices",
                        "Link Harmonix Desktop via pairing code or QR code",
                    ) { showLinkedDevices = true }
                    RowDivider()
                }
                ActionRow(
                    Icons.AutoMirrored.Rounded.Logout, "Sign Out",
                    if (userEmail.isNotEmpty()) "Signed in as $userEmail" else "Sign out of your Harmonix account",
                    actionLabel = "Sign Out",
                    actionColor = HarmonixColors.AccentBright,
                ) { showSignOut = true }
                RowDivider()
                ActionRow(
                    Icons.Rounded.DeleteForever, "Delete Account",
                    "Permanently erase your account and all cloud data",
                    actionLabel = if (deletingAccount) null else "Delete",
                    actionColor = HarmonixColors.AccentBright,
                    trailingBusy = deletingAccount,
                ) { showDeleteAccount = true }
            }
            Spacer(Modifier.size(100.dp))
        }
        }
    }

    if (showImport) UnifiedImportSheet(onDismiss = { showImport = false })
    if (showBackup) BackupSheet(onDismiss = { showBackup = false }, liked = liked, backupVm = backupVm, snackbar = snackbar)
    pendingUpdate?.let { UpdateDialog(info = it, vm = updateVm) }

    if (showEditName) {
        var name by remember { mutableStateOf(settings.userName) }
        AlertDialog(
            onDismissRequest = { showEditName = false },
            containerColor = HarmonixColors.SurfaceAlt,
            titleContentColor = HarmonixColors.White,
            textContentColor = HarmonixColors.Subtle,
            title = { Text("Edit profile name", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    placeholder = { Text("Your name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = HarmonixColors.White,
                        unfocusedTextColor = HarmonixColors.White,
                        cursorColor = HarmonixColors.Accent,
                        focusedBorderColor = HarmonixColors.Accent,
                        unfocusedBorderColor = HarmonixColors.White40.copy(alpha = 0.2f),
                    ),
                )
            },
            confirmButton = {
                val trimmed = name.trim()
                TextButton(
                    onClick = {
                        showEditName = false
                        settingsVm.setUserName(trimmed)
                        snackbar("Profile name updated")
                    },
                    enabled = trimmed.isNotEmpty() && trimmed != settings.userName,
                ) {
                    Text("Save", color = HarmonixColors.AccentBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditName = false }) {
                    Text("Cancel", color = HarmonixColors.Subtle, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    if (showSignOut) {
        AlertDialog(
            onDismissRequest = { showSignOut = false },
            containerColor = HarmonixColors.SurfaceAlt,
            titleContentColor = HarmonixColors.White,
            textContentColor = HarmonixColors.Subtle,
            title = { Text("Sign out?", fontWeight = FontWeight.Bold) },
            text = { Text("Your downloads, playlists, and liked songs stay on this device — nothing is deleted. You'll need to sign in again to keep using Harmonix.") },
            confirmButton = {
                Text(
                    "Sign Out",
                    color = HarmonixColors.AccentBright,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showSignOut = false; authVm.signOut() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            },
            dismissButton = {
                Text(
                    "Cancel",
                    color = HarmonixColors.Subtle,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showSignOut = false }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            },
        )
    }

    if (showLinkedDevices) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            authVm.loadSessions()
        }
        var pairingCode by remember { mutableStateOf("") }
        var linking by remember { mutableStateOf(false) }
        var revokingSessionId by remember { mutableStateOf<String?>(null) }
        val sessions by authVm.activeSessions.collectAsStateWithLifecycle()
        val loadingSessions by authVm.loadingSessions.collectAsStateWithLifecycle()

        AlertDialog(
            onDismissRequest = { if (!linking && revokingSessionId == null) showLinkedDevices = false },
            containerColor = HarmonixColors.SurfaceAlt,
            titleContentColor = HarmonixColors.White,
            textContentColor = HarmonixColors.Subtle,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Devices, null, tint = HarmonixColors.Accent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Linked Devices & Sessions", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            },
            text = {
                Column(modifier = Modifier.heightIn(max = 460.dp)) {
                    Text(
                        "Manage your active Harmonix sessions across Desktop and Mobile, or link a new Harmonix Desktop instance.",
                        fontSize = 12.sp,
                        color = HarmonixColors.Subtle,
                        lineHeight = 16.sp,
                    )
                    Spacer(Modifier.height(14.dp))

                    // Active Sessions Section
                    Text("ACTIVE SESSIONS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HarmonixColors.AccentBright, letterSpacing = 0.5.sp)
                    Spacer(Modifier.height(8.dp))

                    if (loadingSessions && sessions.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = HarmonixColors.Accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Loading active sessions…", fontSize = 12.sp, color = HarmonixColors.Subtle)
                        }
                    } else if (sessions.isEmpty()) {
                        Text("No other active sessions detected.", fontSize = 12.sp, color = HarmonixColors.Subtle, modifier = Modifier.padding(vertical = 4.dp))
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                            items(sessions.size) { i ->
                                val sess = sessions[i]
                                val isDesktop = sess.platform.lowercase() in listOf("desktop", "windows", "mac", "linux")
                                val isCur = sess.isCurrent || (sess.platform == "android" && sess.deviceName.contains(android.os.Build.MODEL, ignoreCase = true))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp)
                                        .background(HarmonixColors.Surface, RoundedCornerShape(10.dp))
                                        .border(1.dp, if (isCur) HarmonixColors.Accent.copy(alpha = 0.35f) else HarmonixColors.White40.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            if (isDesktop) Icons.Rounded.Devices else Icons.Rounded.Smartphone,
                                            null,
                                            tint = if (isCur) HarmonixColors.Accent else HarmonixColors.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    sess.deviceName,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = HarmonixColors.White
                                                )
                                                if (isCur) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        "• This Device",
                                                        fontSize = 10.sp,
                                                        color = HarmonixColors.AccentBright,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            Text(
                                                "${sess.platform.replaceFirstChar { it.uppercase() }} • v${sess.clientVersion} • ${sess.ip}",
                                                fontSize = 10.sp,
                                                color = HarmonixColors.Subtle
                                            )
                                        }
                                    }

                                    if (!isCur) {
                                        val isThisRevoking = revokingSessionId == sess.sessionId
                                        TextButton(
                                            onClick = {
                                                revokingSessionId = sess.sessionId
                                                authVm.revokeSession(sess.sessionId) { success, msg ->
                                                    revokingSessionId = null
                                                    snackbar(msg)
                                                }
                                            },
                                            enabled = !isThisRevoking,
                                        ) {
                                            if (isThisRevoking) {
                                                CircularProgressIndicator(modifier = Modifier.size(12.dp), color = HarmonixColors.Accent, strokeWidth = 1.5.dp)
                                            } else {
                                                Text("Disconnect", color = HarmonixColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("LINK NEW DESKTOP", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HarmonixColors.AccentBright, letterSpacing = 0.5.sp)
                    Spacer(Modifier.height(8.dp))

                    // Scan QR Code Button (Native camera barcode scanner via Google Play services)
                    Button(
                        onClick = {
                            val scannerOptions = GmsBarcodeScannerOptions.Builder()
                                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                .enableAutoZoom()
                                .build()
                            val scanner = GmsBarcodeScanning.getClient(context, scannerOptions)
                            scanner.startScan()
                                .addOnSuccessListener { barcode ->
                                    val raw = barcode.rawValue ?: barcode.displayValue.orEmpty()
                                    if (raw.isNotBlank()) {
                                        linking = true
                                        authVm.linkDevice(raw) { success, msg ->
                                            linking = false
                                            snackbar(msg)
                                            if (success) {
                                                pairingCode = ""
                                            }
                                        }
                                    }
                                }
                                .addOnFailureListener { e ->
                                    snackbar("QR Scan failed: ${e.localizedMessage ?: "Unknown error"}")
                                }
                        },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HarmonixColors.Accent,
                            contentColor = HarmonixColors.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !linking,
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan QR Code", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan Desktop QR Code", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = HarmonixColors.White40.copy(alpha = 0.15f))
                        Text(
                            "  OR ENTER CODE  ",
                            fontSize = 10.sp,
                            color = HarmonixColors.Subtle,
                            fontWeight = FontWeight.SemiBold
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = HarmonixColors.White40.copy(alpha = 0.15f))
                    }
                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = pairingCode,
                        onValueChange = { pairingCode = it.take(120) },
                        singleLine = true,
                        placeholder = { Text("Code (e.g. HX-842-195) or QR payload", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = HarmonixColors.White,
                            unfocusedTextColor = HarmonixColors.White,
                            cursorColor = HarmonixColors.Accent,
                            focusedBorderColor = HarmonixColors.Accent,
                            unfocusedBorderColor = HarmonixColors.White40.copy(alpha = 0.2f),
                        ),
                    )
                }
            },
            confirmButton = {
                val clean = pairingCode.trim()
                TextButton(
                    onClick = {
                        linking = true
                        authVm.linkDevice(clean) { success, msg ->
                            linking = false
                            snackbar(msg)
                            if (success) {
                                pairingCode = ""
                            }
                        }
                    },
                    enabled = clean.isNotEmpty() && !linking,
                ) {
                    if (linking) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = HarmonixColors.Accent, strokeWidth = 2.dp)
                    } else {
                        Text("Link Device", color = HarmonixColors.AccentBright, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showLinkedDevices = false }, enabled = !linking && revokingSessionId == null) {
                    Text("Done", color = HarmonixColors.Subtle, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    if (showDeleteAccount) {
        AlertDialog(
            onDismissRequest = { showDeleteAccount = false },
            containerColor = HarmonixColors.SurfaceAlt,
            titleContentColor = HarmonixColors.White,
            textContentColor = HarmonixColors.Subtle,
            title = { Text("Delete account?", fontWeight = FontWeight.Bold) },
            text = { Text("This permanently erases your account and all cloud-synced data (liked songs, playlists, history). Downloads on this device are also removed. This cannot be undone.") },
            confirmButton = {
                Text(
                    "Delete Forever",
                    color = HarmonixColors.AccentBright,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            showDeleteAccount = false
                            deletingAccount = true
                            authVm.deleteAccount { success, message ->
                                deletingAccount = false
                                snackbar(message)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            },
            dismissButton = {
                Text(
                    "Cancel",
                    color = HarmonixColors.Subtle,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showDeleteAccount = false }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            },
        )
    }

    if (showFontDialog) {
        FontSelectorDialog(
            current = settings.fontStyle,
            onSelect = {
                settingsVm.setFontStyle(it)
                showFontDialog = false
            },
            onDismiss = { showFontDialog = false },
        )
    }

    if (showAccentDialog) {
        AccentSelectorDialog(
            current = settings.appAccentIndex,
            onSelect = {
                settingsVm.setAppAccentIndex(it)
                showAccentDialog = false
            },
            onDismiss = { showAccentDialog = false },
        )
    }

    if (showListenBrainzDialog) {
        var tokenInput by remember { mutableStateOf(settings.listenBrainzToken) }
        AlertDialog(
            onDismissRequest = { showListenBrainzDialog = false },
            containerColor = HarmonixColors.SurfaceAlt,
            title = { Text("ListenBrainz User Token", fontWeight = FontWeight.Bold, color = HarmonixColors.White) },
            text = {
                Column {
                    Text(
                        "Enter your ListenBrainz User Token to submit scrobbles. You can generate one from your ListenBrainz profile settings.",
                        color = HarmonixColors.Subtle,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it.trim() },
                        singleLine = true,
                        placeholder = { Text("API User Token") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = HarmonixColors.White,
                            unfocusedTextColor = HarmonixColors.White,
                            focusedBorderColor = HarmonixColors.Accent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showListenBrainzDialog = false
                        settingsVm.setListenBrainzToken(tokenInput)
                        snackbar(if (tokenInput.isEmpty()) "ListenBrainz token cleared" else "ListenBrainz token saved")
                    },
                ) {
                    Text("Save", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showListenBrainzDialog = false }) {
                    Text("Cancel", color = HarmonixColors.Subtle)
                }
            },
        )
    }

    if (showLastFmDialog) {
        var sessionInput by remember { mutableStateOf(settings.lastFmSession) }
        AlertDialog(
            onDismissRequest = { showLastFmDialog = false },
            containerColor = HarmonixColors.SurfaceAlt,
            title = { Text("Last.fm Session Key", fontWeight = FontWeight.Bold, color = HarmonixColors.White) },
            text = {
                Column {
                    Text(
                        "Enter your 32-character Last.fm session key (or username) to scrobble tracks automatically upon completion.",
                        color = HarmonixColors.Subtle,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = sessionInput,
                        onValueChange = { sessionInput = it.trim() },
                        singleLine = true,
                        placeholder = { Text("Session Key / Username") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = HarmonixColors.White,
                            unfocusedTextColor = HarmonixColors.White,
                            focusedBorderColor = HarmonixColors.Accent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLastFmDialog = false
                        settingsVm.setLastFmSession(sessionInput)
                        snackbar(if (sessionInput.isEmpty()) "Last.fm session cleared" else "Last.fm session saved")
                    },
                ) {
                    Text("Save", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLastFmDialog = false }) {
                    Text("Cancel", color = HarmonixColors.Subtle)
                }
            },
        )
    }
}

@Composable
private fun FontSelectorDialog(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
        titleContentColor = HarmonixColors.White,
        title = {
            Column {
                Text(
                    text = "Font Style",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = HarmonixColors.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Preview and choose your typography style",
                    color = HarmonixColors.Subtle,
                    fontSize = 13.sp,
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(FONT_OPTIONS.size) { i ->
                    val (key, label) = FONT_OPTIONS[i]
                    val isSelected = key.equals(current, ignoreCase = true)
                    val fontFam = com.nandu.harmonix.ui.theme.getFontFamilyPreview(key)

                    com.nandu.harmonix.ui.components.PressableScale(onTap = { onSelect(key) }, pressedScale = 0.98f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.sm))
                                .background(
                                    if (isSelected) HarmonixColors.Accent.copy(alpha = 0.15f)
                                    else HarmonixColors.SurfaceHi.copy(alpha = 0.6f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) HarmonixColors.Accent else HarmonixColors.Gray30,
                                    shape = RoundedCornerShape(AppRadius.sm),
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    fontFamily = fontFam,
                                    color = if (isSelected) HarmonixColors.Accent else HarmonixColors.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Harmonix • Premium Audio Experience",
                                    fontFamily = fontFam,
                                    color = if (isSelected) HarmonixColors.Accent.copy(alpha = 0.85f) else HarmonixColors.Subtle,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isSelected) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(HarmonixColors.Accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = HarmonixColors.Subtle, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun AccentSelectorDialog(
    current: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
        titleContentColor = HarmonixColors.White,
        title = {
            Column {
                Text(
                    text = "Accent Theme Color",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = HarmonixColors.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Choose your brand highlight color",
                    color = HarmonixColors.Subtle,
                    fontSize = 13.sp,
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ACCENT_OPTIONS.size) { i ->
                    val (index, label) = ACCENT_OPTIONS[i]
                    val isSelected = index == current
                    val accentColor = com.nandu.harmonix.ui.theme.accentFor(index)

                    com.nandu.harmonix.ui.components.PressableScale(onTap = { onSelect(index) }, pressedScale = 0.98f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.sm))
                                .background(
                                    if (isSelected) accentColor.copy(alpha = 0.15f)
                                    else HarmonixColors.SurfaceHi.copy(alpha = 0.6f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) accentColor else HarmonixColors.Gray30,
                                    shape = RoundedCornerShape(AppRadius.sm),
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = label,
                                color = if (isSelected) accentColor else HarmonixColors.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = com.nandu.harmonix.ui.theme.onAccentFor(accentColor),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = HarmonixColors.Subtle, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

/* ── Backup & Restore sheet ─────────────────────────────────────────── */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupSheet(onDismiss: () -> Unit, liked: List<Track>, backupVm: BackupViewModel, snackbar: (String) -> Unit) {
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) { backupVm.restoreJson(uri) { snackbar(it) }; onDismiss() }
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(HarmonixColors.Cyan.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Backup, null, tint = HarmonixColors.Cyan, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Data Freedom & Portability", color = HarmonixColors.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Zero walled gardens • Your library is 100% yours", color = HarmonixColors.Cyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.size(16.dp))
            NavRow(Icons.Rounded.FileUpload, "Export JSON Library Backup", "Complete backup of all playlists & preferences") {
                backupVm.exportJson { snackbar(it) }; onDismiss()
            }
            RowDivider()
            NavRow(Icons.AutoMirrored.Rounded.QueueMusic, "Export Liked Songs to M3U8", "Standard playlist compatible with VLC & media players") {
                backupVm.exportLikedM3u(liked) { snackbar(it) }; onDismiss()
            }
            RowDivider()
            NavRow(Icons.Rounded.FileDownload, "Restore Library from JSON Backup", "Restore all playlists, history, and favorites from a file") {
                restorePicker.launch("*/*")
            }
        }
    }
}

/* ── Reusable rows ──────────────────────────────────────────────────── */

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(HarmonixColors.Surface)
            .border(1.dp, HarmonixColors.White40.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
    ) { content() }
}

/** Whether a settings section should show for the current search query (blank = always). */
private fun settingsSectionVisible(query: String, title: String, vararg keywords: String): Boolean {
    val q = query.trim()
    if (q.isBlank()) return true
    return title.contains(q, ignoreCase = true) || keywords.any { it.contains(q, ignoreCase = true) }
}

@Composable
private fun SectionHeader(title: String) {    Text(
        title.uppercase(),
        color = HarmonixColors.Subtle,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun RowDivider() = HorizontalDivider(color = HarmonixColors.White40.copy(alpha = 0.08f))

@Composable
private fun RowScaffold(
    icon: ImageVector?,
    title: String,
    subtitle: String,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = HarmonixColors.Accent, modifier = Modifier.size(22.dp))
            else CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = HarmonixColors.Accent)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = HarmonixColors.Subtle, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing?.let { Spacer(Modifier.width(8.dp)); it() }
    }
}

@Composable
private fun NavRow(icon: ImageVector?, title: String, subtitle: String, trailingBusy: Boolean = false, onClick: () -> Unit) {
    RowScaffold(icon, title, subtitle, trailing = {
        if (trailingBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HarmonixColors.Accent)
        else Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(22.dp))
    }, onClick = onClick)
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    RowScaffold(icon, title, subtitle, trailing = {
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = HarmonixColors.White,
                checkedTrackColor = HarmonixColors.Accent,
                uncheckedThumbColor = HarmonixColors.Subtle,
                uncheckedTrackColor = HarmonixColors.SurfaceHi,
                uncheckedBorderColor = HarmonixColors.White40.copy(alpha = 0.2f),
            ),
        )
    })
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String?,
    actionColor: Color,
    trailingBusy: Boolean = false,
    onAction: () -> Unit,
) {
    RowScaffold(icon, title, subtitle, trailing = {
        when {
            trailingBusy -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HarmonixColors.Accent)
            actionLabel != null -> Text(
                actionLabel, color = actionColor, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    })
}

@Composable
private fun <T> MenuRow(icon: ImageVector, title: String, subtitle: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        RowScaffold(icon, title, subtitle, trailing = {
            Icon(Icons.Rounded.ArrowDropDown, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(24.dp))
        }, onClick = { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, color = if (value == selected) HarmonixColors.Accent else HarmonixColors.White) },
                    onClick = { onSelect(value); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun AccountStat(label: String, value: String, icon: ImageVector, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.size(2.dp))
        Text(label, color = HarmonixColors.Subtle, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/* ── Helpers ────────────────────────────────────────────────────────── */

private val QUALITY_OPTIONS = listOf(320 to "320 kbps (Lossless Studio HD)", 160 to "160 kbps (Standard)", 96 to "96 kbps (Data Saver)")

private val FONT_OPTIONS = listOf(
    "default" to "Default (Outfit & Jakarta)",
    "montserrat" to "Montserrat (Clean & Geometric)",
    "syne" to "Syne (Avant-Garde & Stylish)",
    "caveat" to "Caveat (Playful & Handwritten)",
    "press_start_2p" to "Press Start 2P (Retro 8-Bit)",
    "silkscreen" to "Silkscreen (Cyberpunk Pixel)",
    "rubik_glitch" to "Rubik Glitch (Distorted Digital)",
    "bungee" to "Bungee (Urban Pop Display)",
    "playfair" to "Playfair Display (Luxury Editorial)",
    "ubuntu" to "Ubuntu (Clean & Modern)",
    "dynapuff" to "DynaPuff (Bubbly & Playful)",
    "righteous" to "Righteous (Retro Synthwave)",
    "comfortaa" to "Comfortaa (Smooth & Rounded)",
    "fredoka" to "Fredoka (Cute & Bouncy)",
    "orbitron" to "Orbitron (Futuristic Sci-Fi)",
    "cinzel" to "Cinzel (Cinematic Elegance)",
    "pacifico" to "Pacifico (Vintage Brush Script)",
    "black_ops_one" to "Black Ops One (Heavy Stencil)",
    "creepster" to "Creepster (Spooky Expressive)",
    "henny_penny" to "Henny Penny (Whimsical Carnival)",
)

private fun fontLabel(key: String): String = when (key.lowercase().trim()) {
    "montserrat" -> "Montserrat (Clean & Geometric)"
    "syne" -> "Syne (Avant-Garde & Stylish)"
    "caveat" -> "Caveat (Playful & Handwritten)"
    "press_start_2p", "press start 2p" -> "Press Start 2P (Retro 8-Bit)"
    "silkscreen" -> "Silkscreen (Cyberpunk Pixel)"
    "rubik_glitch", "rubik glitch" -> "Rubik Glitch (Distorted Digital)"
    "bungee" -> "Bungee (Urban Pop Display)"
    "playfair", "playfair display" -> "Playfair Display (Luxury Editorial)"
    "ubuntu" -> "Ubuntu (Clean & Modern)"
    "dynapuff" -> "DynaPuff (Bubbly & Playful)"
    "righteous" -> "Righteous (Retro Synthwave)"
    "comfortaa" -> "Comfortaa (Smooth & Rounded)"
    "fredoka" -> "Fredoka (Cute & Bouncy)"
    "orbitron" -> "Orbitron (Futuristic Sci-Fi)"
    "cinzel" -> "Cinzel (Cinematic Elegance)"
    "pacifico" -> "Pacifico (Vintage Brush Script)"
    "black_ops_one", "black ops one" -> "Black Ops One (Heavy Stencil)"
    "creepster" -> "Creepster (Spooky Expressive)"
    "henny_penny", "henny penny" -> "Henny Penny (Whimsical Carnival)"
    else -> "Default (Outfit & Jakarta)"
}

private val ACCENT_OPTIONS = listOf(
    0 to "Spotify Green",
    1 to "YouTube Red",
    2 to "Electric Cyan",
    3 to "Electric Seafoam",
    4 to "Energy Orange",
    5 to "Chill Salmon",
    6 to "Soft Lavender",
    7 to "Pearl White",
    8 to "Deep Violet",
    9 to "Amber Gold",
    10 to "Neon Pink",
)

private fun accentLabel(idx: Int): String = when (idx) {
    0 -> "Spotify Green"
    1 -> "YouTube Red"
    2 -> "Electric Cyan"
    3 -> "Electric Seafoam"
    4 -> "Energy Orange"
    5 -> "Chill Salmon"
    6 -> "Soft Lavender"
    7 -> "Pearl White"
    8 -> "Deep Violet"
    9 -> "Amber Gold"
    10 -> "Neon Pink"
    else -> "Spotify Green"
}

private fun qualityLabel(kbps: Int): String = when (kbps) {
    320 -> "Lossless Studio HD"
    160 -> "Standard"
    else -> "Data Saver"
}

/** Friendly label for the download location. Empty = default; a content:// tree URI is
 *  decoded to its folder name (e.g. "primary:Music/Trips" → "Music/Trips"). */
private fun downloadLocationLabel(path: String): String {
    if (path.isBlank()) return "Default · Music/Harmonix"
    if (!path.startsWith("content://")) return path
    val decoded = runCatching { android.net.Uri.decode(path) }.getOrDefault(path)
    val afterColon = decoded.substringAfterLast(':').ifBlank { decoded }
    val name = afterColon.substringAfterLast('/').ifBlank { afterColon }
    return "$name/Harmonix"
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
}
