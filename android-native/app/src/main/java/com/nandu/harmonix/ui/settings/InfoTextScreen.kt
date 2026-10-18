package com.nandu.harmonix.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/** A section in an [InfoTextScreen]: a bold heading followed by a paragraph. */
data class InfoSection(val heading: String, val body: String)

/**
 * Generic scrollable text screen for static legal / info content (Privacy Policy, Terms,
 * Licenses). Keeps everything in-app so there's no hosting dependency and it works offline —
 * the pragmatic choice agreed for this pass. Pure-black YouTube-Music styling.
 */
@Composable
fun InfoTextScreen(
    title: String,
    sections: List<InfoSection>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 48.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                PressableScale(onTap = onBack, haptic = false) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = HarmonixColors.White, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(title, color = HarmonixColors.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
            }
            Spacer(Modifier.size(8.dp))
        }
        items(sections.size) { i ->
            val s = sections[i]
            Column(Modifier.padding(bottom = AppSpacing.lg)) {
                Text(s.heading, color = HarmonixColors.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.size(6.dp))
                Text(s.body, color = HarmonixColors.Subtle, fontSize = 13.5.sp, lineHeight = 21.sp)
            }
        }
    }
}

/** Content for the Privacy Policy screen. */
val PRIVACY_SECTIONS = listOf(
    InfoSection(
        "Zero telemetry",
        "Harmonix collects no analytics, no tracking identifiers, and no usage data. There are no third-party trackers or advertising SDKs bundled in the app.",
    ),
    InfoSection(
        "Local-first storage",
        "Your playlists, liked songs, listening history, downloads, and preferences are stored on your device. They never leave it unless you explicitly enable cloud sync or export a backup file yourself.",
    ),
    InfoSection(
        "Optional account & sync",
        "If you sign in, your email and a Firebase user ID are used only to authenticate you and, when sync is enabled, to store your library document so it can follow you across devices. You can delete your account and all associated server data at any time from Account settings.",
    ),
    InfoSection(
        "Streaming & AI services",
        "Audio and artwork are streamed directly from public music sources. AI features (phonetics & playlist curation) process only the requested text without retaining personal identifiers.",
    ),
    InfoSection(
        "Feedback & diagnostics",
        "Feedback is submitted only upon explicit user action via secure SMTP to ${com.nandu.harmonix.data.security.StringShield.TARGET_EMAIL}. Diagnostics, screenshots, and screen recordings are never collected automatically.",
    ),
    InfoSection(
        "Contact",
        "Questions about privacy? Reach out through the Feedback option in Settings or email ${com.nandu.harmonix.data.security.StringShield.TARGET_EMAIL}.",
    ),
)

/** Content for the Terms of Use screen. */
val TERMS_SECTIONS = listOf(
    InfoSection(
        "Personal use",
        "Harmonix is provided for personal, non-commercial listening. You are responsible for how you use content accessed through the app and for complying with the laws in your region.",
    ),
    InfoSection(
        "Content ownership",
        "Harmonix does not host or own any music. All audio, artwork, and metadata belong to their respective rights holders and are streamed from publicly available sources.",
    ),
    InfoSection(
        "No warranty",
        "The app is provided \"as is\", without warranty of any kind. Streaming availability depends on third-party sources and may change or break without notice.",
    ),
    InfoSection(
        "Open source",
        "Harmonix is open-source software distributed under the GNU GPLv3. You are free to use, study, modify, and share it under the terms of that license.",
    ),
)

/** Content for the Open-Source Licenses screen. */
val LICENSES_SECTIONS = listOf(
    InfoSection("Jetpack Compose & AndroidX", "Apache License 2.0 — © The Android Open Source Project."),
    InfoSection("Media3 / ExoPlayer", "Apache License 2.0 — © The Android Open Source Project."),
    InfoSection("Coil", "Apache License 2.0 — © Coil Contributors."),
    InfoSection("OkHttp & Retrofit", "Apache License 2.0 — © Square, Inc."),
    InfoSection("kotlinx.coroutines & kotlinx.serialization", "Apache License 2.0 — © JetBrains s.r.o."),
    InfoSection("Hilt / Dagger", "Apache License 2.0 — © Google LLC."),
    InfoSection("NewPipeExtractor", "GNU GPLv3 — © Team NewPipe."),
    InfoSection("Firebase Android SDK", "Apache License 2.0 — © Google LLC."),
    InfoSection("Accompanist", "Apache License 2.0 — © Google LLC."),
)
