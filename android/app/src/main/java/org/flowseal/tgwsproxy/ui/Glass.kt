package org.flowseal.tgwsproxy.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import kotlin.math.roundToInt

enum class AppTheme(val key: String) { GLASS("glass"), GTA("gta"), AMOLED("amoled"), LIGHT("light");
    companion object { fun of(k: String?) = values().firstOrNull { it.key == k } ?: GLASS }
}

class Palette(
    val bg: Color, val surface: Color, val border: Color, val raised: Color,
    val accent: Color, val green: Color, val amber: Color, val red: Color, val violet: Color,
    val text: Color, val dim: Color, val chipBg: Color, val chipText: Color,
    val onAccent: Color,
    /** 1dp separators between list rows (#1E2A44). */
    val divider: Color,
    /** Toggle track (off) and the 4dp-high sheet handle (#2A3856). */
    val toggleOff: Color,
    /** Toggle knob when on (#06241A) / off (#C7D3E8). */
    val knobOn: Color, val knobOff: Color,
    /** Unfilled part of the power ring (#1B2740); also the neutral "stopped" pill fill. */
    val track: Color,
    /** Green tinted block / pill (#0F2A22) and its text (#6EE7B7). */
    val okBg: Color, val okText: Color,
    /** Amber tinted block (#2E2410), its text (#F5C86B), border (#5A4417), title (#FBD38D), body (#E5C98E), text on amber button (#2A1D04). */
    val warnBg: Color, val warnText: Color, val warnBorder: Color, val warnTitle: Color, val warnBody: Color, val warnOn: Color,
    /** Text of the destructive text button (#FCA5A5). */
    val dangerText: Color,
    /** Text of the neutral "stopped" pill (#B7C6DD). */
    val neutralText: Color,
    /** Page behind a bottom sheet (#070C16). */
    val scrim: Color,
    /** Monospace values: port, secret, link (#9AD2FF). */
    val mono: Color,
    /** White card that holds the QR code (#F4F8FF). */
    val qrCard: Color,
    val dark: Boolean = true,
    /** Green status card: border (#1D5A44), title (#A7F3D0), body (#8FD0B5), inner tile (#0B1F19), tile value (#D1FAE5). */
    val okBorder: Color = Color(0xFF1D5A44), val okTitle: Color = Color(0xFFA7F3D0), val okBody: Color = Color(0xFF8FD0B5),
    val okDeep: Color = Color(0xFF0B1F19), val okValue: Color = Color(0xFFD1FAE5),
    /** Blue info card: fill (#101E36) and border (#2A5A94); its title is mono, its body neutralText. */
    val infoBg: Color = Color(0xFF101E36), val infoBorder: Color = Color(0xFF2A5A94),
    /** Network badges: mobile (#1E1636 / #C4B5FD), Wi-Fi (#10243F / #9AD2FF). */
    val mobBg: Color = Color(0xFF1E1636), val mobFg: Color = Color(0xFFC4B5FD),
    val wifiBg: Color = Color(0xFF10243F), val wifiFg: Color = Color(0xFF9AD2FF),
    /** Failed-route icon tile (#3A1A1E) and unchecked checkbox / radio border (#4A5A7A). */
    val redBg: Color = Color(0xFF3A1A1E), val radioOff: Color = Color(0xFF4A5A7A),
)

