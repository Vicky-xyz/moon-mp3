package com.moon.player

import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private fun folderLabel(f: String): String = Uri.parse(f).lastPathSegment ?: f

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    s: AppSettings,
    pal: Palette,
    folders: List<String>,
    scanStatus: String,
    onAddFolder: () -> Unit,
    onRescan: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onReactive: (Boolean) -> Unit,
    onScanDevice: () -> Unit,
    onRestoreHidden: () -> Unit,
    onCustomize: () -> Unit,
    onStats: () -> Unit,
    onBlacklist: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onImportM3u: () -> Unit,
) {
    SheetBody {
        Text("Settings", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Chip("Customize appearance…", false, pal, onCustomize)
        Text("Themes, motion & custom wallpaper, glass, shadows and visualizer.", color = pal.muted, fontSize = 12.sp)

        CollapsibleSection("PLAYBACK & GESTURES", pal, startOpen = true) {
            ChipGroup("BLUETOOTH / HEADSET AUTO-RESUME", listOf("Off", "On"), s.btAutoPlay, pal) { s.update("btautoplay", it) }
            ChipGroup("SHAKE TO SKIP TRACK", listOf("Off", "On"), s.shakeSkip, pal) { s.update("shakeskip", it) }
            ChipGroup("RESUME TRACK POSITION", listOf("Off", "On"), s.resumePos, pal) { s.update("resumepos", it) }
            Text("Bookmarks position automatically when pausing or switching away from long tracks (>30s).", color = pal.muted, fontSize = 12.sp)
        }

        CollapsibleSection("STATS, BLACKLIST & BACKUP", pal) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Listening Stats", false, pal, onStats)
                Chip("Blacklist Folders", false, pal, onBlacklist)
                Chip("Import .m3u Playlist", false, pal, onImportM3u)
                Chip("Export Backup JSON", false, pal, onExportBackup)
                Chip("Import Backup JSON", false, pal, onImportBackup)
            }
            Text("Backup includes playlists, favorites, play counts, custom tags, blacklist, and listening stats.", color = pal.muted, fontSize = 12.sp)
        }

        CollapsibleSection("AUDIO-REACTIVE VISUALIZER", pal) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("On", s.reactive == 1, pal) { onReactive(true) }
                Chip("Off", s.reactive == 0, pal) { onReactive(false) }
            }
            Text(
                "Makes the visualizer move with the music. Android asks for the microphone permission for this, but Moon only reads its own playback and never records or stores audio.",
                color = pal.muted, fontSize = 12.sp
            )
        }

        CollapsibleSection("SORTING", pal) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SORT_NAMES.forEachIndexed { i, n -> Chip(n, s.sort == i, pal) { s.update("sort", i); s.update("sortdesc", 0) } }
            }
            ChipGroup("SORT DIRECTION", listOf("Normal", "Reverse"), s.sortDesc, pal) { s.update("sortdesc", it) }
        }

        CollapsibleSection("DEVICE MUSIC", pal) {
            Text("Moon finds the music on your phone automatically every time it opens and plays each file straight from its location.", color = pal.muted, fontSize = 13.sp)
            ChipGroup("PLAY EACH FOLDER SEPARATELY", listOf("Off", "On"), s.folderSep, pal) { s.update("foldersep", it) }
            Text("On: tapping a song plays only the songs from the same folder, and next / previous stay inside it.", color = pal.muted, fontSize = 12.sp)
            Label("IGNORE SONGS SHORTER THAN", pal)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 30, 60).forEach { sec ->
                    Chip(if (sec == 0) "Nothing" else "${sec}s", s.minLenSec == sec, pal) { s.update("minlen", sec) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Scan device now", false, pal, onScanDevice)
                Chip("Restore removed songs", false, pal, onRestoreHidden)
            }
        }

        CollapsibleSection("MUSIC FOLDERS", pal) {
            if (folders.isEmpty()) Text("No folders added yet.", color = pal.muted, fontSize = 13.sp)
            folders.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(folderLabel(f), color = pal.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onRemoveFolder(f) }) { Text("Remove", color = pal.muted) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("+ Add folder", false, pal, onAddFolder)
                Chip("Rescan", false, pal, onRescan)
            }
            if (scanStatus.isNotEmpty()) Text(scanStatus, color = pal.accent, fontSize = 12.sp)
            Text("Songs found are added to your library (sidecar .lrc lyrics inside SAF folders are auto-indexed).", color = pal.muted, fontSize = 12.sp)
        }

        CollapsibleSection("HOME-SCREEN WIDGET & ANDROID AUTO", pal) {
            Text("Long-press an empty spot on your home screen, open Widgets and add Moon. Connect to Android Auto to browse Songs, Favorites, Playlists, Albums, and Artists.", color = pal.muted, fontSize = 13.sp)
        }

        Text("Moon 5.0 (Rust core · SQLite · Online · Auto)", color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun VerticalEqBandSlider(
    freqLabel: String,
    db: Float,
    pal: Palette,
    onChange: (Float) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val sign = if (db > 0.05f) "+" else ""
        Text("${sign}${db.roundToInt()}", color = pal.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Box(
            Modifier
                .width(44.dp)
                .height(112.dp)
                .pointerInput(freqLabel) {
                    detectTapGestures { offset ->
                        val frac = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        onChange((frac * 20f - 10f).coerceIn(-10f, 10f))
                    }
                }
                .pointerInput(freqLabel) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val frac = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        onChange((frac * 20f - 10f).coerceIn(-10f, 10f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.width(24.dp).height(104.dp)) {
                val trackW = 5.dp.toPx()
                val cx = size.width / 2f
                val pad = 8.dp.toPx()
                val usableH = size.height - pad * 2
                val norm = ((db + 10f) / 20f).coerceIn(0f, 1f)
                val thumbY = pad + (1f - norm) * usableH
                val midY = pad + usableH / 2f

                drawRoundRect(
                    color = pal.muted.copy(alpha = 0.28f),
                    topLeft = Offset(cx - trackW / 2f, pad),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )
                val topY = minOf(midY, thumbY)
                val fillH = kotlin.math.abs(thumbY - midY).coerceAtLeast(2f)
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(pal.accent, pal.comp1)),
                    topLeft = Offset(cx - trackW / 2f, topY),
                    size = Size(trackW, fillH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )
                drawCircle(pal.accent, radius = 7.dp.toPx(), center = Offset(cx, thumbY))
                drawCircle(pal.onAccent, radius = 2.5.dp.toPx(), center = Offset(cx, thumbY))
            }
        }
        Text(freqLabel, color = pal.muted, fontSize = 10.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundSheet(
    s: AppSettings,
    pal: Palette,
    ui: PlayerUi,
    player: ExoPlayer,
    trackReplayGainDb: Float? = null,
) {
    var booster by remember { mutableFloatStateOf(s.loudness.toFloat()) }
    var bass by remember { mutableFloatStateOf(s.bass.toFloat()) }
    var virt by remember { mutableFloatStateOf(s.virtualizer.toFloat()) }
    var fade by remember { mutableFloatStateOf(s.fadeSec.toFloat()) }
    val sliderColors = SliderDefaults.colors(
        thumbColor = pal.accent, activeTrackColor = pal.accent, inactiveTrackColor = pal.muted.copy(alpha = .3f)
    )
    val bandLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

    fun pushEffects(
        preset: Int = s.eqPreset,
        b: Int = s.bass,
        v: Int = s.virtualizer,
        l: Int = s.loudness,
        custom: List<Float> = s.customEq,
        rg: Boolean = s.replayGain == 1,
    ) {
        PlayerHolder.setEffects(preset, b, v, l, custom, rg)
    }

    SheetBody {
        Text("Sound & Volume Booster", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        val boostPct = (booster / 10f).roundToInt()
        val boostDb = booster / 100f
        Label("VOLUME BOOSTER  +${boostPct}% (+${"%.1f".format(boostDb)} dB)", pal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Off", 500 to "+50%", 1000 to "+100%", 1500 to "+150%", 2000 to "MAX").forEach { (mb, lbl) ->
                Chip(lbl, s.loudness == mb, pal) {
                    booster = mb.toFloat()
                    s.update("loudness", mb)
                    pushEffects(l = mb)
                }
            }
        }
        Slider(
            value = booster,
            onValueChange = {
                booster = it
                s.update("loudness", it.toInt())
                pushEffects(l = it.toInt())
            },
            valueRange = 0f..2000f,
            colors = sliderColors
        )
        Text("Boosts speaker & headphone output via Android LoudnessEnhancer. Keep moderate to avoid clipping.", color = pal.muted, fontSize = 11.sp)

        Label("EQUALIZER PRESET", pal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Custom", s.eqPreset == -1, pal) {
                s.update("eq", -1)
                pushEffects(preset = -1)
            }
            EQ_PRESETS.forEachIndexed { i, p ->
                Chip(p.name, s.eqPreset == i, pal) {
                    s.update("eq", i)
                    pushEffects(preset = i)
                }
            }
        }

        val activeBands = if (s.eqPreset < 0) s.customEq else EQ_PRESETS[s.eqPreset.coerceIn(0, EQ_PRESETS.lastIndex)].gains.toList()
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.panel)
                .border(0.5.dp, Color.White.copy(alpha = if (pal.light) 0.5f else 0.12f), RoundedCornerShape(16.dp))
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            bandLabels.forEachIndexed { i, lbl ->
                VerticalEqBandSlider(lbl, activeBands.getOrElse(i) { 0f }, pal) { newDb ->
                    if (s.eqPreset >= 0) {
                        val seed = EQ_PRESETS[s.eqPreset.coerceIn(0, EQ_PRESETS.lastIndex)].gains
                        seed.forEachIndexed { bi, v -> s.updateCustomEq(bi, if (bi == i) newDb else v) }
                    } else {
                        s.updateCustomEq(i, newDb)
                    }
                    pushEffects(preset = -1, custom = s.customEq)
                }
            }
        }

        Label("BASS BOOST  ${(bass / 10).toInt()}%", pal)
        Slider(
            value = bass, onValueChange = { bass = it },
            onValueChangeFinished = {
                s.update("bass", bass.toInt())
                pushEffects(b = bass.toInt())
            },
            valueRange = 0f..1000f, colors = sliderColors
        )

        Label("3D VIRTUALIZER  ${(virt / 10).toInt()}%", pal)
        Slider(
            value = virt, onValueChange = { virt = it },
            onValueChangeFinished = {
                s.update("virtualizer", virt.toInt())
                pushEffects(v = virt.toInt())
            },
            valueRange = 0f..1000f, colors = sliderColors
        )

        val rgInfo = trackReplayGainDb?.let { "  (${if (it > 0) "+" else ""}${"%.1f".format(it)} dB)" } ?: ""
        Label("REPLAYGAIN NORMALIZATION$rgInfo", pal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("On", s.replayGain == 1, pal) {
                s.update("replaygain", 1)
                pushEffects(rg = true)
            }
            Chip("Off", s.replayGain == 0, pal) {
                s.update("replaygain", 0)
                pushEffects(rg = false)
            }
        }

        Label("OVERLAPPING CROSSFADE  ${if (fade.toInt() == 0) "Off (Gapless)" else "${fade.toInt()}s"}", pal)
        Slider(
            value = fade, onValueChange = { fade = it },
            onValueChangeFinished = {
                s.update("fade", fade.toInt())
                PlayerHolder.fadeMs = fade.toInt() * 1000L
            },
            valueRange = 0f..10f, steps = 9, colors = sliderColors
        )
        Text("0s uses native gapless playback. 1–10s overlaps tracks with Dual-ExoPlayer equal-power crossfade.", color = pal.muted, fontSize = 11.sp)

        Label("PLAYBACK SPEED", pal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { sp ->
                Chip("${sp}x", ui.speed == sp, pal) {
                    player.setPlaybackSpeed(sp)
                    s.savePlayback(player.shuffleModeEnabled, player.repeatMode, sp)
                }
            }
        }
    }
}

@Composable
fun QueueSheet(
    player: ExoPlayer,
    currentMediaId: String?,
    playing: Boolean,
    pal: Palette,
    onJump: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onSavePlaylist: () -> Unit,
    onClear: () -> Unit,
) {
    var version by remember { mutableIntStateOf(0) }
    val count = remember(version, player.mediaItemCount) { player.mediaItemCount }
    val items = remember(version, count, currentMediaId) {
        List(count) { idx -> player.getMediaItemAt(idx) }
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Up Next", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${items.size} tracks", color = pal.muted, fontSize = 12.sp)
        }
        if (items.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Save as playlist", false, pal, onSavePlaylist)
                Chip("Clear queue", false, pal) {
                    onClear()
                    version += 1
                }
            }
        }
        if (items.isEmpty()) {
            Text("Queue is empty. Tap any song to start playing.", color = pal.muted, fontSize = 13.sp)
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().height(380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(items) { idx, mi ->
                    val isCur = mi.mediaId == currentMediaId && idx == player.currentMediaItemIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCur) pal.accent.copy(alpha = 0.18f) else pal.panel)
                            .border(
                                width = if (isCur) 1.dp else 0.5.dp,
                                color = if (isCur) pal.accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onJump(idx) }
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isCur) {
                            MiniEqBars(playing, pal.accent, Modifier.padding(end = 10.dp))
                        } else {
                            Text("${idx + 1}", color = pal.muted, fontSize = 12.sp, modifier = Modifier.width(24.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                mi.mediaMetadata.title?.toString() ?: "Unknown track",
                                color = if (isCur) pal.accent else pal.text,
                                fontSize = 14.sp,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                mi.mediaMetadata.artist?.toString() ?: "",
                                color = pal.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (idx > 0) {
                            IconButton(
                                onClick = { onMove(idx, idx - 1); version += 1 },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, "Move up", tint = pal.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx < items.lastIndex) {
                            IconButton(
                                onClick = { onMove(idx, idx + 1); version += 1 },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, "Move down", tint = pal.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(
                            onClick = { onRemove(idx); version += 1 },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, "Remove", tint = pal.muted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepSheet(pal: Palette) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    SheetBody {
        Text("Sleep timer", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        val status = when {
            PlayerHolder.sleepEndAt > 0 -> "Music stops in " + clock((PlayerHolder.sleepEndAt - now).coerceAtLeast(0))
            PlayerHolder.sleepAtTrackEnd -> "Music stops when this song ends"
            else -> "Timer is off"
        }
        Text(status, color = pal.accent, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 45, 60, 90).forEach { m -> Chip("$m min", false, pal) { PlayerHolder.startSleep(m) } }
            Chip("End of song", PlayerHolder.sleepAtTrackEnd, pal) { PlayerHolder.sleepAtEndOfTrack() }
        }
        Button(
            onClick = { PlayerHolder.cancelSleep() },
            colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = pal.onAccent)
        ) { Text("Turn off timer") }
        Text("Volume fades out gently before playback stops.", color = pal.muted, fontSize = 12.sp)
    }
}

@Composable
fun LyricsSheet(
    hasSong: Boolean,
    lyrics: List<LyricLine>,
    active: Int,
    offsetMs: Int,
    pal: Palette,
    onOffsetChange: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onLoad: () -> Unit,
    onRemove: () -> Unit,
) {
    val state = rememberLazyListState()
    LaunchedEffect(active) {
        if (active >= 0) state.animateScrollToItem((active - 2).coerceAtLeast(0))
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Lyrics", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (lyrics.isNotEmpty()) {
                val sec = offsetMs / 1000f
                val sign = if (sec > 0f) "+" else ""
                Text("Sync ${sign}${"%.1f".format(sec)}s", color = pal.muted, fontSize = 12.sp)
            }
        }
        if (!hasSong) {
            Text("Play a song first, then add its .lrc lyrics file.", color = pal.muted)
        } else if (lyrics.isEmpty()) {
            Text("No sidecar .lrc or embedded lyrics found. Pick a .lrc (synced) or .txt file.", color = pal.muted)
            Button(onClick = onLoad, colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = pal.onAccent)) {
                Text("Load lyrics file")
            }
        } else {
            Text("Tap any synced line to jump there.", color = pal.muted, fontSize = 11.sp)
            LazyColumn(Modifier.fillMaxWidth().height(340.dp), state = state, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(lyrics) { i, l ->
                    Text(
                        l.text.ifBlank { "♪" },
                        color = if (i == active) pal.accent else pal.text.copy(alpha = if (active < 0) 0.9f else 0.55f),
                        fontSize = if (i == active) 20.sp else 17.sp,
                        fontWeight = if (i == active) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = l.timeMs >= 0L) {
                                onSeek((l.timeMs - offsetMs).coerceAtLeast(0L))
                            }
                            .padding(vertical = 2.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("-0.5s", false, pal) { onOffsetChange((offsetMs - 500).coerceIn(-10_000, 10_000)) }
                Chip("Reset", offsetMs == 0, pal) { onOffsetChange(0) }
                Chip("+0.5s", false, pal) { onOffsetChange((offsetMs + 500).coerceIn(-10_000, 10_000)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Replace", false, pal, onLoad)
                Chip("Remove", false, pal, onRemove)
            }
        }
    }
}
