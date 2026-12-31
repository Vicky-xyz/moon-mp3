package com.moon.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Right-edge alphabet list jumper.
 * Idle: glowing dot on a subtle vertical hairline.
 * Accessed (tap/press/drag): enlarges into A-Z + '#' glass rail with floating preview bubble.
 */
@Composable
fun AlphabetJumper(
    letters: List<Char>,
    pal: Palette,
    modifier: Modifier = Modifier,
    onJump: (Char) -> Unit,
) {
    if (letters.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var activeChar by remember { mutableStateOf<Char?>(null) }
    var railHeightPx by remember { mutableFloatStateOf(1f) }
    var collapseTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(collapseTick, dragging) {
        if (!dragging && expanded) {
            delay(650)
            expanded = false
            activeChar = null
        }
    }

    val pillWidth by animateDpAsState(
        targetValue = if (expanded) 30.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "jumperW"
    )
    val pillHeight by animateDpAsState(
        targetValue = if (expanded) (letters.size * 17 + 16).coerceIn(120, 460).dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "jumperH"
    )
    val dotGlow by animateFloatAsState(
        targetValue = if (expanded) 1f else 0.9f,
        animationSpec = tween(Motion.SHORT),
        label = "dotGlow"
    )

    fun pickAt(yPx: Float) {
        val frac = (yPx / railHeightPx.coerceAtLeast(1f)).coerceIn(0f, 0.999f)
        val idx = (frac * letters.size).toInt().coerceIn(0, letters.lastIndex)
        val ch = letters[idx]
        if (ch != activeChar) {
            activeChar = ch
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onJump(ch)
        }
    }

    Row(
        modifier = modifier.padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(
            visible = expanded && activeChar != null,
            enter = fadeIn(tween(Motion.FAST)) + scaleIn(spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), initialScale = 0.6f),
            exit = fadeOut(tween(Motion.SHORT)) + scaleOut(tween(Motion.SHORT), targetScale = 0.7f)
        ) {
            Box(
                Modifier
                    .size(54.dp)
                    .shadow(12.dp, CircleShape, ambientColor = pal.glow, spotColor = pal.glow)
                    .clip(CircleShape)
                    .background(pal.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    activeChar?.toString() ?: "",
                    color = pal.onAccent,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(if (expanded) 34.dp else 32.dp)
                .height(if (expanded) pillHeight else 160.dp)
                .onSizeChanged { railHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(letters) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val wasExpanded = expanded
                        expanded = true
                        dragging = true
                        if (wasExpanded) {
                            pickAt(down.position.y)
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        do {
                            val ev = awaitPointerEvent()
                            val change = ev.changes.firstOrNull()
                            if (change != null && change.pressed) {
                                pickAt(change.position.y)
                                change.consume()
                            }
                        } while (ev.changes.any { it.pressed })
                        dragging = false
                        collapseTick += 1
                    }
                },
            contentAlignment = Alignment.CenterEnd
        ) {
            if (!expanded) {
                Box(
                    Modifier
                        .padding(end = 6.5.dp)
                        .width(1.dp)
                        .height(140.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, pal.accent.copy(alpha = 0.45f), Color.Transparent)
                            )
                        )
                )
            }
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .height(pillHeight)
                    .graphicsLayer { alpha = dotGlow }
                    .shadow(
                        elevation = if (expanded) 10.dp else 8.dp,
                        shape = RoundedCornerShape(50),
                        ambientColor = pal.glow.copy(alpha = 0.6f),
                        spotColor = pal.glow.copy(alpha = 0.85f)
                    )
                    .clip(RoundedCornerShape(50))
                    .background(if (expanded) pal.panel.copy(alpha = maxOf(pal.panel.alpha, 0.92f)) else pal.accent)
                    .border(
                        width = if (expanded) 1.dp else 1.5.dp,
                        color = if (expanded) pal.accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(50)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (expanded) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        letters.forEach { ch ->
                            val isActive = ch == activeChar
                            Text(
                                text = ch.toString(),
                                color = if (isActive) pal.accent else pal.muted,
                                fontSize = if (isActive) 13.sp else 10.sp,
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
