package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.MusicCollections
import com.nandu.harmonix.data.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves a curated [com.nandu.harmonix.data.model.Collection]'s tracks by running its
 * seed queries across all sources and de-duplicating. Direct port of
 * `collectionTracksProvider` in `lib/providers/collection_provider.dart`.
 *
 * Results are cached per collection id for the process lifetime (the Flutter
 * FutureProvider.family memoized the same way), so Home tiles, the Search browse grid,
 * and the Collection detail screen all share one resolution. Dedup key is
 * `"<title>|<artist>"` lowercased, exactly as Dart.
 */
@Singleton
class CollectionRepository @Inject constructor(
    private val repository: MusicRepository,
) {
    private val cache = ConcurrentHashMap<String, List<Track>>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    /** Resolve (or return cached) tracks for collection [id]. Empty if unknown/blank. */
    suspend fun tracksFor(id: String): List<Track> {
        cache[id]?.let { return it }
        val col = MusicCollections.byId(id) ?: MusicCollections.all.firstOrNull() ?: return emptyList()

        // One in-flight resolution per id; concurrent callers await the same result.
        val lock = locks.getOrPut(id) { Mutex() }
        return lock.withLock {
            cache[id]?.let { return@withLock it }
            val out = ArrayList<Track>()
            val seen = HashSet<String>()
            // Raw parallel multi-source search per query — NOT the ranked search path.
            // Mirrors Dart exactly: sources.map((s) => s.search(q, limit: 20)), then a
            // single dedup pass keyed by "<title>|<artist>", preserving query/source order.
            for (q in col.queries) {
                val results = coroutineScope {
                    repository.rawSources.map { s ->
                        async { runCatching { s.search(q, 20) }.getOrDefault(emptyList()) }
                    }.map { it.await() }
                }.flatten()
                for (t in results) {
                    val key = "${t.title.lowercase()}|${t.artist.lowercase()}"
                    if (seen.add(key)) out.add(t)
                }
            }
            if (out.isNotEmpty()) cache[id] = out
            out
        }
    }

    /** First track's artwork for a collection tile, or null while unresolved. */
    suspend fun artFor(id: String): String? = tracksFor(id).firstOrNull()?.imageUrl
}
