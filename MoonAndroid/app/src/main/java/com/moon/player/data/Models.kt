package com.moon.player

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.moon.player.online.InnerTubeClient
import com.moon.player.online.OnlineCacheManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class Song(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val fav: Boolean = false,
    val path: String = "",
)

data class LyricLine(val timeMs: Long, val text: String)

data class Playlist(val id: String, val name: String, val uris: List<String>)

data class TrackInfo(
    val mime: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val sizeBytes: Long,
    val path: String,
)

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(uri)
    .setUri(Uri.parse(uri))
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()
    )
    .build()

fun sortAndFilterSongs(
    list: List<Song>,
    plays: Map<String, Int>,
    query: String,
    mode: Int,
    desc: Boolean,
    folderView: Boolean,
): List<Song> = MoonCore.sortAndFilter(list, plays, query, mode, desc, folderView)

fun parseLrc(raw: String): List<LyricLine> = MoonCore.parseLrc(raw)

fun clock(ms: Long): String {
    val sec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(sec / 60, sec % 60)
}

fun formatDurationLong(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val hrs = totalMin / 60L
    val mins = totalMin % 60L
    return if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
}

@OptIn(ExperimentalCoroutinesApi::class)
object Library {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    @Volatile private var playsCache: ConcurrentHashMap<String, Int>? = null
    private val thumbCache = LruCache<String, ImageBitmap>(120)
    private val thumbMissing = ConcurrentHashMap.newKeySet<String>()
    private val tagCache = LruCache<String, AudioTags>(64)

    fun load(ctx: Context): List<Song> = try {
        MoonDb.get(ctx).getAllSongs()
    } catch (_: Throwable) {
        emptyList()
    }

    fun saveAsync(ctx: Context, songs: List<Song>) {
        val app = ctx.applicationContext
        val snapshot = songs.toList()
        ioScope.launch {
            try { MoonDb.get(app).replaceSongs(snapshot) } catch (_: Throwable) {}
        }
    }

