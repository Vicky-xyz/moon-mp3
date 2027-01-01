package com.moon.player.online

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueuePlayNext
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moon.player.Chip
import com.moon.player.GlassCard
import com.moon.player.Library
import com.moon.player.Palette
import com.moon.player.Song
import com.moon.player.clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QUICK_QUERIES = listOf(
    "Lo-Fi Chill",
    "Synthwave Night",
    "Ambient Focus",
    "Indie Acoustic",
    "Deep Bass Electronic",
    "Classical Piano"
)

@Composable
fun OnlineExplorePane(
    pal: Palette,
    currentUri: String?,
    results: List<Song>,
    onResults: (List<Song>) -> Unit,
    onPlayOnline: (List<Song>, Int) -> Unit,
    onQueueOnline: (Song) -> Unit,
    onCachedToLibrary: (Song) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var activeTag by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val cachingProgress = remember { mutableStateMapOf<String, Float>() }
    val cachedFlags = remember { mutableStateMapOf<String, Boolean>() }

    fun runSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        scope.launch {
            loading = true
            errorMsg = null
            val found = withContext(Dispatchers.IO) { InnerTubeClient.searchSongs(clean, 25) }
            onResults(found)
            found.forEach { s ->
                cachedFlags[s.uri] = OnlineCacheManager.isCached(ctx, s.uri)
            }
            if (found.isEmpty()) errorMsg = "No online tracks found. Check internet or try another search."
            loading = false
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(pal, Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Cloud, null, tint = pal.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "ONLINE STREAM",
                            color = pal.accent,
                            fontSize = 11.sp,
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("Search songs, artists, albums…", color = pal.muted, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = pal.accent) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Close, "Clear", tint = pal.muted)
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { activeTag = ""; runSearch(query) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = pal.accent,
                            unfocusedBorderColor = pal.text.copy(alpha = 0.16f),
                            focusedTextColor = pal.text,
                            unfocusedTextColor = pal.text,
                            cursorColor = pal.accent,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QUICK_QUERIES) { tag ->
                            Chip(tag, activeTag == tag, pal) {
                                activeTag = tag
                                query = tag
                                runSearch(tag)
                            }
                        }
                    }
                    if (loading) {
                        LinearProgressIndicator(
                            color = pal.accent,
                            trackColor = pal.accent.copy(alpha = 0.18f),
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                        )
                    }
                }
            }
        }

        if (errorMsg != null) {
            item {
                Text(
                    text = errorMsg ?: "",
                    color = pal.muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        if (results.isEmpty() && !loading && errorMsg == null) {
            item {
                GlassCard(pal, Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Cloud, null, tint = pal.accent.copy(alpha = 0.7f), modifier = Modifier.size(30.dp))
                        Text("Stream directly into Moon's DSP & Visualizer", color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Search above or tap a mood chip. Cache any track offline in 1 tap.", color = pal.muted, fontSize = 12.sp)
                    }
                }
            }
        }

        itemsIndexed(results, key = { _, s -> s.uri }) { idx, song ->
            val isCurrent = song.uri == currentUri
            val isCached = cachedFlags[song.uri] == true
            val progress = cachingProgress[song.uri]
            var thumb by remember(song.uri) { mutableStateOf<ImageBitmap?>(null) }

            LaunchedEffect(song.uri) {
                thumb = withContext(Dispatchers.IO) { Library.thumb(ctx, song.uri) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isCurrent) pal.accent.copy(alpha = 0.18f) else pal.panel.copy(alpha = 0.74f))
                    .border(
                        1.dp,
                        if (isCurrent) pal.accent.copy(alpha = 0.55f) else pal.text.copy(alpha = 0.08f),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onPlayOnline(results, idx) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(pal.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb!!,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Default.PlayArrow, null, tint = pal.accent, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = if (isCurrent) pal.accent else pal.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            if (isCached) "CACHED" else "ONLINE",
                            color = if (isCached) pal.comp1 else pal.accent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background((if (isCached) pal.comp1 else pal.accent).copy(alpha = 0.16f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                        Text(
                            buildString {
                                append(song.artist)
                                if (song.durationMs > 0L) {
                                    append(" · ")
                                    append(clock(song.durationMs))
                                }
                            },
                            color = pal.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { onQueueOnline(song) }) {
                    Icon(Icons.Default.QueuePlayNext, "Add to queue", tint = pal.muted, modifier = Modifier.size(20.dp))
                }
                if (progress != null) {
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0.05f, 1f) },
                        color = pal.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                } else {
                    IconButton(
                        onClick = {
                            if (isCached) return@IconButton
                            scope.launch {
                                cachingProgress[song.uri] = 0.05f
                                val vid = InnerTubeClient.extractVideoId(song.uri)
                                val file = withContext(Dispatchers.IO) {
                                    OnlineCacheManager.cacheTrack(ctx, vid) { p ->
                                        cachingProgress[song.uri] = p
                                    }
                                }
                                cachingProgress.remove(song.uri)
                                if (file != null) {
                                    cachedFlags[song.uri] = true
                                    onCachedToLibrary(song)
                                }
                            }
                        }
                    ) {
                        Icon(
                            if (isCached) Icons.Default.CloudDone else Icons.Default.CloudDownload,
                            if (isCached) "Cached offline" else "Cache offline",
                            tint = if (isCached) pal.comp1 else pal.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