// Design palette: every value below is a hex literal taken from the concept artboards.
private val darkPalette = Palette(
    bg = Color(0xFF0B1220), surface = Color(0xFF121A2B), border = Color(0xFF24324F), raised = Color(0xFF162036),
    accent = Color(0xFF3AA6FF), green = Color(0xFF34D399), amber = Color(0xFFF5B84A), red = Color(0xFFF87171),
    violet = Color(0xFFA78BFA), text = Color(0xFFE8EEF8), dim = Color(0xFF8FA1BC),
    chipBg = Color(0xFF1B2A47), chipText = Color(0xFF6CC0FF), onAccent = Color(0xFF06101F),
    divider = Color(0xFF1E2A44), toggleOff = Color(0xFF2A3856), knobOn = Color(0xFF06241A), knobOff = Color(0xFFC7D3E8),
    track = Color(0xFF1B2740), okBg = Color(0xFF0F2A22), okText = Color(0xFF6EE7B7),
    warnBg = Color(0xFF2E2410), warnText = Color(0xFFF5C86B), warnBorder = Color(0xFF5A4417),
    warnTitle = Color(0xFFFBD38D), warnBody = Color(0xFFE5C98E), warnOn = Color(0xFF2A1D04),
    dangerText = Color(0xFFFCA5A5), neutralText = Color(0xFFB7C6DD), scrim = Color(0xFF070C16),
    mono = Color(0xFF9AD2FF), qrCard = Color(0xFFF4F8FF))

// "GTA" keeps its warm accent but lives on the same flat surfaces.
private val gtaPalette = Palette(
    bg = Color(0xFF140A24), surface = Color(0xFF1D1033), border = Color(0xFF3A2860), raised = Color(0xFF241540),
    accent = Color(0xFFFF4FA3), green = Color(0xFF2DE2E6), amber = Color(0xFFFFA23C), red = Color(0xFFFF6B6B),
    violet = Color(0xFFB794FF), text = Color(0xFFFFF3FA), dim = Color(0xFFB9A3D6),
    chipBg = Color(0xFF3A1A4F), chipText = Color(0xFFFF8CC6), onAccent = Color(0xFF2A0A24),
    divider = Color(0xFF2E1F4C), toggleOff = Color(0xFF3A2860), knobOn = Color(0xFF06241A), knobOff = Color(0xFFD9CBEF),
    track = Color(0xFF2A1A47), okBg = Color(0xFF0E2D33), okText = Color(0xFF7CF0F2),
    warnBg = Color(0xFF33200F), warnText = Color(0xFFFFC27A), warnBorder = Color(0xFF5E3B17),
    warnTitle = Color(0xFFFFD39E), warnBody = Color(0xFFE9C9A0), warnOn = Color(0xFF2A1604),
    dangerText = Color(0xFFFFA8A8), neutralText = Color(0xFFD0C0E8), scrim = Color(0xFF0C0618),
    mono = Color(0xFFFF9FCF), qrCard = Color(0xFFFFF6FB),
    okBorder = Color(0xFF1F5A60), okTitle = Color(0xFFB6F7F8), okBody = Color(0xFF7CC7CB), okDeep = Color(0xFF0A2328), okValue = Color(0xFFD6FBFC),
    infoBg = Color(0xFF2B1238), infoBorder = Color(0xFF7A3A8E),
    mobBg = Color(0xFF2E1650), mobFg = Color(0xFFD2BFFF), wifiBg = Color(0xFF3A1A4F), wifiFg = Color(0xFFFF9FCF),
    redBg = Color(0xFF3F1A2A), radioOff = Color(0xFF6A558F))

private val amoledPalette = Palette(
    bg = Color(0xFF000000), surface = Color(0xFF0B0F18), border = Color(0xFF1F2A40), raised = Color(0xFF111826),
    accent = Color(0xFF3AA6FF), green = Color(0xFF34D399), amber = Color(0xFFF5B84A), red = Color(0xFFF87171),
    violet = Color(0xFFA78BFA), text = Color(0xFFE8EEF8), dim = Color(0xFF8FA1BC),
    chipBg = Color(0xFF16233D), chipText = Color(0xFF6CC0FF), onAccent = Color(0xFF06101F),
    divider = Color(0xFF1A2338), toggleOff = Color(0xFF26324A), knobOn = Color(0xFF06241A), knobOff = Color(0xFFC7D3E8),
    track = Color(0xFF141C2E), okBg = Color(0xFF0A2019), okText = Color(0xFF6EE7B7),
    warnBg = Color(0xFF241B0B), warnText = Color(0xFFF5C86B), warnBorder = Color(0xFF4A3813),
    warnTitle = Color(0xFFFBD38D), warnBody = Color(0xFFE5C98E), warnOn = Color(0xFF2A1D04),
    dangerText = Color(0xFFFCA5A5), neutralText = Color(0xFFB7C6DD), scrim = Color(0xFF000000),
    mono = Color(0xFF9AD2FF), qrCard = Color(0xFFF4F8FF),
    okDeep = Color(0xFF071813), infoBg = Color(0xFF0A1626), infoBorder = Color(0xFF1F4770), mobBg = Color(0xFF1A1230),
    wifiBg = Color(0xFF0C1E36), redBg = Color(0xFF2E1418), radioOff = Color(0xFF3F4D69))

