package com.nandu.harmonix.utils.potoken

import android.webkit.CookieManager
import com.nandu.harmonix.utils.AppContextHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import timber.log.Timber

class PoTokenGenerator {
  private val TAG = "PoTokenGenerator"

  private val webViewSupported by lazy { runCatching { CookieManager.getInstance() }.isSuccess }
  private var webViewBadImpl = false // whether the system has a bad WebView implementation

  private val webPoTokenGenLock = Mutex()
  private var webPoTokenSessionId: String? = null
  private var webPoTokenStreamingPot: String? = null
  private var webPoTokenGenerator: PoTokenWebView? = null

  private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  fun initialize() {
    if (!webViewSupported || webViewBadImpl) return
    initScope.launch {
      try {
        webPoTokenGenLock.withLock {
          if (webPoTokenGenerator == null) {
            Timber.tag(TAG).d("Pre-initializing PoTokenWebView in background...")
            webPoTokenSessionId = "init-" + System.currentTimeMillis()
            webPoTokenGenerator =
              PoTokenWebView.getNewPoTokenGenerator(AppContextHolder.appContext)
            webPoTokenStreamingPot = webPoTokenGenerator!!.generatePoToken(webPoTokenSessionId!!)
          }
        }
      } catch (e: Exception) {
        Timber.tag(TAG).e(e, "Failed to pre-initialize PoTokenWebView")
      }
    }
  }

  fun getWebClientPoToken(videoId: String, sessionId: String): PoTokenResult? {
    Timber.tag(TAG).d("getWebClientPoToken called: videoId=$videoId, sessionId=$sessionId")
    Timber.tag(TAG).d("WebView state: supported=$webViewSupported, badImpl=$webViewBadImpl")
    if (!webViewSupported || webViewBadImpl) {
      Timber.tag(TAG)
        .d("WebView not available: supported=$webViewSupported, badImpl=$webViewBadImpl")
      return null
    }

    return try {
      Timber.tag(TAG)
        .d("Calling runBlocking to generate poToken (timeout=${POTOKEN_TIMEOUT_MS}ms)...")
      runBlocking {
        withTimeout(POTOKEN_TIMEOUT_MS) {
          getWebClientPoToken(videoId, sessionId, forceRecreate = false)
        }
      }
    } catch (e: TimeoutCancellationException) {
      // The WebView's sandboxed process can be culled by the OS (storage pressure, low
      // memory, etc.) which leaves the PoToken WebView call hung indefinitely. Cap it so
      // playerResponseForPlayback can fall through to non-PoToken fallback clients (e.g.
      // ANDROID_VR) instead of blocking the entire playback path.
      Timber.tag(TAG)
        .w("poToken generation timed out after ${POTOKEN_TIMEOUT_MS}ms; proceeding without PoToken")
      runBlocking {
        webPoTokenGenLock.withLock {
          try {
            withContext(Dispatchers.Main) { webPoTokenGenerator?.close() }
          } catch (closeEx: Exception) {
            Timber.tag(TAG).e(closeEx, "Exception closing PoTokenWebView during timeout cleanup")
          }
          webPoTokenGenerator = null
          webPoTokenStreamingPot = null
          webPoTokenSessionId = null
        }
      }
      null
    } catch (e: Exception) {
      Timber.tag(TAG).e(e, "poToken generation exception: ${e.javaClass.simpleName}: ${e.message}")
      when (e) {
        is BadWebViewException -> {
          Timber.tag(TAG).e(e, "Could not obtain poToken because WebView is broken")
          webViewBadImpl = true
          null
        }
        is PoTokenException -> {
          Timber.tag(TAG).w(e, "poToken generation failed; proceeding without PoToken")
          null
        }
        else -> throw e
      }
    }
  }

  private companion object {
    // Healthy cold-start (WebView spin-up + botguard JS + token gen) is ~2–5s in practice;
    // 8s leaves slack for a slow device without making the user wait too long before the
    // fallback chain (ANDROID_VR, etc.) takes over when the WebView hangs.
    const val POTOKEN_TIMEOUT_MS = 8_000L
  }

  /**
   * @param forceRecreate whether to force the recreation of [webPoTokenGenerator], to be used in
   *   case the current [webPoTokenGenerator] threw an error last time
   *   [PoTokenWebView.generatePoToken] was called
   */
  private suspend fun getWebClientPoToken(
    videoId: String,
    sessionId: String,
    forceRecreate: Boolean,
  ): PoTokenResult {
    Timber.tag(TAG).d("Web poToken requested: videoId=$videoId, sessionId=$sessionId")

    val (poTokenGenerator, streamingPot, hasBeenRecreated) =
      webPoTokenGenLock.withLock {
        val shouldRecreate =
          forceRecreate ||
            webPoTokenGenerator == null ||
            webPoTokenGenerator!!.isExpired ||
            webPoTokenSessionId != sessionId

        if (shouldRecreate) {
          Timber.tag(TAG).d("Creating new PoTokenWebView (forceRecreate=$forceRecreate)")
          webPoTokenSessionId = sessionId

          withContext(Dispatchers.Main) { webPoTokenGenerator?.close() }

          // create a new webPoTokenGenerator
          webPoTokenGenerator = PoTokenWebView.getNewPoTokenGenerator(AppContextHolder.appContext)

          // The streaming poToken needs to be generated exactly once before generating
          // any other (player) tokens.
          webPoTokenStreamingPot = webPoTokenGenerator!!.generatePoToken(webPoTokenSessionId!!)
          Timber.tag(TAG)
            .d("Streaming poToken generated for sessionId=${webPoTokenSessionId?.take(20)}...")
        }

        Triple(webPoTokenGenerator!!, webPoTokenStreamingPot!!, shouldRecreate)
      }

    Timber.tag(TAG).d("poToken generated successfully: session=${streamingPot.take(20)}...")

    return PoTokenResult(
      playerRequestPoToken = streamingPot,
      streamingDataPoToken = streamingPot,
    )
  }
}
