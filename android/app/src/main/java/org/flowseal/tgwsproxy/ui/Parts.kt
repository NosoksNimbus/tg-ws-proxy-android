package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Editable code box (Advanced "Домены Cloudflare Worker" / "IP дата-центров"): radius 12, page-bg fill,
 * 1dp border outside the padding, padding 10/12, mono 13px / line-height 20, colour #9AD2FF.
 * [minLines] = 2 text lines (concept shows two).
 */
@Composable
fun MonoInput(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, minLines: Int = 2) {
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().clip(shape).background(G.bg).border(1.dp, G.border, shape).padding(1.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp).heightIn(min = (20 * minLines).dp),
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp, color = G.mono),
        cursorBrush = SolidColor(G.cyan),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )
}

/** Progress bar: track [track], fill [fill], both radius [height]/2. */
@Composable
fun BarMeter(fraction: Float, height: Dp, track: Color, fill: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(height / 2)
    Box(modifier.fillMaxWidth().height(height).clip(shape).background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(shape).background(fill))
    }
}

/** 10dp colour dot + 13px / 18 text (System "Работа в фоне" status lines). */
@Composable
fun DotLine(color: Color, text: String, textColor: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Txt(text, 13f, Modifier.weight(1f), textColor, lineHeight = 18f)
    }
}

/**
 * Advanced "Готовых соединений": text block (14/600 + optional 12/17 hint, padding-right 12) and
 * 44x44 r14 buttons around a 30dp Manrope 800 20 value, gap 6.
 */
@Composable
fun PoolStepper(title: String, hint: String?, value: Int, onChange: (Int) -> Unit, less: String, more: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Txt(title, 14f, weight = FontWeight.SemiBold)
            if (hint != null) Txt(hint, 12f, color = G.textDim, lineHeight = 17f)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StepButton("\u2212", less) { onChange((value - 1).coerceIn(1, 16)) }
            Heading(value.toString(), 20f, Modifier.width(30.dp), weight = FontWeight.ExtraBold, align = TextAlign.Center)
            StepButton("+", more) { onChange((value + 1).coerceIn(1, 16)) }
        }
    }
}

@Composable
private fun StepButton(sign: String, desc: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.requiredSize(44.dp).clip(shape).background(G.raised).border(1.dp, G.border, shape)
            .clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Txt(sign, 20f) }
}
