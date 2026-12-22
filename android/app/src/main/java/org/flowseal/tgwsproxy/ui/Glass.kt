package org.flowseal.tgwsproxy.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState

enum class AppTheme(val key: String) { GLASS("glass"), GTA("gta"), AMOLED("amoled"), LIGHT("light");
    companion object { fun of(k: String?) = values().firstOrNull { it.key == k } ?: GLASS }
}

class Palette(
    val bg: Color, val surface: Color, val border: Color, val raised: Color,
    val accent: Color, val green: Color, val amber: Color, val red: Color, val violet: Color,
    val text: Color, val dim: Color, val chipBg: Color, val chipText: Color,
    val onAccent: Color, val dark: Boolean = true,
)

// Design palette: deep navy, flat surfaces with 1dp borders, one blue accent.
private val darkPalette = Palette(
    bg = Color(0xFF0B1220), surface = Color(0xFF121A2B), border = Color(0xFF24324F), raised = Color(0xFF162036),
    accent = Color(0xFF3AA6FF), green = Color(0xFF34D399), amber = Color(0xFFF5B84A), red = Color(0xFFF87171),
    violet = Color(0xFFA78BFA), text = Color(0xFFE8EEF8), dim = Color(0xFF8FA1BC),
    chipBg = Color(0xFF1B2A47), chipText = Color(0xFF6CC0FF), onAccent = Color(0xFF06101F))

// "GTA" keeps its warm accent but now lives on the same flat navy surfaces.
private val gtaPalette = Palette(
    bg = Color(0xFF140A24), surface = Color(0xFF1D1033), border = Color(0xFF3A2860), raised = Color(0xFF241540),
    accent = Color(0xFFFF4FA3), green = Color(0xFF2DE2E6), amber = Color(0xFFFFA23C), red = Color(0xFFFF6B6B),
    violet = Color(0xFFB794FF), text = Color(0xFFFFF3FA), dim = Color(0xFFB9A3D6),
    chipBg = Color(0xFF3A1A4F), chipText = Color(0xFFFF8CC6), onAccent = Color(0xFF2A0A24))

private val amoledPalette = Palette(
    bg = Color(0xFF000000), surface = Color(0xFF0B0F18), border = Color(0xFF1F2A40), raised = Color(0xFF111826),
    accent = Color(0xFF3AA6FF), green = Color(0xFF34D399), amber = Color(0xFFF5B84A), red = Color(0xFFF87171),
    violet = Color(0xFFA78BFA), text = Color(0xFFE8EEF8), dim = Color(0xFF8FA1BC),
    chipBg = Color(0xFF16233D), chipText = Color(0xFF6CC0FF), onAccent = Color(0xFF06101F))

private val lightPalette = Palette(
    bg = Color(0xFFF3F6FB), surface = Color(0xFFFFFFFF), border = Color(0xFFD5DEEC), raised = Color(0xFFEAF0F8),
    accent = Color(0xFF1B7FD6), green = Color(0xFF0E9F6E), amber = Color(0xFFB7791F), red = Color(0xFFDC2626),
    violet = Color(0xFF7C5CE0), text = Color(0xFF0F1A2E), dim = Color(0xFF5B6B85),
    chipBg = Color(0xFFDCEBFB), chipText = Color(0xFF1366B5), onAccent = Color(0xFFFFFFFF), dark = false)

object Themes {
    var current by mutableStateOf(AppTheme.GLASS)
    val palette: Palette
        get() = when (current) {
            AppTheme.GTA -> gtaPalette
            AppTheme.AMOLED -> amoledPalette
            AppTheme.LIGHT -> lightPalette
            else -> darkPalette
        }
}

/** Colours of the active theme; reading them inside a composable recomposes on theme change. */
object G {
    val bg get() = Themes.palette.bg
    val surface get() = Themes.palette.surface
    val border get() = Themes.palette.border
    val raised get() = Themes.palette.raised
    val chipBg get() = Themes.palette.chipBg
    val chipText get() = Themes.palette.chipText
    val cyan get() = Themes.palette.accent
    val violet get() = Themes.palette.violet
    val pink get() = Themes.palette.red
    val mint get() = Themes.palette.green
    val text get() = Themes.palette.text
    val textDim get() = Themes.palette.dim
    val textFaint get() = Themes.palette.dim.copy(alpha = 0.80f)
    /** Neutral overlay colour: white on dark themes, ink on the light one. */
    val tint get() = if (Themes.palette.dark) Color.White else Color(0xFF1B2240)
    val danger get() = Themes.palette.red
    val amber get() = Themes.palette.amber
    val orange get() = lerp(Themes.palette.amber, Themes.palette.red, 0.45f)
    val seafoam get() = lerp(Themes.palette.green, Themes.palette.accent, 0.5f)
    val navFill get() = Themes.palette.surface
    val onAccent get() = Themes.palette.onAccent
}

/** Flat app background (the old animated aurora is gone). */
@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(G.bg))
}

