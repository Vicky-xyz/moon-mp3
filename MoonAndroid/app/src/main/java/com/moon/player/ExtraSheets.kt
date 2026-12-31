package com.moon.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TagEditorDialog(
    song: Song,
    pal: Palette,
    onPickCover: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (title: String, artist: String, album: String) -> Unit,
) {
    var title by remember(song.uri) { mutableStateOf(song.title) }
    var artist by remember(song.uri) { mutableStateOf(song.artist) }
    var album by remember(song.uri) { mutableStateOf(song.album) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = pal.accent,
        unfocusedBorderColor = pal.muted.copy(alpha = 0.35f),
        focusedTextColor = pal.text,
        unfocusedTextColor = pal.text,
        cursorColor = pal.accent,
        focusedLabelColor = pal.accent,
        unfocusedLabelColor = pal.muted,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.bg,
        titleContentColor = pal.text,
        textContentColor = pal.text,
        title = { Text("Edit Track Tags", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, singleLine = true,
                    label = { Text("Title") }, colors = fieldColors, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artist, onValueChange = { artist = it }, singleLine = true,
                    label = { Text("Artist") }, colors = fieldColors, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = album, onValueChange = { album = it }, singleLine = true,
                    label = { Text("Album") }, colors = fieldColors, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Chip("Change cover art…", false, pal, onPickCover)
                Text("Overrides are saved in Moon's SQLite library without modifying the source audio file.", color = pal.muted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    title.trim().ifBlank { song.title },
                    artist.trim().ifBlank { "Unknown artist" },
                    album.trim()
                )
            }) { Text("Save", color = pal.accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = pal.muted) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackInfoSheet(
    song: Song,
    info: TrackInfo?,
    pal: Palette,
    onShare: () -> Unit,
    onRingtone: () -> Unit,
    onEditTags: () -> Unit,
    onSetLoopA: () -> Unit,
    onSetLoopB: () -> Unit,
    onClearLoop: () -> Unit,
) {
    SheetBody {
        Text("Track Info & Tools", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.panel)
                .border(0.5.dp, Color.White.copy(alpha = if (pal.light) 0.5f else 0.12f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            InfoRow("Title", song.title, pal)
            InfoRow("Artist", song.artist, pal)
            if (song.album.isNotBlank()) InfoRow("Album", song.album, pal)
            InfoRow("Duration", clock(song.durationMs), pal)
            if (info != null) {
                InfoRow("Format", info.mime, pal)
                if (info.bitrateKbps > 0) InfoRow("Bitrate", "${info.bitrateKbps} kbps", pal)
                if (info.sampleRateHz > 0) InfoRow("Sample Rate", "${info.sampleRateHz} Hz", pal)
                if (info.sizeBytes > 0) InfoRow("Size", "%.2f MB".format(info.sizeBytes / 1_048_576.0), pal)
                InfoRow("Location", info.path, pal)
            } else {
                Text("Reading audio metadata…", color = pal.muted, fontSize = 12.sp)
            }
        }

        Label("QUICK ACTIONS", pal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Edit tags & cover", false, pal, onEditTags)
            Chip("Share file", false, pal, onShare)
            Chip("Set as ringtone", false, pal, onRingtone)
        }

        Label("A-B LOOP", pal)
        val aText = if (PlayerHolder.loopAMs >= 0L) "A: ${clock(PlayerHolder.loopAMs)}" else "Set A"
        val bText = if (PlayerHolder.loopBMs >= 0L) "B: ${clock(PlayerHolder.loopBMs)}" else "Set B"
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(aText, PlayerHolder.loopAMs >= 0L, pal, onSetLoopA)
            Chip(bText, PlayerHolder.loopBMs >= 0L, pal, onSetLoopB)
            if (PlayerHolder.loopAMs >= 0L || PlayerHolder.loopBMs >= 0L) {
                Chip("Clear loop", false, pal, onClearLoop)
            }
        }
        Text("Loops the currently playing track between A and B points.", color = pal.muted, fontSize = 11.sp)
    }
}

@Composable
private fun InfoRow(label: String, value: String, pal: Palette) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, color = pal.muted, fontSize = 12.sp, modifier = Modifier.width(88.dp))
        Text(value, color = pal.text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
fun StatsSheet(
    songs: List<Song>,
    plays: Map<String, Int>,
    totalListenMs: Long,
    pal: Palette,
    onPlaySong: (Song) -> Unit,
) {
    val totalPlays = remember(plays) { plays.values.sum() }
    val topSongs = remember(songs, plays) {
        songs.map { it to (plays[it.uri] ?: 0) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(10)
    }
    val topArtists = remember(songs, plays) {
        songs.groupBy { it.artist.ifBlank { "Unknown artist" } }
            .map { (artist, list) -> artist to list.sumOf { plays[it.uri] ?: 0 } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(5)
    }

    SheetBody {
        Text("Listening Stats", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("LISTEN TIME", formatDurationLong(totalListenMs), pal, Modifier.weight(1f))
            StatCard("PLAYS", "$totalPlays", pal, Modifier.weight(1f))
            StatCard("TRACKS", "${songs.size}", pal, Modifier.weight(1f))
        }

        Label("TOP SONGS", pal)
        if (topSongs.isEmpty()) {
            Text("Play some tracks to build your listening stats.", color = pal.muted, fontSize = 13.sp)
        } else {
            topSongs.forEachIndexed { idx, (song, count) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(pal.panel)
                        .clickable { onPlaySong(song) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${idx + 1}", color = pal.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${count}×", color = pal.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (topArtists.isNotEmpty()) {
            Label("TOP ARTISTS", pal)
            topArtists.forEachIndexed { idx, (artist, count) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(pal.panel)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${idx + 1}", color = pal.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                    Text(artist, color = pal.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("$count plays", color = pal.muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, pal: Palette, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(pal.panel)
            .border(0.5.dp, Color.White.copy(alpha = if (pal.light) 0.5f else 0.12f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(value, color = pal.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = pal.muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun BlacklistSheet(
    allFolders: List<String>,
    blacklist: Set<String>,
    pal: Palette,
    onToggleFolder: (String) -> Unit,
) {
    val combined = remember(allFolders, blacklist) { (allFolders + blacklist).distinct().sorted() }
    SheetBody {
        Text("Folder Blacklist", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Excluded folders are skipped during device scans (useful for voice recordings or WhatsApp audio).", color = pal.muted, fontSize = 12.sp)
        if (combined.isEmpty()) {
            Text("No folders detected yet. Scan your device first.", color = pal.muted, fontSize = 13.sp)
        } else {
            combined.forEach { dir ->
                val excluded = dir in blacklist
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (excluded) pal.accent.copy(alpha = 0.14f) else pal.panel)
                        .clickable { onToggleFolder(dir) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dir.substringAfterLast('/').ifBlank { dir }, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(dir, color = pal.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Chip(if (excluded) "Excluded" else "Included", excluded, pal) { onToggleFolder(dir) }
                }
            }
        }
    }
}
