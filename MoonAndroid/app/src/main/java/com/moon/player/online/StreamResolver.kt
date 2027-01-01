package com.moon.player.online

import android.content.Context
import android.net.Uri
import java.util.concurrent.ConcurrentHashMap

/** Resolves ytm://<videoId> URIs on-demand with local-cache priority and 5-hour TTL memory cache. */
object StreamResolver {
    private data class CachedUrl(val url: String, val expiresAtMs: Long)
    private const val TTL_MS = 5L * 60L * 60L * 1000L
    private val cache = ConcurrentHashMap<String, CachedUrl>()

    fun resolvePlayableUri(ctx: Context, uri: Uri): Uri {
        val raw = uri.toString()
        if (!InnerTubeClient.isOnlineUri(raw)) return uri
        val videoId = InnerTubeClient.extractVideoId(raw)
        val local = OnlineCacheManager.cachedFile(ctx, videoId)
        if (local.exists() && local.length() > 16_384L) {
            return Uri.fromFile(local)
        }
        val direct = resolveAudioUrl(ctx, videoId)
            ?: throw IllegalStateException("Unable to resolve online audio stream for $videoId")
        return Uri.parse(direct)
    }

    fun resolveAudioUrl(ctx: Context, videoId: String): String? {
        val now = System.currentTimeMillis()
        cache[videoId]?.let { entry ->
            if (entry.expiresAtMs > now) return entry.url
            cache.remove(videoId)
        }
        val resolved = InnerTubeClient.resolveAudioStreamUrl(videoId) ?: return null
        cache[videoId] = CachedUrl(resolved, now + TTL_MS)
        return resolved
    }

    fun invalidate(videoId: String) {
        cache.remove(videoId)
    }
}
