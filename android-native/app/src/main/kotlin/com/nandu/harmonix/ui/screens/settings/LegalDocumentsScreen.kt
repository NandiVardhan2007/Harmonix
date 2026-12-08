package com.nandu.harmonix.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.LocalPlayerAwareWindowInsets
import com.nandu.harmonix.R
import com.nandu.harmonix.ui.component.IconButton
import com.nandu.harmonix.ui.utils.backToMain

enum class LegalDocType(val title: String, val subtitle: String) {
  PRIVACY_POLICY(
    title = "Privacy Policy",
    subtitle = "Last updated December 8, 2026 • Harmonix v${BuildConfig.VERSION_NAME}",
  ),
  TERMS_AND_CONDITIONS(
    title = "Terms & Conditions",
    subtitle = "Last updated December 8, 2026 • End-User Agreement",
  ),
}

data class LegalSection(
  val heading: String,
  val body: String,
)

fun legalSectionsFor(type: LegalDocType): List<LegalSection> =
  when (type) {
    LegalDocType.PRIVACY_POLICY ->
      listOf(
        LegalSection(
          heading = "1. Zero Third-Party Behavioral Analytics",
          body =
            "Harmonix Android contains zero third-party behavioral analytics, ad SDKs, or tracking beacons — no Google Analytics, Firebase Analytics, Firebase Crashlytics, Mixpanel, or profiling libraries. Your listening habits, searches, and local downloads remain private.",
        ),
        LegalSection(
          heading = "2. Account & Authentication",
          body =
            "When you sign in (via email/OTP, Google Sign-In, or paired sessions), Firebase Authentication verifies your account identity and issues an authenticated UID. Active session metadata (device name, platform, client version, IP address, and last active timestamp) is kept so you can inspect and revoke sessions at any time.",
        ),
        LegalSection(
          heading = "3. Cloud Sync & Data Deletion",
          body =
            "If cloud sync is enabled, your favorites, playlists, stats, friends list, and preferences sync to your UID-scoped record on the Harmonix backend (${BuildConfig.HARMONIX_API_URL}). Every request checks your verified auth token. You can delete your account and purge cloud records at any time from Account Settings.",
        ),
        LegalSection(
          heading = "4. Local-First Storage & API Keys",
          body =
            "Downloaded songs, cached artwork, playback history, and any optional AI provider API keys you configure stay locally on your device inside private app storage and are never sold or shared with third-party advertisers.",
        ),
        LegalSection(
          heading = "5. Feedback & Support Diagnostics",
          body =
            "Harmonix never uploads crash dumps or screenshots silently in the background. Device details and optional attachments are sent only when you explicitly submit feedback or a bug report from Settings → Feedback / Report Bug.",
        ),
        LegalSection(
          heading = "6. Contact",
          body = "Privacy questions or deletion requests: harmonixapplication@gmail.com",
        ),
      )

    LegalDocType.TERMS_AND_CONDITIONS ->
      listOf(
        LegalSection(
          heading = "1. Acceptance of Terms",
          body =
            "By creating an account or using Harmonix, you agree to these Terms & Conditions and the Harmonix Privacy Policy. If you do not agree, please discontinue use of the application.",
        ),
        LegalSection(
          heading = "2. Personal, Non-Commercial License",
          body =
            "Harmonix is proprietary software (Copyright © 2026 Nandi Vardhan Reddy Kovvuri) incorporating open-source components such as NewPipeExtractor (GPLv3). Pre-built releases are licensed strictly for personal, non-commercial listening. Redistribution or unauthorized commercial exploitation is prohibited.",
        ),
        LegalSection(
          heading = "3. Third-Party Services & Content",
          body =
            "Harmonix connects to external music, lyrics, and metadata providers (including YouTube Music, JioSaavn, Audius, LRCLib, and Last.fm) on your behalf. Harmonix is not affiliated with those platforms, does not claim ownership over third-party media, and cannot guarantee uninterrupted third-party endpoint availability.",
        ),
        LegalSection(
          heading = "4. Account Responsibility & Conduct",
          body =
            "You are responsible for safeguarding your account credentials, linked API keys, and active sessions. Abusive traffic, automated scraping, impersonation, or attempts to compromise backend services may result in session revocation or account suspension.",
        ),
        LegalSection(
          heading = "5. Disclaimer & Termination",
          body =
            "Harmonix is provided \"as is\" without warranties of any kind. We may update or discontinue features, or terminate accounts that violate these terms, at any time. You may stop using Harmonix and delete your cloud account whenever you choose.",
        ),
        LegalSection(
          heading = "6. Support",
          body = "Questions regarding these terms may be sent to harmonixapplication@gmail.com.",
        ),
      )
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocumentScreen(
  docType: LegalDocType,
  navController: NavController,
  scrollBehavior: TopAppBarScrollBehavior,
) {
  val sections = legalSectionsFor(docType)

  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      TopAppBar(
        title = { Text(docType.title, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
          IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
          }
        },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { padding ->
    LazyColumn(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(
              WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
            ),
          ),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text(
          text = docType.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
      }

      items(sections) { section ->
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = section.heading,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = section.body,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      item { Spacer(modifier = Modifier.height(32.dp)) }
    }
  }
}
