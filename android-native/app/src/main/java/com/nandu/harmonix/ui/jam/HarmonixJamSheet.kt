package com.nandu.harmonix.ui.jam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.nandu.harmonix.data.jam.ChatMessagePayload
import com.nandu.harmonix.data.jam.JamRepository
import com.nandu.harmonix.data.jam.JamSessionState
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.ui.theme.SquircleMedium
import com.nandu.harmonix.ui.theme.SquirclePill
import com.nandu.harmonix.ui.theme.SquircleSmall

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HarmonixJamSheet(
    jamRepository: JamRepository,
    onDismissRequest: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sessionState by jamRepository.sessionState.collectAsStateWithLifecycle()
    val chatMessages by jamRepository.chatMessages.collectAsStateWithLifecycle(initialValue = null)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = HarmonixColors.ObsidianContainer,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            when (val state = sessionState) {
                is JamSessionState.Disconnected -> {
                    JamConnectView(
                        onCreateRoom = { name -> jamRepository.createRoom(name) },
                        onJoinRoom = { code, name -> jamRepository.joinRoom(code, name) },
                    )
                }

                is JamSessionState.Connecting -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = HarmonixColors.Accent)
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Connecting to Jam Room...",
                                color = HarmonixColors.White70,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }

                is JamSessionState.Active -> {
                    JamActiveRoomView(
                        session = state,
                        newChat = chatMessages,
                        onSendChat = { text -> jamRepository.sendChat(text) },
                        onLeave = { jamRepository.leaveRoom() },
                        onCopyCode = { code ->
                            clipboard.setText(AnnotatedString(code))
                            Toast.makeText(context, "Room Code Copied!", Toast.LENGTH_SHORT).show()
                        },
                        onShare = { code ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Join my Harmonix Jam")
                                putExtra(Intent.EXTRA_TEXT, "Listen together with me on Harmonix! Room Code: $code")
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Jam Room"))
                        },
                    )
                }

                is JamSessionState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Jam Connection Error",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 18.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(text = state.message, color = HarmonixColors.White70, fontSize = 14.sp)
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { jamRepository.leaveRoom() },
                            colors = ButtonDefaults.buttonColors(containerColor = HarmonixColors.Accent),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JamConnectView(
    onCreateRoom: (String) -> Unit,
    onJoinRoom: (String, String) -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var displayName by remember { mutableStateOf("") }
    var roomCode by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Listen Together (Jam)",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = "Real-time collaborative listening with millisecond synchronization & chat",
            fontSize = 13.sp,
            color = HarmonixColors.White70,
        )

        Spacer(Modifier.height(16.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = HarmonixColors.ObsidianContainerLow,
            contentColor = Color.White,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = HarmonixColors.Accent,
                )
            },
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Create Room", fontWeight = FontWeight.SemiBold) },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Join Room", fontWeight = FontWeight.SemiBold) },
            )
        }

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text("Your Display Name") },
            placeholder = { Text("e.g. Nandu") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = SquircleMedium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HarmonixColors.Accent,
                unfocusedBorderColor = HarmonixColors.Border,
            ),
        )

        Spacer(Modifier.height(12.dp))

        if (selectedTab == 1) {
            OutlinedTextField(
                value = roomCode,
                onValueChange = { roomCode = it.uppercase() },
                label = { Text("6-Character Room Code") },
                placeholder = { Text("e.g. INDIA or ABC123") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = SquircleMedium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.Border,
                ),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onJoinRoom(roomCode, displayName) },
                enabled = roomCode.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = SquirclePill,
                colors = ButtonDefaults.buttonColors(containerColor = HarmonixColors.Accent),
            ) {
                Text("Join Jam Room", fontWeight = FontWeight.Bold, color = Color.Black)
            }
        } else {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onCreateRoom(displayName) },
                modifier = Modifier.fillMaxWidth(),
                shape = SquirclePill,
                colors = ButtonDefaults.buttonColors(containerColor = HarmonixColors.Accent),
            ) {
                Text("Start Jam Room (Host)", fontWeight = FontWeight.Bold, color = Color.Black)
            }
        }
    }
}

