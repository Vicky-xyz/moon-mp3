package com.moon.player

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GlassCard(pal: Palette, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier.shadow(
            14.dp, RoundedCornerShape(Dimens.CARD),
            ambientColor = pal.glow.copy(alpha = 0.5f), spotColor = pal.glow.copy(alpha = 0.7f)
        ),
        shape = RoundedCornerShape(Dimens.CARD),
        color = pal.panel,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (pal.light) 0.9f else 0.28f),
                    Color.White.copy(alpha = if (pal.light) 0.25f else 0.04f)
                )
            )
        )
    ) {
        Box(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
fun VinylIcon(color: Color, highlight: Color, modifier: Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_moon_disc),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(CircleShape)
            .border(1.dp, color.copy(alpha = 0.45f), CircleShape)
    )
}


@Composable
fun ShimmerBox(pal: Palette, shape: Shape, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "shimmer")
    val shift by t.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerShift"
    )
    val base = if (pal.light) pal.muted.copy(alpha = 0.16f) else pal.text.copy(alpha = 0.08f)
    val hi = pal.accent.copy(alpha = if (pal.light) 0.28f else 0.24f)
    Canvas(modifier.clip(shape)) {
        val w = size.width.coerceAtLeast(1f)
        val x0 = shift * w
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(base, hi, base),
                start = Offset(x0 - w * 0.45f, 0f),
                end = Offset(x0 + w * 0.45f, size.height)
            )
        )
    }
}

