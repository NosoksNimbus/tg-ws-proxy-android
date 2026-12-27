package org.flowseal.tgwsproxy.ui

import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import kotlin.math.roundToInt

/** Small tag (network badge): radius [radius], padding [v]/[h], Inter [size]px / 600. */
@Composable
fun TagBadge(
    text: String, bg: Color, fg: Color, modifier: Modifier = Modifier,
    size: Float = 12f, h: Dp = 10.dp, v: Dp = 4.dp, radius: Dp = 10.dp,
) {
    Box(modifier.clip(RoundedCornerShape(radius)).background(bg).padding(horizontal = h, vertical = v)) {
        Txt(text, size, color = fg, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---- hero: the power button -------------------------------------------------------------

/**
 * The hero button, [diameter] 190 in the concept. The ring is the concept's 220-unit SVG: radius 98, stroke 10,
 * track #1B2740, progress arc 570/616 of the circumference starting at 12 o'clock, round caps.
 * Inside: a disc (120 of 190) with surface fill, 1dp border and the power icon (48 of 190).
 * OFF: track only, dim icon. ON: green arc + green icon.
 */
@Composable
fun PowerOrb(state: RunState, onClick: () -> Unit, modifier: Modifier = Modifier, diameter: Dp = 190.dp) {
    val accent by animateColorAsState(when (state) {
        RunState.ON -> G.mint
        RunState.STARTING -> G.cyan
        RunState.STOPPING -> G.amber
        RunState.ERROR -> G.pink
        RunState.OFF -> G.textDim
    }, motion(350), label = "accent")
    // a short spinning arc while starting or stopping, then it closes into the ring or disappears
    val busy = state == RunState.STARTING || state == RunState.STOPPING
    val sweep by animateFloatAsState(
        when {
            state == RunState.OFF -> 0f
            busy -> 110f
            else -> 360f * 570f / 616f
        }, motion(350), label = "sweep")
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val track = G.track
    val saving = PowerSave.active
    val inf = if (saving || !busy) null else rememberInfiniteTransition(label = "orb")
    val rot by (if (inf == null) rememberUpdatedState(0f) else inf.animateFloat(
        0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "rot"))

    Box(
        modifier.size(diameter).pressScale(source, 0.95f)
            .clickable(interactionSource = source, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width / 220f
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = 98f * s
            val sw = 10f * s
            drawCircle(track, radius = r, center = c, style = Stroke(width = sw))
            if (sweep > 0f) {
                rotate(if (busy) rot else 0f, pivot = c) {
                    drawArc(
                        color = accent, startAngle = -90f, sweepAngle = sweep, useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r), size = Size(2f * r, 2f * r),
                        style = Stroke(width = sw, cap = StrokeCap.Round))
                }
            }
        }
        Box(
            Modifier.size(diameter * (120f / 190f)).clip(CircleShape).background(G.surface)
                .border(1.dp, G.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_power), androidx.compose.ui.res.stringResource(R.string.power_toggle), tint = accent, modifier = Modifier.size(diameter * (48f / 190f)))
        }
    }
}

/**
 * Sparkline: the concept's `viewBox 0 0 120 18` polyline (stroke 2, round joins/caps, stretched
 * horizontally). Values are normalised to y = 16 .. 2 of the 18 unit height.
 */
@Composable
fun Spark(values: List<Float>, modifier: Modifier = Modifier, color: Color = G.cyan) {
    Canvas(modifier) {
        val u = size.height / 18f
        val path = Path()
        if (values.size < 2) {
            path.moveTo(0f, 16f * u); path.lineTo(size.width, 16f * u)
        } else {
            val mx = maxOf(values.max(), 1f)
            values.forEachIndexed { i, v ->
                val x = size.width * i / (values.size - 1)
                val y = (16f - 14f * v / mx) * u
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ---- bottom navigation ------------------------------------------------------------------

class NavItem(val label: String, val icon: Int)

/**
 * Floating bar. The caller positions it 16dp from the left / right / bottom edge.
 * Height 64 incl. 1dp border, radius 24, surface fill, padding 6 (+1 border), gap 4.
 * Each item: radius 18, icon 22, label Inter 11px / 600, gap 2; selected = chip fill #1B2A47 + #6CC0FF,
 * others #8FA1BC.
 */
@Composable
fun GlassNav(items: List<NavItem>, position: Float, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    val selected = position.roundToInt().coerceIn(0, items.size - 1)
    Row(
        modifier.height(64.dp).clip(shape).background(G.surface).border(1.dp, G.border, shape).padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { i, item ->
            val on = i == selected
            val tint by animateColorAsState(if (on) G.chipText else G.textDim, motion(), label = "tint")
            val chip by animateColorAsState(
                if (on) G.chipBg else G.chipBg.copy(alpha = 0f), motion(), label = "chip")
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp))
                    .background(chip)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(item.icon), null, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(2.dp))
                Txt(item.label, 11f, color = tint, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/**
 * Status pill: radius 999, padding 5/12, gap 8, 8dp dot, text Inter 13px / 600.
 * Concept: running = fill #0F2A22 / text #6EE7B7 / dot #34D399; stopped = #1B2740 / #B7C6DD / #8FA1BC.
 */
@Composable
fun StatusPill(text: String, bg: Color, fg: Color, dot: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(bg).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Dot(dot)
        Txt(text, 13f, color = fg, weight = FontWeight.SemiBold)
    }
}

/**
 * Small tinted block: radius 12, padding 6/8, text 11px / line-height 15 (concept DC1 / DC2 / DC4 tiles).
 * Line one regular, line two weight 600.
 */
@Composable
fun TintTile(line1: String, line2: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Txt(line1, 11f, color = fg, lineHeight = 15f, maxLines = 1)
        Txt(line2, 11f, color = fg, weight = FontWeight.SemiBold, lineHeight = 15f, maxLines = 1)
    }
}

/** 8dp status dot. */
@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
fun GapH(h: Dp) = Spacer(Modifier.height(h))
