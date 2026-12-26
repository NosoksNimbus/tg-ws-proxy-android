package org.flowseal.tgwsproxy.ui

import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ---- buttons ----------------------------------------------------------------------------------

/** Primary: height 52, radius 16, accent fill, text #06101F Inter 15px / 600. No border. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(52.dp).pressScale(source).clip(shape).background(G.cyan)
            .clickable(source, LocalIndication.current, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 15f, color = G.onAccent, weight = FontWeight.SemiBold, align = TextAlign.Center) }
}

/** Secondary: height 48, radius 14, 1dp border, raised fill, text Inter 14px / 600. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(48.dp).pressScale(source).clip(shape).background(G.raised)
            .border(1.dp, G.border, shape).clickable(source, LocalIndication.current, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 14f, color = G.text, weight = FontWeight.SemiBold, align = TextAlign.Center) }
}

/** Amber warning-card button: height 44, padding 0 16, radius 14, fill amber, text #2A1D04 14px / 600. */
@Composable
fun WarnButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.height(44.dp).pressScale(source).clip(shape).background(G.amber).clickable(source, LocalIndication.current, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 14f, color = G.warnOn, weight = FontWeight.SemiBold) }
}

/** Accent button (Check "Открыть WARP" 48/14, Done 52/16): text #06101F Inter 600. */
@Composable
fun AccentButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    height: Dp = 48.dp, radius: Dp = 14.dp, textSize: Float = 15f, horizontalPadding: Dp = 0.dp,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.height(height).pressScale(source).clip(RoundedCornerShape(radius)).background(G.cyan).clickable(source, LocalIndication.current, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) { Txt(text, textSize, color = G.onAccent, weight = FontWeight.SemiBold, align = TextAlign.Center) }
}

/**
 * Bordered button on a filled surface (Check "Проверить снова" 40/13, Warp "Выбрать" 44/14): radius 14,
 * 1dp border, border-box height, text 600. [hPad] = CSS horizontal padding + 1 (border).
 */
@Composable
fun OutlineButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    height: Dp = 44.dp, textSize: Float = 14f, hPad: Dp = 17.dp, fill: Color = G.raised, enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(height).pressScale(source).clip(shape).background(fill)
            .border(1.dp, G.border, shape).clickable(source, LocalIndication.current, enabled = enabled, onClick = onClick).padding(horizontal = hPad),
        contentAlignment = Alignment.Center,
    ) { Txt(text, textSize, color = G.text, weight = FontWeight.SemiBold, maxLines = 1) }
}

/**
 * Square icon button with a border. 44dp: radius 14, fill surface, icon 20 (header menu button).
 * Larger (52dp): radius 16, fill raised, icon 22 (copy).
 */
@Composable
fun IconSquareButton(
    icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    size: Dp = 52.dp, tint: Color = G.text,
) {
    val source = remember { MutableInteractionSource() }
    val small = size <= 44.dp
    val shape = RoundedCornerShape(if (small) 14.dp else 16.dp)
    Box(
        modifier.requiredSize(size).pressScale(source).clip(shape).background(if (small) G.surface else G.raised)
            .border(1.dp, G.border, shape).clickable(source, LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), description, tint = tint, modifier = Modifier.size(if (small) 20.dp else 22.dp))
    }
}
