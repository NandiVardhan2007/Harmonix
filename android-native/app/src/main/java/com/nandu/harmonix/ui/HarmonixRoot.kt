package com.nandu.harmonix.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nandu.harmonix.ui.album.AlbumScreen
import com.nandu.harmonix.ui.album.encodeAlbumArg
import com.nandu.harmonix.ui.artist.ArtistScreen
import com.nandu.harmonix.ui.artist.encodeArtistArg
import com.nandu.harmonix.ui.collection.CollectionScreen
import com.nandu.harmonix.ui.equalizer.EqualizerScreen
import com.nandu.harmonix.ui.stats.StatsScreen
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.OfflineBanner
import com.nandu.harmonix.ui.components.LocalTrackSheets
import com.nandu.harmonix.ui.components.TrackSheets
import com.nandu.harmonix.ui.components.rememberTrackSheetController
import com.nandu.harmonix.ui.home.HomeScreen
import com.nandu.harmonix.ui.library.LibraryScreen
import com.nandu.harmonix.ui.library.PlaylistScreen
import com.nandu.harmonix.ui.lyrics.LyricsScreen
import com.nandu.harmonix.ui.navigation.HarmonixNavBar
import com.nandu.harmonix.ui.navigation.TopLevelDestination
import com.nandu.harmonix.ui.player.MiniPlayer
import com.nandu.harmonix.ui.player.AmbientScreen
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.components.ShakeToShuffle
import com.nandu.harmonix.ui.settings.SettingsViewModel
import com.nandu.harmonix.ui.stats.StatsShareScreen
import com.nandu.harmonix.ui.player.NowPlayingScreen
import com.nandu.harmonix.ui.queue.QueueScreen
import com.nandu.harmonix.ui.settings.InfoTextScreen
import com.nandu.harmonix.ui.settings.LICENSES_SECTIONS
import com.nandu.harmonix.ui.settings.PRIVACY_SECTIONS
import com.nandu.harmonix.ui.settings.TERMS_SECTIONS
import com.nandu.harmonix.ui.settings.SettingsScreen
import com.nandu.harmonix.ui.sleep.SleepTimerCompletionDialog
import com.nandu.harmonix.ui.search.SearchScreen
import com.nandu.harmonix.ui.theme.AppMotion
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.ui.update.UpdateDialog
import com.nandu.harmonix.ui.update.UpdateViewModel
import kotlinx.coroutines.launch

/** Detail (non-tab) routes layered over the four top-level tabs. */
internal object Routes {
    const val NOW_PLAYING = "nowplaying"
    const val AMBIENT = "ambient"
    const val LYRICS = "lyrics"
    const val EQUALIZER = "equalizer"
    const val STATS = "stats"
    const val STATS_STORY = "stats/story"
    const val QUEUE = "queue"
    const val COLLECTION = "collection/{collectionId}"
    const val ALBUM = "album/{albumJson}"
    const val PLAYLIST = "playlist/{playlistId}"
    const val ONLINE_PLAYLIST = "online_playlist/{playlistId}"
    const val PODCAST_SHOW = "podcast_show/{showId}/{showTitle}"
    const val ARTIST = "artist/{artistName}"
    const val PRIVACY = "info/privacy"
    const val TERMS = "info/terms"
    const val LICENSES = "info/licenses"
    const val FEEDBACK = "feedback"
    const val AI_SETTINGS = "ai_settings"
    const val FM_RADIO = "fm_radio"
    fun collection(id: String) = "collection/$id"
    fun album(albumJson: String) = "album/$albumJson"
    fun playlist(id: String) = "playlist/$id"
    fun onlinePlaylist(id: String) = "online_playlist/${java.net.URLEncoder.encode(id, "UTF-8")}"
    fun podcastShow(id: String, title: String) = "podcast_show/${java.net.URLEncoder.encode(id, "UTF-8")}/${java.net.URLEncoder.encode(title, "UTF-8")}"
    fun artist(name: String) = "artist/${encodeArtistArg(name)}"
}

/**
 * Root shell. The four tabs (Home/Search/Library/Settings) sit under a flat nav bar with
 * the mini-player docked above it; detail screens (Now Playing, Collection, Album) push
 * on top. Now Playing is full-bleed (no chrome, slides up from the bottom); Collection and
 * Album keep the mini-player but drop the tab bar, matching the Flutter navigation.
 *
 * Provides the app-wide [LocalSnackbar] + [LocalTrackSheets] so any [TrackTile]/screen can
 * raise the shared options/add-to-playlist sheets and SnackBars (ports what the Flutter
 * app did via `ScaffoldMessenger` + `TrackTile.showTrackOptionsSheet`).
 */
