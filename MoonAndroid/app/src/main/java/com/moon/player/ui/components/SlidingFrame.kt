package com.moon.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moon.player.Motion
import com.moon.player.Palette

/**
 * Glassmorphic sliding-frame pill switcher (Library <-> Online) synchronized with HorizontalPager.
 */
@Composable
fun SlidingFrameTabs(
    currentPage: Int,
    pal: Palette,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(pal.panel.copy(alpha = 0.72f))
            .border(1.dp, pal.text.copy(alpha = 0.10f), RoundedCornerShape(50))
            .padding(3.dp)
    ) {
        val halfWidth = maxWidth / 2
        val indicatorOffset by animateDpAsState(
            targetValue = if (currentPage == 0) 0.dp else halfWidth,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "slidingFrameOffset"
        )
        Box(
            Modifier
                .offset(x = indicatorOffset)
                .width(halfWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(pal.accent.copy(alpha = 0.24f))
                .border(1.dp, pal.accent.copy(alpha = 0.45f), RoundedCornerShape(50))
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            listOf(
                Triple(0, "Library", Icons.Default.LibraryMusic),
                Triple(1, "Online", Icons.Default.Cloud),
            ).forEach { (idx, label, icon) ->
                val selected = currentPage == idx
                val fg by animateColorAsState(
                    targetValue = if (selected) pal.accent else pal.muted,
                    animationSpec = tween(Motion.SHORT),
                    label = "slidingTabFg$idx"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(idx) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = label,
                        color = fg,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