/** A flat card: surface fill, 1dp border, 20dp radius. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier
            .clip(shape)
            .background(G.surface)
            .border(1.dp, G.border, shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.padding(bottom = 10.dp),
        color = G.textDim, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
        fontFamily = ManropeFamily)
}

@Composable
fun ScreenTitle(text: String) {
    Text(text, color = G.text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
        fontFamily = ManropeFamily, modifier = Modifier.padding(top = 20.dp, bottom = 16.dp))
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(text, modifier, color = G.textFaint, fontSize = 12.5.sp, lineHeight = 17.sp,
        textAlign = if (center) androidx.compose.ui.text.style.TextAlign.Center else null)
}

/** Rounded button. [primary] is a solid accent fill, otherwise a raised surface with a border. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(if (primary) G.cyan else G.raised)
            .border(1.dp, if (primary) G.cyan else G.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (primary) G.onAccent else G.text,
            fontWeight = FontWeight.Bold, fontSize = 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** Square 52dp icon button with a border (QR, copy, menu). */
@Composable
fun IconSquareButton(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val shape = RoundedCornerShape(if (size >= 52.dp) 16.dp else 14.dp)
    Box(
        modifier.size(size).clip(shape).background(G.raised).border(1.dp, G.border, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), description, tint = G.text, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun GlassSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = G.text, fontSize = 15.5.sp)
            if (subtitle != null) Hint(subtitle, Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = G.cyan,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = G.textDim,
                uncheckedTrackColor = G.raised,
                uncheckedBorderColor = G.border,
            ),
        )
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

// ---- hero: the power button -------------------------------------------------------------

@Composable
fun PowerOrb(state: RunState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = when (state) {
        RunState.ON -> G.mint
        RunState.STARTING -> G.cyan
        RunState.ERROR -> G.pink
        RunState.OFF -> G.textDim
    }
    val saving = PowerSave.active
    val inf = if (saving || state != RunState.STARTING) null else rememberInfiniteTransition(label = "orb")
    val rot by (if (inf == null) rememberUpdatedState(0f) else inf.animateFloat(
        0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "rot"))

    Box(
        modifier.size(190.dp).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val stroke = 6.dp.toPx()
            // soft halo, then the ring
            if (state != RunState.OFF) drawCircle(accent.copy(alpha = 0.10f), radius = r)
            rotate(if (state == RunState.STARTING) rot else 0f) {
                drawCircle(
                    color = if (state == RunState.OFF) G.border else accent.copy(alpha = 0.85f),
                    radius = r - stroke,
                    style = Stroke(width = stroke, cap = StrokeCap.Round))
            }
        }
        Box(
            Modifier.size(120.dp).clip(CircleShape).background(G.surface)
                .border(1.dp, G.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_power), androidx.compose.ui.res.stringResource(R.string.power_toggle), tint = accent, modifier = Modifier.size(48.dp))
        }
    }
}

/** Download-speed history as a glowing line. */
@Composable
fun Spark(values: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val mx = maxOf(values.max(), 1f)
        val path = androidx.compose.ui.graphics.Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height * (1f - 0.9f * v / mx) - 2f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val brush = Brush.horizontalGradient(listOf(G.cyan, G.cyan))
        drawPath(path, brush, alpha = 0.25f,
            style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, brush,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ---- bottom navigation ------------------------------------------------------------------

class NavItem(val label: String, val icon: Int)

/** Floating rounded bottom bar: inset by the caller, 64dp tall, selected tab gets a chip-coloured pill. */
@Composable
fun GlassNav(items: List<NavItem>, position: Float, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    val selected = position.roundToInt().coerceIn(0, items.size - 1)
    Row(
        modifier.height(64.dp).clip(shape).background(G.surface).border(1.dp, G.border, shape).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { i, item ->
            val on = i == selected
            val tint = if (on) G.chipText else G.textDim
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp))
                    .background(if (on) G.chipBg else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(item.icon), null, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(2.dp))
                Text(item.label, color = tint, fontSize = 11.sp, maxLines = 1,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

/** Row of mutually exclusive options; the selected one gets the accent fill. */
@Composable
fun GlassSegmented(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(G.raised).border(1.dp, G.border, shape).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(shape)
                    .background(if (on) G.chipBg else Color.Transparent)
                    .clickable { onSelect(key) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) G.chipText else G.textDim, fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** Small coloured pill, e.g. a route method with its session count. */
@Composable
fun GlassChip(text: String, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.clip(shape).background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.40f), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(color)
        GapW(6.dp)
        Text(text, color = G.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
fun GapW(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun GapH(h: Dp) = Spacer(Modifier.height(h))

@Suppress("unused")
private val unusedBorderStroke = BorderStroke(0.dp, Color.Transparent)


/** Fades the content out behind the floating tab bar so text never shows through it. */
@Composable
fun NavFade(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(110.dp)
        .background(Brush.verticalGradient(listOf(Color.Transparent, G.bg.copy(alpha = 0.92f), G.bg))))
}
