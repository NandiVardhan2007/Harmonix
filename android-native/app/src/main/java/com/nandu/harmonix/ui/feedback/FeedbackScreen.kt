package com.nandu.harmonix.ui.feedback

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.theme.HarmonixColors
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(
    onBack: () -> Unit,
    vm: FeedbackViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current

    LaunchedEffect(Unit) {
        vm.events.collectLatest { msg ->
            snackbar(msg)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        if (uris.isNotEmpty()) {
            vm.addScreenshots(uris)
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            vm.setScreenRecording(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Help & Feedback",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        containerColor = Color.Black,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                "REPORT AN ISSUE OR SHARE AN IDEA",
                color = HarmonixColors.Gray70,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(10.dp))

            // Category Chips
            val categories = listOf(
                "Bug / Glitch" to Icons.Rounded.BugReport,
                "Feature Idea" to Icons.Rounded.Lightbulb,
                "UI / Design" to Icons.Rounded.Palette,
                "Audio Issue" to Icons.AutoMirrored.Rounded.VolumeUp,
                "Other" to Icons.Rounded.CheckCircle,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categories.forEach { (cat, icon) ->
                    val isSelected = state.category == cat
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isSelected) HarmonixColors.Accent.copy(alpha = 0.2f) else HarmonixColors.Surface)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) HarmonixColors.Accent else Color.Transparent,
                                shape = RoundedCornerShape(20.dp),
                            )
                            .clickable { vm.setCategory(cat) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) HarmonixColors.Accent else HarmonixColors.Gray70,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            cat,
                            color = if (isSelected) HarmonixColors.Accent else Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Title Field
            Text("Title", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.title,
                onValueChange = { vm.setTitle(it) },
                placeholder = { Text("Short summary of the bug or idea", color = HarmonixColors.Gray70) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.White.copy(alpha = 0.12f),
                    focusedContainerColor = HarmonixColors.Surface,
                    unfocusedContainerColor = HarmonixColors.Surface,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
            )

            Spacer(Modifier.height(14.dp))

            // Description Field
            Text("Description", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.description,
                onValueChange = { vm.setDescription(it) },
                placeholder = {
                    Text(
                        "Please describe the glitch, steps to reproduce, or your feature suggestion in detail...",
                        color = HarmonixColors.Gray70,
                        fontSize = 13.sp,
                    )
                },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.White.copy(alpha = 0.12f),
                    focusedContainerColor = HarmonixColors.Surface,
                    unfocusedContainerColor = HarmonixColors.Surface,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
            )

            Spacer(Modifier.height(14.dp))

            // User Email Field (Optional)
            Text("Your Email (Optional)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.userEmail,
                onValueChange = { vm.setEmail(it) },
                placeholder = { Text("Enter your email if you'd like a developer reply", color = HarmonixColors.Gray70) },
                leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null, tint = HarmonixColors.Gray70) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.White.copy(alpha = 0.12f),
                    focusedContainerColor = HarmonixColors.Surface,
                    unfocusedContainerColor = HarmonixColors.Surface,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
            )

            Spacer(Modifier.height(18.dp))

            // Screenshot Section (Up to 5)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Attach Screenshots (Optional)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("${state.screenshotUris.size}/5", color = HarmonixColors.Gray70, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))

            if (state.screenshotUris.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    state.screenshotUris.forEachIndexed { index, uri ->
                        Box(
                            modifier = Modifier
                                .size(width = 110.dp, height = 150.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(HarmonixColors.Surface)
                                .border(1.dp, HarmonixColors.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Attached screenshot ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            IconButton(
                                onClick = { vm.removeScreenshot(index) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.75f)),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    if (state.screenshotUris.size < 5) {
                        Box(
                            modifier = Modifier
                                .size(width = 110.dp, height = 150.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(HarmonixColors.Surface)
                                .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = HarmonixColors.Accent,
                                    modifier = Modifier.size(28.dp),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "+ Add More",
                                    color = HarmonixColors.Accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HarmonixColors.Surface)
                        .border(1.dp, HarmonixColors.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Add up to 5 screenshots", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Attach images of errors or glitches to help us fix them fast", color = HarmonixColors.Gray70, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Screen Recording Section (for animations/glitches)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Screen Recording (Optional)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (state.videoUri != null) {
                    Text("1 Attached", color = HarmonixColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text("Max 8MB", color = HarmonixColors.Gray70, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))

            if (state.videoUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HarmonixColors.Surface)
                        .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(HarmonixColors.Accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = HarmonixColors.Accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = state.videoName ?: "screen_recording.mp4",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val mb = state.videoSizeBytes / (1024f * 1024f)
                        Text(
                            text = String.format(java.util.Locale.US, "%.1f MB • Attached recording", mb),
                            color = HarmonixColors.Gray70,
                            fontSize = 11.sp,
                        )
                    }
                    IconButton(
                        onClick = { vm.removeScreenRecording() },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove video",
                            tint = HarmonixColors.Gray70,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HarmonixColors.Surface)
                        .border(1.dp, HarmonixColors.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .clickable {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Add screen recording", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Record animated glitches or stuttering (MP4 / MKV, up to 8MB)", color = HarmonixColors.Gray70, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // System Diagnostics Card
            state.diagnostics?.let { diag ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HarmonixColors.Surface.copy(alpha = 0.6f))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Devices, contentDescription = null, tint = HarmonixColors.Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Automatic Diagnostics Attached", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "• Version: Harmonix v${diag.appVersion} (${diag.buildNumber})\n" +
                            "• Device: ${diag.deviceModel} (Android ${diag.androidVersion})\n" +
                            "• Audio Output: ${diag.audioOutput}",
                        color = HarmonixColors.Gray70,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // Submit Button
            Button(
                onClick = {
                    vm.submit {
                        onBack()
                    }
                },
                enabled = !state.isSubmitting && state.title.isNotBlank() && state.description.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HarmonixColors.Accent,
                    contentColor = Color.White,
                    disabledContainerColor = HarmonixColors.Accent.copy(alpha = 0.3f),
                    disabledContentColor = Color.White.copy(alpha = 0.4f),
                ),
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Submitting Report...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Feedback", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            Spacer(Modifier.height(30.dp))
        }
    }
}
