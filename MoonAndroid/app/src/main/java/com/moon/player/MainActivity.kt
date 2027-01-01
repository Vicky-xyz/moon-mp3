package com.moon.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette as PaletteIcon
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.moon.player.online.OnlineExplorePane
import com.moon.player.ui.components.SlidingFrameTabs
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val player = PlayerHolder.get(this)
        val settings = AppSettings(this)
        if (player.mediaItemCount == 0) {
            player.shuffleModeEnabled = settings.shuffle
            player.repeatMode = settings.repeat
            player.setPlaybackSpeed(settings.speed)
        }
        PlayerHolder.fadeMs = settings.fadeSec * 1000L
        PlayerHolder.resumeEnabled = settings.resumePos == 1
        PlayerHolder.setEffects(
            preset = settings.eqPreset,
            bass = settings.bass,
            virtualizer = settings.virtualizer,
            loudnessMb = settings.loudness,
            customEq = settings.customEq,
            replayGainOn = settings.replayGain == 1,
        )
        if (settings.reactive == 1 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) PlayerHolder.setVisualizer(true)
        setContent { MoonApp(settings, player) }
    }

    override fun onStart() {
        super.onStart()
        PlayerHolder.vizVisible = true
    }

    override fun onStop() {
        PlayerHolder.vizVisible = false
        super.onStop()
    }
}


private enum class Sheet { None, Settings, Sound, Sleep, Lyrics, Queue, Info, Stats, Blacklist }

