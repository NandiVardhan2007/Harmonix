package com.nandu.harmonix.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.Text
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
import com.nandu.harmonix.data.backend.BackendEntryPoint
import com.nandu.harmonix.data.backend.FriendUserCard
import com.nandu.harmonix.playback.queues.YouTubeQueue
import com.nandu.harmonix.ui.component.IconButton as HarmonixIconButton
import com.nandu.harmonix.ui.component.Material3SettingsGroup
import com.nandu.harmonix.ui.component.Material3SettingsItem
import com.nandu.harmonix.ui.utils.backToMain
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
  navController: NavController,
  @Suppress("UNUSED_PARAMETER") snackbarHostState: SnackbarHostState,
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
  val friendsOverview by socialRepo.friendsOverview.collectAsState()

  var refreshing by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var searchResults by remember { mutableStateOf<List<FriendUserCard>>(emptyList()) }
  var searching by remember { mutableStateOf(false) }

  suspend fun reloadFriends() {
    if (cloudUser == null) return
    refreshing = true
    runCatching { socialRepo.refreshFriends() }
    refreshing = false
  }

  LaunchedEffect(cloudUser) {
    if (cloudUser != null) {
      reloadFriends()
    }
  }

  // Live refresh friends' listening status while screen is visible.
  LaunchedEffect(cloudUser) {
    while (cloudUser != null) {
      delay(20_000L)
      runCatching { socialRepo.refreshFriends() }
    }
  }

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

  val cardColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Friends", fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
          HarmonixIconButton(
            onClick = navController::navigateUp,
            onLongClick = navController::backToMain,
          ) {
            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
          }
        },
        actions = {
          IconButton(onClick = { navController.navigate("profile") }) {
            Icon(Icons.Rounded.AccountCircle, contentDescription = "Your Profile")
          }
          IconButton(
            onClick = { scope.launch { reloadFriends() } },
            enabled = !refreshing,
          ) {
            if (refreshing) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Friends")
            }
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
      // 1. Add Friends by Username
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
              text = "Find & Add Friends",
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

      // 2. Incoming Friend Requests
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

      // 3. Friends List with Live Listening Activity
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

      // 4. Listen Together & Profile Shortcuts
      item {
        Material3SettingsGroup(
          title = "Social",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.group_outlined),
                title = { Text("Harmonix Jam Sessions") },
                description = { Text("Listen together with friends in real time") },
                onClick = { navController.navigate("listen_together_from_topbar") },
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.account),
                title = { Text("Your Profile") },
                description = { Text("Manage username, avatar, stats & live listening visibility") },
                onClick = { navController.navigate("profile") },
              ),
            ),
        )
      }
    }
  }
}

internal fun formatHandle(username: String): String =
  if (username.startsWith("@")) username else "@$username"

@Composable
internal fun FriendAvatar(url: String, name: String) {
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
