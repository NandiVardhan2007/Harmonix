package com.nandu.harmonix.data.source

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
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
import java.util.concurrent.ConcurrentHashMap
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

    /** In-flight OkHttp audio calls, keyed by track id, so a download can be cancelled mid-stream. */
    private val activeCalls = ConcurrentHashMap<String, okhttp3.Call>()

    init {
        scope.launch { load() }
    }

    // --- Queries -------------------------------------------------------------

    fun isDownloaded(trackId: String): Boolean = _downloads.value.containsKey(trackId)
    fun isDownloading(trackId: String): Boolean = _activeIds.value.contains(trackId)
    fun getDownloadedTrack(trackId: String): DownloadedTrack? = _downloads.value[trackId]

    /** Local audio path for a downloaded track, or null. Used by [com.nandu.harmonix.playback.PlaybackManager]. */
    fun localAudioPath(trackId: String): String? =
        _downloads.value[trackId]?.localAudioPath?.takeIf { storedExists(it) }

    /** Existence check for a stored path — content:// document (SAF) or plain file. */
    private fun storedExists(path: String): Boolean = runCatching {
        if (path.startsWith("content://")) {
            DocumentFile.fromSingleUri(context, Uri.parse(path))?.exists() == true
        } else {
            File(path).exists()
        }
    }.getOrDefault(false)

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
                activeCalls.remove(track.id)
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
                    activeCalls.remove(t.id)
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

    /**
     * Cancel an in-flight download. Aborts the OkHttp audio stream (the running coroutine's
     * catch swallows the resulting IOException and its `finally` clears state); the partial
     * file is discarded on the next attempt. No-op if the id isn't downloading.
     */
    fun cancelDownload(trackId: String) {
        activeCalls.remove(trackId)?.cancel()
        _activeIds.value = _activeIds.value - trackId
        _progress.value = _progress.value - trackId
    }

    // --- File IO (ports DownloadService) -------------------------------------

    private suspend fun performDownload(
        track: Track,
        onProgress: (Float) -> Unit,
    ): DownloadedTrack = withContext(Dispatchers.IO) {
        val customPath = settingsRepository.settings.first().customDownloadPath
        // A content:// tree URI means the user picked a folder via the system picker (SAF);
        // otherwise we write to a plain File directory. [store] hides that difference.
        val store: DownloadStore = if (customPath.startsWith("content://")) {
            safStore(customPath) ?: FileStore(downloadDirectory(""))
        } else {
            FileStore(downloadDirectory(customPath))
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

        // 2. Stream audio with a clean "Title - Artist.ext" filename.
        val ext = if (streamUrl.contains(".mp3")) "mp3" else "m4a"
        val mime = if (ext == "mp3") "audio/mpeg" else "audio/mp4"
        val audio = store.create(cleanAudioFilename(resolved, ext), mime, meta = false)
            ?: throw IllegalStateException("Could not create download file")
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
        val call = client.newCall(req)
        activeCalls[track.id] = call
        call.execute().use { res ->
            if (!res.isSuccessful) {
                store.delete(audio.path)
                throw IllegalStateException("Audio download failed with HTTP ${res.code}")
            }
            val bodyStream = res.body?.byteStream() ?: throw IllegalStateException("Empty audio body")
            val total = res.body?.contentLength() ?: -1L
            (store.openOutput(audio.path) ?: throw IllegalStateException("Could not open output")).use { sink ->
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

        // Integrity check: a real audio file is well over 10 KB (by bytes received —
        // works for both File and SAF targets).
        if (received < 10_240) {
            store.delete(audio.path)
            throw IllegalStateException("Audio integrity check failed: $received bytes")
        }

        // 3. Cover art (meta).
        var localImagePath: String? = null
        val imageUrl = resolved.imageUrl
        if (!imageUrl.isNullOrEmpty() && imageUrl.startsWith("http")) {
            runCatching {
                client.newCall(Request.Builder().url(imageUrl).get().build()).execute().use { res ->
                    if (res.isSuccessful) {
                        res.body?.bytes()?.let { bytes ->
                            val img = store.create("$sanitizedId.jpg", "image/jpeg", meta = true)
                            if (img != null) {
                                store.openOutput(img.path)?.use { it.write(bytes) }
                                localImagePath = img.path
                            }
                        }
                    }
                }
            }
        }
        onProgress(0.9f)

        // 4. Synced lyrics (meta) as .lrc.
        var localLyricsPath: String? = null
        runCatching {
            val lyrics = lyricsService.fetch(resolved.artist, resolved.title)
            if (lyrics != null && lyrics.lines.isNotEmpty()) {
                val sb = StringBuilder()
                for (line in lyrics.lines) {
                    val ms = line.timeMs
                    val min = (ms / 60000).toString().padStart(2, '0')
                    val sec = ((ms % 60000) / 1000).toString().padStart(2, '0')
                    val hundredths = ((ms % 1000) / 10).toString().padStart(2, '0')
                    sb.append("[$min:$sec.$hundredths] ${line.text}\n")
                }
                val lrc = store.create("$sanitizedId.lrc", "text/plain", meta = true)
                if (lrc != null) {
                    store.openOutput(lrc.path)?.use { it.write(sb.toString().toByteArray()) }
                    localLyricsPath = lrc.path
                }
            }
        }
        onProgress(1.0f)

        DownloadedTrack(
            track = resolved.copy(streamUrl = audio.path, imageUrl = localImagePath ?: resolved.imageUrl),
            localAudioPath = audio.path,
            localImagePath = localImagePath,
            localLyricsPath = localLyricsPath,
            fileSizeBytes = received,
            downloadedAt = System.currentTimeMillis(),
        )
    }

    private fun deleteFiles(dt: DownloadedTrack) {
        deleteStored(dt.localAudioPath)
        dt.localImagePath?.let { deleteStored(it) }
        dt.localLyricsPath?.let { deleteStored(it) }
    }

    /** Delete a stored path whether it is a content:// document URI (SAF) or a file path. */
    private fun deleteStored(path: String) {
        runCatching {
            if (path.startsWith("content://")) {
                DocumentFile.fromSingleUri(context, Uri.parse(path))?.delete()
            } else {
                File(path).takeIf { it.exists() }?.delete()
            }
        }
    }

    // --- Storage abstraction: File dir (default) vs SAF tree (user-picked folder) ------

    /** A created download entry: [path] is a file path or a content:// document URI. */
    private data class StoreEntry(val path: String)

    private interface DownloadStore {
        /** Create (replacing any existing) a file; [meta] routes covers/lyrics to a hidden subfolder. */
        fun create(name: String, mime: String, meta: Boolean): StoreEntry?
        fun openOutput(path: String): java.io.OutputStream?
        fun delete(path: String)
    }

    private inner class FileStore(private val dir: File) : DownloadStore {
        private val metaDir = File(dir, ".harmonix_meta").also {
            runCatching {
                if (!it.exists()) it.mkdirs()
                File(it, ".nomedia").takeIf { f -> !f.exists() }?.writeText("")
            }
        }

        override fun create(name: String, mime: String, meta: Boolean): StoreEntry {
            val f = File(if (meta) metaDir else dir, name)
            return StoreEntry(f.path)
        }

        override fun openOutput(path: String) = File(path).outputStream()
        override fun delete(path: String) { runCatching { File(path).delete() } }
    }

    private inner class SafStore(private val root: DocumentFile) : DownloadStore {
        private val metaDir: DocumentFile? by lazy {
            root.findFile(".harmonix_meta") ?: root.createDirectory(".harmonix_meta")
        }

        override fun create(name: String, mime: String, meta: Boolean): StoreEntry? {
            val parent = if (meta) (metaDir ?: root) else root
            parent.findFile(name)?.delete()
            val doc = parent.createFile(mime, name) ?: return null
            return StoreEntry(doc.uri.toString())
        }

        override fun openOutput(path: String) =
            context.contentResolver.openOutputStream(Uri.parse(path))

        override fun delete(path: String) {
            runCatching { DocumentFile.fromSingleUri(context, Uri.parse(path))?.delete() }
        }
    }

    /** Build a SAF store rooted at a "Harmonix" folder inside the user-picked tree, or null. */
    private fun safStore(treeUriString: String): DownloadStore? {
        val tree = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(treeUriString)) }.getOrNull()
        if (tree == null || !tree.canWrite()) return null
        val harmonix = tree.findFile("Harmonix") ?: tree.createDirectory("Harmonix") ?: tree
        return SafStore(harmonix)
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