@Composable
private fun JamActiveRoomView(
    session: JamSessionState.Active,
    newChat: ChatMessagePayload?,
    onSendChat: (String) -> Unit,
    onLeave: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    var showQrDialog by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }
    val chatHistory = remember { mutableListOf<ChatMessagePayload>() }

    LaunchedEffect(newChat) {
        newChat?.let { msg ->
            if (chatHistory.none { it.id == msg.id && it.timestamp == msg.timestamp }) {
                chatHistory.add(msg)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Room header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ROOM: ${session.roomCode}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = HarmonixColors.Accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(SquirclePill)
                            .background(if (session.isHost) HarmonixColors.Accent.copy(alpha = 0.2f) else HarmonixColors.Border)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (session.isHost) "HOST" else "GUEST",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (session.isHost) HarmonixColors.Accent else HarmonixColors.White70,
                        )
                    }
                }
                Text(
                    text = "${session.participants.size} participant(s) listening",
                    fontSize = 12.sp,
                    color = HarmonixColors.White70,
                )
            }

            Row {
                IconButton(onClick = { onCopyCode(session.roomCode) }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Code", tint = Color.White)
                }
                IconButton(onClick = { showQrDialog = !showQrDialog }) {
                    Icon(Icons.Filled.QrCode, contentDescription = "QR Code", tint = Color.White)
                }
                IconButton(onClick = { onShare(session.roomCode) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White)
                }
                IconButton(onClick = onLeave) {
                    Icon(Icons.Filled.Close, contentDescription = "Leave", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        // QR Code expansion
        if (showQrDialog) {
            val qrBitmap = remember(session.roomCode) { generateQrCode("harmonix://jam?code=${session.roomCode}") }
            if (qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Room QR Code",
                            modifier = Modifier
                                .size(160.dp)
                                .clip(SquircleMedium)
                                .background(Color.White)
                                .padding(8.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Scan to join instantly", fontSize = 12.sp, color = HarmonixColors.White70)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Now Playing strip
        val track = session.currentTrack
        if (track != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SquircleMedium)
                    .background(HarmonixColors.ObsidianContainerHigh)
                    .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (session.isPlaying) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = null,
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            fontSize = 12.sp,
                            color = HarmonixColors.White70,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // In-room chat feed
        Text("In-Room Chat", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = HarmonixColors.White70)
        Spacer(Modifier.height(6.dp))

        val chatListState = rememberLazyListState()
        LazyColumn(
            state = chatListState,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(SquircleMedium)
                .background(HarmonixColors.ObsidianContainerLowest)
                .padding(8.dp),
        ) {
            if (chatHistory.isEmpty()) {
                item {
                    Text(
                        text = "No messages yet. Say hello to the room!",
                        fontSize = 12.sp,
                        color = HarmonixColors.White40,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            } else {
                items(chatHistory) { msg ->
                    Row(modifier = Modifier.padding(vertical = 3.dp)) {
                        Text(
                            text = "${msg.userName}: ",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (msg.isHost) HarmonixColors.Accent else HarmonixColors.White85,
                        )
                        Text(
                            text = msg.text,
                            fontSize = 13.sp,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Chat Input row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = chatInput,
                onValueChange = { chatInput = it },
                placeholder = { Text("Send a message...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = SquirclePill,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.Border,
                ),
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (chatInput.isNotBlank()) {
                        onSendChat(chatInput)
                        chatInput = ""
                    }
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(HarmonixColors.Accent),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.Black)
            }
        }
    }
}

private fun generateQrCode(content: String): Bitmap? {
    return runCatching {
        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, 512, 512)
        val w = bitMatrix.width
        val h = bitMatrix.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        for (x in 0 until w) {
            for (y in 0 until h) {
                bmp.setPixel(x, y, if (bitMatrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
        bmp
    }.getOrNull()
}
