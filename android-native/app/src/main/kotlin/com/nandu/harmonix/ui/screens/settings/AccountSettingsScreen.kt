package com.nandu.harmonix.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.utils.parseCookieString
import com.nandu.harmonix.LocalPlayerAwareWindowInsets
import com.nandu.harmonix.R
import com.nandu.harmonix.constants.*
import com.nandu.harmonix.constants.SavedAccountsKey
import com.nandu.harmonix.models.AccountData
import com.nandu.harmonix.ui.component.*
import com.nandu.harmonix.ui.utils.backToMain
import com.nandu.harmonix.utils.rememberPreference
import com.nandu.harmonix.viewmodels.AccountSettingsViewModel
import com.nandu.harmonix.viewmodels.HomeViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccountSettingsScreen(
  navController: NavController,
  scrollBehavior: TopAppBarScrollBehavior,
  highlightKey: String? = null,
) {
  val scrollState = androidx.compose.foundation.rememberScrollState()

  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current

  val (accountNamePref, _) = rememberPreference(AccountNameKey, "")
  val (accountEmail, _) = rememberPreference(AccountEmailKey, "")
  val (accountChannelHandle, _) = rememberPreference(AccountChannelHandleKey, "")
  val (innerTubeCookie, onInnerTubeCookieChange) = rememberPreference(InnerTubeCookieKey, "")
  val (visitorData, _) = rememberPreference(VisitorDataKey, "")
  val (dataSyncId, _) = rememberPreference(DataSyncIdKey, "")
  val (savedAccountsJson, onSavedAccountsJsonChange) = rememberPreference(SavedAccountsKey, "[]")

  val (listenBrainzEnabled, onListenBrainzEnabledChange) =
    rememberPreference(ListenBrainzEnabledKey, false)
  val (listenBrainzToken, onListenBrainzTokenChange) = rememberPreference(ListenBrainzTokenKey, "")

  val isLoggedIn = remember(innerTubeCookie) { "SAPISID" in parseCookieString(innerTubeCookie) }
  val (useLoginForBrowse, onUseLoginForBrowseChange) = rememberPreference(UseLoginForBrowse, true)
  val (ytmSync, onYtmSyncChange) = rememberPreference(YtmSyncKey, true)

  val homeViewModel: HomeViewModel = hiltViewModel()
  val accountSettingsViewModel: AccountSettingsViewModel = hiltViewModel()
  val accountName by homeViewModel.accountName.collectAsState()
  val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()

  val cloudEntryPoint = remember {
    dagger.hilt.android.EntryPointAccessors.fromApplication(
      context.applicationContext,
      com.nandu.harmonix.cloud.CloudEntryPoint::class.java,
    )
  }
  val navidromeRepo = remember { cloudEntryPoint.navidromeRepository() }
  val jellyfinRepo = remember { cloudEntryPoint.jellyfinRepository() }

  val navidromeConnected by navidromeRepo.isLoggedInFlow.collectAsState()
  val navidromeServer by navidromeRepo.serverUrlFlow.collectAsState()
  val navidromeUser by navidromeRepo.usernameFlow.collectAsState()

  val jellyfinConnected by jellyfinRepo.isLoggedInFlow.collectAsState()
  val jellyfinServer by jellyfinRepo.serverUrlFlow.collectAsState()
  val jellyfinUser by jellyfinRepo.usernameFlow.collectAsState()

  val backendEntryPoint = remember {
    dagger.hilt.android.EntryPointAccessors.fromApplication(
      context.applicationContext,
      com.nandu.harmonix.data.backend.BackendEntryPoint::class.java,
    )
  }
  val authRepo = remember { backendEntryPoint.authRepository() }
  val cloudSyncRepo = remember { backendEntryPoint.cloudSyncRepository() }
  val deviceLoginRepo = remember { backendEntryPoint.deviceLoginRepository() }
  val supportRepo = remember { backendEntryPoint.supportRepository() }
  val cloudUser by authRepo.currentUser.collectAsState()
  val pendingDeviceRequests by deviceLoginRepo.pendingRequests.collectAsState()
  val backendScope = rememberCoroutineScope()

  var showCloudAuthDialog by remember { mutableStateOf(false) }
  var showDeviceApprovalsDialog by remember { mutableStateOf(false) }
  var showFeedbackDialog by remember { mutableStateOf(false) }
  var cloudSyncEnabled by remember { mutableStateOf(cloudSyncRepo.isEnabled()) }
  var cloudSyncBusy by remember { mutableStateOf(false) }

  var showToken by remember { mutableStateOf(false) }
  var showTokenEditor by remember { mutableStateOf(false) }
  var showLogoutDialog by remember { mutableStateOf(false) }
  var showListenBrainzTokenEditor by remember { mutableStateOf(false) }

  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.account)) },
        navigationIcon = {
          IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
          }
        },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { padding ->
    Column(
      modifier =
        Modifier.padding(padding)
          .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
          )
          .verticalScroll(scrollState)
          .padding(horizontal = 16.dp),
    ) {
      Spacer(modifier = Modifier.height(16.dp))

      val savedAccounts =
        try {
          Json.decodeFromString<List<AccountData>>(savedAccountsJson)
        } catch (e: Exception) {
          emptyList()
        }

      LaunchedEffect(isLoggedIn, innerTubeCookie, accountImageUrl, accountName) {
        val nameToUse = if (accountNamePref.isNotBlank()) accountNamePref else accountName
        if (isLoggedIn && nameToUse.isNotBlank() && nameToUse != "Guest") {
          val mutableAccounts = savedAccounts.toMutableList()
          val index = mutableAccounts.indexOfFirst { it.cookie == innerTubeCookie }
          if (index == -1) {
            mutableAccounts.add(
              AccountData(
                name = nameToUse,
                email = accountEmail,
                channelHandle = accountChannelHandle,
                cookie = innerTubeCookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId,
                avatarUrl = accountImageUrl ?: "",
              ),
            )
            onSavedAccountsJsonChange(Json.encodeToString(mutableAccounts))
          } else if (
            mutableAccounts[index].name.isBlank() || mutableAccounts[index].avatarUrl.isBlank()
          ) {
            mutableAccounts[index] =
              mutableAccounts[index].copy(
                name = nameToUse,
                avatarUrl = accountImageUrl ?: mutableAccounts[index].avatarUrl,
              )
            onSavedAccountsJsonChange(Json.encodeToString(mutableAccounts))
          }
        }
      }

      if (savedAccounts.isNotEmpty()) {
        Material3SettingsGroup(
          scrollState = scrollState,
          title = "Switch Accounts",
          items =
            savedAccounts.map { account ->
              Material3SettingsItem(
                icon =
                  if (account.avatarUrl.isNotBlank()) null else painterResource(R.drawable.login),
                title = {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (account.avatarUrl.isNotBlank()) {
                      AsyncImage(
                        model = account.avatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(CircleShape),
                      )
                      Spacer(modifier = Modifier.width(12.dp))
                    }
                    Column {
                      Text(
                        text = account.name,
                        color =
                          if (account.cookie == innerTubeCookie) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurface,
                        style =
                          MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                      )
                      if (account.email.isNotBlank()) {
                        Text(text = account.email, style = MaterialTheme.typography.bodySmall)
                      }
                    }
                  }
                },
                trailingContent = {
                  if (account.cookie != innerTubeCookie) {
                    IconButton(
                      onClick = {
                        val mutableAccounts = savedAccounts.toMutableList()
                        mutableAccounts.remove(account)
                        onSavedAccountsJsonChange(Json.encodeToString(mutableAccounts))
                      },
                    ) {
                      Icon(painterResource(R.drawable.close), contentDescription = "Remove Account")
                    }
                  } else {
                    OutlinedButton(
                      onClick = { showLogoutDialog = true },
                      colors =
                        ButtonDefaults.outlinedButtonColors(
                          containerColor = MaterialTheme.colorScheme.surfaceContainer,
                          contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                      Text(stringResource(R.string.action_logout))
                    }
                  }
                },
                onClick = {
                  if (account.cookie != innerTubeCookie) {
                    accountSettingsViewModel.saveTokenAndRestart(
                      context = context,
                      cookie = account.cookie,
                      visitorData = account.visitorData,
                      dataSyncId = account.dataSyncId,
                      accountName = account.name,
                      accountEmail = account.email,
                      accountChannelHandle = account.channelHandle,
                    )
                  }
                },
              )
            } +
              listOf(
                Material3SettingsItem(
                  icon = painterResource(R.drawable.add),
                  title = { Text("Add another account") },
                  onClick = { navController.navigate("login") },
                ),
              ),
        )
        Spacer(modifier = Modifier.height(16.dp))
      } else {
        Material3SettingsGroup(
          scrollState = scrollState,
          title = "Accounts",
          items =
            listOf(
              Material3SettingsItem(
                icon =
                  if (isLoggedIn && !accountImageUrl.isNullOrBlank()) null
                  else painterResource(R.drawable.login),
                title = {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLoggedIn && !accountImageUrl.isNullOrBlank()) {
                      AsyncImage(
                        model = accountImageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(CircleShape),
                      )
                      Spacer(modifier = Modifier.width(12.dp))
                    }
                    Text(
                      text = if (isLoggedIn) accountName else "Log In",
                      color = MaterialTheme.colorScheme.primary,
                      style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                  }
                },
                trailingContent =
                  if (isLoggedIn)
                    ({
                      OutlinedButton(
                        onClick = { showLogoutDialog = true },
                        colors =
                          ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                          ),
                      ) {
                        Text(stringResource(R.string.action_logout))
                      }
                    })
                  else null,
                onClick = { if (!isLoggedIn) navController.navigate("login") },
              ),
            ) +
              if (isLoggedIn) {
                listOf(
                  Material3SettingsItem(
                    icon = painterResource(R.drawable.add),
                    title = { Text("Add another account") },
                    onClick = { navController.navigate("login") },
                  ),
                )
              } else emptyList(),
        )
        Spacer(modifier = Modifier.height(16.dp))
      }

      Material3SettingsGroup(
        scrollState = scrollState,
        title = stringResource(R.string.advanced_login),
        items =
          listOf(
            Material3SettingsItem(
              isHighlighted =
                (highlightKey == stringResource(R.string.advanced_login) ||
                  highlightKey == stringResource(R.string.token_shown) ||
                  highlightKey == stringResource(R.string.token_hidden)),
              icon = painterResource(R.drawable.token),
              title = {
                Text(
                  when {
                    !isLoggedIn -> stringResource(R.string.advanced_login)
                    showToken -> stringResource(R.string.token_shown)
                    else -> stringResource(R.string.token_hidden)
                  },
                )
              },
              onClick = {
                if (!isLoggedIn) showTokenEditor = true
                else if (!showToken) showToken = true else showTokenEditor = true
              },
            ),
          ),
      )

      Spacer(modifier = Modifier.height(16.dp))

      if (isLoggedIn) {

        Spacer(modifier = Modifier.height(16.dp))

        Material3SettingsGroup(
          scrollState = scrollState,
          title = stringResource(R.string.settings_section_player_content),
          items =
            listOf(
              Material3SettingsItem(
                isHighlighted = (highlightKey == stringResource(R.string.more_content)),
                icon = painterResource(R.drawable.add_circle),
                title = { Text(stringResource(R.string.more_content)) },
                description = { Text(stringResource(R.string.more_content_desc)) },
                trailingContent = {
                  Switch(
                    checked = useLoginForBrowse,
                    onCheckedChange = {
                      YouTube.useLoginForBrowse = it
                      onUseLoginForBrowseChange(it)
                    },
                    thumbContent = {
                      Icon(
                        painter =
                          painterResource(
                            id = if (useLoginForBrowse) R.drawable.check else R.drawable.close,
                          ),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                      )
                    },
                  )
                },
                onClick = {
                  val newValue = !useLoginForBrowse
                  YouTube.useLoginForBrowse = newValue
                  onUseLoginForBrowseChange(newValue)
                },
              ),
              Material3SettingsItem(
                isHighlighted = (highlightKey == stringResource(R.string.yt_sync)),
                icon = painterResource(R.drawable.cached),
                title = { Text(stringResource(R.string.yt_sync)) },
                description = { Text(stringResource(R.string.yt_sync_desc)) },
                trailingContent = {
                  Switch(
                    checked = ytmSync,
                    onCheckedChange = onYtmSyncChange,
                    thumbContent = {
                      Icon(
                        painter =
                          painterResource(id = if (ytmSync) R.drawable.check else R.drawable.close),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                      )
                    },
                  )
                },
                onClick = { onYtmSyncChange(!ytmSync) },
              ),
            ),
        )

        Spacer(modifier = Modifier.height(16.dp))
      }

      Material3SettingsGroup(
        scrollState = scrollState,
        title = "Personal Cloud",
        items =
          listOf(
            Material3SettingsItem(
              icon = painterResource(R.drawable.ic_navidrome_md3),
              title = { Text("Subsonic / Navidrome") },
              description = {
                Text(
                  if (navidromeConnected)
                    "Connected: ${navidromeServer ?: ""} (${navidromeUser ?: ""})"
                  else "Stream lossless audio from your Subsonic/Navidrome server",
                )
              },
              trailingContent =
                if (navidromeConnected) {
                  {
                    Icon(
                      painter = painterResource(R.drawable.check),
                      contentDescription = "Connected",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                } else null,
              onClick = {
                if (navidromeConnected) {
                  navController.navigate("settings/navidrome_dashboard")
                } else {
                  navController.navigate("settings/navidrome_login")
                }
              },
            ),
            Material3SettingsItem(
              icon = painterResource(R.drawable.ic_jellyfin),
              title = { Text("Jellyfin") },
              description = {
                Text(
                  if (jellyfinConnected)
                    "Connected: ${jellyfinServer ?: ""} (${jellyfinUser ?: ""})"
                  else "Direct bit-exact lossless streaming from Jellyfin media server",
                )
              },
              trailingContent =
                if (jellyfinConnected) {
                  {
                    Icon(
                      painter = painterResource(R.drawable.check),
                      contentDescription = "Connected",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                } else null,
              onClick = {
                if (jellyfinConnected) {
                  navController.navigate("settings/jellyfin_dashboard")
                } else {
                  navController.navigate("settings/jellyfin_login")
                }
              },
            ),
          ),
      )

      Spacer(modifier = Modifier.height(16.dp))

      Material3SettingsGroup(
        scrollState = scrollState,
        title = "Harmonix Cloud",
        items =
          listOfNotNull(
            Material3SettingsItem(
              icon = painterResource(R.drawable.account),
              title = {
                Text(if (cloudUser != null) "Harmonix Account" else "Sign in to Harmonix Cloud")
              },
              description = {
                Text(
                  cloudUser?.email
                    ?: "Sync likes, playlists, and device approvals across Android & Desktop",
                )
              },
              onClick = { showCloudAuthDialog = true },
            ),
            if (cloudUser != null) {
              Material3SettingsItem(
                icon = painterResource(R.drawable.sync),
                title = { Text("Cloud Library Sync") },
                description = {
                  Text(
                    when {
                      cloudSyncBusy -> "Syncing..."
                      cloudSyncEnabled -> "Tap to sync now"
                      else -> "Disabled (tap to enable & sync)"
                    },
                  )
                },
                onClick = {
                  if (!cloudSyncBusy) {
                    cloudSyncBusy = true
                    if (!cloudSyncEnabled) {
                      cloudSyncRepo.setEnabled(true)
                      cloudSyncEnabled = true
                    }
                    backendScope.launch {
                      runCatching { cloudSyncRepo.syncNow() }
                        .onSuccess {
                          android.widget.Toast.makeText(
                              context,
                              "Cloud library synced",
                              android.widget.Toast.LENGTH_SHORT,
                            )
                            .show()
                        }
                        .onFailure { err ->
                          android.widget.Toast.makeText(
                              context,
                              err.message ?: "Cloud sync failed",
                              android.widget.Toast.LENGTH_LONG,
                            )
                            .show()
                        }
                      cloudSyncBusy = false
                    }
                  }
                },
              )
            } else null,
            if (cloudUser != null) {
              Material3SettingsItem(
                icon = painterResource(R.drawable.cloud),
                title = { Text("Device Approvals") },
                description = {
                  Text(
                    if (pendingDeviceRequests.isNotEmpty())
                      "${pendingDeviceRequests.size} pending request(s)"
                    else "Review desktop/web sign-in requests",
                  )
                },
                onClick = {
                  backendScope.launch { runCatching { deviceLoginRepo.refreshPending() } }
                  showDeviceApprovalsDialog = true
                },
              )
            } else null,
            Material3SettingsItem(
              icon = painterResource(R.drawable.info),
              title = { Text("Send Feedback") },
              description = { Text("Report a bug or suggest a feature to Harmonix support") },
              onClick = { showFeedbackDialog = true },
            ),
          ),
      )

      Spacer(modifier = Modifier.height(16.dp))

      Material3SettingsGroup(
        scrollState = scrollState,
        title = stringResource(R.string.integrations),
        items =
          listOf(
            Material3SettingsItem(
              isHighlighted =
                (highlightKey == "Spotify" ||
                  highlightKey == "Integrations" ||
                  highlightKey == stringResource(R.string.integrations)),
              icon = painterResource(R.drawable.ic_spotify),
              title = { Text("Spotify") },
              description = { Text("Connect Spotify for recommendations") },
              onClick = { navController.navigate("settings/spotify_import") },
            ),
            Material3SettingsItem(
              isHighlighted = (highlightKey == stringResource(R.string.discord)),
              icon = painterResource(R.drawable.discord),
              title = { Text(stringResource(R.string.discord)) },
              description = { Text(stringResource(R.string.discord_integration_desc)) },
              onClick = { navController.navigate("settings/discord") },
            ),
            Material3SettingsItem(
              isHighlighted = (highlightKey == stringResource(R.string.lastfm_integration)),
              icon = painterResource(R.drawable.ic_lastfm),
              title = { Text(stringResource(R.string.lastfm_integration)) },
              description = { Text(stringResource(R.string.lastfm_integration_desc)) },
              onClick = { navController.navigate("settings/lastfm") },
            ),
          ),
      )
    }

    if (showTokenEditor) {
      val text =
        """
                ***INNERTUBE COOKIE*** =$innerTubeCookie
                ***VISITOR DATA*** =$visitorData
                ***DATASYNC ID*** =$dataSyncId
                ***ACCOUNT NAME*** =$accountNamePref
                ***ACCOUNT EMAIL*** =$accountEmail
                ***ACCOUNT CHANNEL HANDLE*** =$accountChannelHandle
            """
          .trimIndent()

      TextFieldDialog(
        initialTextFieldValue = TextFieldValue(text),
        onDone = { data ->
          var cookie = ""
          var visitorDataValue = ""
          var dataSyncIdValue = ""
          var accountNameValue = ""
          var accountEmailValue = ""
          var accountChannelHandleValue = ""

          data.split("\n").forEach {
            when {
              it.startsWith("***INNERTUBE COOKIE*** =") -> cookie = it.substringAfter("=")
              it.startsWith("***VISITOR DATA*** =") -> visitorDataValue = it.substringAfter("=")
              it.startsWith("***DATASYNC ID*** =") -> dataSyncIdValue = it.substringAfter("=")
              it.startsWith("***ACCOUNT NAME*** =") -> accountNameValue = it.substringAfter("=")
              it.startsWith("***ACCOUNT EMAIL*** =") -> accountEmailValue = it.substringAfter("=")
              it.startsWith("***ACCOUNT CHANNEL HANDLE*** =") ->
                accountChannelHandleValue = it.substringAfter("=")
            }
          }
          accountSettingsViewModel.saveTokenAndRestart(
            context = context,
            cookie = cookie,
            visitorData = visitorDataValue,
            dataSyncId = dataSyncIdValue,
            accountName = accountNameValue,
            accountEmail = accountEmailValue,
            accountChannelHandle = accountChannelHandleValue,
          )
        },
        onDismiss = { showTokenEditor = false },
        singleLine = false,
        maxLines = 8,
        isInputValid = { fullText ->
          val cookieLine = fullText.lines().find { it.startsWith("***INNERTUBE COOKIE*** =") }
          val cookieValue = cookieLine?.substringAfter("***INNERTUBE COOKIE*** =")?.trim() ?: ""
          cookieValue.isNotEmpty() && "SAPISID" in parseCookieString(cookieValue)
        },
        extraContent = { InfoLabel(text = stringResource(R.string.token_adv_login_description)) },
      )
    }
    if (showLogoutDialog) {
      DefaultDialog(
        onDismiss = { showLogoutDialog = false },
        title = { Text(stringResource(R.string.logout_dialog_title)) },
        buttons = {
          Column(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                accountSettingsViewModel.logoutKeepData(context, onInnerTubeCookieChange)
                showLogoutDialog = false
                navController.navigateUp()
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(stringResource(R.string.logout_keep_data))
            }

            FilledTonalButton(
              onClick = {
                accountSettingsViewModel.logoutAndClearSyncedContent(
                  context,
                  onInnerTubeCookieChange,
                )
                showLogoutDialog = false
              },
              modifier = Modifier.fillMaxWidth(),
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
              Text(stringResource(R.string.logout_clear_data))
            }

            TextButton(onClick = { showLogoutDialog = false }, modifier = Modifier.fillMaxWidth()) {
              Text(stringResource(android.R.string.cancel))
            }
          }
        },
      ) {
        Text(
          text = stringResource(R.string.logout_dialog_message),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(bottom = 8.dp),
        )
      }
    }

    if (showListenBrainzTokenEditor) {
      TextFieldDialog(
        initialTextFieldValue = TextFieldValue(listenBrainzToken),
        onDone = { data ->
          onListenBrainzTokenChange(data)
          showListenBrainzTokenEditor = false
        },
        onDismiss = { showListenBrainzTokenEditor = false },
        singleLine = true,
        maxLines = 1,
        isInputValid = { it.isNotEmpty() },
        extraContent = {
          InfoLabel(text = stringResource(R.string.listenbrainz_scrobbling_description))
        },
      )
    }

    if (showCloudAuthDialog) {
      var emailText by remember { mutableStateOf("") }
      var passwordText by remember { mutableStateOf("") }
      var otpText by remember { mutableStateOf("") }
      var authMode by remember { mutableStateOf("signin") } // signin | signup_otp | reset_request | reset_confirm
      var authError by remember { mutableStateOf<String?>(null) }
      var authBusy by remember { mutableStateOf(false) }

      DefaultDialog(
        onDismiss = { if (!authBusy) showCloudAuthDialog = false },
        title = {
          Text(
            when {
              cloudUser != null -> "Harmonix Account"
              authMode == "reset_request" || authMode == "reset_confirm" -> "Reset Password"
              authMode == "signup_otp" -> "Verify Email"
              else -> "Harmonix Cloud Sign In"
            },
          )
        },
        buttons = {
          if (cloudUser != null) {
            TextButton(onClick = { showCloudAuthDialog = false }) { Text("Close") }
            Button(
              onClick = {
                authBusy = true
                backendScope.launch {
                  authRepo.signOut()
                  authBusy = false
                  showCloudAuthDialog = false
                }
              },
              enabled = !authBusy,
            ) {
              Text("Sign Out")
            }
          } else {
            TextButton(onClick = { showCloudAuthDialog = false }, enabled = !authBusy) {
              Text(stringResource(android.R.string.cancel))
            }
            if (authMode == "signin") {
              TextButton(
                onClick = {
                  authBusy = true
                  authError = null
                  backendScope.launch {
                    runCatching { authRepo.signUp(emailText, passwordText) }
                      .onSuccess { authMode = "signup_otp" }
                      .onFailure { authError = it.message ?: "Sign up failed" }
                    authBusy = false
                  }
                },
                enabled = !authBusy && emailText.isNotBlank() && passwordText.length >= 6,
              ) {
                Text("Sign Up")
              }
            }
            Button(
              onClick = {
                authBusy = true
                authError = null
                backendScope.launch {
                  runCatching {
                    when (authMode) {
                      "signup_otp" -> {
                        authRepo.confirmSignupOtp(emailText, otpText)
                        runCatching { deviceLoginRepo.registerSession() }
                        showCloudAuthDialog = false
                      }
                      "reset_request" -> {
                        authRepo.requestPasswordReset(emailText)
                        passwordText = ""
                        otpText = ""
                        authMode = "reset_confirm"
                      }
                      "reset_confirm" -> {
                        authRepo.confirmPasswordReset(emailText, otpText, passwordText)
                        authMode = "signin"
                        android.widget.Toast.makeText(
                            context,
                            "Password updated. Sign in with your new password.",
                            android.widget.Toast.LENGTH_LONG,
                          )
                          .show()
                      }
                      else -> {
                        authRepo.signInWithPassword(emailText, passwordText)
                        runCatching { deviceLoginRepo.registerSession() }
                        showCloudAuthDialog = false
                      }
                    }
                  }.onFailure { authError = it.message ?: "Authentication failed" }
                  authBusy = false
                }
              },
              enabled =
                !authBusy &&
                  emailText.isNotBlank() &&
                  when (authMode) {
                    "signup_otp" -> otpText.isNotBlank()
                    "reset_request" -> true
                    "reset_confirm" -> otpText.isNotBlank() && passwordText.length >= 6
                    else -> passwordText.isNotBlank()
                  },
            ) {
              Text(
                when (authMode) {
                  "signup_otp" -> "Verify Code"
                  "reset_request" -> "Send Code"
                  "reset_confirm" -> "Set Password"
                  else -> "Sign In"
                },
              )
            }
          }
        },
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (cloudUser != null) {
            Text("Signed in as ${cloudUser?.email ?: ""}")
          } else {
            OutlinedTextField(
              value = emailText,
              onValueChange = { emailText = it },
              label = { Text("Email") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            if (authMode == "signin" || authMode == "reset_confirm") {
              OutlinedTextField(
                value = passwordText,
                onValueChange = { passwordText = it },
                label = { Text(if (authMode == "reset_confirm") "New Password" else "Password") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
            if (authMode == "signup_otp" || authMode == "reset_confirm") {
              OutlinedTextField(
                value = otpText,
                onValueChange = { otpText = it },
                label = { Text("6-digit Email Code") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
            if (authMode == "signin") {
              TextButton(
                onClick = {
                  authError = null
                  authMode = "reset_request"
                },
                modifier = Modifier.align(Alignment.End),
              ) {
                Text("Forgot password?")
              }
              OutlinedButton(
                onClick = {
                  backendScope.launch {
                    runCatching { authRepo.googleOAuthUrl() }
                      .onSuccess { url -> uriHandler.openUri(url) }
                      .onFailure { authError = it.message ?: "Google sign-in unavailable" }
                  }
                },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Continue with Google")
              }
            } else {
              TextButton(
                onClick = {
                  authError = null
                  authMode = "signin"
                },
                modifier = Modifier.align(Alignment.End),
              ) {
                Text("Back to Sign In")
              }
            }
            authError?.let {
              Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }
    }

    if (showDeviceApprovalsDialog) {
      DefaultDialog(
        onDismiss = { showDeviceApprovalsDialog = false },
        title = { Text("Pending Device Approvals") },
        buttons = {
          TextButton(onClick = { showDeviceApprovalsDialog = false }) { Text("Close") }
        },
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (pendingDeviceRequests.isEmpty()) {
            Text("No pending device login requests.")
          } else {
            pendingDeviceRequests.forEach { req ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(req.device_name, fontWeight = FontWeight.Medium)
                  Text(req.device_type, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(
                  onClick = {
                    backendScope.launch { runCatching { deviceLoginRepo.deny(req.id) } }
                  },
                ) {
                  Text("Deny")
                }
                Button(
                  onClick = {
                    backendScope.launch { runCatching { deviceLoginRepo.approve(req.id) } }
                  },
                ) {
                  Text("Approve")
                }
              }
            }
          }
        }
      }
    }

    if (showFeedbackDialog) {
      var feedbackMsg by remember { mutableStateOf("") }
      var feedbackBusy by remember { mutableStateOf(false) }
      DefaultDialog(
        onDismiss = { if (!feedbackBusy) showFeedbackDialog = false },
        title = { Text("Send Feedback") },
        buttons = {
          TextButton(onClick = { showFeedbackDialog = false }, enabled = !feedbackBusy) {
            Text(stringResource(android.R.string.cancel))
          }
          Button(
            onClick = {
              feedbackBusy = true
              backendScope.launch {
                runCatching { supportRepo.submitFeedback(feedbackMsg) }
                  .onSuccess {
                    android.widget.Toast.makeText(
                        context,
                        "Feedback sent!",
                        android.widget.Toast.LENGTH_SHORT,
                      )
                      .show()
                    showFeedbackDialog = false
                  }
                  .onFailure { err ->
                    android.widget.Toast.makeText(
                        context,
                        err.message ?: "Failed to send feedback",
                        android.widget.Toast.LENGTH_LONG,
                      )
                      .show()
                  }
                feedbackBusy = false
              }
            },
            enabled = !feedbackBusy && feedbackMsg.isNotBlank(),
          ) {
            Text("Send")
          }
        },
      ) {
        OutlinedTextField(
          value = feedbackMsg,
          onValueChange = { feedbackMsg = it },
          label = { Text("Your message") },
          minLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    Spacer(modifier = Modifier.height(100.dp))
    Spacer(
      Modifier.windowInsetsPadding(
        LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom),
      ),
    )
  }
}
