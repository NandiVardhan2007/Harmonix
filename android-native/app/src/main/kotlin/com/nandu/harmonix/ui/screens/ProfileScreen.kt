package com.nandu.harmonix.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.models.WatchEndpoint
import com.nandu.harmonix.LocalPlayerAwareWindowInsets
import com.nandu.harmonix.LocalPlayerConnection
import com.nandu.harmonix.R
import com.nandu.harmonix.constants.ShareLiveListeningStatusKey
import com.nandu.harmonix.data.backend.BackendEntryPoint
import com.nandu.harmonix.data.backend.FriendUserCard
import com.nandu.harmonix.playback.queues.YouTubeQueue
import com.nandu.harmonix.ui.component.DefaultDialog
import com.nandu.harmonix.ui.component.IconButton as HarmonixIconButton
import com.nandu.harmonix.ui.component.Material3SettingsGroup
import com.nandu.harmonix.ui.component.Material3SettingsItem
import com.nandu.harmonix.ui.utils.backToMain
import com.nandu.harmonix.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  navController: NavController,
  snackbarHostState: SnackbarHostState,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val playerConnection = LocalPlayerConnection.current

  val entryPoint = remember(context) {
    EntryPointAccessors.fromApplication(context.applicationContext, BackendEntryPoint::class.java)
  }
  val authRepo = remember { entryPoint.authRepository() }
  val socialRepo = remember { entryPoint.socialProfileRepository() }

  val cloudUser by authRepo.currentUser.collectAsState()
  val profileSummary by socialRepo.profile.collectAsState()
  val friendsOverview by socialRepo.friendsOverview.collectAsState()

  val isPlaying by
    playerConnection?.isEffectivelyPlaying?.collectAsState(initial = false)
      ?: remember { mutableStateOf(false) }
  val mediaMetadata by
    playerConnection?.mediaMetadata?.collectAsState() ?: remember { mutableStateOf(null) }

  val (shareLiveStatus, onShareLiveStatusChange) =
    rememberPreference(ShareLiveListeningStatusKey, defaultValue = true)

  var refreshing by remember { mutableStateOf(false) }
  var avatarBusy by remember { mutableStateOf(false) }
  var showEditDialog by remember { mutableStateOf(false) }

  var searchQuery by remember { mutableStateOf("") }
  var searchResults by remember { mutableStateOf<List<FriendUserCard>>(emptyList()) }
  var searching by remember { mutableStateOf(false) }

  suspend fun reloadAll() {
    if (cloudUser == null) return
    refreshing = true
    runCatching { socialRepo.refreshProfile() }
    runCatching { socialRepo.refreshFriends() }
    refreshing = false
  }

  LaunchedEffect(cloudUser) {
    if (cloudUser != null) {
      reloadAll()
    }
  }

  // Live refresh friends' listening status every 20s while screen is visible
  LaunchedEffect(cloudUser) {
    while (cloudUser != null) {
      delay(20_000L)
      runCatching { socialRepo.refreshFriends() }
    }
  }

  // Debounced friend search
  LaunchedEffect(searchQuery) {
    val q = searchQuery.trim()
    if (q.length < 2) {
      searchResults = emptyList()
      searching = false
      return@LaunchedEffect
    }
    searching = true
    delay(300L)
    searchResults = runCatching { socialRepo.searchUsers(q) }.getOrDefault(emptyList())
    searching = false
  }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
      if (uri == null) return@rememberLauncherForActivityResult
      avatarBusy = true
      scope.launch {
        runCatching {
            val (bytes, mimeType) =
              withContext(Dispatchers.IO) {
                val detectedMime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
                val rawBytes =
                  context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not read selected image")
                val isGifHeader =
                  rawBytes.size >= 6 &&
                    rawBytes[0] == 'G'.code.toByte() &&
                    rawBytes[1] == 'I'.code.toByte() &&
                    rawBytes[2] == 'F'.code.toByte()
                val isGif = detectedMime == "image/gif" || isGifHeader
                if (isGif) {
                  if (rawBytes.size > 4_800_000) {
                    throw IllegalStateException("GIF profile picture must be under 4.8 MB")
                  }
                  rawBytes to "image/gif"
                } else {
                  val original =
                    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                      ?: throw IllegalStateException("Unsupported image format")
                  val maxDim = 384
                  val scale =
                    minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
                  val w = (original.width * scale).toInt().coerceAtLeast(1)
                  val h = (original.height * scale).toInt().coerceAtLeast(1)
                  val scaled = Bitmap.createScaledBitmap(original, w, h, true)
                  val out = ByteArrayOutputStream()
                  val keepPng = detectedMime == "image/png" || original.hasAlpha()
                  if (keepPng) {
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                  } else {
                    scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
                  }
                  if (scaled != original) scaled.recycle()
                  original.recycle()
                  out.toByteArray() to if (keepPng) "image/png" else "image/jpeg"
                }
              }
            socialRepo.uploadAvatarBytes(bytes, mimeType)
          }
          .onSuccess {
            Toast.makeText(context, "Profile picture updated", Toast.LENGTH_SHORT).show()
          }
          .onFailure { err ->
            Toast.makeText(
                context,
                err.message ?: "Failed to update profile picture",
                Toast.LENGTH_LONG,
              )
              .show()
          }
        avatarBusy = false
      }
    }

  val cardColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
  val user = profileSummary?.user
  val stats = profileSummary?.stats

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Profile & Friends", fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
          HarmonixIconButton(
            onClick = navController::navigateUp,
            onLongClick = navController::backToMain,
          ) {
            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
          }
        },
        actions = {
          IconButton(
            onClick = { scope.launch { reloadAll() } },
            enabled = !refreshing,
          ) {
            if (refreshing) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
            }
          }
          IconButton(onClick = { navController.navigate("settings") }) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
          }
        },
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
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // 1. Profile Header Card
      item {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = cardColor,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(76.dp)
                    .clickable(enabled = !avatarBusy && cloudUser != null) {
                      photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                      )
                    },
                contentAlignment = Alignment.Center,
              ) {
                val avatarUrl = user?.avatarUrl.orEmpty()
                if (avatarUrl.isNotBlank()) {
                  AsyncImage(
                    model = avatarUrl,
                    contentDescription = "Profile Picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                  )
                } else {
                  Box(
                    modifier =
                      Modifier.fillMaxSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    val initials =
                      (user?.displayName?.takeIf { it.isNotBlank() } ?: cloudUser?.email ?: "H")
                        .take(1)
                        .uppercase()
                    Text(
                      text = initials,
                      style = MaterialTheme.typography.headlineMedium,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }
                Box(
                  modifier =
                    Modifier.align(Alignment.BottomEnd)
                      .size(26.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.surface)
                      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                  contentAlignment = Alignment.Center,
                ) {
                  if (avatarBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.CameraAlt,
                      contentDescription = "Change Picture",
                      modifier = Modifier.size(14.dp),
                      tint = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }

              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text =
                    user?.displayName?.takeIf { it.isNotBlank() }
                      ?: cloudUser?.email?.substringBefore('@')
                      ?: "Harmonix Listener",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                val uname = user?.username.orEmpty()
                Text(
                  text = if (uname.isNotBlank()) formatHandle(uname) else "Tap Edit to set username",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Medium,
                )
                if (!cloudUser?.email.isNullOrBlank()) {
                  Text(
                    text = cloudUser!!.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              IconButton(
                onClick = { showEditDialog = true },
                enabled = cloudUser != null,
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit Profile")
              }
            }

            // Live Listening Status Pill + Toggle
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                val activelyListening = shareLiveStatus && isPlaying && mediaMetadata != null
                Box(
                  modifier =
                    Modifier.size(10.dp)
                      .clip(CircleShape)
                      .background(
                        if (activelyListening) Color(0xFF34C759)
                        else MaterialTheme.colorScheme.outlineVariant,
                      ),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text =
                      when {
                        !shareLiveStatus -> "Live status hidden"
                        activelyListening -> "Listening to ${mediaMetadata?.title}"
                        else -> "Not listening right now"
                      },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (activelyListening && !mediaMetadata?.artists.isNullOrEmpty()) {
                    Text(
                      text = mediaMetadata!!.artists.joinToString(", ") { it.name },
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  } else {
                    Text(
                      text = "Visible to your friends",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Switch(
                  checked = shareLiveStatus,
                  onCheckedChange = { enabled ->
                    onShareLiveStatusChange(enabled)
                    scope.launch {
                      if (!enabled) {
                        runCatching { socialRepo.updateLivePresence(isListening = false) }
                      } else if (isPlaying && mediaMetadata != null) {
                        val m = mediaMetadata!!
                        runCatching {
                          socialRepo.updateLivePresence(
                            isListening = true,
                            trackId = m.id,
                            title = m.title,
                            artist = m.artists.joinToString(", ") { it.name },
                            album = m.album?.title,
                            artworkUrl = m.thumbnailUrl,
                          )
                        }
                      }
                    }
                  },
                )
              }
            }
          }
        }
      }

      // 2. Listening Stats Card
      item {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = cardColor,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Your Stats",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { navController.navigate("stats") }) {
                  Text("Detailed Stats")
                }
                TextButton(onClick = { navController.navigate("wrapped") }) {
                  Text("Wrapped")
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val hours = ((stats?.totalListeningMs ?: 0L) / 3_600_000.0)
              ProfileStatPill(
                label = "Plays",
                value = (stats?.totalPlays ?: 0L).toString(),
                modifier = Modifier.weight(1f),
              )
              ProfileStatPill(
                label = "Hours",
                value = String.format("%.1f", hours),
                modifier = Modifier.weight(1f),
              )
              ProfileStatPill(
                label = "Streak",
                value = "${stats?.streakDays ?: 0}d",
                modifier = Modifier.weight(1f),
              )
              ProfileStatPill(
                label = "Friends",
                value = (profileSummary?.friendsCount ?: friendsOverview.friends.size).toString(),
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }

      // 3. Add Friends by Username
      item {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = cardColor,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Add Friends",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = { Text("Search by @username or display name") },
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                  IconButton(onClick = { searchQuery = "" }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                  }
                }
              },
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth(),
            )

            if (searching) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
              ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
              }
            } else if (searchQuery.trim().length >= 2 && searchResults.isEmpty()) {
              Text(
                text = "No users found matching \"$searchQuery\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else if (searchResults.isNotEmpty()) {
              val existingFriendUids = friendsOverview.friends.map { it.uid }.toSet()
              val outgoingUids = friendsOverview.outgoingRequests.mapNotNull { it.to?.uid }.toSet()
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                searchResults.forEach { candidate ->
                  val isFriend = candidate.uid in existingFriendUids
                  val isPending = candidate.uid in outgoingUids
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    FriendAvatar(url = candidate.avatarUrl, name = candidate.displayName)
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = candidate.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = formatHandle(candidate.username),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    when {
                      isFriend -> Text("Friends", style = MaterialTheme.typography.labelMedium)
                      isPending -> Text("Requested", style = MaterialTheme.typography.labelMedium)
                      else -> {
                        OutlinedButton(
                          onClick = {
                            scope.launch {
                              runCatching { socialRepo.sendFriendRequest(candidate.uid, isUid = true) }
                                .onSuccess { st ->
                                  val msg =
                                    if (st == "accepted") "You are now friends!"
                                    else "Friend request sent to ${formatHandle(candidate.username)}"
                                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { err ->
                                  Toast.makeText(
                                      context,
                                      err.message ?: "Could not send request",
                                      Toast.LENGTH_SHORT,
                                    )
                                    .show()
                                }
                            }
                          },
                          shape = RoundedCornerShape(14.dp),
                        ) {
                          Icon(
                            Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                          Spacer(Modifier.width(6.dp))
                          Text("Add")
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 4. Incoming Friend Requests
      if (friendsOverview.incomingRequests.isNotEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = cardColor,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Friend Requests (${friendsOverview.incomingRequests.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              friendsOverview.incomingRequests.forEach { req ->
                val from = req.from ?: return@forEach
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  FriendAvatar(url = from.avatarUrl, name = from.displayName)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = from.displayName,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = formatHandle(from.username),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(
                    onClick = {
                      scope.launch {
                        runCatching { socialRepo.respondToFriendRequest(req.requestId, accept = false) }
                      }
                    },
                  ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Decline")
                  }
                  Button(
                    onClick = {
                      scope.launch {
                        runCatching { socialRepo.respondToFriendRequest(req.requestId, accept = true) }
                      }
                    },
                    shape = RoundedCornerShape(14.dp),
                  ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Accept")
                  }
                }
              }
            }
          }
        }
      }

      // 5. Friends List with Live Listening Status
      item {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = cardColor,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Friends Activity (${friendsOverview.friends.size})",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )

            if (friendsOverview.friends.isEmpty()) {
              Text(
                text = "No friends added yet. Search by @username above to connect and see what your friends are listening to live.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              friendsOverview.friends.forEachIndexed { idx, friend ->
                if (idx > 0) {
                  HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                  )
                }
                val activeLive =
                  friend.listeningStatus?.takeIf {
                    it.isListening && !it.title.isNullOrBlank()
                  }
                val isListening = activeLive != null
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box {
                    FriendAvatar(url = friend.avatarUrl, name = friend.displayName)
                    Box(
                      modifier =
                        Modifier.align(Alignment.BottomEnd)
                          .size(12.dp)
                          .clip(CircleShape)
                          .background(
                            if (isListening) Color(0xFF34C759)
                            else MaterialTheme.colorScheme.outlineVariant,
                          )
                          .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    )
                  }

                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Text(
                        text = friend.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      if (friend.username.isNotBlank()) {
                        Text(
                          text = formatHandle(friend.username),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }

                    if (activeLive != null) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.Equalizer,
                          contentDescription = null,
                          tint = Color(0xFF34C759),
                          modifier = Modifier.size(14.dp),
                        )
                        Text(
                          text =
                            listOfNotNull(
                                activeLive.title,
                                activeLive.artist?.takeIf { it.isNotBlank() },
                              )
                              .joinToString(" · "),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.primary,
                          fontWeight = FontWeight.Medium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    } else {
                      Text(
                        text = "Not listening",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }

                  val trackId = activeLive?.trackId?.takeIf { it.isNotBlank() }
                  if (trackId != null && playerConnection != null) {
                    IconButton(
                      onClick = {
                        playerConnection.playQueue(
                          YouTubeQueue(WatchEndpoint(videoId = trackId)),
                        )
                      },
                    ) {
                      Icon(Icons.Rounded.PlayArrow, contentDescription = "Play song")
                    }
                  }

                  IconButton(
                    onClick = {
                      scope.launch { runCatching { socialRepo.removeFriend(friend.uid) } }
                    },
                  ) {
                    Icon(
                      Icons.Rounded.PersonRemove,
                      contentDescription = "Remove friend",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // 6. Quick Account & Settings Shortcuts
      item {
        Material3SettingsGroup(
          title = "Account & Settings",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.account),
                title = { Text("Account & Cloud Sync") },
                description = { Text("YouTube Music, cloud library sync, and security") },
                onClick = { navController.navigate("settings/account") },
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.group_outlined),
                title = { Text("Harmonix Jam Sessions") },
                description = { Text("Listen together with friends in real time") },
                onClick = { navController.navigate("listen_together_from_topbar") },
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.settings),
                title = { Text("App Settings") },
                description = { Text("Audio, playback, appearance, and updates") },
                onClick = { navController.navigate("settings") },
              ),
            ),
        )
      }
    }
  }

  if (showEditDialog) {
    var displayNameDraft by remember(user) { mutableStateOf(user?.displayName.orEmpty()) }
    var usernameDraft by remember(user) { mutableStateOf(user?.username.orEmpty()) }
    var checkingUsername by remember { mutableStateOf(false) }
    var usernameMessage by remember { mutableStateOf<String?>(null) }
    var usernameValid by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(usernameDraft) {
      val clean = usernameDraft.trim().lowercase()
      if (clean == user?.username?.lowercase()) {
        usernameMessage = null
        usernameValid = true
        checkingUsername = false
        return@LaunchedEffect
      }
      if (clean.length < 3 || !clean.matches(USERNAME_ALLOWED_REGEX)) {
        usernameMessage = "3-24 chars: lowercase a-z, 0-9, . and @ only"
        usernameValid = false
        return@LaunchedEffect
      }
      checkingUsername = true
      delay(350L)
      runCatching { socialRepo.checkUsernameAvailable(clean) }
        .onSuccess { res ->
          usernameValid = res.available
          usernameMessage =
            if (res.available) "${formatHandle(res.username)} is available"
            else (res.reason ?: "${formatHandle(res.username)} is already taken")
        }
        .onFailure {
          usernameMessage = null
          usernameValid = true
        }
      checkingUsername = false
    }

    DefaultDialog(
      onDismiss = { if (!saving) showEditDialog = false },
      title = { Text("Edit Profile") },
      buttons = {
        TextButton(onClick = { showEditDialog = false }, enabled = !saving) {
          Text("Cancel")
        }
        Button(
          onClick = {
            saving = true
            saveError = null
            scope.launch {
              runCatching {
                  socialRepo.updateProfile(
                    displayName = displayNameDraft.trim(),
                    username = usernameDraft.trim().lowercase(),
                  )
                }
                .onSuccess {
                  saving = false
                  showEditDialog = false
                  Toast.makeText(context, "Profile saved", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                  saving = false
                  saveError = err.message ?: "Failed to save profile"
                }
            }
          },
          enabled = !saving && !checkingUsername && usernameValid && usernameDraft.trim().length >= 3,
        ) {
          Text(if (saving) "Saving..." else "Save")
        }
      },
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = displayNameDraft,
          onValueChange = { displayNameDraft = it },
          label = { Text("Display Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = usernameDraft,
          onValueChange = { input ->
            val filtered =
              input.lowercase().filter { ch ->
                ch in 'a'..'z' || ch in '0'..'9' || ch == '.' || ch == '@'
              }
            if (filtered.length <= 24) {
              usernameDraft = filtered
            }
          },
          label = { Text("Username (a-z, 0-9, . and @)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        usernameMessage?.let { msg ->
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color =
              if (usernameValid) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.error,
          )
        }
        saveError?.let { err ->
          Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

private val USERNAME_ALLOWED_REGEX = Regex("^[a-z0-9.@]{3,24}$")

private fun formatHandle(username: String): String =
  if (username.startsWith("@")) username else "@$username"

@Composable
private fun ProfileStatPill(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun FriendAvatar(url: String, name: String) {
  if (url.isNotBlank()) {
    AsyncImage(
      model = url,
      contentDescription = name,
      contentScale = ContentScale.Crop,
      modifier = Modifier.size(44.dp).clip(CircleShape),
    )
  } else {
    Box(
      modifier =
        Modifier.size(44.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = name.ifBlank { "H" }.take(1).uppercase(),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}
