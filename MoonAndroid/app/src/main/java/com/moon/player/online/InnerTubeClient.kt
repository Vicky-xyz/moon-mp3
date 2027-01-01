package com.moon.player.online

import com.moon.player.Song
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight YouTube Music InnerTube client (search + audio stream extraction).
 * Uses ANDROID_VR / WEB_REMIX payloads with zero third-party HTTP dependencies.
 */
object InnerTubeClient {
    const val SCHEME = "ytm://"
    private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val PLAYER_URL = "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false"
    private const val UA_WEB = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val UA_ANDROID_VR = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    fun isOnlineUri(uri: String): Boolean = uri.startsWith(SCHEME)
    fun extractVideoId(uri: String): String = uri.removePrefix(SCHEME).substringBefore("?")
    fun thumbUrlFor(videoId: String): String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

    fun searchSongs(query: String, limit: Int = 25): List<Song> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val payload = JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20250101.01.00")
                    put("hl", "en")
                    put("gl", "US")
                })
            })
            put("query", trimmed)
            // Songs filter param on YouTube Music
            put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
        }

        val raw = postJson(SEARCH_URL, payload, UA_WEB, mapOf("Origin" to "https://music.youtube.com"))
            ?: return emptyList()

        val root = try { JSONObject(raw) } catch (_: Throwable) { return emptyList() }
        val results = mutableListOf<Song>()
        val seen = HashSet<String>()
        collectMusicItems(root, results, seen, limit)
        return results
    }

    fun resolveAudioStreamUrl(videoId: String): String? {
        val clients = listOf(
            Triple("ANDROID_VR", "1.60.19", UA_ANDROID_VR),
            Triple("IOS", "20.10.4", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"),
            Triple("ANDROID_MUSIC", "7.29.52", "com.google.android.apps.youtube.music/7.29.52 (Linux; U; Android 14) gzip")
        )
        for ((name, version, ua) in clients) {
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", name)
                        put("clientVersion", version)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
            }
            val raw = postJson(PLAYER_URL, payload, ua) ?: continue
            val best = parseBestAudioUrl(raw)
            if (best != null) return best
        }
        return null
    }

    private fun parseBestAudioUrl(rawJson: String): String? {
        val root = try { JSONObject(rawJson) } catch (_: Throwable) { return null }
        val streaming = root.optJSONObject("streamingData") ?: return null
        val adaptive = streaming.optJSONArray("adaptiveFormats")
        var bestUrl: String? = null
        var bestBitrate = -1

        if (adaptive != null) {
            for (i in 0 until adaptive.length()) {
                val f = adaptive.optJSONObject(i) ?: continue
                val mime = f.optString("mimeType", "")
                if (!mime.startsWith("audio/")) continue
                val url = f.optString("url", "")
                if (url.isEmpty()) continue
                val bitrate = f.optInt("bitrate", 0)
                // Prefer audio/mp4 (AAC/m4a) slightly for universal Media3/offline caching compatibility
                val score = bitrate + if (mime.contains("audio/mp4")) 25_000 else 0
                if (score > bestBitrate) {
                    bestBitrate = score
                    bestUrl = url
                }
            }
        }
        if (bestUrl != null) return bestUrl

        val formats = streaming.optJSONArray("formats")
        if (formats != null) {
            for (i in 0 until formats.length()) {
                val url = formats.optJSONObject(i)?.optString("url", "").orEmpty()
                if (url.isNotEmpty()) return url
            }
        }
        return null
    }

    private fun collectMusicItems(node: Any?, out: MutableList<Song>, seen: MutableSet<String>, limit: Int) {
        if (node == null || out.size >= limit) return
        when (node) {
            is JSONObject -> {
                val item = node.optJSONObject("musicResponsiveListItemRenderer")
                if (item != null) {
                    parseListItem(item)?.let { song ->
                        if (seen.add(song.uri)) out.add(song)
                    }
                    if (out.size >= limit) return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < limit) {
                    collectMusicItems(node.opt(keys.next()), out, seen, limit)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= limit) break
                    collectMusicItems(node.opt(i), out, seen, limit)
                }
            }
        }
    }

    private fun parseListItem(item: JSONObject): Song? {
        val videoId = item.optJSONObject("playlistItemData")?.optString("videoId", "")
            ?.takeIf { it.isNotEmpty() }
            ?: item.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId", "")
                ?.takeIf { it.isNotEmpty() }
            ?: return null

        val cols = item.optJSONArray("flexColumns") ?: return null
        val title = extractFlexText(cols.optJSONObject(0)).ifBlank { return null }
        val metaRuns = extractFlexRuns(cols.optJSONObject(1))
        val cleanParts = metaRuns.filter { it.isNotBlank() && it != " • " && it != "•" && !it.equals("Song", true) }

        var durationMs = 0L
        val nonDuration = mutableListOf<String>()
        for (p in cleanParts) {
            val parsed = parseClockMs(p)
            if (parsed > 0L) durationMs = parsed else nonDuration.add(p)
        }
        val artist = nonDuration.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "YouTube Music"
        val album = nonDuration.getOrNull(1)?.takeIf { it.isNotBlank() && !it.endsWith("plays", true) } ?: "Online"

        return Song(
            uri = "$SCHEME$videoId",
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            fav = false,
            path = "Online/$artist"
        )
    }

    private fun extractFlexText(col: JSONObject?): String {
        val runs = extractFlexRuns(col)
        return runs.joinToString("").trim()
    }

    private fun extractFlexRuns(col: JSONObject?): List<String> {
        val arr = col?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i)?.optString("text", "").orEmpty()
            if (t.isNotEmpty()) out.add(t)
        }
        return out
    }

    private fun parseClockMs(text: String): Long {
        val parts = text.trim().split(":")
        if (parts.size !in 2..3) return 0L
        val nums = parts.map { it.toLongOrNull() ?: return 0L }
        val secs = if (nums.size == 2) nums[0] * 60 + nums[1] else nums[0] * 3600 + nums[1] * 60 + nums[2]
        return secs * 1000L
    }

    private fun postJson(urlStr: String, body: JSONObject, userAgent: String, extraHeaders: Map<String, String> = emptyMap()): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", userAgent)
                for ((k, v) in extraHeaders) setRequestProperty(k, v)
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (stream == null || code !in 200..299) return null
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