private val lightPalette = Palette(
    bg = Color(0xFFF3F6FB), surface = Color(0xFFFFFFFF), border = Color(0xFFD5DEEC), raised = Color(0xFFEAF0F8),
    accent = Color(0xFF1B7FD6), green = Color(0xFF0E9F6E), amber = Color(0xFFB7791F), red = Color(0xFFDC2626),
    violet = Color(0xFF7C5CE0), text = Color(0xFF0F1A2E), dim = Color(0xFF5B6B85),
    chipBg = Color(0xFFDCEBFB), chipText = Color(0xFF1366B5), onAccent = Color(0xFFFFFFFF),
    divider = Color(0xFFE3EAF5), toggleOff = Color(0xFFC3CEE0), knobOn = Color(0xFFFFFFFF), knobOff = Color(0xFFFFFFFF),
    track = Color(0xFFDCE5F2), okBg = Color(0xFFDDF5EA), okText = Color(0xFF0B7A55),
    warnBg = Color(0xFFFDF1D8), warnText = Color(0xFF8A5A0B), warnBorder = Color(0xFFEBCB8B),
    warnTitle = Color(0xFF7A4E08), warnBody = Color(0xFF8A5F14), warnOn = Color(0xFFFFFFFF),
    dangerText = Color(0xFFDC2626), neutralText = Color(0xFF4B5B75), scrim = Color(0xFFD9E1EE),
    mono = Color(0xFF1366B5), qrCard = Color(0xFFFFFFFF), dark = false,
    okBorder = Color(0xFF9BDDBF), okTitle = Color(0xFF0B7A55), okBody = Color(0xFF1C8A63), okDeep = Color(0xFFC9EEDC), okValue = Color(0xFF0B5E42),
    infoBg = Color(0xFFE4F0FC), infoBorder = Color(0xFF9CC3EA),
    mobBg = Color(0xFFEDE7FB), mobFg = Color(0xFF5B3FC0), wifiBg = Color(0xFFDCEBFB), wifiFg = Color(0xFF1366B5),
    redBg = Color(0xFFFBE3E3), radioOff = Color(0xFF9AA9C2))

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
    val divider get() = Themes.palette.divider
    val toggleOff get() = Themes.palette.toggleOff
    val knobOn get() = Themes.palette.knobOn
    val knobOff get() = Themes.palette.knobOff
    val track get() = Themes.palette.track
    val okBg get() = Themes.palette.okBg
    val okText get() = Themes.palette.okText
    val warnBg get() = Themes.palette.warnBg
    val warnText get() = Themes.palette.warnText
    val warnBorder get() = Themes.palette.warnBorder
    val warnTitle get() = Themes.palette.warnTitle
    val warnBody get() = Themes.palette.warnBody
    val warnOn get() = Themes.palette.warnOn
    val dangerText get() = Themes.palette.dangerText
    val neutralText get() = Themes.palette.neutralText
    val scrim get() = Themes.palette.scrim
    val mono get() = Themes.palette.mono
    val qrCard get() = Themes.palette.qrCard
    val okBorder get() = Themes.palette.okBorder
    val okTitle get() = Themes.palette.okTitle
    val okBody get() = Themes.palette.okBody
    val okDeep get() = Themes.palette.okDeep
    val okValue get() = Themes.palette.okValue
    val infoBg get() = Themes.palette.infoBg
    val infoBorder get() = Themes.palette.infoBorder
    val mobBg get() = Themes.palette.mobBg
    val mobFg get() = Themes.palette.mobFg
    val wifiBg get() = Themes.palette.wifiBg
    val wifiFg get() = Themes.palette.wifiFg
    val redBg get() = Themes.palette.redBg
    val radioOff get() = Themes.palette.radioOff
}

