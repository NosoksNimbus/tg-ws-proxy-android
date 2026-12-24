package org.flowseal.tgwsproxy.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// ---- text ---------------------------------------------------------------------------------

private val CssLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/**
 * Text with CSS semantics: [size] is the CSS px / sp, [lineHeight] the CSS line-height in px
 * (0 = "normal", i.e. the font's own metrics), [letterSpacing] in px. Body text is Inter
 * (default), headings pass [family] = [ManropeFamily] (see [Heading]).
 */
@Composable
fun Txt(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    color: Color = G.text,
    weight: FontWeight = FontWeight.Normal,
    family: FontFamily = InterFamily,
    lineHeight: Float = 0f,
    letterSpacing: Float = 0f,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text, modifier, color = color, fontSize = size.sp, fontWeight = weight, fontFamily = family,
        lineHeight = if (lineHeight > 0f) lineHeight.sp else TextUnit.Unspecified,
        letterSpacing = if (letterSpacing != 0f) letterSpacing.sp else TextUnit.Unspecified,
        textAlign = align, maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        style = TextStyle(lineHeightStyle = CssLine))
}

/** Manrope heading (weights 700 / 800 in the concept). */
@Composable
fun Heading(
    text: String, size: Float, modifier: Modifier = Modifier, color: Color = G.text,
    weight: FontWeight = FontWeight.Bold, lineHeight: Float = 0f, align: TextAlign? = null,
) = Txt(text, size, modifier, color, weight, ManropeFamily, lineHeight, 0f, align)

/** Monospace value (CSS ui-monospace): port, secret, link. 14px #9AD2FF by default. */
@Composable
fun MonoText(
    text: String, modifier: Modifier = Modifier, size: Float = 14f, color: Color = G.mono, lineHeight: Float = 0f,
) = Txt(text, size, modifier, color, FontWeight.Normal, FontFamily.Monospace, lineHeight)

/** Secondary text: 12px / 17px dim (concept hint lines). */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Txt(text, 12f, modifier, G.textDim, lineHeight = 17f, align = if (center) TextAlign.Center else null)
}