@Composable
fun HarmonixRoot(
    openNowPlayingSignal: StateFlow<Int> = MutableStateFlow(0),
    openLyricsSignal: StateFlow<Int> = MutableStateFlow(0),
    deepLinkManager: com.nandu.harmonix.ui.navigation.DeepLinkManager? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topLevel = backStackEntry?.destination?.hierarchy
        ?.firstNotNullOfOrNull { dest ->
            TopLevelDestination.entries.firstOrNull { it.route == dest.route }
        }
        ?: TopLevelDestination.Home

    val isNowPlaying = currentRoute == Routes.NOW_PLAYING
    val isAmbient = currentRoute == Routes.AMBIENT
    val isDetail = currentRoute == Routes.COLLECTION || currentRoute == Routes.ALBUM ||
        currentRoute == Routes.PLAYLIST || currentRoute == Routes.QUEUE ||
        currentRoute == Routes.ARTIST || currentRoute == Routes.PRIVACY ||
        currentRoute == Routes.TERMS || currentRoute == Routes.LICENSES ||
        currentRoute == Routes.STATS || currentRoute == Routes.STATS_STORY ||
        currentRoute == Routes.LYRICS ||
        currentRoute == Routes.EQUALIZER ||
        currentRoute == Routes.ONLINE_PLAYLIST ||
        currentRoute == Routes.PODCAST_SHOW ||
        currentRoute == Routes.FEEDBACK ||
        currentRoute == Routes.AI_SETTINGS ||
        currentRoute == Routes.FM_RADIO
    // Tab bar only on top-level tabs; mini-player everywhere except the full-screen
    // Now Playing / Ambient surfaces.
    val showNavBar = !isNowPlaying && !isAmbient && !isDetail
    val showMiniPlayer = !isNowPlaying && !isAmbient

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val sheetController = rememberTrackSheetController()
    var showSupportSheet by remember { mutableStateOf(false) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }

    val openNowPlaying: () -> Unit = {
        navController.navigate(Routes.NOW_PLAYING) { launchSingleTop = true }
    }

    val openLyrics: () -> Unit = {
        navController.navigate(Routes.LYRICS) { launchSingleTop = true }
    }

    // Deep-link: notification / widget tap bumps the signal → open Now Playing.
    val openNowPlayingTick by openNowPlayingSignal.collectAsStateWithLifecycle()
    LaunchedEffect(openNowPlayingTick) {
        if (openNowPlayingTick > 0) openNowPlaying()
    }

    // Deep-link: widget live lyrics card tap bumps the signal → open Lyrics directly.
    val openLyricsTick by openLyricsSignal.collectAsStateWithLifecycle()
    LaunchedEffect(openLyricsTick) {
        if (openLyricsTick > 0) openLyrics()
    }

    val showSnackbar: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // Collect global deep-link and shared-music events (Spotify/YouTube/JioSaavn/Harmonix)
    LaunchedEffect(deepLinkManager) {
        deepLinkManager?.events?.collect { event ->
            when (event) {
                is com.nandu.harmonix.ui.navigation.DeepLinkEvent.OpenNowPlaying -> {
                    openNowPlaying()
                }
                is com.nandu.harmonix.ui.navigation.DeepLinkEvent.NavigateTo -> {
                    navController.navigate(event.route) {
                        launchSingleTop = true
                    }
                }
                is com.nandu.harmonix.ui.navigation.DeepLinkEvent.ShowMessage -> {
                    showSnackbar(event.message)
                }
            }
        }
    }

    // Opt-in shake-to-shuffle (toggle in Settings). Backed by the singleton PlaybackManager,
    // so a local PlayerViewModel here just forwards the toggle.
    val shakePlayer: PlayerViewModel = hiltViewModel()
    val shakeSettingsVm: SettingsViewModel = hiltViewModel()
    val shakeSettings by shakeSettingsVm.state.collectAsStateWithLifecycle()
    ShakeToShuffle(enabled = shakeSettings.shakeToShuffle) {
        shakePlayer.toggleShuffle()
        showSnackbar(if (shakePlayer.state.value.shuffle) "Shuffle on" else "Shuffle off")
    }

    CompositionLocalProvider(
        LocalSnackbar provides showSnackbar,
        LocalTrackSheets provides sheetController,
    ) {
        Scaffold(
            containerColor = HarmonixColors.Background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Column {
                    if (showMiniPlayer) {
                        MiniPlayer(onExpand = openNowPlaying)
                    }
                    if (showNavBar) {
                        HarmonixNavBar(
                            current = topLevel,
                            onSelect = { dest ->
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                OfflineBanner()
                NavHost(
                    navController = navController,
                    startDestination = TopLevelDestination.Home.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                ) {
                composable(TopLevelDestination.Home.route) {
                    HomeScreen(
                        onOpenCollection = { navController.navigate(Routes.collection(it)) },
                        onOpenOnlinePlaylist = { navController.navigate(Routes.onlinePlaylist(it)) },
                        onOpenPodcastShow = { id, title -> navController.navigate(Routes.podcastShow(id, title)) },
                        onOpenFmRadio = { navController.navigate(Routes.FM_RADIO) { launchSingleTop = true } },
                        onOpenStats = { navController.navigate(Routes.STATS) { launchSingleTop = true } },
                        onOpenDonate = { showSupportSheet = true },
                    )
                }
                composable(TopLevelDestination.Search.route) {
                    SearchScreen(
                        onOpenCollection = { navController.navigate(Routes.collection(it)) },
                        onOpenAlbum = { navController.navigate(Routes.album(encodeAlbumArg(it))) },
                        onOpenOnlinePlaylist = { navController.navigate(Routes.onlinePlaylist(it)) },
                        onOpenPodcastShow = { id, title -> navController.navigate(Routes.podcastShow(id, title)) },
                        deepLinkManager = deepLinkManager,
                    )
                }
                composable(TopLevelDestination.Library.route) {
                    val libVm: com.nandu.harmonix.ui.library.LibraryViewModel = hiltViewModel()
                    LibraryScreen(
                        onOpenPlaylist = { playlistId ->
                            val pl = libVm.playlists.value.firstOrNull { it.id == playlistId }
                            if (pl?.isOnline == true) {
                                navController.navigate(Routes.onlinePlaylist(playlistId))
                            } else {
                                navController.navigate(Routes.playlist(playlistId))
                            }
                        },
                        onOpenArtist = { navController.navigate(Routes.artist(it)) { launchSingleTop = true } },
                        onOpenAlbum = { navController.navigate(Routes.album(encodeAlbumArg(it))) },
                        onOpenPodcastShow = { id, title -> navController.navigate(Routes.podcastShow(id, title)) },
                        onOpenStats = { navController.navigate(Routes.STATS) { launchSingleTop = true } },
                        onOpenFmRadio = { navController.navigate(Routes.FM_RADIO) { launchSingleTop = true } },
                    )
                }
                composable(TopLevelDestination.Settings.route) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) { launchSingleTop = true } },
                        onOpenStats = { navController.navigate(Routes.STATS) { launchSingleTop = true } },
                        onOpenPrivacy = { navController.navigate(Routes.PRIVACY) { launchSingleTop = true } },
                        onOpenTerms = { navController.navigate(Routes.TERMS) { launchSingleTop = true } },
                        onOpenLicenses = { navController.navigate(Routes.LICENSES) { launchSingleTop = true } },
                        onOpenFeedback = { navController.navigate(Routes.FEEDBACK) { launchSingleTop = true } },
                        onOpenAiSettings = { navController.navigate(Routes.AI_SETTINGS) { launchSingleTop = true } },
                        onOpenFmRadio = { navController.navigate(Routes.FM_RADIO) { launchSingleTop = true } },
                        onOpenWhatsNew = { showWhatsNewDialog = true },
                        onOpenDonate = { showSupportSheet = true },
                    )
                }

                composable(Routes.COLLECTION) {
                    CollectionScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.ALBUM) {
                    AlbumScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.ARTIST,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    ArtistScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAlbum = { navController.navigate(Routes.album(encodeAlbumArg(it))) },
                    )
                }
                composable(Routes.PLAYLIST) { entry ->
                    PlaylistScreen(
                        playlistId = entry.arguments?.getString("playlistId").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = Routes.ONLINE_PLAYLIST,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    com.nandu.harmonix.ui.playlist.OnlinePlaylistDetailScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = Routes.PODCAST_SHOW,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    com.nandu.harmonix.ui.podcast.PodcastShowDetailScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = Routes.NOW_PLAYING,
                    // Expand: slide up while fading in for a richer sheet-open feel.
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } + fadeIn(tween(AppMotion.page)) },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } + fadeOut(tween(AppMotion.page)) },
                ) {
                    NowPlayingScreen(
                        onBack = { navController.popBackStack() },
                        onOpenLyrics = { navController.navigate(Routes.LYRICS) { launchSingleTop = true } },
                        onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) { launchSingleTop = true } },
                        onOpenQueue = { navController.navigate(Routes.QUEUE) { launchSingleTop = true } },
                        onOpenArtist = { navController.navigate(Routes.artist(it)) { launchSingleTop = true } },
                        onOpenAmbient = { navController.navigate(Routes.AMBIENT) { launchSingleTop = true } },
                    )
                }
                composable(
                    route = Routes.AMBIENT,
                    enterTransition = { fadeIn(tween(AppMotion.page)) },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                ) {
                    AmbientScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    route = Routes.QUEUE,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    QueueScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.EQUALIZER,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    EqualizerScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.STATS,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    StatsScreen(
                        onOpenArtist = { navController.navigate(Routes.artist(it)) { launchSingleTop = true } },
                        onBack = { navController.popBackStack() },
                        onShareStats = { navController.navigate(Routes.STATS_STORY) { launchSingleTop = true } },
                    )
                }
                composable(
                    route = Routes.STATS_STORY,
                    enterTransition = { fadeIn(tween(AppMotion.page)) },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                ) {
                    StatsShareScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.LYRICS,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    LyricsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.PRIVACY) {
                    InfoTextScreen("Privacy Policy", PRIVACY_SECTIONS, onBack = { navController.popBackStack() })
                }
                composable(Routes.TERMS) {
                    InfoTextScreen("Terms of Use", TERMS_SECTIONS, onBack = { navController.popBackStack() })
                }
                composable(Routes.LICENSES) {
                    InfoTextScreen("Open-Source Licenses", LICENSES_SECTIONS, onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.FEEDBACK,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    com.nandu.harmonix.ui.feedback.FeedbackScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.AI_SETTINGS,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    com.nandu.harmonix.ui.ai.AiSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.FM_RADIO,
                    enterTransition = { slideInVertically(tween(AppMotion.page)) { it } },
                    exitTransition = { fadeOut(tween(AppMotion.fast)) },
                    popExitTransition = { slideOutVertically(tween(AppMotion.page)) { it } },
                ) {
                    com.nandu.harmonix.ui.radio.FmRadioScreen(onBack = { navController.popBackStack() })
                }
            }
            }
        }
    }

    // Shared options / add-to-playlist sheets, driven by LocalTrackSheets.
    TrackSheets(
        controller = sheetController,
        onGoToArtist = { navController.navigate(Routes.artist(it)) { launchSingleTop = true } },
    )

    // App-wide sleep-timer completion prompt (ports the global listener in main.dart).
    SleepTimerCompletionDialog()

    // Silent update check on launch; the dialog appears only when a newer release exists
    // (ports the startup check in main.dart). Manual checks live in Settings.
    val updateVm: UpdateViewModel = hiltViewModel()
    val pendingUpdate by updateVm.available.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { updateVm.check(manual = false) }
    pendingUpdate?.let { UpdateDialog(info = it, vm = updateVm) }

    // Cloud library sync on launch to pull newest favorites and playlists from desktop/devices
    val rootLibraryVm: com.nandu.harmonix.ui.library.LibraryViewModel = hiltViewModel()
    LaunchedEffect(Unit) { rootLibraryVm.syncNow() }

    // Version Tracking: show What's New changelog dialog once after every app update
    val lastSeenVersion by shakeSettingsVm.lastSeenVersionCode.collectAsStateWithLifecycle(initialValue = -1)
    LaunchedEffect(lastSeenVersion) {
        if (lastSeenVersion in 0 until com.nandu.harmonix.BuildConfig.VERSION_CODE) {
            showWhatsNewDialog = true
        }
    }

    if (showWhatsNewDialog) {
        com.nandu.harmonix.ui.update.WhatsNewDialog(
            onDismiss = {
                showWhatsNewDialog = false
                shakeSettingsVm.setLastSeenVersionCode(com.nandu.harmonix.BuildConfig.VERSION_CODE)
            },
            onOpenDonate = {
                showSupportSheet = true
            },
        )
    }

    if (showSupportSheet) {
        com.nandu.harmonix.ui.components.SupportHarmonixSheet(
            onDismiss = { showSupportSheet = false },
        )
    }
}