    private fun fileName(ctx: Context, uri: Uri): String {
        var name: String? = null
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        } catch (_: Exception) {
        }
        val n = name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Unknown track"
        return n.substringBeforeLast('.').replace('_', ' ')
    }

    private fun safPath(ctx: Context, uri: Uri): String {
        return try {
            val docId = if (DocumentsContract.isDocumentUri(ctx, uri)) {
                DocumentsContract.getDocumentId(uri)
            } else {
                uri.lastPathSegment ?: ""
            }
            val cleaned = docId.substringAfter(':', docId).trimStart('/')
            if (cleaned.contains('/')) cleaned else ""
        } catch (_: Exception) {
            val seg = uri.lastPathSegment ?: ""
            val cleaned = seg.substringAfter(':', seg).trimStart('/')
            if (cleaned.contains('/')) cleaned else ""
        }
    }

    fun read(ctx: Context, uri: Uri, pathHint: String = ""): Song {
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var dur = 0L
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
        val t: String = title?.takeIf { it.isNotBlank() } ?: fileName(ctx, uri)
        val a: String = artist?.takeIf { it.isNotBlank() } ?: "Unknown artist"
        val resolvedPath = pathHint.ifBlank { safPath(ctx, uri) }
        return Song(uri.toString(), t, a, album ?: "", dur, false, resolvedPath)
    }

    fun readTrackInfo(ctx: Context, song: Song): TrackInfo {
        if (InnerTubeClient.isOnlineUri(song.uri)) {
            val vid = InnerTubeClient.extractVideoId(song.uri)
            val cached = OnlineCacheManager.cachedFile(ctx, vid)
            val isCached = cached.exists() && cached.length() > 16_384L
            return TrackInfo(
                mime = if (isCached) "audio/mp4 (Cached Offline)" else "audio/mp4 (Online Stream)",
                bitrateKbps = 128,
                sampleRateHz = 44100,
                sizeBytes = if (isCached) cached.length() else 0L,
                path = if (isCached) cached.absolutePath else "https://music.youtube.com/watch?v=$vid"
            )
        }
        var mime = "Unknown"
        var bitrate = 0
        var sampleRate = 0
        var size = 0L
        val u = Uri.parse(song.uri)
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, u)
            mime = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "audio/*"
            bitrate = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
            if (Build.VERSION.SDK_INT >= 31) {
                sampleRate = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
            }
        } catch (_: Throwable) {
        } finally {
            try { r.release() } catch (_: Throwable) {}
        }
        try {
            ctx.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) size = c.getLong(0)
            }
        } catch (_: Throwable) {
        }
        return TrackInfo(mime, bitrate, sampleRate, size, song.path.ifBlank { song.uri })
    }

    // ----- custom cover overrides (Tag Editor) -----
    private fun customCoverFile(ctx: Context, uri: String): File {
        val dir = File(ctx.filesDir, "covers")
        dir.mkdirs()
        return File(dir, MoonCore.lyricKey(uri) + ".jpg")
    }

    fun saveCustomCover(ctx: Context, uri: String, bmp: Bitmap) {
        val scale = 512f / maxOf(bmp.width, bmp.height).coerceAtLeast(1)
        val outBmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
        } else bmp
        customCoverFile(ctx, uri).outputStream().use { outBmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        thumbCache.remove(uri)
        thumbMissing.remove(uri)
    }

    fun saveTagOverrideAsync(ctx: Context, uri: String, title: String, artist: String, album: String) {
        val app = ctx.applicationContext
        ioScope.launch {
            try { MoonDb.get(app).saveTagOverride(uri, title, artist, album) } catch (_: Throwable) {}
        }
    }

    private fun onlineArtBytes(ctx: Context, uri: String): ByteArray? {
        val vid = InnerTubeClient.extractVideoId(uri)
        val dir = File(ctx.filesDir, "online_art").apply { mkdirs() }
        val file = File(dir, "$vid.jpg")
        if (file.exists() && file.length() > 512L) {
            try { return file.readBytes() } catch (_: Throwable) {}
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(InnerTubeClient.thumbUrlFor(vid)).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size > 512) {
                try { file.writeBytes(bytes) } catch (_: Throwable) {}
                bytes
            } else null
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Cached 64x64 cover thumbnail (checks custom cover override, online cache, then embedded picture). */
    fun thumb(ctx: Context, uri: String): ImageBitmap? {
        thumbCache.get(uri)?.let { return it }
        if (InnerTubeClient.isOnlineUri(uri)) {
            if (uri in thumbMissing) return null
            val raw = onlineArtBytes(ctx, uri) ?: run { thumbMissing.add(uri); return null }
            val bmp = try { BitmapFactory.decodeByteArray(raw, 0, raw.size) } catch (_: Throwable) { null }
                ?: run { thumbMissing.add(uri); return null }
            val scaled = Bitmap.createScaledBitmap(bmp, 64, 64, true).asImageBitmap()
            thumbCache.put(uri, scaled)
            return scaled
        }
        val custom = customCoverFile(ctx, uri)
        if (custom.exists()) {
            try {
                val bmp = BitmapFactory.decodeFile(custom.path)
                if (bmp != null) {
                    val scaled = Bitmap.createScaledBitmap(bmp, 64, 64, true).asImageBitmap()
                    thumbCache.put(uri, scaled)
                    return scaled
                }
            } catch (_: Throwable) {
            }
        }
        if (uri in thumbMissing) return null
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, Uri.parse(uri))
            val raw = r.embeddedPicture ?: run {
                thumbMissing.add(uri)
                return null
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 128) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: run {
                    thumbMissing.add(uri)
                    return null
                }
            val scaled = Bitmap.createScaledBitmap(bmp, 64, 64, true).asImageBitmap()
            thumbCache.put(uri, scaled)
            scaled
        } catch (_: Throwable) {
            thumbMissing.add(uri)
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    fun art(ctx: Context, uri: String): ByteArray? {
        val custom = customCoverFile(ctx, uri)
        if (custom.exists()) {
            try { return custom.readBytes() } catch (_: Throwable) {}
        }
        if (InnerTubeClient.isOnlineUri(uri)) {
            return onlineArtBytes(ctx, uri)
        }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, Uri.parse(uri))
            val raw = r.embeddedPicture ?: return null
            val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return null
            val scale = 512f / maxOf(bmp.width, bmp.height)
            val small = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bmp
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 88, out)
            out.toByteArray()
        } catch (_: Throwable) {
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    fun readAudioTags(ctx: Context, uri: String): AudioTags {
        tagCache.get(uri)?.let { return it }
        if (InnerTubeClient.isOnlineUri(uri)) {
            val f = OnlineCacheManager.cachedFile(ctx, InnerTubeClient.extractVideoId(uri))
            if (!f.exists()) return AudioTags()
            val parsed = try {
                f.inputStream().use { ins ->
                    val buf = ByteArray(minOf(f.length().toInt(), 512 * 1024))
                    val n = ins.read(buf)
                    if (n > 0) MoonCore.extractAudioTags(buf.copyOf(n)) else AudioTags()
                }
            } catch (_: Throwable) { AudioTags() }
            tagCache.put(uri, parsed)
            return parsed
        }
        val parsed = try {
            ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { ins ->
                val maxRead = 512 * 1024
                val buf = ByteArray(16 * 1024)
                val out = ByteArrayOutputStream()
                var total = 0
                while (total < maxRead) {
                    val n = ins.read(buf, 0, minOf(buf.size, maxRead - total))
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                MoonCore.extractAudioTags(out.toByteArray())
            } ?: AudioTags()
        } catch (_: Throwable) {
            AudioTags()
        }
        tagCache.put(uri, parsed)
        return parsed
    }

    private fun lyricFile(ctx: Context, uri: String): File {
        val dir = File(ctx.filesDir, "lyrics")
        dir.mkdirs()
        return File(dir, MoonCore.lyricKey(uri) + ".lrc")
    }

    /** Loads user-picked .lrc, SAF-indexed sidecar .lrc, direct sidecar .lrc, then embedded USLT/SYLT tags. */
    fun loadLyrics(ctx: Context, uri: String, songPath: String = ""): List<LyricLine> {
        val f = lyricFile(ctx, uri)
        if (f.exists()) {
            val parsed = parseLrc(f.readText())
            if (parsed.isNotEmpty()) return parsed
        }
        if (songPath.isNotBlank()) {
            val base = songPath.substringBeforeLast('.')
            // 1) SAF-indexed sidecar .lrc (Android 11+ Scoped Storage safe)
            val safKey = base.substringAfterLast('/').lowercase()
            val safUri = try { MoonDb.get(ctx).getSafLyricUri(safKey) } catch (_: Throwable) { null }
            if (safUri != null) {
                try {
                    val txt = ctx.contentResolver.openInputStream(Uri.parse(safUri))?.bufferedReader()?.use { it.readText() }
                    if (!txt.isNullOrBlank()) {
                        val parsed = parseLrc(txt)
                        if (parsed.isNotEmpty()) return parsed
                    }
                } catch (_: Throwable) {
                }
            }
            // 2) Direct file path fallback
            val cand = if (base.startsWith("/")) File("$base.lrc") else File(Environment.getExternalStorageDirectory(), "$base.lrc")
            try {
                if (cand.exists() && cand.canRead()) {
                    val parsed = parseLrc(cand.readText())
                    if (parsed.isNotEmpty()) return parsed
                }
            } catch (_: Throwable) {
            }
        }
        val embedded = readAudioTags(ctx, uri).lyrics
        if (!embedded.isNullOrBlank()) return parseLrc(embedded)
        return emptyList()
    }

    fun saveLyrics(ctx: Context, uri: String, text: String) = lyricFile(ctx, uri).writeText(text)
    fun deleteLyrics(ctx: Context, uri: String) { lyricFile(ctx, uri).delete() }

    @Suppress("DEPRECATION")
    fun scanDevice(ctx: Context, minMs: Long, hidden: Set<String>, blacklist: Set<String> = emptySet()): List<Song> {
        val out = mutableListOf<Song>()
        val overrides = try { MoonDb.get(ctx).getTagOverrides() } catch (_: Throwable) { emptyMap() }
        val useRelative = Build.VERSION.SDK_INT >= 29
        val volume = if (useRelative) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val pathCol = if (useRelative) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        val proj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            pathCol,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        val sel = MediaStore.Audio.Media.IS_MUSIC + " != 0 AND " + MediaStore.Audio.Media.DURATION + " >= ?"
        try {
            ctx.contentResolver.query(volume, proj, sel, arrayOf(minMs.toString()), MediaStore.Audio.Media.DATE_ADDED + " DESC")?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                    if (uri in hidden) continue
                    val name = c.getString(6) ?: ""
                    val rawPath = c.getString(5) ?: ""
                    val path = if (useRelative) {
                        val dir = rawPath.trimEnd('/')
                        if (dir.isNotEmpty() && name.isNotEmpty()) "$dir/$name" else rawPath
                    } else rawPath
                    val dirPath = path.substringBeforeLast('/', "")
                    if (dirPath.isNotEmpty() && dirPath in blacklist) continue
                    val ov = overrides[uri]
                    val title = ov?.title?.takeIf { it.isNotBlank() }
                        ?: c.getString(1)?.takeIf { it.isNotBlank() }
                        ?: name.substringBeforeLast('.').ifBlank { "Unknown track" }
                    val artistRaw = c.getString(2)
                    val artist = ov?.artist?.takeIf { it.isNotBlank() }
                        ?: if (artistRaw.isNullOrBlank() || artistRaw == "<unknown>") "Unknown artist" else artistRaw
                    val album = ov?.album ?: (c.getString(3) ?: "")
                    out.add(Song(uri, title, artist, album, c.getLong(4), false, path))
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun merge(existing: List<Song>, scanned: List<Song>): List<Song> {
        if (scanned.isEmpty()) return existing
        val favs = existing.filter { it.fav }.map { it.uri }.toSet()
        val keys = scanned.map { it.title.lowercase() to it.durationMs }.toSet()
        val fresh = scanned.map { if (it.uri in favs) it.copy(fav = true) else it }
        val others = existing.filter {
            !it.uri.startsWith("content://media/") && (it.title.lowercase() to it.durationMs) !in keys
        }
        return fresh + others
    }

    fun loadHidden(ctx: Context): Set<String> = try { MoonDb.get(ctx).getHidden() } catch (_: Throwable) { emptySet() }
    fun saveHiddenAsync(ctx: Context, hidden: Set<String>) {
        val app = ctx.applicationContext; val snap = hidden.toSet()
        ioScope.launch { try { MoonDb.get(app).replaceHidden(snap) } catch (_: Throwable) {} }
    }

    fun loadBlacklist(ctx: Context): Set<String> = try { MoonDb.get(ctx).getBlacklist() } catch (_: Throwable) { emptySet() }
    fun saveBlacklistAsync(ctx: Context, bl: Set<String>) {
        val app = ctx.applicationContext; val snap = bl.toSet()
        ioScope.launch { try { MoonDb.get(app).replaceBlacklist(snap) } catch (_: Throwable) {} }
    }

    fun dominantColor(bmp: Bitmap): Int = MoonCore.dominantColor(bmp)

    // ----- play counts, recent plays, listening time, bookmarks -----
    fun loadPlays(ctx: Context): Map<String, Int> {
        playsCache?.let { return HashMap(it) }
        val map = ConcurrentHashMap<String, Int>()
        try { map.putAll(MoonDb.get(ctx).getPlays()) } catch (_: Throwable) {}
        playsCache = map
        return HashMap(map)
    }

    fun incPlayAsync(ctx: Context, uri: String) {
        val app = ctx.applicationContext
        val map = playsCache ?: ConcurrentHashMap<String, Int>().also {
            loadPlays(app).forEach { (k, v) -> it[k] = v }
            playsCache = it
        }
        val next = (map[uri] ?: 0) + 1
        map[uri] = next
        ioScope.launch {
            try {
                val db = MoonDb.get(app)
                db.upsertPlay(uri, next)
                db.recordRecentPlay(uri)
            } catch (_: Throwable) {
            }
        }
    }

    fun recordRecentPlayAsync(ctx: Context, uri: String) {
        val app = ctx.applicationContext
        ioScope.launch { try { MoonDb.get(app).recordRecentPlay(uri) } catch (_: Throwable) {} }
    }

    fun loadRecentUris(ctx: Context): List<String> = try { MoonDb.get(ctx).getRecentUris(60) } catch (_: Throwable) { emptyList() }

    fun addListenMsAsync(ctx: Context, deltaMs: Long) {
        val app = ctx.applicationContext
        ioScope.launch { try { MoonDb.get(app).addListenMs(deltaMs) } catch (_: Throwable) {} }
    }

    fun getTotalListenMs(ctx: Context): Long = try { MoonDb.get(ctx).getTotalListenMs() } catch (_: Throwable) { 0L }

    fun saveBookmarkAsync(ctx: Context, uri: String, posMs: Long) {
        val app = ctx.applicationContext
        ioScope.launch { try { MoonDb.get(app).saveBookmark(uri, posMs) } catch (_: Throwable) {} }
    }

    fun getBookmark(ctx: Context, uri: String): Long = try { MoonDb.get(ctx).getBookmark(uri) } catch (_: Throwable) { 0L }

    // ----- M3U8 playlist import / export & JSON backup -----
    fun exportM3u(pl: Playlist, allSongs: List<Song>): String {
        val byUri = allSongs.associateBy { it.uri }
        val sb = StringBuilder("#EXTM3U\n#PLAYLIST:${pl.name}\n")
        for (u in pl.uris) {
            val s = byUri[u]
            if (s != null) {
                sb.append("#EXTINF:${s.durationMs / 1000},${s.artist} - ${s.title}\n")
                sb.append(if (s.path.isNotBlank()) s.path else s.uri).append('\n')
            } else {
                sb.append(u).append('\n')
            }
        }
        return sb.toString()
    }

    fun importM3u(raw: String, allSongs: List<Song>, fallbackName: String): Playlist {
        var name = fallbackName
        val byUri = allSongs.associateBy { it.uri }
        val byPath = allSongs.filter { it.path.isNotBlank() }.associateBy { it.path.lowercase() }
        val byFile = allSongs.filter { it.path.isNotBlank() }.associateBy { it.path.substringAfterLast('/').lowercase() }
        val uris = mutableListOf<String>()
        for (line in raw.lines()) {
            val t = line.trim()
            if (t.isEmpty()) continue
            if (t.startsWith("#PLAYLIST:")) {
                name = t.removePrefix("#PLAYLIST:").trim().ifBlank { name }
                continue
            }
            if (t.startsWith("#")) continue
            val match = byUri[t]
                ?: byPath[t.lowercase()]
                ?: byFile[t.substringAfterLast('/').substringAfterLast('\\').lowercase()]
            if (match != null && match.uri !in uris) uris.add(match.uri)
        }
        return Playlist(java.util.UUID.randomUUID().toString(), name, uris)
    }

    fun exportBackupJson(ctx: Context): String = MoonDb.get(ctx).exportBackupJson()
    fun importBackupJson(ctx: Context, raw: String): Boolean {
        val ok = MoonDb.get(ctx).importBackupJson(raw)
        if (ok) playsCache = null
        return ok
    }

    // ----- Share & Set as Ringtone -----
    fun shareSong(ctx: Context, song: Song) {
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, Uri.parse(song.uri))
                putExtra(Intent.EXTRA_SUBJECT, song.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(i, "Share ${song.title}"))
        } catch (_: Throwable) {
        }
    }

    fun setAsRingtone(ctx: Context, song: Song): String {
        return try {
            if (!Settings.System.canWrite(ctx)) {
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                ctx.startActivity(intent)
                "Allow 'Modify system settings' then tap Set as Ringtone again"
            } else {
                RingtoneManager.setActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE, Uri.parse(song.uri))
                "Ringtone set to ${song.title}"
            }
        } catch (_: Throwable) {
            "Could not set ringtone for this file"
        }
    }

    // ----- last queue persistence -----
    fun saveLastQueueAsync(ctx: Context, queue: List<Song>, index: Int) {
        val app = ctx.applicationContext
        val uris = queue.map { it.uri }
        val cur = queue.getOrNull(index)
        ioScope.launch { try { MoonDb.get(app).saveLastQueue(uris, index, cur?.title, cur?.artist) } catch (_: Throwable) {} }
    }

    fun saveLastIndex(ctx: Context, index: Int, item: MediaItem?) {
        val app = ctx.applicationContext
        val title = item?.mediaMetadata?.title?.toString()
        val artist = item?.mediaMetadata?.artist?.toString()
        ioScope.launch { try { MoonDb.get(app).saveLastIndex(index, title, artist) } catch (_: Throwable) {} }
    }

    fun loadLastQueue(ctx: Context): Pair<List<Song>, Int> {
        val all = load(ctx).associateBy { it.uri }
        val (uris, idx) = try { MoonDb.get(ctx).getLastQueueUris() } catch (_: Throwable) { emptyList<String>() to 0 }
        return uris.mapNotNull { all[it] } to idx
    }

    fun loadLastTrackInfo(ctx: Context): Pair<String?, String?> = try {
        val db = MoonDb.get(ctx)
        db.getMeta("last_title") to db.getMeta("last_artist")
    } catch (_: Throwable) {
        null to null
    }

    // ----- custom wallpaper -----
    fun loadWallpaper(ctx: Context, name: String = "wallpaper.jpg"): ImageBitmap? {
        val f = File(ctx.filesDir, name)
        if (!f.exists()) return null
        return try { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } catch (_: Throwable) { null }
    }

    fun promoteDraftWallpaper(ctx: Context) {
        for ((from, to) in listOf("wallpaper_draft.jpg" to "wallpaper.jpg", "wallpaper_src_draft.jpg" to "wallpaper_src.jpg")) {
            val f = File(ctx.filesDir, from)
            if (f.exists()) f.copyTo(File(ctx.filesDir, to), overwrite = true)
        }
    }

    fun clearDraftWallpaper(ctx: Context) {
        File(ctx.filesDir, "wallpaper_draft.jpg").delete()
        File(ctx.filesDir, "wallpaper_src_draft.jpg").delete()
    }

    fun decodeSampled(ctx: Context, uri: Uri, maxSide: Int): Bitmap? {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
            val orientation = try {
                ctx.contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Throwable) { ExifInterface.ORIENTATION_NORMAL }
            val deg = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            return if (deg != 0f) Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true) else bmp
        } catch (_: Throwable) {
            return null
        }
    }

    fun saveBitmap(ctx: Context, bmp: Bitmap, name: String) {
        File(ctx.filesDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    fun loadBitmap(ctx: Context, name: String): Bitmap? {
        val f = File(ctx.filesDir, name)
        if (!f.exists()) return null
        return try { BitmapFactory.decodeFile(f.path) } catch (_: Throwable) { null }
    }

    fun cropAndSave(ctx: Context, src: Bitmap, x: Int, y: Int, w: Int, h: Int, name: String): Boolean {
        try {
            val cx = x.coerceIn(0, src.width - 1)
            val cy = y.coerceIn(0, src.height - 1)
            val cw = w.coerceIn(1, src.width - cx)
            val ch = h.coerceIn(1, src.height - cy)
            var out = Bitmap.createBitmap(src, cx, cy, cw, ch)
            val longSide = maxOf(out.width, out.height)
            if (longSide > 1800) {
                val sc = 1800f / longSide
                out = Bitmap.createScaledBitmap(out, (out.width * sc).toInt().coerceAtLeast(1), (out.height * sc).toInt().coerceAtLeast(1), true)
            }
            saveBitmap(ctx, out, name)
            return true
        } catch (_: Throwable) {
            return false
        }
    }

    fun loadPlaylists(ctx: Context): List<Playlist> = try { MoonDb.get(ctx).getPlaylists() } catch (_: Throwable) { emptyList() }
    fun savePlaylistsAsync(ctx: Context, list: List<Playlist>) {
        val app = ctx.applicationContext; val snap = list.toList()
        ioScope.launch { try { MoonDb.get(app).replacePlaylists(snap) } catch (_: Throwable) {} }
    }

    fun loadFolders(ctx: Context): List<String> = try { MoonDb.get(ctx).getFolders() } catch (_: Throwable) { emptyList() }
    fun saveFoldersAsync(ctx: Context, list: List<String>) {
        val app = ctx.applicationContext; val snap = list.toList()
        ioScope.launch { try { MoonDb.get(app).replaceFolders(snap) } catch (_: Throwable) {} }
    }

    /** Recursively finds audio files + caches sidecar .lrc URIs inside a SAF tree URI. */
    fun scanTree(ctx: Context, treeUri: Uri): List<Pair<Uri, String>> {
        val out = mutableListOf<Pair<Uri, String>>()
        val lrcEntries = mutableListOf<Pair<String, String>>()
        val rootName = (DocumentsContract.getTreeDocumentId(treeUri).substringAfter(':', "")).trim('/')
        fun walk(docId: String, relDir: String, depth: Int) {
            if (depth > 10) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            try {
                ctx.contentResolver.query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    ),
                    null, null, null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val mime = c.getString(1) ?: ""
                        val name = c.getString(2) ?: ""
                        val full = if (relDir.isEmpty()) name else "$relDir/$name"
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            walk(id, full, depth + 1)
                        } else if (mime.startsWith("audio/") || mime == "application/ogg") {
                            out.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, id) to full)
                        } else if (name.endsWith(".lrc", ignoreCase = true)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString()
                            lrcEntries.add(name.substringBeforeLast('.').lowercase() to docUri)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        try {
            walk(DocumentsContract.getTreeDocumentId(treeUri), rootName, 0)
            if (lrcEntries.isNotEmpty()) MoonDb.get(ctx).putSafLyrics(lrcEntries)
        } catch (_: Exception) {
        }
        return out
    }
}
