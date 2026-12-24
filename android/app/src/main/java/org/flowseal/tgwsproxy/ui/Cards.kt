package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.R

// ---- containers -----------------------------------------------------------------------------

/**
 * Card: surface fill, 1dp border, radius [corner] (20 default; 18 for the small stat cards),
 * padding 14 vertical / 16 horizontal by default (concept: `padding:14px 16px`).
 * Use [ListCard] for cards that hold divider rows.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    fill: Color = G.surface,
    borderColor: Color = G.border,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Column(
        // CSS cards are content-box: the 1px border sits outside the padding, so inset by 1dp more.
        modifier.clip(shape).background(fill).border(1.dp, borderColor, shape).padding(1.dp).padding(padding),
        content = content,
    )
}

/** Same card with a uniform padding (kept for existing call sites). */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    padding: Dp,
    content: @Composable ColumnScope.() -> Unit,
) = GlassCard(modifier, corner, PaddingValues(padding), content = content)

/** Card that holds [ListRow]s: padding 4dp vertical / 16dp horizontal (concept `padding:4px 16px`). */
@Composable
fun ListCard(
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 4.dp,
    content: @Composable ColumnScope.() -> Unit,
) = GlassCard(modifier, 20.dp, PaddingValues(horizontal = 16.dp, vertical = verticalPadding), content = content)

/**
 * Tab / page header row: height 56, padding-top 16, horizontal 20 is supplied by the page column.
 * Title Manrope 800 24px; [trailing] is right-aligned (e.g. "Применяются сразу" 12px dim).
 */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Heading(title, 24f, weight = FontWeight.ExtraBold)
        if (trailing != null) trailing()
    }
}

/**
 * Warning card (amber): radius 20, fill #2E2410, border #5A4417, padding 14/16.
 * Title Manrope 700 15 #FBD38D; body 13/19 #E5C98E (margin-top 4); button margin-top 10.
 */
@Composable
fun WarnCard(title: String, body: String, buttonText: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier, 20.dp, fill = G.warnBg, borderColor = G.warnBorder) {
        Heading(title, 15f, color = G.warnTitle)
        Txt(body, 13f, Modifier.padding(top = 4.dp), G.warnBody, lineHeight = 19f)
        WarnButton(buttonText, onClick, Modifier.padding(top = 10.dp))
    }
}

enum class NoticeTone { WARN, OK, NEUTRAL }

/**
 * Notice card (Network summary, Check verdict): radius 20, padding 14/16, gap 12, 40dp round icon
 * (WARN: fill #F5B84A, icon #2A1D04 stroke 2.4; OK: fill #34D399, icon #06241A). Title Manrope 700
 * 16/22, body 13/19 (margin-top 2). WARN card #2E2410 / #5A4417 / #FBD38D / #E5C98E;
 * OK card #0F2A22 / #1D5A44 / #A7F3D0 / #8FD0B5. NEUTRAL is not in the concept (surface card).
 */
@Composable
fun NoticeCard(title: String, body: String?, tone: NoticeTone, modifier: Modifier = Modifier) {
    val fill = when (tone) { NoticeTone.WARN -> G.warnBg; NoticeTone.OK -> G.okBg; NoticeTone.NEUTRAL -> G.surface }
    val line = when (tone) { NoticeTone.WARN -> G.warnBorder; NoticeTone.OK -> G.okBorder; NoticeTone.NEUTRAL -> G.border }
    val circle = when (tone) { NoticeTone.WARN -> G.amber; NoticeTone.OK -> G.mint; NoticeTone.NEUTRAL -> G.track }
    val iconTint = when (tone) { NoticeTone.WARN -> G.warnOn; NoticeTone.OK -> G.knobOn; NoticeTone.NEUTRAL -> G.neutralText }
    val icon = when (tone) {
        NoticeTone.WARN -> R.drawable.ic_warning; NoticeTone.OK -> R.drawable.ic_check_24; NoticeTone.NEUTRAL -> R.drawable.ic_pulse
    }
    val titleColor = when (tone) { NoticeTone.WARN -> G.warnTitle; NoticeTone.OK -> G.okTitle; NoticeTone.NEUTRAL -> G.text }
    val bodyColor = when (tone) { NoticeTone.WARN -> G.warnBody; NoticeTone.OK -> G.okBody; NoticeTone.NEUTRAL -> G.textDim }
    GlassCard(modifier, 20.dp, fill = fill, borderColor = line) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Heading(title, 16f, color = titleColor, lineHeight = 22f)
                if (body != null) Txt(body, 13f, Modifier.padding(top = 2.dp), bodyColor, lineHeight = 19f)
            }
        }
    }
}

/** Blue info card (WARP suggestion): radius 20, fill #101E36, border #2A5A94, padding 14/16. */
@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    GlassCard(modifier, 20.dp, fill = G.infoBg, borderColor = G.infoBorder, content = content)