private fun folderOf(s: Song): String = s.path.substringBeforeLast('/', "")

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MoonApp(settings: AppSettings, player: ExoPlayer) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val isWide = config.screenWidthDp >= 600
    val scope = rememberCoroutineScope()

    var view by remember { mutableStateOf("all") }
    var songColor by remember { mutableStateOf<Color?>(null) }
    val page = when {
        view == "fav" || view == "top" -> 1
        view.startsWith("pl:") || view == "albums" || view.startsWith("alb:") -> 2
        view.startsWith("dir:") || view == "artists" || view.startsWith("art:") -> 3
        else -> 0
    }
    val pal = animatedPalette(buildPalette(settings, songColor, page))
    SideEffect {
        MotionConfig.spec = motionFor(settings.motion)
        PlayerHolder.resumeEnabled = settings.resumePos == 1
    }
    val act = ctx as ComponentActivity

    LaunchedEffect(pal.light) {
        val t = android.graphics.Color.TRANSPARENT
        val style = if (pal.light) SystemBarStyle.light(t, t) else SystemBarStyle.dark(t)
        act.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    var songs by remember { mutableStateOf(Library.load(ctx)) }
    var onlineTracks by remember { mutableStateOf<List<Song>>(emptyList()) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var playlists by remember { mutableStateOf(Library.loadPlaylists(ctx)) }
    var nameDialog by remember { mutableStateOf<String?>(null) }
    var nameText by remember { mutableStateOf("") }
    var addTo by remember { mutableStateOf<String?>(null) }
    var batchAddPlaylist by remember { mutableStateOf(false) }
    var scanStatus by remember { mutableStateOf("") }
    var wallImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var customizing by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var draftPhoto by remember { mutableStateOf<ImageBitmap?>(null) }
    var photoChanged by remember { mutableStateOf(false) }
    val draft = remember(customizing) { AppSettings(ctx, false) }
    var folders by remember { mutableStateOf(Library.loadFolders(ctx)) }
    var blacklist by remember { mutableStateOf(Library.loadBlacklist(ctx)) }
    var plays by remember { mutableStateOf(Library.loadPlays(ctx)) }
    var recentUris by remember { mutableStateOf(Library.loadRecentUris(ctx)) }
    var totalListenMs by remember { mutableLongStateOf(Library.getTotalListenMs(ctx)) }
    var sortMenu by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }
    var toastOn by remember { mutableStateOf(false) }
    val seenRows = remember { mutableSetOf<String>() }
    var sheet by remember { mutableStateOf(Sheet.None) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var art by remember { mutableStateOf<ImageBitmap?>(null) }
    var trackLoading by remember { mutableStateOf(false) }
    var lyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var trackReplayGainDb by remember { mutableStateOf<Float?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var editingSong by remember { mutableStateOf<Song?>(null) }
    var infoSong by remember { mutableStateOf<Song?>(null) }
    var infoData by remember { mutableStateOf<TrackInfo?>(null) }
    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var coverBump by remember { mutableIntStateOf(0) }
    var pendingExportPl by remember { mutableStateOf<Playlist?>(null) }
    val coverSwipeX = remember { Animatable(0f) }

    val ui = remember { PlayerUi(player) }
    DisposableEffect(Unit) { onDispose { ui.dispose() } }

    val current = songs.firstOrNull { it.uri == ui.mediaId } ?: onlineTracks.firstOrNull { it.uri == ui.mediaId }

    LaunchedEffect(trackLoading, current?.uri) {
        if (trackLoading) {
            delay(600L)
            trackLoading = false
        }
    }

    LaunchedEffect(ui.mediaId) {
        plays = Library.loadPlays(ctx)
        recentUris = Library.loadRecentUris(ctx)
        totalListenMs = Library.getTotalListenMs(ctx)
        delay(17_000)
        plays = Library.loadPlays(ctx)
        totalListenMs = Library.getTotalListenMs(ctx)
    }

    LaunchedEffect(sheet) {
        if (sheet == Sheet.Stats) {
            plays = Library.loadPlays(ctx)
            totalListenMs = Library.getTotalListenMs(ctx)
        }
    }

    LaunchedEffect(infoSong?.uri) {
        val target = infoSong
        infoData = if (target != null) withContext(Dispatchers.IO) { Library.readTrackInfo(ctx, target) } else null
    }

    // Shake-to-skip accelerometer listener
    DisposableEffect(settings.shakeSkip) {
        if (settings.shakeSkip != 1) return@DisposableEffect onDispose {}
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) return@DisposableEffect onDispose {}
        var lastShake = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val gForce = sqrt((x * x + y * y + z * z).toDouble()).toFloat() - SensorManager.GRAVITY_EARTH
                val now = SystemClock.elapsedRealtime()
                if (gForce > 14f && now - lastShake > 1200L && player.isPlaying && player.mediaItemCount > 1) {
                    lastShake = now
                    trackLoading = true
                    PlayerHolder.cancelCrossfade()
                    player.seekToNext()
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val currentPlaylist = playlists.firstOrNull { "pl:" + it.id == view }
    val isGroupedView = view == "albums" || view == "artists"

    val albumsList = remember(songs, query) {
        val q = query.trim().lowercase()
        songs.groupBy { it.album.ifBlank { "Unknown album" } }
            .map { (alb, list) -> Triple(alb, list.firstOrNull()?.artist ?: "", list) }
            .filter { q.isEmpty() || it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
            .sortedBy { it.first.lowercase() }
    }

    val artistsList = remember(songs, query) {
        val q = query.trim().lowercase()
        songs.groupBy { it.artist.ifBlank { "Unknown artist" } }
            .map { (artName, list) -> artName to list }
            .filter { q.isEmpty() || it.first.lowercase().contains(q) }
            .sortedBy { it.first.lowercase() }
    }

    val visible = remember(songs, query, view, playlists, settings.sort, settings.sortDesc, plays, recentUris) {
        val byUri = songs.associateBy { it.uri }
        when {
            view == "recent" -> {
                val base = recentUris.mapNotNull { byUri[it] }
                val q = query.trim().lowercase()
                if (q.isEmpty()) base else base.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
            }
            view == "top" -> {
                val base = songs.filter { (plays[it.uri] ?: 0) > 0 }.sortedByDescending { plays[it.uri] ?: 0 }
                val q = query.trim().lowercase()
                if (q.isEmpty()) base else base.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
            }
            else -> {
                val base = when {
                    view == "fav" -> songs.filter { it.fav }
                    view == "never" -> songs.filter { (plays[it.uri] ?: 0) == 0 }
                    view.startsWith("dir:") -> songs.filter { folderOf(it) == view.removePrefix("dir:") }
                    view.startsWith("alb:") -> {
                        val target = view.removePrefix("alb:")
                        songs.filter { it.album.ifBlank { "Unknown album" } == target }
                    }
                    view.startsWith("art:") -> {
                        val target = view.removePrefix("art:")
                        songs.filter { it.artist.ifBlank { "Unknown artist" } == target }
                    }
                    view.startsWith("pl:") ->
                        (playlists.firstOrNull { "pl:" + it.id == view }?.uris ?: emptyList()).mapNotNull { byUri[it] }
                    else -> songs
                }
                sortAndFilterSongs(base, plays, query, settings.sort, settings.sortDesc == 1, view.startsWith("dir:"))
            }
        }
    }

    val folderList = remember(songs) {
        val groups = songs.filter { it.path.isNotEmpty() }.groupBy { folderOf(it) }
        val names = groups.keys.associateWith { it.substringAfterLast('/') }
        val dupes = names.values.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        groups.map { (dir, list) ->
            val n = names.getValue(dir)
            val label = if (n in dupes) dir.substringBeforeLast('/', "").substringAfterLast('/') + "/" + n else n
            Triple(dir, label.ifBlank { "Storage" }, list.size)
        }.sortedBy { it.second.lowercase() }
    }

    val showSearchBar = searchOpen || query.isNotEmpty()
    val showFoldersRow = folderList.isNotEmpty() && !isGroupedView
    val showBatchBar = selectedUris.isNotEmpty()
    val libraryHeaderCount = 3 + (if (showSearchBar) 1 else 0) + (if (showBatchBar) 1 else 0) + (if (showFoldersRow) 1 else 0)
    val headerCount = if (isWide) libraryHeaderCount else (2 + libraryHeaderCount)

    val alphaIndex = remember(visible, settings.sort) {
        val map = LinkedHashMap<Char, Int>()
        visible.forEachIndexed { idx, sg ->
            val keyStr = when (settings.sort) {
                2 -> sg.artist
                4 -> sg.album.ifBlank { sg.title }
                5 -> folderOf(sg).substringAfterLast('/').ifBlank { sg.title }
                else -> sg.title
            }
            val bucket = MoonCore.alphaBucket(keyStr, skipArticles = settings.sort != 5)
            if (bucket !in map) map[bucket] = idx
        }
        map
    }
    val jumperLetters = remember(alphaIndex) { alphaIndex.keys.toList() }

    LaunchedEffect(player, ui.playing) {
        pos = player.currentPosition.coerceAtLeast(0)
        dur = player.duration.takeIf { it > 0 } ?: 0L
        while (ui.playing) {
            pos = player.currentPosition.coerceAtLeast(0)
            dur = player.duration.takeIf { it > 0 } ?: 0L
            delay(250)
        }
    }

    LaunchedEffect(current?.uri, coverBump) {
        art = null
        lyrics = emptyList()
        trackReplayGainDb = null
        val s = current ?: run {
            trackLoading = false
            songColor = null
            PlayerHolder.setTrackReplayGain(null)
            return@LaunchedEffect
        }
        trackLoading = true
        val startedAt = SystemClock.elapsedRealtime()
        try {
            val tags = withContext(Dispatchers.IO) { Library.readAudioTags(ctx, s.uri) }
            trackReplayGainDb = tags.replayGainDb
            PlayerHolder.setTrackReplayGain(tags.replayGainDb)
            lyrics = withContext(Dispatchers.IO) { Library.loadLyrics(ctx, s.uri, s.path) }
            val bytes = withContext(Dispatchers.IO) { Library.art(ctx, s.uri) }
            if (bytes != null) {
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                art = decoded?.asImageBitmap()
                songColor = if (decoded != null) Color(withContext(Dispatchers.Default) { Library.dominantColor(decoded) }) else null
                val cur = player.currentMediaItem
                if (cur != null && cur.mediaId == s.uri) {
                    val meta = cur.mediaMetadata.buildUpon()
                        .setTitle(s.title)
                        .setArtist(s.artist)
                        .setAlbumTitle(s.album)
                        .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                        .build()
                    player.replaceMediaItem(player.currentMediaItemIndex, cur.buildUpon().setMediaMetadata(meta).build())
                }
            } else {
                songColor = null
            }
            val elapsed = SystemClock.elapsedRealtime() - startedAt
            if (elapsed < 220L) delay(220L - elapsed)
        } finally {
            trackLoading = false
        }
    }

    fun persist(list: List<Song>) {
        songs = list
        Library.saveAsync(ctx, list)
    }

    fun persistPl(list: List<Playlist>) {
        playlists = list
        Library.savePlaylistsAsync(ctx, list)
    }

    fun showToast(msg: String) {
        toast = msg
        toastOn = true
    }

    fun scanFolders(list: List<Uri>) {
        if (list.isEmpty()) return
        scope.launch {
            scanStatus = "Scanning folders…"
            scanning = true
            val found = withContext(Dispatchers.IO) { list.flatMap { Library.scanTree(ctx, it) } }
            val known = songs.map { it.uri }.toSet()
            val fresh = found.filter { it.first.toString() !in known }.distinctBy { it.first.toString() }
            val added = withContext(Dispatchers.IO) { fresh.map { (u, p) -> Library.read(ctx, u, p) } }
            persist(songs + added)
            scanStatus = "Found ${found.size} audio files, added ${added.size} new"
            scanning = false
        }
    }

    fun startQueue(queue: List<Song>, index: Int) {
        if (queue.isEmpty()) return
        PlayerHolder.cancelCrossfade()
        val safeIdx = index.coerceIn(0, queue.lastIndex)
        player.setMediaItems(queue.map { it.toMediaItem() }, safeIdx, 0L)
        player.prepare()
        player.play()
        Library.saveLastQueueAsync(ctx, queue, safeIdx)
        PlaybackService.start(ctx)
    }

    fun play(index: Int) {
        val item = visible.getOrNull(index) ?: return
        if (item.uri == ui.mediaId) {
            if (player.isPlaying) player.pause() else { player.play(); PlaybackService.start(ctx) }
            return
        }
        val queue = if (view == "all" && settings.folderSep == 1 && item.path.isNotEmpty()) {
            val same = visible.filter { folderOf(it) == folderOf(item) }
            if (settings.sort == 0) sortAndFilterSongs(same, plays, "", 0, settings.sortDesc == 1, true) else same
        } else visible
        startQueue(queue, queue.indexOfFirst { it.uri == item.uri })
    }

    fun remove(s: Song) {
        for (i in player.mediaItemCount - 1 downTo 0) {
            if (player.getMediaItemAt(i).mediaId == s.uri) player.removeMediaItem(i)
        }
        Library.deleteLyrics(ctx, s.uri)
        if (s.uri.startsWith("content://media/")) Library.saveHiddenAsync(ctx, Library.loadHidden(ctx) + s.uri)
        persistPl(playlists.map { it.copy(uris = it.uris - s.uri) })
        persist(songs.filter { it.uri != s.uri })
    }

    fun toggleSelect(uri: String) {
        selectedUris = if (uri in selectedUris) selectedUris - uri else selectedUris + uri
    }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            val list = (folders + uri.toString()).distinct()
            folders = list
            Library.saveFoldersAsync(ctx, list)
            scanFolders(listOf(uri))
        }
    }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        settings.update("reactive", if (granted) 1 else 0)
        PlayerHolder.setVisualizer(granted)
    }

    fun setReactive(on: Boolean) {
        if (!on) {
            settings.update("reactive", 0)
            PlayerHolder.setVisualizer(false)
        } else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            settings.update("reactive", 1)
            PlayerHolder.setVisualizer(true)
        } else {
            micPerm.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var cropSource by remember { mutableStateOf<Bitmap?>(null) }

    val wallPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                Library.decodeSampled(ctx, uri, 2400)?.also { Library.saveBitmap(ctx, it, "wallpaper_src_draft.jpg") }
            }
            if (bmp != null) cropSource = bmp
        }
    }

    val tagCoverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = editingSong
        if (uri != null && target != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { Library.decodeSampled(ctx, uri, 720) }
            if (bmp != null) {
                withContext(Dispatchers.IO) { Library.saveCustomCover(ctx, target.uri, bmp) }
                coverBump += 1
                showToast("Updated cover art for ${target.title}")
            }
        }
    }

    val m3uExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        val pl = pendingExportPl
        pendingExportPl = null
        if (uri != null && pl != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                        it.write(Library.exportM3u(pl, songs))
                    }
                    true
                } catch (_: Throwable) { false }
            }
            showToast(if (ok) "Exported ${pl.name}.m3u8" else "Failed to export playlist")
        }
    }

    val m3uImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val raw = withContext(Dispatchers.IO) {
                try { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } } catch (_: Throwable) { null }
            }
            if (!raw.isNullOrBlank()) {
                val fallback = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.ifBlank { "Imported" } ?: "Imported"
                val pl = Library.importM3u(raw, songs, fallback)
                persistPl(playlists + pl)
                view = "pl:${pl.id}"
                showToast("Imported '${pl.name}' (${pl.uris.size} matched tracks)")
            } else {
                showToast("Could not read .m3u playlist")
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val json = Library.exportBackupJson(ctx)
                    ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    true
                } catch (_: Throwable) { false }
            }
            showToast(if (ok) "Backup exported successfully" else "Backup export failed")
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@withContext false
                    Library.importBackupJson(ctx, raw)
                } catch (_: Throwable) { false }
            }
            if (ok) {
                songs = Library.load(ctx)
                playlists = Library.loadPlaylists(ctx)
                plays = Library.loadPlays(ctx)
                blacklist = Library.loadBlacklist(ctx)
                recentUris = Library.loadRecentUris(ctx)
                totalListenMs = Library.getTotalListenMs(ctx)
                showToast("Backup restored")
            } else {
                showToast("Invalid backup JSON")
            }
        }
    }

    fun recrop() {
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                Library.loadBitmap(ctx, "wallpaper_src_draft.jpg") ?: Library.loadBitmap(ctx, "wallpaper_src.jpg")
            }
            if (bmp != null) cropSource = bmp else wallPicker.launch(arrayOf("image/*"))
        }
    }

    fun finishCrop(x: Int, y: Int, w: Int, h: Int) {
        val src = cropSource ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) { Library.cropAndSave(ctx, src, x, y, w, h, "wallpaper_draft.jpg") }
            if (ok) {
                draftPhoto = withContext(Dispatchers.IO) { Library.loadWallpaper(ctx, "wallpaper_draft.jpg") }
                photoChanged = true
                draft.update("walltype", 1)
            }
            cropSource = null
        }
    }

    LaunchedEffect(customizing) {
        if (customizing) {
            photoChanged = false
            withContext(Dispatchers.IO) { Library.clearDraftWallpaper(ctx) }
            draftPhoto = wallImage ?: withContext(Dispatchers.IO) { Library.loadWallpaper(ctx) }
        }
    }

    fun applyCustomize() {
        scope.launch {
            if (photoChanged) withContext(Dispatchers.IO) { Library.promoteDraftWallpaper(ctx) }
            if (draftPhoto != null) wallImage = draftPhoto
            settings.applyFrom(draft)
            customizing = false
        }
    }

    LaunchedEffect(settings.wallType) {
        if (settings.wallType == 1 && wallImage == null) {
            wallImage = withContext(Dispatchers.IO) { Library.loadWallpaper(ctx) }
        }
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasAudioPerm(): Boolean =
        ContextCompat.checkSelfPermission(ctx, audioPermission) == PackageManager.PERMISSION_GRANTED

    fun scanDevice() {
        scope.launch {
            scanStatus = "Scanning your device…"
            scanning = true
            val found = withContext(Dispatchers.IO) {
                Library.scanDevice(ctx, settings.minLenSec * 1000L, Library.loadHidden(ctx), blacklist)
            }
            persist(Library.merge(songs, found))
            scanStatus = "Found ${found.size} songs on this device"
            scanning = false
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        if (hasAudioPerm()) {
            scanDevice()
        } else {
            scanStatus = "Allow access to your music so Moon can find songs automatically."
        }
    }

    fun requestScan() {
        if (hasAudioPerm()) scanDevice() else permLauncher.launch(arrayOf(audioPermission))
    }

    LaunchedEffect(Unit) {
        val need = mutableListOf<String>()
        if (!hasAudioPerm()) need.add(audioPermission)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isEmpty()) scanDevice() else permLauncher.launch(need.toTypedArray())
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val added = withContext(Dispatchers.IO) {
                uris.map { u ->
                    try {
                        ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (_: Exception) {
                    }
                    Library.read(ctx, u)
                }
            }
            val known = songs.map { it.uri }.toSet()
            persist(songs + added.filter { it.uri !in known }.distinctBy { it.uri })
        }
    }

    val lrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val s = current
        if (uri != null && s != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
            if (text != null) {
                withContext(Dispatchers.IO) { Library.saveLyrics(ctx, s.uri, text) }
                lyrics = parseLrc(text)
            }
        }
    }

    fun addMusic() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        audioPicker.launch(arrayOf("audio/*"))
    }

    fun togglePlay() {
        if (player.mediaItemCount == 0) {
            if (visible.isNotEmpty()) play(0) else addMusic()
        } else if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
            PlaybackService.start(ctx)
        }
    }

    fun skipPrev() {
        if (player.mediaItemCount > 0) {
            trackLoading = true
            PlayerHolder.cancelCrossfade()
            player.seekToPrevious()
        }
    }

    fun skipNext() {
        if (player.mediaItemCount > 0) {
            trackLoading = true
            PlayerHolder.cancelCrossfade()
            player.seekToNext()
        }
    }

    fun toggleShuffle() {
        player.shuffleModeEnabled = !player.shuffleModeEnabled
        settings.savePlayback(player.shuffleModeEnabled, player.repeatMode, ui.speed)
    }

    fun cycleRepeat() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        settings.savePlayback(player.shuffleModeEnabled, player.repeatMode, ui.speed)
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val scrollShade = remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 500f).coerceIn(0f, 1f)
        }
    }
    val spin = rememberSpin(ui.playing, settings.spin == 1)

    val arc = remember { Animatable(1f) }
    LaunchedEffect(ui.mediaId) {
        arc.snapTo(0f)
        arc.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
    }
    val peak = remember { Animatable(0f) }
    LaunchedEffect(ui.mediaId) {
        peak.snapTo(1f)
        peak.animateTo(0f, tween(900, easing = Motion.EaseOut))
    }
    LaunchedEffect(ui.ended) {
        if (ui.ended) showToast("That's the end of the queue  ·  tap play to start again")
    }
    LaunchedEffect(PlayerHolder.sleepEnded) {
        if (PlayerHolder.sleepEnded > 0) showToast("Sleep well  ·  timer finished")
    }
    LaunchedEffect(toastOn) {
        if (toastOn) {
            delay(3500)
            toastOn = false
        }
    }
    val showMini by remember(isWide) { derivedStateOf { !isWide && (pagerState.currentPage == 1 || listState.firstVisibleItemIndex >= 2) } }
    val activeLine = remember(pos, lyrics, settings.lyricOffsetMs) {
        val adj = pos + settings.lyricOffsetMs
        lyrics.indexOfLast { it.timeMs in 0..adj }
    }
    val activeLyricText = lyrics.getOrNull(activeLine)?.takeIf { it.timeMs >= 0 }?.text ?: ""
    val soundActive = settings.loudness > 0 || settings.eqPreset != 0 || settings.bass > 0 || settings.virtualizer > 0

    if (selectedUris.isNotEmpty()) {
        BackHandler { selectedUris = emptySet() }
    }

    // Reusable header, Now Playing card, and Controls card
    @Composable
    fun TopBar() {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("MOON", color = pal.accent, fontSize = 12.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                Text("Your sound, your space.", color = pal.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            }
            RoundIcon(Icons.Default.PaletteIcon, pal) {
                settings.update("palette", (settings.palette + 1) % THEMES.size)
            }
            Spacer(Modifier.width(8.dp))
            RoundIcon(Icons.Default.Settings, pal) { sheet = Sheet.Settings }
        }
    }

    @Composable
    fun NowPlayingCard() {
        GlassCard(pal, Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VinylIcon(
                            pal.accent, pal.text,
                            Modifier.size(16.dp).graphicsLayer { rotationZ = spin.value }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("NOW PLAYING", color = pal.muted, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (settings.loudness > 0) {
                            Text(
                                "BOOST +${settings.loudness / 10}%",
                                color = pal.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(pal.accent.copy(alpha = 0.16f))
                                    .clickable { sheet = Sheet.Sound }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (PlayerHolder.loopAMs >= 0L && PlayerHolder.loopBMs > PlayerHolder.loopAMs) {
                            Text(
                                "A-B",
                                color = pal.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(pal.accent.copy(alpha = 0.16f))
                                    .clickable { current?.let { infoSong = it; sheet = Sheet.Info } }
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (ui.speed != 1f) Text("${ui.speed}x", color = pal.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        IconButton(
                            onClick = { fullscreen = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.OpenInFull, "Fullscreen player", tint = pal.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                val swipeThreshPx = with(density) { 72.dp.toPx() }
                Box(
                    Modifier
                        .pointerInput(player) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    scope.launch {
                                        val dx = coverSwipeX.value
                                        if (dx < -swipeThreshPx) skipNext()
                                        else if (dx > swipeThreshPx) skipPrev()
                                        coverSwipeX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { coverSwipeX.animateTo(0f, spring()) }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    scope.launch {
                                        coverSwipeX.snapTo((coverSwipeX.value + dragAmount).coerceIn(-swipeThreshPx * 1.6f, swipeThreshPx * 1.6f))
                                    }
                                }
                            )
                        }
                        .graphicsLayer {
                            val p = arc.value
                            val e = MotionConfig.spec.exaggeration.coerceAtMost(1.6f)
                            translationX = (1f - p) * 110.dp.toPx() * e + coverSwipeX.value * 0.45f
                            translationY = -kotlin.math.sin(Math.PI.toFloat() * (1f - p).coerceIn(0f, 1f)) * 36.dp.toPx() * e
                            rotationZ = (1f - p) * 14f * e + (coverSwipeX.value / swipeThreshPx) * 5f
                            alpha = p.coerceIn(0f, 1f)
                        }
                ) {
                    Box(
                        Modifier
                            .size(if (isWide) 160.dp else 190.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(Brush.linearGradient(listOf(pal.accent.copy(alpha = .85f), Color(0xFF594D9D), Color(0xFF23263E))))
                            .clickable { fullscreen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        val a = art
                        if (a != null) {
                            Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Image(
                                painter = painterResource(R.drawable.ic_moon_disc),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = trackLoading,
                            enter = fadeIn(tween(100)),
                            exit = fadeOut(tween(220))
                        ) {
                            ShimmerBox(pal, RoundedCornerShape(32.dp), Modifier.fillMaxSize())
                        }
                    }
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (trackLoading) {
                        ShimmerBox(pal, RoundedCornerShape(8.dp), Modifier.width(176.dp).height(22.dp))
                        Spacer(Modifier.height(6.dp))
                        ShimmerBox(pal, RoundedCornerShape(6.dp), Modifier.width(114.dp).height(14.dp))
                    } else {
                        Text(
                            current?.title ?: "Nothing playing", color = pal.text, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE)
                        )
                        Text(
                            current?.artist ?: "Add music to begin", color = pal.muted, fontSize = 14.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (lyrics.isNotEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().height(24.dp).padding(top = 4.dp).clickable { sheet = Sheet.Lyrics },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(activeLyricText, color = pal.accent, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                VizView(settings, ui.playing, pal.accent, pal.text, pal.comp1, pal.comp2, Modifier.fillMaxWidth().height(listOf(28, 40, 64, 96)[settings.vizHeight.coerceIn(0, 3)].dp))
            }
        }
    }

    @Composable
    fun ControlsCard() {
        GlassCard(pal, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Slider(
                    value = drag ?: pos.toFloat().coerceIn(0f, maxOf(dur, 1L).toFloat()),
                    onValueChange = { drag = it },
                    onValueChangeFinished = {
                        drag?.let {
                            PlayerHolder.cancelCrossfade()
                            player.seekTo(it.toLong())
                            pos = it.toLong()
                        }
                        drag = null
                    },
                    valueRange = 0f..maxOf(dur, 1L).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = pal.accent, activeTrackColor = pal.accent,
                        inactiveTrackColor = pal.muted.copy(alpha = .3f)
                    )
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(clock(drag?.toLong() ?: pos), color = pal.muted, fontSize = 11.sp)
                    Text(clock(dur), color = pal.muted, fontSize = 11.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { toggleShuffle() }) {
                        Icon(Icons.Default.Shuffle, null, tint = if (ui.shuffle) pal.accent else pal.muted)
                    }
                    MotionButton(onTap = { skipPrev() }, dir = -1, frequent = true, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Default.SkipPrevious, null, tint = pal.text, modifier = Modifier.size(30.dp))
                    }
                    MotionButton(
                        onTap = { togglePlay() },
                        frequent = true,
                        modifier = Modifier
                            .size(62.dp)
                            .shadow(14.dp, CircleShape, ambientColor = pal.accent, spotColor = pal.accent)
                            .clip(CircleShape)
                            .background(pal.accent)
                    ) {
                        Icon(if (ui.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = pal.onAccent, modifier = Modifier.size(30.dp))
                    }
                    MotionButton(onTap = { skipNext() }, dir = 1, frequent = true, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Default.SkipNext, null, tint = pal.text, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { cycleRepeat() }) {
                        Icon(
                            if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            null, tint = if (ui.repeat == Player.REPEAT_MODE_OFF) pal.muted else pal.accent
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { sheet = Sheet.Queue }) {
                        Icon(Icons.Default.QueueMusic, null, tint = pal.muted)
                    }
                    IconButton(onClick = { sheet = Sheet.Lyrics }) {
                        Icon(Icons.Default.Subject, null, tint = if (lyrics.isNotEmpty()) pal.accent else pal.muted)
                    }
                    IconButton(onClick = { sheet = Sheet.Sound }) {
                        Icon(Icons.Default.Equalizer, null, tint = if (soundActive) pal.accent else pal.muted)
                    }
                    SleepButton(pal) { sheet = Sheet.Sleep }
                    IconButton(onClick = { current?.let { infoSong = it; sheet = Sheet.Info } }) {
                        Icon(Icons.Default.Info, null, tint = if (PlayerHolder.loopAMs >= 0L) pal.accent else pal.muted)
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable {
                            val steps = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                            val next = steps[(steps.indexOfFirst { it == ui.speed } + 1).mod(steps.size)]
                            player.setPlaybackSpeed(next)
                            settings.savePlayback(player.shuffleModeEnabled, player.repeatMode, next)
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${ui.speed}x", color = if (ui.speed != 1f) pal.accent else pal.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    fun LazyListScope.libraryItems() {
        // Library header 0: Title
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("YOUR LIBRARY", color = pal.text, fontSize = 13.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { addMusic() }) {
                    Icon(Icons.Default.Add, null, tint = pal.accent)
                    Text(" Add music", color = pal.accent)
                }
            }
        }

        // Library header 1: Filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip("All", view == "all", pal) { view = "all" } }
                item { Chip("Favorites", view == "fav", pal) { view = "fav" } }
                item { Chip("Recent", view == "recent", pal) { view = "recent" } }
                item { Chip("Top Played", view == "top", pal) { view = "top" } }
                item { Chip("Never Played", view == "never", pal) { view = "never" } }
                item { Chip("Albums", view == "albums" || view.startsWith("alb:"), pal) { view = "albums" } }
                item { Chip("Artists", view == "artists" || view.startsWith("art:"), pal) { view = "artists" } }
                item {
                    Chip(
                        label = if (query.isNotBlank()) "Search: $query" else "Search",
                        selected = showSearchBar,
                        pal = pal
                    ) {
                        if (showSearchBar) {
                            query = ""
                            searchOpen = false
                        } else {
                            searchOpen = true
                        }
                    }
                }
                items(playlists, key = { it.id }) { pl ->
                    Chip(pl.name, view == "pl:" + pl.id, pal) { view = "pl:" + pl.id }
                }
                item { Chip("+ Playlist", false, pal) { nameText = ""; nameDialog = "new" } }
            }
        }

        // Optional: Search field
        if (showSearchBar) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Search songs, albums or artists…", color = pal.muted) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = pal.muted) },
                    trailingIcon = {
                        IconButton(onClick = { query = ""; searchOpen = false }) {
                            Icon(Icons.Default.Close, null, tint = pal.muted)
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = pal.accent, unfocusedBorderColor = pal.muted.copy(alpha = .3f),
                        focusedTextColor = pal.text, unfocusedTextColor = pal.text, cursorColor = pal.accent
                    )
                )
            }
        }

        // Optional: Multi-select batch action bar
        if (showBatchBar) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(pal.accent.copy(alpha = 0.16f))
                        .border(1.dp, pal.accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${selectedUris.size} selected", color = pal.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Select all", false, pal) { selectedUris = visible.map { it.uri }.toSet() }
                        Chip("Queue", false, pal) {
                            val chosen = visible.filter { it.uri in selectedUris }
                            if (chosen.isNotEmpty()) {
                                if (player.mediaItemCount > 0) {
                                    chosen.forEach { player.addMediaItem(it.toMediaItem()) }
                                    showToast("Added ${chosen.size} tracks to queue")
                                } else {
                                    startQueue(chosen, 0)
                                }
                            }
                            selectedUris = emptySet()
                        }
                        Chip("Playlist", false, pal) { batchAddPlaylist = true }
                        Chip("Favorite", false, pal) {
                            persist(songs.map { if (it.uri in selectedUris) it.copy(fav = true) else it })
                            showToast("Marked ${selectedUris.size} tracks as favorites")
                            selectedUris = emptySet()
                        }
                        Chip("Remove", false, pal) {
                            val toDrop = songs.filter { it.uri in selectedUris }
                            toDrop.forEach { remove(it) }
                            selectedUris = emptySet()
                        }
                        Chip("Cancel", false, pal) { selectedUris = emptySet() }
                    }
                }
            }
        }

        // Optional: Folders row
        if (showFoldersRow) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("FOLDERS  ·  each folder plays on its own", color = pal.muted, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(folderList, key = { it.first }) { f ->
                            Chip(f.second + " (" + f.third + ")", view == "dir:" + f.first, pal) { view = "dir:" + f.first }
                        }
                    }
                }
            }
        }

        // Library header 2: Sort & context actions
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (view.startsWith("alb:")) {
                    Chip("← Albums · " + view.removePrefix("alb:"), true, pal) { view = "albums" }
                }
                if (view.startsWith("art:")) {
                    Chip("← Artists · " + view.removePrefix("art:"), true, pal) { view = "artists" }
                }
                if (!isGroupedView) {
                    Box {
                        Chip("Sort: " + sortLabel(settings.sort, settings.sortDesc == 1) + "  ▾", false, pal) { sortMenu = true }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SORT_NAMES.forEachIndexed { i, n ->
                                DropdownMenuItem(
                                    text = {
                                        Text(if (settings.sort == i) n + (if (settings.sortDesc == 1) "   ↓ reversed" else "   ↑") else n)
                                    },
                                    onClick = {
                                        if (settings.sort == i) {
                                            settings.update("sortdesc", 1 - settings.sortDesc)
                                        } else {
                                            settings.update("sort", i)
                                            settings.update("sortdesc", 0)
                                        }
                                        sortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                Chip("Scan device", false, pal) { requestScan() }
                if (!isGroupedView && (view.startsWith("dir:") || view.startsWith("alb:") || view.startsWith("art:") || currentPlaylist != null || view == "recent" || view == "top")) {
                    Chip("Play all", false, pal) { startQueue(visible, 0) }
                    Chip("Shuffle", false, pal) {
                        player.shuffleModeEnabled = true
                        settings.savePlayback(true, player.repeatMode, ui.speed)
                        startQueue(visible, 0)
                    }
                }
                if (currentPlaylist != null) {
                    Chip("Export .m3u", false, pal) {
                        pendingExportPl = currentPlaylist
                        m3uExportLauncher.launch("${currentPlaylist.name}.m3u8")
                    }
                    Chip("Rename", false, pal) { nameText = currentPlaylist.name; nameDialog = "rename" }
                    Chip("Delete", false, pal) {
                        persistPl(playlists.filter { it.id != currentPlaylist.id })
                        view = "all"
                    }
                }
            }
        }

        // Body: Albums 2-column grid, Artists list, or Songs list
        when (view) {
            "albums" -> {
                if (albumsList.isEmpty()) {
                    item { Text("No albums found.", color = pal.muted, modifier = Modifier.padding(24.dp)) }
                } else {
                    val rows = albumsList.chunked(2)
                    itemsIndexed(rows) { _, pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { (albName, artistName, list) ->
                                val rep = list.firstOrNull()
                                var albThumb by remember(rep?.uri, coverBump) { mutableStateOf<ImageBitmap?>(null) }
                                LaunchedEffect(rep?.uri, coverBump) {
                                    albThumb = rep?.let { withContext(Dispatchers.IO) { Library.thumb(ctx, it.uri) } }
                                }
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(pal.panel)
                                        .border(0.5.dp, Color.White.copy(alpha = if (pal.light) 0.5f else 0.1f), RoundedCornerShape(18.dp))
                                        .clickable { view = "alb:$albName" }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(104.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(pal.accent.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (albThumb != null) {
                                            Image(albThumb!!, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        } else {
                                            Icon(Icons.Default.Album, null, tint = pal.accent, modifier = Modifier.size(38.dp))
                                        }
                                    }
                                    Text(albName, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$artistName · ${list.size} tracks", color = pal.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            "artists" -> {
                if (artistsList.isEmpty()) {
                    item { Text("No artists found.", color = pal.muted, modifier = Modifier.padding(24.dp)) }
                } else {
                    items(artistsList, key = { it.first }) { (artistName, list) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Dimens.ROW))
                                .background(pal.panel)
                                .border(0.5.dp, Color.White.copy(alpha = if (pal.light) 0.5f else 0.1f), RoundedCornerShape(Dimens.ROW))
                                .clickable { view = "art:$artistName" }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(pal.accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Person, null, tint = pal.accent, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(artistName, color = pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val albumsCount = list.map { it.album }.filter { it.isNotBlank() }.distinct().size
                                val sub = "${list.size} tracks" + if (albumsCount > 0) " · $albumsCount albums" else ""
                                Text(sub, color = pal.muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            else -> {
                if (visible.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                if (songs.isEmpty()) "No songs yet. Moon finds the music on your phone automatically once you allow access."
                                else "No matching songs.",
                                color = pal.muted
                            )
                            if (songs.isEmpty()) PulseCta { Chip("Scan device", true, pal) { requestScan() } }
                        }
                    }
                }

                itemsIndexed(visible, key = { _, s -> s.uri }) { index, song ->
                    val isCur = song.uri == ui.mediaId
                    val isSel = song.uri in selectedUris
                    var rowThumb by remember(song.uri, coverBump) { mutableStateOf<ImageBitmap?>(null) }
                    LaunchedEffect(song.uri, coverBump) {
                        rowThumb = withContext(Dispatchers.IO) { Library.thumb(ctx, song.uri) }
                    }
                    val rowShape = RoundedCornerShape(Dimens.ROW)
                    val borderMod = when {
                        isSel -> Modifier.border(1.5.dp, pal.accent, rowShape)
                        isCur -> Modifier.border(1.2.dp, Brush.linearGradient(listOf(pal.accent, pal.comp1)), rowShape)
                        else -> Modifier.border(0.5.dp, Color.White.copy(alpha = if (pal.light) 0.6f else 0.1f), rowShape)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .staggerIn(index, song.uri, seenRows, MotionConfig.spec.stagger)
                            .clip(rowShape)
                            .background(when {
                                isSel -> pal.accent.copy(alpha = 0.24f)
                                isCur -> pal.accent.copy(alpha = 0.18f)
                                else -> pal.panel
                            })
                            .then(borderMod)
                            .combinedClickable(
                                onClick = {
                                    if (selectedUris.isNotEmpty()) toggleSelect(song.uri) else play(index)
                                },
                                onLongClick = { toggleSelect(song.uri) }
                            )
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(pal.accent.copy(alpha = .18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSel) {
                                Box(Modifier.fillMaxSize().background(pal.accent), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Check, null, tint = pal.onAccent, modifier = Modifier.size(22.dp))
                                }
                            } else if (isCur) {
                                VinylIcon(
                                    pal.accent, pal.text,
                                    Modifier.size(34.dp).graphicsLayer { rotationZ = spin.value }
                                )
                            } else if (rowThumb != null) {
                                Image(
                                    bitmap = rowThumb!!,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Image(
                                    painter = painterResource(R.drawable.ic_moon_disc),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(32.dp).clip(CircleShape).graphicsLayer { alpha = 0.88f }
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                song.title,
                                color = if (isCur) pal.accent else pal.text,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val folder = song.path.substringBeforeLast('/', "").substringAfterLast('/')
                            val extra = (if (folder.isNotEmpty()) " · " + folder else "") +
                                (if (song.durationMs > 0) " · " + clock(song.durationMs) else "")
                            Text(song.artist + extra, color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (isCur) {
                            MiniEqBars(ui.playing, pal.accent, Modifier.padding(end = 4.dp))
                        }
                        FavHeart(song.fav, pal) { persist(songs.map { if (it.uri == song.uri) it.copy(fav = !it.fav) else it }) }
                        Box {
                            IconButton(onClick = { menuFor = song.uri }) { Icon(Icons.Default.MoreVert, null, tint = pal.muted) }
                            DropdownMenu(expanded = menuFor == song.uri, onDismissRequest = { menuFor = null }) {
                                DropdownMenuItem(text = { Text("Play next") }, onClick = {
                                    menuFor = null
                                    if (player.mediaItemCount > 0) {
                                        val insertAt = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
                                        player.addMediaItem(insertAt, song.toMediaItem())
                                        showToast("Playing next: ${song.title}")
                                    } else {
                                        startQueue(listOf(song), 0)
                                    }
                                })
                                DropdownMenuItem(text = { Text("Add to queue") }, onClick = {
                                    menuFor = null
                                    if (player.mediaItemCount > 0) {
                                        player.addMediaItem(song.toMediaItem())
                                        showToast("Added to queue: ${song.title}")
                                    } else {
                                        startQueue(listOf(song), 0)
                                    }
                                })
                                DropdownMenuItem(text = { Text("Track info & A-B loop") }, onClick = {
                                    menuFor = null
                                    infoSong = song
                                    sheet = Sheet.Info
                                })
                                DropdownMenuItem(text = { Text("Edit tags & cover") }, onClick = {
                                    menuFor = null
                                    editingSong = song
                                })
                                DropdownMenuItem(text = { Text("Share") }, onClick = {
                                    menuFor = null
                                    Library.shareSong(ctx, song)
                                })
                                DropdownMenuItem(text = { Text("Add to playlist") }, onClick = { menuFor = null; addTo = song.uri })
                                if (currentPlaylist != null) {
                                    DropdownMenuItem(text = { Text("Remove from this playlist") }, onClick = {
                                        menuFor = null
                                        persistPl(playlists.map { if (it.id == currentPlaylist.id) it.copy(uris = it.uris - song.uri) else it })
                                    })
                                }
                                DropdownMenuItem(text = { Text("Remove from library") }, onClick = { menuFor = null; remove(song) })
                            }
                        }
                    }
                }
            }
        }
    }

    MaterialTheme(colorScheme = if (pal.light) lightColorScheme() else darkColorScheme()) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(Brush.verticalGradient(listOf(lerp(pal.top, pal.bg, scrollShade.value), pal.bg, pal.bg)))
            }
        ) {
            WallpaperLayer(settings, pal, wallImage, art, animate = !customizing && !fullscreen && cropSource == null)
            val glow = if (ui.playing) {
                val transition = rememberInfiniteTransition(label = "ambient")
                val g by transition.animateFloat(
                    initialValue = 0.78f, targetValue = 1.12f,
                    animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                    label = "glow"
                )
                g
            } else 1f
            Box(
                Modifier.offset(150.dp, (-120).dp).size(340.dp).scale(glow)
                    .graphicsLayer { val k = 1f + 0.3f * peak.value; scaleX = k; scaleY = k }
                    .background(Brush.radialGradient(listOf(pal.glow.copy(alpha = 0.38f), Color.Transparent)), CircleShape)
            )
            Box(
                Modifier.align(Alignment.BottomStart).offset((-120).dp, 120.dp).size(320.dp).scale(glow)
                    .background(Brush.radialGradient(listOf(pal.glow2.copy(alpha = 0.32f), Color.Transparent)), CircleShape)
            )

            if (isWide) {
                // Landscape / Tablet 2-Pane Layout with Sliding Frame (Library <-> Online)
                Row(
                    Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        Modifier
                            .weight(0.44f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 10.dp, bottom = 24.dp + navBottom),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        TopBar()
                        NowPlayingCard()
                        ControlsCard()
                    }
                    Column(
                        Modifier.weight(0.56f).fillMaxHeight().padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SlidingFrameTabs(
                            currentPage = pagerState.currentPage,
                            pal = pal,
                            onSelect = { target -> scope.launch { pagerState.animateScrollToPage(target) } }
                        )
                        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth()) { pg ->
                            if (pg == 0) {
                                LazyColumn(
                                    Modifier.fillMaxSize(),
                                    state = listState,
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp + navBottom),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    libraryItems()
                                }
                            } else {
                                OnlineExplorePane(
                                    pal = pal,
                                    currentUri = ui.mediaId,
                                    results = onlineTracks,
                                    onResults = { onlineTracks = it },
                                    onPlayOnline = { list, idx -> startQueue(list, idx) },
                                    onQueueOnline = { s ->
                                        if (player.mediaItemCount > 0) {
                                            player.addMediaItem(s.toMediaItem())
                                            showToast("Added to queue: ${s.title}")
                                        } else {
                                            startQueue(listOf(s), 0)
                                        }
                                    },
                                    onCachedToLibrary = { s ->
                                        if (songs.none { it.uri == s.uri }) persist(listOf(s) + songs)
                                        showToast("Cached offline: ${s.title}")
                                    },
                                    bottomPadding = 36.dp + navBottom
                                )
                            }
                        }
                    }
                }
            } else {
                // Portrait Sliding Frame Layout (Library <-> Online)
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TopBar()
                        SlidingFrameTabs(
                            currentPage = pagerState.currentPage,
                            pal = pal,
                            onSelect = { target -> scope.launch { pagerState.animateScrollToPage(target) } }
                        )
                    }
                    HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth()) { pg ->
                        if (pg == 0) {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                state = listState,
                                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 100.dp + navBottom),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                item { NowPlayingCard() }
                                item { ControlsCard() }
                                libraryItems()
                            }
                        } else {
                            OnlineExplorePane(
                                pal = pal,
                                currentUri = ui.mediaId,
                                results = onlineTracks,
                                onResults = { onlineTracks = it },
                                onPlayOnline = { list, idx -> startQueue(list, idx) },
                                onQueueOnline = { s ->
                                    if (player.mediaItemCount > 0) {
                                        player.addMediaItem(s.toMediaItem())
                                        showToast("Added to queue: ${s.title}")
                                    } else {
                                        startQueue(listOf(s), 0)
                                    }
                                },
                                onCachedToLibrary = { s ->
                                    if (songs.none { it.uri == s.uri }) persist(listOf(s) + songs)
                                    showToast("Cached offline: ${s.title}")
                                },
                                bottomPadding = 100.dp + navBottom
                            )
                        }
                    }
                }
            }

            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(80.dp)
                    .graphicsLayer { alpha = scrollShade.value }
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (pal.light) 0.16f else 0.5f), Color.Transparent)))
            )

            if (pagerState.currentPage == 0 && !isGroupedView && visible.size >= 4 && !customizing && !fullscreen && cropSource == null && sheet == Sheet.None) {
                AlphabetJumper(
                    letters = jumperLetters,
                    pal = pal,
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) { ch ->
                    val songIdx = alphaIndex[ch]
                    if (songIdx != null) {
                        scope.launch { listState.scrollToItem(headerCount + songIdx) }
                    }
                }
            }

            // Fullscreen Now Playing Overlay
            AnimatedVisibility(
                visible = fullscreen,
                enter = slideInVertically(tween(Motion.MEDIUM, easing = Motion.EaseOut)) { it } + fadeIn(tween(Motion.SHORT)),
                exit = slideOutVertically(tween(Motion.SHORT, easing = Motion.EaseIn)) { it } + fadeOut(tween(Motion.SHORT))
            ) {
                FullscreenPlayer(
                    song = current,
                    art = art,
                    pal = pal,
                    settings = settings,
                    wallImage = wallImage,
                    ui = ui,
                    pos = pos,
                    dur = dur,
                    trackLoading = trackLoading,
                    activeLyric = activeLyricText,
                    hasLyrics = lyrics.isNotEmpty(),
                    soundActive = soundActive,
                    onClose = { fullscreen = false },
                    onTogglePlay = { togglePlay() },
                    onPrev = { skipPrev() },
                    onNext = { skipNext() },
                    onSeek = { target ->
                        PlayerHolder.cancelCrossfade()
                        player.seekTo(target)
                        pos = target
                    },
                    onToggleShuffle = { toggleShuffle() },
                    onCycleRepeat = { cycleRepeat() },
                    onToggleFav = {
                        current?.let { cur ->
                            persist(songs.map { if (it.uri == cur.uri) it.copy(fav = !it.fav) else it })
                        }
                    },
                    onOpenQueue = { sheet = Sheet.Queue },
                    onOpenLyrics = { sheet = Sheet.Lyrics },
                    onOpenSound = { sheet = Sheet.Sound },
                    onOpenSleep = { sheet = Sheet.Sleep },
                    onOpenInfo = { current?.let { infoSong = it; sheet = Sheet.Info } }
                )
            }

            AnimatedVisibility(
                visible = customizing,
                enter = fadeIn(tween(Motion.MEDIUM, easing = Motion.EaseOut)) +
                    scaleIn(tween(Motion.MEDIUM, easing = Motion.EaseOut), initialScale = 0.82f, transformOrigin = TransformOrigin(0.93f, 0.03f)),
                exit = fadeOut(tween(Motion.SHORT, easing = Motion.EaseIn)) +
                    scaleOut(tween(Motion.SHORT, easing = Motion.EaseIn), targetScale = 0.9f, transformOrigin = TransformOrigin(0.93f, 0.03f))
            ) {
                BackHandler { customizing = false }
                CustomizeWindow(
                    d = draft, pal = pal, songColor = songColor, art = art, photo = draftPhoto,
                    onPickPhoto = { wallPicker.launch(arrayOf("image/*")) },
                    onRecrop = { recrop() },
                    onApply = { applyCustomize() },
                    onCancel = { customizing = false }
                )
            }

            cropSource?.let { bmp ->
                BackHandler { cropSource = null }
                val dm = ctx.resources.displayMetrics
                CropScreen(
                    bmp = bmp,
                    screenAspect = dm.heightPixels.toFloat() / dm.widthPixels.toFloat(),
                    onCancel = { cropSource = null },
                    onDone = { x, y, w, h -> finishCrop(x, y, w, h) }
                )
            }

            AnimatedVisibility(
                visible = scanning,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 18.dp, vertical = 2.dp)
            ) {
                LinearProgressIndicator(
                    color = pal.accent, trackColor = pal.accent.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                )
            }

            AnimatedVisibility(
                visible = showMini && current != null && sheet == Sheet.None && !customizing && !fullscreen,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp).padding(bottom = navBottom + 10.dp),
                enter = slideInVertically(spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(Motion.SHORT)),
                exit = slideOutVertically(tween(Motion.SHORT, easing = Motion.EaseIn)) { it } + fadeOut(tween(Motion.SHORT))
            ) {
                MiniPlayer(
                    title = current?.title ?: "", artist = current?.artist ?: "", playing = ui.playing, pal = pal, spin = spin,
                    onToggle = { togglePlay() },
                    onPrev = { skipPrev() },
                    onNext = { skipNext() },
                    onOpen = { fullscreen = true }
                )
            }

            AnimatedVisibility(
                visible = toastOn,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = navBottom + 90.dp).padding(horizontal = 24.dp),
                enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.6f) + fadeIn(tween(Motion.SHORT)),
                exit = fadeOut(tween(Motion.SHORT, easing = Motion.EaseIn)) + slideOutVertically(tween(Motion.SHORT)) { it / 2 }
            ) {
                EndToast(toast, pal)
            }

            // Tag Editor Dialog
            val ed = editingSong
            if (ed != null) {
                TagEditorDialog(
                    song = ed,
                    pal = pal,
                    onPickCover = { tagCoverPicker.launch(arrayOf("image/*")) },
                    onDismiss = { editingSong = null },
                    onSave = { newTitle, newArtist, newAlbum ->
                        Library.saveTagOverrideAsync(ctx, ed.uri, newTitle, newArtist, newAlbum)
                        persist(songs.map {
                            if (it.uri == ed.uri) it.copy(title = newTitle, artist = newArtist, album = newAlbum) else it
                        })
                        if (ed.uri == current?.uri) coverBump += 1
                        editingSong = null
                        showToast("Saved tags for $newTitle")
                    }
                )
            }

            val nd = nameDialog
            if (nd != null) {
                AlertDialog(
                    onDismissRequest = { nameDialog = null },
                    containerColor = pal.bg, titleContentColor = pal.text, textContentColor = pal.text,
                    title = {
                        Text(when (nd) {
                            "rename" -> "Rename playlist"
                            "savequeue" -> "Save queue as playlist"
                            else -> "New playlist"
                        })
                    },
                    text = {
                        OutlinedTextField(
                            value = nameText, onValueChange = { nameText = it }, singleLine = true,
                            placeholder = { Text("Playlist name", color = pal.muted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = pal.accent, unfocusedBorderColor = pal.muted.copy(alpha = .3f),
                                focusedTextColor = pal.text, unfocusedTextColor = pal.text, cursorColor = pal.accent
                            )
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val name = nameText.trim()
                            if (name.isNotEmpty()) {
                                when {
                                    nd == "rename" -> {
                                        val cp = currentPlaylist
                                        if (cp != null) persistPl(playlists.map { if (it.id == cp.id) it.copy(name = name) else it })
                                    }
                                    nd == "savequeue" -> {
                                        val qUris = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }.distinct()
                                        val pl = Playlist(java.util.UUID.randomUUID().toString(), name, qUris)
                                        persistPl(playlists + pl)
                                        showToast("Saved queue as '$name'")
                                    }
                                    nd == "newbatch" -> {
                                        val pl = Playlist(java.util.UUID.randomUUID().toString(), name, selectedUris.toList())
                                        persistPl(playlists + pl)
                                        selectedUris = emptySet()
                                        view = "pl:" + pl.id
                                    }
                                    else -> {
                                        val first = if (nd.startsWith("newfor:")) listOf(nd.removePrefix("newfor:")) else emptyList()
                                        val pl = Playlist(java.util.UUID.randomUUID().toString(), name, first)
                                        persistPl(playlists + pl)
                                        view = "pl:" + pl.id
                                    }
                                }
                            }
                            nameDialog = null
                        }) { Text("Save", color = pal.accent) }
                    },
                    dismissButton = { TextButton(onClick = { nameDialog = null }) { Text("Cancel", color = pal.muted) } }
                )
            }

            val at = addTo
            if (at != null || batchAddPlaylist) {
                AlertDialog(
                    onDismissRequest = { addTo = null; batchAddPlaylist = false },
                    containerColor = pal.bg, titleContentColor = pal.text, textContentColor = pal.text,
                    title = { Text(if (batchAddPlaylist) "Add ${selectedUris.size} tracks to playlist" else "Add to playlist") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            playlists.forEach { pl ->
                                TextButton(onClick = {
                                    if (batchAddPlaylist) {
                                        val toAdd = selectedUris.filter { it !in pl.uris }
                                        persistPl(playlists.map { if (it.id == pl.id) it.copy(uris = it.uris + toAdd) else it })
                                        showToast("Added ${toAdd.size} tracks to ${pl.name}")
                                        selectedUris = emptySet()
                                        batchAddPlaylist = false
                                    } else if (at != null) {
                                        persistPl(playlists.map { if (it.id == pl.id && at !in it.uris) it.copy(uris = it.uris + at) else it })
                                        addTo = null
                                    }
                                }) { Text(pl.name, color = pal.text) }
                            }
                            TextButton(onClick = {
                                nameText = ""
                                if (batchAddPlaylist) {
                                    batchAddPlaylist = false
                                    nameDialog = "newbatch"
                                } else {
                                    val target = at
                                    addTo = null
                                    nameDialog = if (target != null) "newfor:$target" else "new"
                                }
                            }) {
                                Text("+ New playlist", color = pal.accent)
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { addTo = null; batchAddPlaylist = false }) { Text("Close", color = pal.muted) } }
                )
            }

            if (sheet != Sheet.None) {
                ModalBottomSheet(
                    onDismissRequest = { sheet = Sheet.None },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = pal.bg,
                    contentColor = pal.text
                ) {
                    when (sheet) {
                        Sheet.Settings -> SettingsSheet(
                            settings, pal, folders, scanStatus,
                            onAddFolder = { folderPicker.launch(null) },
                            onRescan = { scanFolders(folders.map { Uri.parse(it) }) },
                            onRemoveFolder = { f ->
                                val l = folders - f
                                folders = l
                                Library.saveFoldersAsync(ctx, l)
                            },
                            onReactive = { setReactive(it) },
                            onScanDevice = { requestScan() },
                            onRestoreHidden = { Library.saveHiddenAsync(ctx, emptySet()); requestScan() },
                            onCustomize = { sheet = Sheet.None; customizing = true },
                            onStats = { sheet = Sheet.Stats },
                            onBlacklist = { sheet = Sheet.Blacklist },
                            onExportBackup = { backupExportLauncher.launch("moon-backup.json") },
                            onImportBackup = { backupImportLauncher.launch(arrayOf("application/json", "*/*")) },
                            onImportM3u = { m3uImportLauncher.launch(arrayOf("*/*")) }
                        )
                        Sheet.Sound -> SoundSheet(settings, pal, ui, player, trackReplayGainDb)
                        Sheet.Sleep -> SleepSheet(pal)
                        Sheet.Queue -> QueueSheet(
                            player = player,
                            currentMediaId = ui.mediaId,
                            playing = ui.playing,
                            pal = pal,
                            onJump = { idx ->
                                if (idx in 0 until player.mediaItemCount) {
                                    PlayerHolder.cancelCrossfade()
                                    player.seekTo(idx, 0L)
                                    if (!player.isPlaying) {
                                        player.play()
                                        PlaybackService.start(ctx)
                                    }
                                }
                                sheet = Sheet.None
                            },
                            onMove = { from, to ->
                                if (from in 0 until player.mediaItemCount && to in 0 until player.mediaItemCount) {
                                    player.moveMediaItem(from, to)
                                }
                            },
                            onRemove = { idx ->
                                if (idx in 0 until player.mediaItemCount) {
                                    player.removeMediaItem(idx)
                                }
                            },
                            onSavePlaylist = {
                                sheet = Sheet.None
                                nameText = ""
                                nameDialog = "savequeue"
                            },
                            onClear = {
                                PlayerHolder.cancelCrossfade()
                                player.clearMediaItems()
                            }
                        )
                        Sheet.Lyrics -> LyricsSheet(
                            hasSong = current != null,
                            lyrics = lyrics,
                            active = activeLine,
                            offsetMs = settings.lyricOffsetMs,
                            pal = pal,
                            onOffsetChange = { settings.update("lyricoffset", it) },
                            onSeek = { targetMs ->
                                PlayerHolder.cancelCrossfade()
                                player.seekTo(targetMs)
                                pos = targetMs
                            },
                            onLoad = { lrcPicker.launch(arrayOf("*/*")) },
                            onRemove = {
                                current?.let { Library.deleteLyrics(ctx, it.uri) }
                                lyrics = emptyList()
                            }
                        )
                        Sheet.Info -> {
                            val target = infoSong ?: current
                            if (target != null) {
                                TrackInfoSheet(
                                    song = target,
                                    info = infoData,
                                    pal = pal,
                                    onShare = { Library.shareSong(ctx, target) },
                                    onRingtone = { showToast(Library.setAsRingtone(ctx, target)) },
                                    onEditTags = { sheet = Sheet.None; editingSong = target },
                                    onSetLoopA = { PlayerHolder.setLoopA(); showToast("Loop A set") },
                                    onSetLoopB = { PlayerHolder.setLoopB(); showToast("Loop B set") },
                                    onClearLoop = { PlayerHolder.clearLoop(); showToast("A-B loop cleared") }
                                )
                            }
                        }
                        Sheet.Stats -> StatsSheet(
                            songs = songs,
                            plays = plays,
                            totalListenMs = totalListenMs,
                            pal = pal,
                            onPlaySong = { sg ->
                                startQueue(listOf(sg), 0)
                                sheet = Sheet.None
                            }
                        )
                        Sheet.Blacklist -> BlacklistSheet(
                            allFolders = folderList.map { it.first },
                            blacklist = blacklist,
                            pal = pal,
                            onToggleFolder = { dir ->
                                val next = if (dir in blacklist) blacklist - dir else blacklist + dir
                                blacklist = next
                                Library.saveBlacklistAsync(ctx, next)
                                scanDevice()
                            }
                        )
                        Sheet.None -> {}
                    }
                }
            }
        }
    }
}
