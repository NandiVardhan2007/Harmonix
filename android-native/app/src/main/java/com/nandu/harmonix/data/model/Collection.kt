package com.nandu.harmonix.data.model

/**
 * A curated collection — a "Made For You" / genre tile that Home quick-picks and
 * the Search browse grid open into. Each maps to one or more search queries
 * resolved against the music sources. Ported from `lib/providers/collection_provider.dart`.
 *
 * The Flutter `ColorSeed` is intentionally dropped: it was legacy from the
 * pre-monochrome design and the current YouTube-Music UI ignores it (art carries
 * all color). [editorial] still distinguishes the larger "Made for you" shelf set.
 */
data class Collection(
    val id: String,
    val title: String,
    val description: String,
    val queries: List<String>,
    val editorial: Boolean = false,
)

/**
 * The curated set surfaced from Home + Search — South-Indian spotlight (Telugu,
 * Tamil, Malayalam, Kannada) alongside global charts. Ported 1:1 (ids, titles,
 * descriptions, query seeds, editorial flags) from `collectionsProvider`.
 */
object MusicCollections {
    val all: List<Collection> = listOf(
        Collection(
            id = "telugu_top",
            title = "Telugu Top 50",
            description = "Tollywood blockbusters and viral chartbusters.",
            queries = listOf("telugu top songs", "latest telugu songs", "tollywood hits"),
            editorial = true,
        ),
        Collection(
            id = "tamil_hits",
            title = "Tamil Hotlist",
            description = "Kollywood viral anthems & energetic beats.",
            queries = listOf("tamil trending hits", "anirudh hits", "tamil top songs"),
            editorial = true,
        ),
        Collection(
            id = "malayalam_chill",
            title = "Malayalam Melodies",
            description = "Soothing God's Own Country acoustic & lush melodies.",
            queries = listOf("malayalam top songs", "malayalam melodies", "hesham abdul wahab"),
            editorial = true,
        ),
        Collection(
            id = "kannada_hits",
            title = "Kannada Top Hits",
            description = "Sandalwood trending tracks & hits.",
            queries = listOf("kannada top hits", "kannada trending songs"),
        ),
        Collection(
            id = "south_mass",
            title = "South Mass Energy",
            description = "High-voltage hero intro tracks & festival dance beats.",
            queries = listOf("telugu mass songs", "tamil mass songs", "dsp mass hits"),
        ),
        Collection(
            id = "south_love",
            title = "South Romantic Melodies",
            description = "Heartfelt Telugu, Tamil & Malayalam love melodies.",
            queries = listOf("telugu love songs", "tamil romantic hits", "sid sriram hits"),
        ),
        Collection(
            id = "made_for_you",
            title = "Made For You",
            description = "Daily mixes and discovery, tuned to what you play.",
            queries = listOf("telugu hits", "tamil hits", "lofi chill"),
            editorial = true,
        ),
        Collection(
            id = "charts",
            title = "Global & Indian Charts",
            description = "What's trending hot across streaming platforms.",
            queries = listOf("south trending", "viral songs", "top hits"),
            editorial = true,
        ),
        Collection(
            id = "podcasts_talk",
            title = "Podcasts & Shows",
            description = "Trending talks, interviews and investigative stories.",
            queries = listOf("podcast", "talk show", "stories"),
            editorial = true,
        ),
        Collection(
            id = "featured_playlists",
            title = "Featured Playlists",
            description = "Viral playlists, party anthems & chartbusters.",
            queries = listOf("trending playlist", "viral hits", "party songs"),
            editorial = true,
        ),
    )

    /** The editorial subset for the Home "Made for you" shelf (falls back to all). */
    val editorial: List<Collection> get() = all.filter { it.editorial }.ifEmpty { all }

    fun byId(id: String): Collection? = all.firstOrNull { it.id == id }

    /** The synthetic "Liked Songs" collection opened from Library (not query-backed). */
    const val LIKED_SONGS_ID = "liked_songs"
}