@Composable
fun MiniEqBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val phase = if (playing) {
        val t = rememberInfiniteTransition(label = "miniEq")
        val p by t.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
            label = "eqPhase"
        )
        p
    } else 0f

    Canvas(modifier.size(width = 16.dp, height = 14.dp)) {
        val barW = size.width / 5f
        val gap = barW
        val phases = floatArrayOf(0f, 2.1f, 4.2f)
        for (i in 0..2) {
            val hFrac = if (playing) {
                0.28f + 0.72f * ((sin(phase + phases[i]) + 1f) * 0.5f)
            } else {
                0.25f + i * 0.08f
            }
            val h = size.height * hFrac
            val x = i * (barW + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

@Composable
fun MotionWallpaperCanvas(style: Int, pal: Palette, animate: Boolean, modifier: Modifier = Modifier) {
    val phase = if (animate) {
        val t = rememberInfiniteTransition(label = "motionWall")
        val p by t.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
            label = "mwPhase"
        )
        p
    } else 0.7f

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val alphaScale = if (pal.light) 0.55f else 1f

        when (style.coerceIn(0, 3)) {
            0 -> { // Starfield + celestial nebula
                val cx1 = w * (0.28f + 0.14f * cos(phase))
                val cy1 = h * (0.22f + 0.08f * sin(phase))
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(pal.comp1.copy(alpha = 0.28f * alphaScale), Color.Transparent),
                        center = Offset(cx1, cy1), radius = w * 0.72f
                    ),
                    radius = w * 0.72f, center = Offset(cx1, cy1)
                )
                val cx2 = w * (0.76f + 0.12f * sin(phase * 0.8f))
                val cy2 = h * (0.74f + 0.10f * cos(phase * 0.8f))
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(pal.accent.copy(alpha = 0.24f * alphaScale), Color.Transparent),
                        center = Offset(cx2, cy2), radius = w * 0.68f
                    ),
                    radius = w * 0.68f, center = Offset(cx2, cy2)
                )
                for (i in 0 until 42) {
                    val sx = ((i * 73 + 17) % 100) / 100f * w
                    val syBase = ((i * 41 + 29) % 100) / 100f
                    val sy = ((syBase + phase / (2f * PI.toFloat()) * (0.04f + (i % 4) * 0.015f)) % 1f) * h
                    val twinkle = 0.25f + 0.75f * ((sin(phase * 2f + i * 1.3f) + 1f) * 0.5f)
                    val radius = (1.1f + (i % 3) * 0.85f).dp.toPx()
                    val starColor = when (i % 3) {
                        0 -> pal.accent
                        1 -> pal.comp2
                        else -> pal.text
                    }
                    drawCircle(starColor.copy(alpha = twinkle * 0.55f * alphaScale), radius, Offset(sx, sy))
                }
            }
            1 -> { // Aurora ribbons
                for (r in 0..2) {
                    val path = Path()
                    val yBase = h * (0.24f + r * 0.23f)
                    val amp = h * (0.055f + r * 0.018f)
                    path.moveTo(0f, yBase)
                    val steps = 28
                    for (s in 0..steps) {
                        val frac = s / steps.toFloat()
                        val x = frac * w
                        val y = yBase + sin(frac * 4.5f + phase * (1f + r * 0.25f) + r * 1.8f) * amp
                        path.lineTo(x, y)
                    }
                    val col = when (r) {
                        0 -> pal.comp1
                        1 -> pal.accent
                        else -> pal.comp2
                    }
                    drawPath(
                        path = path,
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, col.copy(alpha = 0.30f * alphaScale), Color.Transparent)
                        ),
                        style = Stroke(width = (56 + r * 18).dp.toPx())
                    )
                }
            }
            2 -> { // Cosmic Dust drifting orbs
                for (i in 0 until 24) {
                    val angle = phase + i * 0.65f
                    val ox = (((i * 53 + 11) % 100) / 100f + 0.07f * cos(angle)) * w
                    val oy = (((i * 37 + 19) % 100) / 100f + 0.06f * sin(angle * 0.8f)) * h
                    val r = (10f + (i % 5) * 12f).dp.toPx()
                    val col = when (i % 3) {
                        0 -> pal.accent
                        1 -> pal.comp1
                        else -> pal.comp2
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(col.copy(alpha = 0.22f * alphaScale), Color.Transparent),
                            center = Offset(ox, oy), radius = r
                        ),
                        radius = r, center = Offset(ox, oy)
                    )
                }
            }
            else -> { // Liquid Wave
                for (l in 0..2) {
                    val path = Path()
                    val baseY = h * (0.58f + l * 0.13f)
                    path.moveTo(0f, h)
                    path.lineTo(0f, baseY)
                    val steps = 32
                    for (s in 0..steps) {
                        val frac = s / steps.toFloat()
                        val x = frac * w
                        val y = baseY +
                            sin(frac * 5f + phase + l * 1.4f) * (18f + l * 6f).dp.toPx() +
                            cos(frac * 3f - phase * 0.7f + l) * 10.dp.toPx()
                        path.lineTo(x, y)
                    }
                    path.lineTo(w, h)
                    path.close()
                    val col = when (l) {
                        0 -> pal.comp1
                        1 -> pal.accent
                        else -> pal.comp2
                    }
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            listOf(col.copy(alpha = 0.20f * alphaScale), Color.Transparent),
                            startY = baseY - 30.dp.toPx(), endY = h
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun RoundIcon(icon: ImageVector, pal: Palette, onClick: () -> Unit) {
    Surface(shape = CircleShape, color = pal.panel, onClick = onClick) {
        Icon(icon, null, tint = pal.accent, modifier = Modifier.padding(10.dp).size(20.dp))
    }
}

@Composable
fun Chip(label: String, selected: Boolean, pal: Palette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.widthIn(max = 220.dp),
        shape = RoundedCornerShape(50),
        color = if (selected) pal.accent else pal.panel,
        border = BorderStroke(1.dp, if (selected) pal.accent else pal.muted.copy(alpha = .3f))
    ) {
        Text(
            label,
            color = if (selected) pal.onAccent else pal.text,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
fun SleepButton(pal: Palette, onClick: () -> Unit) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val active = PlayerHolder.sleepEndAt > 0
    LaunchedEffect(active) {
        while (active) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val on = active || PlayerHolder.sleepAtTrackEnd
    Row(
        Modifier.height(44.dp).clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Timer, null, tint = if (on) pal.accent else pal.muted, modifier = Modifier.size(20.dp))
        if (active) {
            Text(" " + clock((PlayerHolder.sleepEndAt - now).coerceAtLeast(0)), color = pal.accent, fontSize = 11.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipGroup(title: String, options: List<String>, selected: Int, pal: Palette, onSelect: (Int) -> Unit) {
    Label(title, pal)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, n -> Chip(n, selected == i, pal) { onSelect(i) } }
    }
}

@Composable
fun ThemeChip(t: AppTheme, selected: Boolean, pal: Palette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = t.bg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) pal.accent else pal.muted.copy(alpha = 0.35f))
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(t.surface, t.accent, t.accent2, t.comp1, t.comp2).forEach { c ->
                    Box(Modifier.size(18.dp).clip(CircleShape).background(c).border(0.5.dp, t.text.copy(alpha = 0.25f), CircleShape))
                }
            }
            Text(t.name, color = t.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SettingSlider(title: String, value: Int, max: Int, pal: Palette, min: Int = 0, onChange: (Int) -> Unit) {
    Label(title, pal)
    Slider(
        value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = min.toFloat()..max.toFloat(),
        colors = SliderDefaults.colors(
            thumbColor = pal.accent, activeTrackColor = pal.accent, inactiveTrackColor = pal.muted.copy(alpha = .3f)
        )
    )
}

@Composable
fun WallpaperLayer(s: AppSettings, pal: Palette, photo: ImageBitmap?, art: ImageBitmap?, animate: Boolean = true) {
    when (s.wallType) {
        3 -> {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                MotionWallpaperCanvas(s.motionWall, pal, animate, Modifier.fillMaxSize())
            }
        }
        1, 2 -> {
            val wp = if (s.wallType == 1) photo else art
            if (wp != null) {
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    Image(
                        wp, null,
                        Modifier.fillMaxSize().then(if (s.wallBlur > 0) Modifier.blur(s.wallBlur.dp) else Modifier),
                        contentScale = ContentScale.Crop
                    )
                    Box(Modifier.fillMaxSize().background((if (pal.light) Color.White else Color.Black).copy(alpha = s.wallDim / 100f)))
                }
            }
        }
    }
}

@Composable
fun WallTile(label: String, selected: Boolean, pal: Palette, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    ) {
        Box(
            Modifier.size(72.dp, 100.dp).clip(RoundedCornerShape(14.dp))
                .border(if (selected) 2.dp else 1.dp, if (selected) pal.accent else pal.muted.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
            content = content
        )
        Text(label, color = if (selected) pal.accent else pal.muted, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
fun FavHeart(fav: Boolean, pal: Palette, onToggle: () -> Unit) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(fav) {
        if (fav) {
            val e = MotionConfig.spec.exaggeration.coerceAtMost(1.3f)
            pop.snapTo(1f - 0.45f * e)
            pop.animateTo(1f, spring(dampingRatio = 0.28f, stiffness = 260f))
        }
    }
    MotionButton(onTap = onToggle, modifier = Modifier.size(44.dp)) {
        Icon(
            if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null,
            tint = if (fav) pal.comp2 else pal.muted,
            modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }
        )
    }
}

@Composable
fun PulseCta(content: @Composable () -> Unit) {
    val t = rememberInfiniteTransition(label = "cta")
    val k = t.animateFloat(
        1f, 1.06f, infiniteRepeatable(tween(1100, easing = Motion.Standard), RepeatMode.Reverse), label = "ctaScale"
    )
    Box(Modifier.graphicsLayer { scaleX = k.value; scaleY = k.value }) { content() }
}

@Composable
fun EndToast(message: String, pal: Palette) {
    Surface(shape = RoundedCornerShape(50), color = pal.accent, shadowElevation = 8.dp) {
        Text(
            message, color = pal.onAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayer(
    title: String,
    artist: String,
    playing: Boolean,
    pal: Palette,
    spin: State<Float>,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth().shadow(
            14.dp, RoundedCornerShape(Dimens.CARD),
            ambientColor = pal.glow.copy(alpha = 0.5f), spotColor = pal.glow.copy(alpha = 0.7f)
        ),
        shape = RoundedCornerShape(Dimens.CARD),
        color = pal.panel.copy(alpha = maxOf(pal.panel.alpha, 0.92f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = if (pal.light) 0.8f else 0.16f))
    ) {
        Row(
            Modifier.clickable(onClick = onOpen).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VinylIcon(pal.accent, pal.text, Modifier.size(34.dp).graphicsLayer { rotationZ = spin.value })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE)
                )
                Text(artist, color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MotionButton(onTap = onPrev, dir = -1, frequent = true, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.SkipPrevious, null, tint = pal.text)
            }
            MotionButton(onTap = onToggle, frequent = true, modifier = Modifier.size(48.dp).clip(CircleShape).background(pal.accent)) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = pal.onAccent)
            }
            MotionButton(onTap = onNext, dir = 1, frequent = true, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.SkipNext, null, tint = pal.text)
            }
        }
    }
}

@Composable
fun CollapsibleSection(title: String, pal: Palette, startOpen: Boolean = false, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(startOpen) }
    val rot by animateFloatAsState(if (open) 180f else 0f, tween(Motion.SHORT, easing = Motion.Standard), label = "chevron")
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = !open }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = pal.muted, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.Default.KeyboardArrowDown, null, tint = pal.muted, modifier = Modifier.graphicsLayer { rotationZ = rot })
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(Motion.MEDIUM, easing = Motion.EaseOut)) + fadeIn(tween(Motion.MEDIUM)),
            exit = shrinkVertically(tween(Motion.SHORT, easing = Motion.EaseIn)) + fadeOut(tween(Motion.SHORT))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) { content() }
        }
    }
}

@Composable
fun Label(text: String, pal: Palette) {
    Text(text, color = pal.muted, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun SheetBody(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) { content() }
}
