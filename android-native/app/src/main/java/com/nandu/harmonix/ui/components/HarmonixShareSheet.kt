package com.nandu.harmonix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.util.Share

/**
 * Curated Spotify-style Share Bottom Sheet.
 * Displays rich track metadata and 1-tap direct targets (WhatsApp, Instagram, Telegram,
 * X, Messages, Copy Link) while completely filtering out non-compatible apps like calculators.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HarmonixShareSheet(
    track: Track,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val shareText = Share.getTrackShareText(track)
    val shareUrl = Share.getTrackShareUrl(track)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = HarmonixColors.SurfaceAlt,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp),
        ) {
            // Header: Cover + Track info preview
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = track.imageUrl,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    radius = 8.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        track.artist.ifBlank { "Unknown Artist" },
                        color = HarmonixColors.Gray70,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Direct 1-tap app targets horizontal row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Copy Link Target
                ShareTargetItem(
                    label = "Copy Link",
                    bgColor = HarmonixColors.Surface,
                    icon = Icons.Rounded.ContentCopy,
                    iconTint = HarmonixColors.Accent,
                ) {
                    Share.copyLinkToClipboard(context, shareUrl)
                    snackbar("Link copied to clipboard!")
                    onDismiss()
                }

                // WhatsApp Target
                ShareTargetItem(
                    label = "WhatsApp",
                    bgColor = Color(0xFF25D366),
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    iconTint = Color.White,
                ) {
                    Share.shareToWhatsApp(context, shareText)
                    onDismiss()
                }

                // Telegram Target
                ShareTargetItem(
                    label = "Telegram",
                    bgColor = Color(0xFF2AABEE),
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    iconTint = Color.White,
                ) {
                    Share.shareToTelegram(context, shareText)
                    onDismiss()
                }

                // Instagram Target
                ShareTargetItem(
                    label = "Instagram",
                    bgColor = Color(0xFFE1306C),
                    icon = Icons.Rounded.Share,
                    iconTint = Color.White,
                ) {
                    val launched = Share.shareToInstagram(context, shareText)
                    if (!launched) {
                        Share.copyLinkToClipboard(context, shareUrl)
                        snackbar("Link copied! Open Instagram to share")
                    }
                    onDismiss()
                }

                // Twitter / X Target
                ShareTargetItem(
                    label = "X",
                    bgColor = Color(0xFF14171A),
                    icon = Icons.Rounded.Share,
                    iconTint = Color.White,
                ) {
                    Share.shareToTwitter(context, shareText)
                    onDismiss()
                }

                // SMS Messages Target
                ShareTargetItem(
                    label = "Messages",
                    bgColor = Color(0xFF1A73E8),
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    iconTint = Color.White,
                ) {
                    Share.shareToSms(context, shareText)
                    onDismiss()
                }
            }

            Spacer(Modifier.height(18.dp))

            // "More Apps" Action (filtered system chooser excluding calculators)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(HarmonixColors.Surface)
                    .clickable {
                        onDismiss()
                        Share.openCustomChooser(context, shareText, "Share \"${track.title}\"")
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(HarmonixColors.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        contentDescription = "More apps",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("More apps...", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Select other installed apps (calculators filtered out)", color = HarmonixColors.Gray70, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ShareTargetItem(
    label: String,
    bgColor: Color,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(68.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
