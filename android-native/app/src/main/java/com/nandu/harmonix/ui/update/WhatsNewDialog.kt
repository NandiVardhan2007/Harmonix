package com.nandu.harmonix.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.HarmonixColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewDialog(
    onDismiss: () -> Unit,
    onOpenDonate: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(HarmonixColors.Accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "What's New in Harmonix",
                        color = HarmonixColors.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        color = HarmonixColors.Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Text(
                        text = "Thank you for updating! Here is everything new, improved, and updated in this version:",
                        color = HarmonixColors.Subtle,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }

                // Newly Added Features
                item {
                    ChangelogSectionHeader(
                        title = "✨ Newly Added Features",
                        color = HarmonixColors.Accent,
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.Favorite,
                        iconTint = Color(0xFFFF5252),
                        title = "Pay via UPI & Custom Amounts",
                        description = "Directly launch any installed UPI app (PhonePe, GPay, Paytm) with Android's system chooser and dynamic QR codes.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.CheckCircle,
                        iconTint = Color(0xFF00E676),
                        title = "Playlist & Username Persistence",
                        description = "Your playlists and custom profile name are now permanently preserved across login, logout, and device sync.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.Radio,
                        iconTint = Color(0xFF4CAF50),
                        title = "Over-the-Air FM Radio (0 Internet)",
                        description = "Listen to live broadcast radio without mobile data or internet. Uses wired earphones as the analog RF antenna.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.AutoAwesome,
                        iconTint = Color(0xFFFFB300),
                        title = "Detailed Song Credits",
                        description = "Full breakdown of Singers, Songwriters, Composers, Lyricists, and Record Labels from JioSaavn.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.AutoAwesome,
                        iconTint = Color(0xFF29B6F6),
                        title = "Smart Shuffle (✨ Algorithmic Queue)",
                        description = "Intelligently injects context-aware song recommendations into your queue without clearing your original tracks.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.CheckCircle,
                        iconTint = Color(0xFFAB47BC),
                        title = "Harmonix Wrapped 2026 & Stats",
                        description = "100% private, on-device listening recap with your top songs, artists, and shareable aesthetic stories.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.CheckCircle,
                        iconTint = Color(0xFF26A69A),
                        title = "Audio Loudness Normalization",
                        description = "Spotify-standard -14 LUFS peak limiter and AGC dynamics processing for consistent volume across all tracks.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.CheckCircle,
                        iconTint = Color(0xFFFFA726),
                        title = "Android Auto & Scrobbling",
                        description = "In-car MediaLibraryService dashboard playback support, plus ListenBrainz and Last.fm real-time track scrobbling.",
                    )
                }

                // Performance & Bug Fixes
                item {
                    ChangelogSectionHeader(
                        title = "⚡ Performance & Fixes",
                        color = Color(0xFF42A5F5),
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.Speed,
                        iconTint = Color(0xFF42A5F5),
                        title = "Update Connection Fix",
                        description = "Fixed the 'Unable to check for updates' error by resolving transparent OkHttp decompression.",
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.Speed,
                        iconTint = Color(0xFF66BB6A),
                        title = "Ultra-Low Latency Playback",
                        description = "Tuned streaming buffer windows for faster start times and seamless gapless transitions.",
                    )
                }

                // Removed / Deprecated Facilities
                item {
                    ChangelogSectionHeader(
                        title = "🗑️ Removed & Cleaned Facilities",
                        color = HarmonixColors.Subtle,
                    )
                }

                item {
                    ChangelogItem(
                        icon = Icons.Rounded.DeleteOutline,
                        iconTint = HarmonixColors.Faint,
                        title = "Streamlined Headers & Redundant Polls",
                        description = "Removed conflicting uncompressed headers and retired legacy polling routines to save battery and mobile bandwidth.",
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HarmonixColors.Accent,
                    contentColor = HarmonixColors.White,
                ),
                shape = RoundedCornerShape(AppRadius.md),
            ) {
                Text("Got It! Let's Listen", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onOpenDonate()
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF5252),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Support via UPI",
                    color = Color(0xFFFF5252),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        containerColor = HarmonixColors.Card,
    )
}

@Composable
private fun ChangelogSectionHeader(
    title: String,
    color: Color,
) {
    Text(
        text = title,
        color = color,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun ChangelogItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.sm))
            .background(HarmonixColors.Background.copy(alpha = 0.5f))
            .border(1.dp, HarmonixColors.CardBorder, RoundedCornerShape(AppRadius.sm))
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                color = HarmonixColors.Subtle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}
