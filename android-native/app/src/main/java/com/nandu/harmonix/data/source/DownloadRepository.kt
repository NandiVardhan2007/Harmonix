package com.nandu.harmonix.data.source

import android.content.Context
import android.os.Environment
import com.nandu.harmonix.data.model.DownloadedTrack
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline downloads. Merges the Flutter `DownloadNotifier` (state/persistence,
 * `download_provider.dart`) and `DownloadService` (file IO, `download_service.dart`)
 * into one singleton, mirroring the other repositories in this package.
 *
 * A downloaded song keeps the audio in the public/app Music dir under a clean
 * "Title - Artist.ext" name, while cover + synced .lrc go in a hidden
 * `.harmonix_meta/` folder (with `.nomedia`) so the gallery/media scanner ignores them.
 * Progress: 0–80% audio, 90% cover, 100% lyrics. Metadata list is persisted as a JSON
 * string list under `offline_downloads_metadata`, keyed by track id — same key and shape
 * as Flutter so an in-place migration round-trips.
 */
@Singleton
class DownloadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MusicRepository,
    private val lyricsService: LyricsService,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val prefs = context.getSharedPreferences("harmonix_downloads", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _downloads = MutableStateFlow<Map<String, DownloadedTrack>>(emptyMap())
    /** id -> completed [DownloadedTrack]. */
    val downloads: StateFlow<Map<String, DownloadedTrack>> = _downloads.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    /** id -> 0f..1f for in-flight downloads. */
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    private val _activeIds = MutableStateFlow<Set<String>>(emptySet())
    val activeIds: StateFlow<Set<String>> = _activeIds.asStateFlow()

    init {
        scope.launch { load() }
    }

    // --- Queries -------------------------------------------------------------

    fun isDownloaded(trackId: String): Boolean = _downloads.value.containsKey(trackId)
    fun isDownloading(trackId: String): Boolean = _activeIds.value.contains(trackId)
    fun getDownloadedTrack(trackId: String): DownloadedTrack? = _downloads.value[trackId]

    /** Local audio path for a downloaded track, or null. Used by [com.nandu.harmonix.playback.PlaybackManager]. */
    fun localAudioPath(trackId: String): String? =
        _downloads.value[trackId]?.localAudioPath?.takeIf { File(it).exists() }

    val totalSizeBytes: Long get() = _downloads.value.values.sumOf { it.fileSizeBytes }
    val downloadedTracks: List<Track> get() = _downloads.value.values.map { it.track }

    // --- Persistence ---------------------------------------------------------

    private fun load() {
        runCatching {
            val raw = prefs.getString(KEY, null) ?: return
            val list = json.decodeFromString(ListSerializer(DownloadedTrack.serializer()), raw)
            _downloads.value = list.associateBy { it.track.id }
        }
    }

    private fun save() {
        runCatching {
            val list = _downloads.value.values.toList()
            prefs.edit()
                .putString(KEY, json.encodeToString(ListSerializer(DownloadedTrack.serializer()), list))
                .apply()
        }
    }

    // --- Download ------------------------------------------------------------

    /** Download one song (audio + cover + synced lyrics). Ports `downloadTrack`. No-op if already present/active. */
    fun downloadTrack(track: Track) {
        if (isDownloaded(track.id) || isDownloading(track.id)) return
        _activeIds.value = _activeIds.value + track.id
        _progress.value = _progress.value + (track.id to 0f)

        scope.launch {
            try {
                val dt = performDownload(track) { p ->
                    _progress.value = _progress.value + (track.id to p)
                }
                _downloads.value = _downloads.value + (dt.track.id to dt)
                save()
            } catch (_: Exception) {
                // Swallow (Flutter did the same); the UI simply drops back to un-downloaded.
            } finally {
                _activeIds.value = _activeIds.value - track.id
                _progress.value = _progress.value - track.id
            }
        }
    }

    /** Download a list in sequence, skipping already-downloaded songs. Ports `downloadPlaylist`. */
    fun downloadPlaylist(tracks: List<Track>) {
        scope.launch {
            for (t in tracks) {
                if (isDownloaded(t.id) || isDownloading(t.id)) continue
                _activeIds.value = _activeIds.value + t.id
                _progress.value = _progress.value + (t.id to 0f)
                try {
                    val dt = performDownload(t) { p -> _progress.value = _progress.value + (t.id to p) }
                    _downloads.value = _downloads.value + (dt.track.id to dt)
                    save()
                } catch (_: Exception) {
                } finally {
                    _activeIds.value = _activeIds.value - t.id
                    _progress.value = _progress.value - t.id
                }
            }
        }
    }

    /** Delete a downloaded track's files + metadata entry. Ports `deleteDownload`. */
    fun deleteDownload(trackId: String) {
        val dt = _downloads.value[trackId] ?: return
        scope.launch {
            deleteFiles(dt)
            _downloads.value = _downloads.value - trackId
            save()
        }
    }

    /** Remove every offline download. Ports `clearAllDownloads`. */
    fun clearAllDownloads() {
        scope.launch {
            _downloads.value.values.forEach { deleteFiles(it) }
            _downloads.value = emptyMap()
            _progress.value = emptyMap()
            _activeIds.value = emptySet()
            save()
        }
    }

    // --- File IO (ports DownloadService) -------------------------------------

    private suspend fun performDownload(
        track: Track,
        onProgress: (Float) -> Unit,
    ): DownloadedTrack = withContext(Dispatchers.IO) {
        val customPath = settingsRepository.settings.first().customDownloadPath
        val dir = downloadDirectory(customPath)

        val metaDir = File(dir, ".harmonix_meta")
        if (!metaDir.exists()) {
            runCatching {
                metaDir.mkdirs()
                File(metaDir, ".nomedia").takeIf { !it.exists() }?.writeText("")
            }
        }

        val sanitizedId = sanitizeFilename("${track.id}_${track.title}")

        // 1. Resolve a playable http(s) stream URL.
        var resolved = track
        if (resolved.streamUrl.isNullOrEmpty() || !resolved.streamUrl!!.startsWith("http")) {
            resolved = repository.resolve(resolved)
        }
        val streamUrl = resolved.streamUrl
        if (streamUrl.isNullOrEmpty() || !streamUrl.startsWith("http")) {
            throw IllegalStateException("Could not resolve stream URL for download")
        }

        // 2. Stream audio to disk with a clean "Title - Artist.ext" filename.
        val ext = if (streamUrl.contains(".mp3")) "mp3" else "m4a"
        val audioFile = File(dir, cleanAudioFilename(resolved, ext))
        val req = Request.Builder()
            .url(streamUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
            )
            .header("Referer", "https://www.jiosaavn.com/")
            .get()
            .build()

        var received = 0L
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Audio download failed with HTTP ${res.code}")
            val bodyStream = res.body?.byteStream() ?: throw IllegalStateException("Empty audio body")
            val total = res.body?.contentLength() ?: -1L
            audioFile.outputStream().use { sink ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = bodyStream.read(buffer)
                    if (n < 0) break
                    sink.write(buffer, 0, n)
                    received += n
                    if (total > 0) onProgress((received.toFloat() / total * 0.8f).coerceIn(0f, 0.8f))
                }
                sink.flush()
            }
        }

        // Integrity check: a real audio file is well over 10 KB.
        if (audioFile.length() < 10_240) {
            runCatching { audioFile.delete() }
            throw IllegalStateException("Audio integrity check failed: ${audioFile.length()} bytes")
        }

        // 3. Cover art into the hidden meta folder.
        var localImagePath: String? = null
        val imageUrl = resolved.imageUrl
        if (!imageUrl.isNullOrEmpty() && imageUrl.startsWith("http")) {
            runCatching {
                val imgFile = File(metaDir, "$sanitizedId.jpg")
                client.newCall(Request.Builder().url(imageUrl).get().build()).execute().use { res ->
                    if (res.isSuccessful) {
                        res.body?.bytes()?.let { imgFile.writeBytes(it); localImagePath = imgFile.path }
                    }
                }
            }
        }
        onProgress(0.9f)

        // 4. Synced lyrics into the hidden meta folder as .lrc.
        var localLyricsPath: String? = null
        runCatching {
            val lyrics = lyricsService.fetch(resolved.artist, resolved.title)
            if (lyrics != null && lyrics.lines.isNotEmpty()) {
                val lrcFile = File(metaDir, "$sanitizedId.lrc")
                val sb = StringBuilder()
                for (line in lyrics.lines) {
                    val ms = line.timeMs
                    val min = (ms / 60000).toString().padStart(2, '0')
                    val sec = ((ms % 60000) / 1000).toString().padStart(2, '0')
                    val hundredths = ((ms % 1000) / 10).toString().padStart(2, '0')
                    sb.append("[$min:$sec.$hundredths] ${line.text}\n")
                }
                lrcFile.writeText(sb.toString())
                localLyricsPath = lrcFile.path
            }
        }
        onProgress(1.0f)

        DownloadedTrack(
            track = resolved.copy(streamUrl = audioFile.path, imageUrl = localImagePath ?: resolved.imageUrl),
            localAudioPath = audioFile.path,
            localImagePath = localImagePath,
            localLyricsPath = localLyricsPath,
            fileSizeBytes = received,
            downloadedAt = System.currentTimeMillis(),
        )
    }

    private fun deleteFiles(dt: DownloadedTrack) {
        runCatching { File(dt.localAudioPath).takeIf { it.exists() }?.delete() }
        dt.localImagePath?.let { runCatching { File(it).takeIf { f -> f.exists() }?.delete() } }
        dt.localLyricsPath?.let { runCatching { File(it).takeIf { f -> f.exists() }?.delete() } }
    }

    /**
     * Resolve the download folder. Ports `getDownloadDirectory`:
     *   1. user custom path, 2. public Music/Harmonix, 3. app external Music, 4. app files fallback.
     */
    private fun downloadDirectory(customPath: String): File {
        if (customPath.isNotBlank()) {
            val dir = File(customPath.trim())
            runCatching { if (!dir.exists()) dir.mkdirs() }
            if (dir.exists()) return dir
        }
        runCatching {
            val publicMusic = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Harmonix")
            if (!publicMusic.exists()) publicMusic.mkdirs()
            if (publicMusic.exists()) return publicMusic
        }
        runCatching {
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.let { ext ->
                val extMusic = File(ext, "Harmonix")
                if (!extMusic.exists()) extMusic.mkdirs()
                if (extMusic.exists()) return extMusic
            }
        }
        val fallback = File(context.filesDir, "Harmonix/Music")
        if (!fallback.exists()) fallback.mkdirs()
        return fallback
    }

    /** "Title - Artist.ext" with illegal chars stripped. Ports `formatCleanAudioFilename`. */
    private fun cleanAudioFilename(track: Track, extension: String): String {
        val title = track.title.trim()
        val artist = track.artist.trim()
        val base = if (artist.isNotEmpty() && !artist.equals("unknown", ignoreCase = true)) "$title - $artist" else title
        var clean = base.replace(Regex("""[\\/:*?"<>|]"""), "").replace(Regex("""\s+"""), " ").trim()
        if (clean.isEmpty()) clean = "Harmonix_${track.id}"
        return "$clean.$extension"
    }

    /** Ports `_sanitizeFilename`: non-word/space/dot/dash -> '_', spaces -> '_'. */
    private fun sanitizeFilename(input: String): String =
        input.replace(Regex("""[^\w\s.-]"""), "_").replace(" ", "_")

    private companion object {
        const val KEY = "offline_downloads_metadata"
    }
}
