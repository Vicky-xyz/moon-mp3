package com.moon.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullscreenPlayer(
    song: Song?,
    art: ImageBitmap?,
    pal: Palette,
    settings: AppSettings,
    wallImage: ImageBitmap?,
    ui: PlayerUi,
    pos: Long,
    dur: Long,
    trackLoading: Boolean,
    activeLyric: String,
    hasLyrics: Boolean,
    soundActive: Boolean,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFav: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenSound: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenInfo: () -> Unit,
) {
    BackHandler { onClose() }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val swipeX = remember { Animatable(0f) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    var sliderDrag by remember { mutableStateOf<Float?>(null) }
    val swipeThreshPx = with(density) { 72.dp.toPx() }
    val dismissThreshPx = with(density) { 120.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .background(pal.bg)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dismissDragY > dismissThreshPx) onClose()
                        dismissDragY = 0f
                    },
                    onDragCancel = { dismissDragY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dismissDragY = (dismissDragY + dragAmount).coerceAtLeast(0f)
                    }
                )
            }
            .graphicsLayer { translationY = dismissDragY * 0.45f }
    ) {
        WallpaperLayer(settings, pal, wallImage, art, animate = true)
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(pal.bg.copy(alpha = 0.52f), pal.bg.copy(alpha = 0.88f))))
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.KeyboardArrowDown, "Collapse", tint = pal.text, modifier = Modifier.size(30.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NOW PLAYING", color = pal.muted, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    if (settings.loudness > 0) {
                        Text("BOOST +${settings.loudness / 10}%", color = pal.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onOpenInfo) {
                    Icon(Icons.Default.Info, "Track info", tint = pal.muted)
                }
            }

            // Large swipeable cover art
            Box(
                Modifier
                    .pointerInput(song?.uri) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    val dx = swipeX.value
                                    if (dx < -swipeThreshPx) onNext()
                                    else if (dx > swipeThreshPx) onPrev()
                                    swipeX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
                                }
                            },
                            onDragCancel = { scope.launch { swipeX.animateTo(0f, spring()) } },
                            onHorizontalDrag = { _, dragAmount ->
                                scope.launch {
                                    swipeX.snapTo((swipeX.value + dragAmount).coerceIn(-swipeThreshPx * 1.6f, swipeThreshPx * 1.6f))
                                }
                            }
                        )
                    }
                    .graphicsLayer {
                        translationX = swipeX.value * 0.45f
                        rotationZ = (swipeX.value / swipeThreshPx) * 5f
                    }
            ) {
                Box(
                    Modifier
                        .size(280.dp)
                        .shadow(24.dp, RoundedCornerShape(36.dp), ambientColor = pal.glow, spotColor = pal.glow)
                        .clip(RoundedCornerShape(36.dp))
                        .background(Brush.linearGradient(listOf(pal.accent.copy(alpha = 0.85f), Color(0xFF594D9D), Color(0xFF23263E))))
                        .clickable(onClick = onOpenLyrics),
                    contentAlignment = Alignment.Center
                ) {
                    if (art != null) {
                        Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
                        ShimmerBox(pal, RoundedCornerShape(36.dp), Modifier.fillMaxSize())
                    }
                }
            }

            // Title, Artist, Fav, Lyric preview
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (trackLoading) {
                            ShimmerBox(pal, RoundedCornerShape(8.dp), Modifier.fillMaxWidth(0.75f).height(24.dp))
                            Spacer(Modifier.height(6.dp))
                            ShimmerBox(pal, RoundedCornerShape(6.dp), Modifier.fillMaxWidth(0.45f).height(14.dp))
                        } else {
                            Text(
                                song?.title ?: "Nothing playing",
                                color = pal.text,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE)
                            )
                            Text(
                                song?.artist ?: "",
                                color = pal.muted,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (song != null) {
                        FavHeart(song.fav, pal, onToggleFav)
                    }
                }
                if (activeLyric.isNotBlank()) {
                    Text(
                        activeLyric,
                        color = pal.accent,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenLyrics).padding(top = 4.dp)
                    )
                }
            }

            // A-B Loop compact controls
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val aLabel = if (PlayerHolder.loopAMs >= 0L) "A ${clock(PlayerHolder.loopAMs)}" else "Set A"
                val bLabel = if (PlayerHolder.loopBMs >= 0L) "B ${clock(PlayerHolder.loopBMs)}" else "Set B"
                Chip(aLabel, PlayerHolder.loopAMs >= 0L, pal) { PlayerHolder.setLoopA() }
                Chip(bLabel, PlayerHolder.loopBMs >= 0L, pal) { PlayerHolder.setLoopB() }
                if (PlayerHolder.loopAMs >= 0L || PlayerHolder.loopBMs >= 0L) {
                    Chip("Clear", false, pal) { PlayerHolder.clearLoop() }
                }
            }

            // Seekbar + Transport
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Slider(
                    value = sliderDrag ?: pos.toFloat().coerceIn(0f, maxOf(dur, 1L).toFloat()),
                    onValueChange = { sliderDrag = it },
                    onValueChangeFinished = {
                        sliderDrag?.let { onSeek(it.toLong()) }
                        sliderDrag = null
                    },
                    valueRange = 0f..maxOf(dur, 1L).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = pal.accent,
                        activeTrackColor = pal.accent,
                        inactiveTrackColor = pal.muted.copy(alpha = 0.3f)
                    )
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(clock(sliderDrag?.toLong() ?: pos), color = pal.muted, fontSize = 12.sp)
                    Text(clock(dur), color = pal.muted, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(Icons.Default.Shuffle, null, tint = if (ui.shuffle) pal.accent else pal.muted)
                    }
                    MotionButton(onTap = onPrev, dir = -1, frequent = true, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Default.SkipPrevious, null, tint = pal.text, modifier = Modifier.size(34.dp))
                    }
                    MotionButton(
                        onTap = onTogglePlay,
                        frequent = true,
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(18.dp, CircleShape, ambientColor = pal.accent, spotColor = pal.accent)
                            .clip(CircleShape)
                            .background(pal.accent)
                    ) {
                        Icon(
                            if (ui.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            null,
                            tint = pal.onAccent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    MotionButton(onTap = onNext, dir = 1, frequent = true, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Default.SkipNext, null, tint = pal.text, modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            null,
                            tint = if (ui.repeat == Player.REPEAT_MODE_OFF) pal.muted else pal.accent
                        )
                    }
                }
            }

            // Bottom utility bar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenQueue) { Icon(Icons.Default.QueueMusic, null, tint = pal.muted) }
                IconButton(onClick = onOpenLyrics) { Icon(Icons.Default.Subject, null, tint = if (hasLyrics) pal.accent else pal.muted) }
                IconButton(onClick = onOpenSound) { Icon(Icons.Default.Equalizer, null, tint = if (soundActive) pal.accent else pal.muted) }
                SleepButton(pal, onOpenSleep)
                IconButton(onClick = onOpenInfo) { Icon(Icons.Default.Info, null, tint = pal.muted) }
            }
        }
    }
}
