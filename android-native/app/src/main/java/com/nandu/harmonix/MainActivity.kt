package com.nandu.harmonix

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.nandu.harmonix.playback.PlaybackService
import com.nandu.harmonix.ui.HarmonixRoot
import com.nandu.harmonix.ui.auth.AuthScreen
import com.nandu.harmonix.ui.auth.AuthViewModel
import com.nandu.harmonix.ui.splash.AnimatedSplash
import com.nandu.harmonix.ui.settings.SettingsViewModel
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.ui.theme.HarmonixTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single-activity Compose host. Replaces the Flutter `MainActivity`
 * (which extended AudioServiceActivity). The old onboarding first-run gate is
 * gone; instead a required sign-in gate (see [AuthViewModel.session]) shows
 * [AuthScreen] until the user authenticates, then reveals the tabbed shell.
 *
 * Connects a [MediaController] to [PlaybackService] across the started lifecycle. The UI
 * drives playback through the injected PlaybackManager (via PlayerViewModel), but this
 * controller connection is what binds/starts the MediaSessionService so it can promote
 * itself to a foreground service and post the lock-screen notification while playing.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        /** Intent extra: tapping the media notification / widget opens the Now Playing screen. */
        const val EXTRA_OPEN_NOW_PLAYING = "com.nandu.harmonix.OPEN_NOW_PLAYING"
        /** Intent extra: tapping the widget live lyrics wing opens the full-screen Lyrics screen. */
        const val EXTRA_OPEN_LYRICS = "com.nandu.harmonix.OPEN_LYRICS"
    }

    @javax.inject.Inject
    lateinit var deepLinkManager: com.nandu.harmonix.ui.navigation.DeepLinkManager

    private var controllerFuture: ListenableFuture<MediaController>? = null

    // Bumped each time an intent asks to open Now Playing (notification / widget tap).
    // HarmonixRoot observes it and navigates. Starts at 0 (no navigation on cold launch).
    private val openNowPlaying = MutableStateFlow(0)
    // Bumped each time an intent asks to open Lyrics directly (widget lyrics tap).
    private val openLyrics = MutableStateFlow(0)

    /** If the launching/new intent carries the deep-link flag or url, signal resolution. */
    private fun handleOpenIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_LYRICS, false)) {
            openLyrics.value += 1
        } else if (intent.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false)) {
            openNowPlaying.value += 1
        }
        deepLinkManager.handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate to swap the splash theme for Theme.Harmonix.
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleOpenIntent(intent)
        setContent {
            val settingsVm: SettingsViewModel = hiltViewModel()
            val settings by settingsVm.state.collectAsStateWithLifecycle()
            val authVm: AuthViewModel = hiltViewModel()
            val session by authVm.session.collectAsStateWithLifecycle()
            var showIntro by rememberSaveable { mutableStateOf(true) }
            HarmonixTheme(
                // Dark-only: the app's ~670 chrome references read the dark HarmonixColors
                // palette directly, and the root Surface below is pure black, so a "light"
                // theme renders black-on-black. Rather than carry a broken theme (OLED music
                // apps are dark-first anyway), force the working dark scheme until a full
                // colorScheme migration lands. isDarkMode is left in settings but no longer
                // drives a broken light mode.
                darkTheme = true,
                accentIndex = settings.appAccentIndex,
                fontStyle = settings.fontStyle,
            ) {
              androidx.compose.runtime.CompositionLocalProvider(
                com.nandu.harmonix.ui.components.LocalReducedMotion provides
                    com.nandu.harmonix.ui.components.rememberReducedMotion(),
              ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = HarmonixColors.Background,
                ) {
                    // Sign-in gate: no session → AuthScreen; signed in → the tabbed app.
                    // Crossfaded so login/logout transitions don't snap.
                    AnimatedContent(
                        targetState = session != null,
                        transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
                        label = "authGate",
                    ) { signedIn ->
                        if (signedIn) {
                            HarmonixRoot(
                                openNowPlayingSignal = openNowPlaying.asStateFlow(),
                                openLyricsSignal = openLyrics.asStateFlow(),
                                deepLinkManager = deepLinkManager,
                            )
                        } else {
                            AuthScreen(vm = authVm)
                        }
                    }
                    // Animated intro overlays everything on first launch, then reveals it.
                    if (showIntro) {
                        AnimatedSplash(onFinished = { showIntro = false })
                    }
                }
              }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
    }

    override fun onResume() {
        super.onResume()
        com.nandu.harmonix.data.security.SecurityGuard.verifyEnvironment(this)
        requestHighestRefreshRate()
    }

    /**
     * Opt the window into the display's highest-refresh-rate mode (90/120Hz where the
     * panel supports it) so scrolling and animations run as smooth as the hardware allows.
     * On API 30+ we set the preferred display mode to the one with the highest refresh
     * rate at the current resolution; on older devices we fall back to the frame-rate hint.
     * Harmless no-op on 60Hz-only panels.
     */
    private fun requestHighestRefreshRate() {
        runCatching {
            @Suppress("DEPRECATION")
            val targetDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay
            val modes = targetDisplay?.supportedModes ?: return
            val current = targetDisplay.mode ?: return
            // Same physical resolution, highest refresh rate available.
            val best = modes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            if (best.refreshRate > current.refreshRate + 1f) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = best.modeId
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        preferredRefreshRate = best.refreshRate
                    }
                }
                window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
            }
        }
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onStop()
    }
}