/** Flat app background. */
@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(G.bg))
}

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

/** Card title: Manrope 700 15px. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, bottom: Dp = 10.dp) {
    Heading(text, 15f, modifier.padding(bottom = bottom))
}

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

@Composable
fun ScreenTitle(text: String) = ScreenHeader(text)

/** Secondary text: 12px / 17px dim (concept hint lines). */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Txt(text, 12f, modifier, G.textDim, lineHeight = 17f, align = if (center) TextAlign.Center else null)
}

// ---- buttons ----------------------------------------------------------------------------------

/** Primary: height 52, radius 16, accent fill, text #06101F Inter 15px / 600. No border. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(52.dp).clip(shape).background(G.cyan)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 15f, color = G.onAccent, weight = FontWeight.SemiBold, align = TextAlign.Center) }
}

/** Secondary: height 48, radius 14, 1dp border, raised fill, text Inter 14px / 600. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(48.dp).clip(shape).background(G.raised)
            .border(1.dp, G.border, shape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 14f, color = G.text, weight = FontWeight.SemiBold, align = TextAlign.Center) }
}

/** Danger text button: height 48, radius 14, transparent, text #FCA5A5 Inter 14px / 600. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(48.dp).clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 14f, color = G.dangerText, weight = FontWeight.SemiBold, align = TextAlign.Center) }
}

/** Amber warning-card button: height 44, padding 0 16, radius 14, fill amber, text #2A1D04 14px / 600. */
@Composable
fun WarnButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.height(44.dp).clip(shape).background(G.amber).clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 14f, color = G.warnOn, weight = FontWeight.SemiBold) }
}

/** Legacy entry point: [primary] = [PrimaryButton], otherwise [SecondaryButton]. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    if (primary) PrimaryButton(text, onClick, modifier, enabled) else SecondaryButton(text, onClick, modifier, enabled)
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

/** Accent button (Network "Открыть" 44/14/16, Check "Открыть WARP" 48/14, Done 52/16): text #06101F Inter 600. */
@Composable
fun AccentButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    height: Dp = 48.dp, radius: Dp = 14.dp, textSize: Float = 15f, horizontalPadding: Dp = 0.dp,
) {
    Box(
        modifier.height(height).clip(RoundedCornerShape(radius)).background(G.cyan).clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) { Txt(text, textSize, color = G.onAccent, weight = FontWeight.SemiBold, align = TextAlign.Center) }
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

/**
 * Bordered button on a filled surface (Check "Проверить снова" 40/13, Warp "Выбрать" 44/14): radius 14,
 * 1dp border, border-box height, text 600. [hPad] = CSS horizontal padding + 1 (border).
 */
@Composable
fun OutlineButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    height: Dp = 44.dp, textSize: Float = 14f, hPad: Dp = 17.dp, fill: Color = G.raised, enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(height).clip(shape).background(fill)
            .border(1.dp, G.border, shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = hPad),
        contentAlignment = Alignment.Center,
    ) { Txt(text, textSize, color = G.text, weight = FontWeight.SemiBold, maxLines = 1) }
}

/** Blue info card (WARP suggestion): radius 20, fill #101E36, border #2A5A94, padding 14/16. */
@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    GlassCard(modifier, 20.dp, fill = G.infoBg, borderColor = G.infoBorder, content = content)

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

