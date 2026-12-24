package org.flowseal.tgwsproxy.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.flowseal.tgwsproxy.R

// ---- toggle & rows ----------------------------------------------------------------------------

/**
 * Toggle 48x28, radius 14, knob 22 (radius 11) inset 3 from top and sides.
 * On: track green #34D399, knob #06241A. Off: track #2A3856, knob #C7D3E8.
 */
@Composable
fun GlassToggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val track by animateColorAsState(if (checked) G.mint else G.toggleOff, tween(120), label = "tt")
    val knob by animateColorAsState(if (checked) G.knobOn else G.knobOff, tween(120), label = "tk")
    val x by animateDpAsState(if (checked) 23.dp else 3.dp, tween(120), label = "tx")
    Box(
        modifier.size(width = 48.dp, height = 28.dp).clip(RoundedCornerShape(14.dp)).background(track)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Box(Modifier.offset(x = x, y = 3.dp).size(22.dp).clip(CircleShape).background(knob))
    }
}

/** 18dp chevron (stroke 2.2, dim) used at the end of link rows. */
@Composable
fun ChevronIcon(modifier: Modifier = Modifier, tint: Color = G.textDim) {
    Icon(painterResource(R.drawable.ic_chevron_right), null, tint = tint, modifier = modifier.size(18.dp))
}

/**
 * Row inside a [ListCard]: min-height [minHeight] (56 with subtitle, 52 without), gap 12,
 * title Inter 14px / 600, subtitle Inter [subtitleSize]px (12 default) dim, optional 1dp bottom
 * divider (#1E2A44) that sits OUTSIDE the min-height (CSS content-box + border-bottom),
 * [leading] before the text (icon tile, avatar), [trailing] at the end (toggle, value, chevron...).
 * [verticalPadding] is the CSS padding of rows that have no min-height (e.g. `padding:10px 0`).
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    divider: Boolean = true,
    minHeight: Dp = if (subtitle != null) 56.dp else 52.dp,
    onClick: (() -> Unit)? = null,
    subtitleSize: Float = 12f,
    subtitleColor: Color = G.textDim,
    subtitleLineHeight: Float = 0f,
    verticalPadding: Dp = 0.dp,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val line = G.divider
    Row(
        modifier.fillMaxWidth()
            .then(if (divider) Modifier.drawBehind {
                val h = 1.dp.toPx()
                drawRect(line, Offset(0f, size.height - h), Size(size.width, h))
            } else Modifier)
            .then(if (divider) Modifier.padding(bottom = 1.dp) else Modifier)
            .heightIn(min = minHeight)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) leading()
        Column(Modifier.weight(1f)) {
            Txt(title, 14f, weight = FontWeight.SemiBold)
            if (subtitle != null) Txt(subtitle, subtitleSize, color = subtitleColor, lineHeight = subtitleLineHeight)
        }
        if (trailing != null) trailing()
    }
}

/** [ListRow] with a [GlassToggle] at the end. */
@Composable
fun GlassSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null,
    divider: Boolean = false,
    minHeight: Dp = 56.dp,
    subtitleLineHeight: Float = 0f,
) {
    ListRow(title, subtitle = subtitle, divider = divider, minHeight = minHeight, subtitleLineHeight = subtitleLineHeight) {
        GlassToggle(checked, onChange)
    }
}

@Composable
fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    number: Boolean = false,
    mono: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = if (error != null) ({ Text(error) }) else null,
        singleLine = singleLine,
        minLines = minLines,
        trailingIcon = trailing,
        visualTransformation = VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
        textStyle = androidx.compose.ui.text.TextStyle(
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default, fontSize = 15.sp),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = G.text, unfocusedTextColor = G.text,
            errorTextColor = G.text,
            focusedContainerColor = G.raised,
            unfocusedContainerColor = G.raised,
            errorContainerColor = G.raised,
            cursorColor = G.cyan, errorCursorColor = G.pink,
            focusedBorderColor = G.cyan,
            unfocusedBorderColor = G.border,
            errorBorderColor = G.pink,
            focusedLabelColor = G.cyan, unfocusedLabelColor = G.textDim,
            errorLabelColor = G.pink, errorSupportingTextColor = G.pink,
        ),
    )
}

/**
 * Segmented control: container padding 3, radius 14, fill = page bg, 1dp border; items flex 1,
 * height 38, radius 11, Inter 13px / 600; selected = #1B2A47 fill + #6CC0FF text, others #8FA1BC.
 */
@Composable
fun GlassSegmented(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val outer = RoundedCornerShape(14.dp)
    val inner = RoundedCornerShape(11.dp)
    Row(modifier.fillMaxWidth().clip(outer).background(G.bg).border(1.dp, G.border, outer).padding(4.dp)) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                Modifier.weight(1f).height(38.dp).clip(inner)
                    .background(if (on) G.chipBg else Color.Transparent)
                    .clickable { onSelect(key) },
                contentAlignment = Alignment.Center,
            ) {
                Txt(label, 13f, color = if (on) G.chipText else G.textDim, weight = FontWeight.SemiBold,
                    align = TextAlign.Center, maxLines = 1)
            }
        }
    }
}
