package com.nandu.harmonix.ui.stats

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.theme.HarmonixColors
import kotlinx.coroutines.launch
import java.io.File

/**
 * A single, shareable "stats card" rendered off the user's on-device listening stats.
 * The card is captured to a PNG via a GraphicsLayer and handed to the system share sheet
 * as an image (Spotify-Wrapped style). Nothing leaves the device except what the user shares.
 */
@Composable
fun StatsShareScreen(onBack: () -> Unit, viewModel: StatsViewModel = hiltViewModel()) {
    val topTracks by viewModel.topTracks.collectAsStateWithLifecycle()
    val topArtists by viewModel.topArtists.collectAsStateWithLifecycle()
    val totalPlays by viewModel.totalPlays.collectAsStateWithLifecycle()
    val uniqueTracks by viewModel.uniqueTracks.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()

    val topSong = topTracks.firstOrNull()
    val topArtist = topArtists.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonixColors.Background)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = HarmonixColors.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.size(8.dp))
            Text("Share your stats", color = HarmonixColors.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }

        Spacer(Modifier.height(16.dp))

        // The capturable card.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .drawWithContent {
                    graphicsLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(graphicsLayer)
                }
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(listOf(HarmonixColors.Accent, Color(0xFF14001A), Color.Black)),
                )
                .padding(28.dp),
        ) {
            Column(Modifier.fillMaxSize()) {
                Text("MY HARMONIX", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.height(28.dp))
                StatLine("TOP SONG", topSong?.title ?: "—")
                Spacer(Modifier.height(20.dp))
                StatLine("TOP ARTIST", topArtist?.name ?: "—")
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatBig("$totalPlays", "plays")
                    StatBig("$uniqueTracks", "songs")
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = { scope.launch { shareStatsCard(context, graphicsLayer) } },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HarmonixColors.Accent),
            shape = RoundedCornerShape(26.dp),
        ) {
            Icon(Icons.Rounded.IosShare, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text("Share as image", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Column {
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.5).sp)
    }
}

@Composable
private fun StatBig(value: String, label: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(value, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

private suspend fun shareStatsCard(
    context: android.content.Context,
    graphicsLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
) {
    runCatching {
        val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "harmonix_stats.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share your Harmonix stats"))
    }
}