/**
 * Square icon button with a border. 44dp: radius 14, fill surface, icon 20 (header menu button).
 * Larger (52dp): radius 16, fill raised, icon 22 (QR / copy).
 */
@Composable
fun IconSquareButton(
    icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    size: Dp = 52.dp, tint: Color = G.text,
) {
    val small = size <= 44.dp
    val shape = RoundedCornerShape(if (small) 14.dp else 16.dp)
    Box(
        modifier.requiredSize(size).clip(shape).background(if (small) G.surface else G.raised)
            .border(1.dp, G.border, shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), description, tint = tint, modifier = Modifier.size(if (small) 20.dp else 22.dp))
    }
}

/** 44x44 radius-14 icon button without fill or border (sheet close: icon 20, dim). */
@Composable
fun IconGhostButton(
    icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = G.textDim,
) {
    Box(
        modifier.requiredSize(44.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), description, tint = tint, modifier = Modifier.size(20.dp)) }
}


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



// ---- hero: the power button -------------------------------------------------------------

/**
 * 190x190 hero. The ring is the concept's 220-unit SVG scaled by 190/220: radius 98, stroke 10,
 * track #1B2740, progress arc 570/616 of the circumference starting at 12 o'clock, round caps.
 * Inside: 120dp disc (inset 35) with surface fill, 1dp border and the 48dp power icon.
 * OFF: track only, dim icon. ON: green arc + green icon.
 */
@Composable
fun PowerOrb(state: RunState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = when (state) {
        RunState.ON -> G.mint
        RunState.STARTING -> G.cyan
        RunState.ERROR -> G.pink
        RunState.OFF -> G.textDim
    }
    val track = G.track
    val saving = PowerSave.active
    val inf = if (saving || state != RunState.STARTING) null else rememberInfiniteTransition(label = "orb")
    val rot by (if (inf == null) rememberUpdatedState(0f) else inf.animateFloat(
        0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "rot"))

    Box(
        modifier.size(190.dp).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width / 220f
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = 98f * s
            val sw = 10f * s
            drawCircle(track, radius = r, center = c, style = Stroke(width = sw))
            if (state != RunState.OFF) {
                rotate(if (state == RunState.STARTING) rot else 0f, pivot = c) {
                    drawArc(
                        color = accent, startAngle = -90f, sweepAngle = 360f * 570f / 616f, useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r), size = Size(2f * r, 2f * r),
                        style = Stroke(width = sw, cap = StrokeCap.Round))
                }
            }
        }
        Box(
            Modifier.offset(35.dp, 35.dp).size(120.dp).clip(CircleShape).background(G.surface)
                .border(1.dp, G.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_power), androidx.compose.ui.res.stringResource(R.string.power_toggle), tint = accent, modifier = Modifier.size(48.dp))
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
                Txt(item.label, 11f, color = tint, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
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

/** Pill tinted with [color] (fill = 14% of it, text = lightened [color]); see [StatusPill] for exact colours. */
@Composable
fun GlassChip(text: String, color: Color, modifier: Modifier = Modifier) {
    val dark = Themes.palette.dark
    StatusPill(
        text, color.copy(alpha = 0.14f),
        if (dark) lerp(color, Color.White, 0.35f) else lerp(color, Color.Black, 0.25f), color, modifier)
}

/**
 * Small tinted block: radius 12, padding 6/8, text 11px / line-height 15 (concept DC1 / DC2 / DC4 tiles).
 * Line one regular, line two weight 600.
 */
@Composable
fun TintTile(line1: String, line2: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Txt(line1, 11f, color = fg, lineHeight = 15f)
        Txt(line2, 11f, color = fg, weight = FontWeight.SemiBold, lineHeight = 15f)
    }
}

/** 8dp status dot. */
@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
fun GapW(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun GapH(h: Dp) = Spacer(Modifier.height(h))
