package com.moon.player.online

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Manages local offline audio cache for online tracks (filesDir/moon_online_cache). */
object OnlineCacheManager {
    private fun cacheDir(ctx: Context): File = File(ctx.filesDir, "moon_online_cache").apply { mkdirs() }

    fun cachedFile(ctx: Context, videoId: String): File = File(cacheDir(ctx), "$videoId.m4a")

    fun isCached(ctx: Context, uri: String): Boolean {
        if (!InnerTubeClient.isOnlineUri(uri)) return false
        val f = cachedFile(ctx, InnerTubeClient.extractVideoId(uri))
        return f.exists() && f.length() > 16_384L
    }

    fun deleteCached(ctx: Context, videoId: String): Boolean = cachedFile(ctx, videoId).delete()

    fun cacheTrack(ctx: Context, videoId: String, onProgress: (Float) -> Unit = {}): File? {
        val target = cachedFile(ctx, videoId)
        if (target.exists() && target.length() > 16_384L) {
            onProgress(1f)
            return target
        }
        val streamUrl = StreamResolver.resolveAudioUrl(ctx, videoId) ?: return null
        val tmp = File(cacheDir(ctx), "$videoId.part")
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 25_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode !in 200..299) return null
            val total = conn.contentLengthLong.coerceAtLeast(1L)
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        if (total > 1L) onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (tmp.length() > 16_384L) {
                if (target.exists()) target.delete()
                tmp.renameTo(target)
                onProgress(1f)
                target
            } else {
                tmp.delete()
                null
            }
        } catch (_: Throwable) {
            tmp.delete()
            null
        } finally {
            conn?.disconnect()
        }
    }
}
