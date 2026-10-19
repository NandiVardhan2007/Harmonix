package com.nandu.harmonix.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Global audio cache for ExoPlayer streaming.
 * Automatically caches audio streams (up to 250MB LRU) to disk so previously heard tracks,
 * replaying loops, seeking, and preloaded next-tracks achieve instant 0ms playback.
 */
@OptIn(UnstableApi::class)
object AudioCache {
    private const val CACHE_SIZE = 250L * 1024 * 1024 // 250 MB
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: run {
            val cacheDir = File(context.cacheDir, "media3_audio_cache")
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val evictor = LeastRecentlyUsedCacheEvictor(CACHE_SIZE)
            val databaseProvider = StandaloneDatabaseProvider(context)
            try {
                SimpleCache(cacheDir, evictor, databaseProvider).also {
                    simpleCache = it
                }
            } catch (_: Exception) {
                // If previous process crashed leaving locks or corrupted DB, clean and retry
                cacheDir.deleteRecursively()
                cacheDir.mkdirs()
                SimpleCache(cacheDir, evictor, databaseProvider).also {
                    simpleCache = it
                }
            }
        }
    }

    /**
     * Builds a DataSource.Factory that uses the disk SimpleCache upstream of
     * DefaultHttpDataSource with cross-protocol redirects and HTTP keep-alive.
     * If the cache fails to initialize, gracefully falls back to direct network streaming.
     */
    fun buildDataSourceFactory(context: Context): androidx.media3.datasource.DataSource.Factory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)
            .setUserAgent(USER_AGENT)

        val upstreamFactory = DefaultDataSource.Factory(context, httpFactory)
        return try {
            val cache = getCache(context)
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstreamFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } catch (_: Exception) {
            upstreamFactory
        }
    }
}

