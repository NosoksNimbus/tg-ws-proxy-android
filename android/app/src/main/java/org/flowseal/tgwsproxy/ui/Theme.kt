package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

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
    /** Monospace values: port, secret, link (#9AD2FF). */
    val mono: Color,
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
    dangerText = Color(0xFFFCA5A5), neutralText = Color(0xFFB7C6DD),
    mono = Color(0xFF9AD2FF))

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
    dangerText = Color(0xFFFFA8A8), neutralText = Color(0xFFD0C0E8),
    mono = Color(0xFFFF9FCF),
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
    dangerText = Color(0xFFFCA5A5), neutralText = Color(0xFFB7C6DD),
    mono = Color(0xFF9AD2FF),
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
    dangerText = Color(0xFFDC2626), neutralText = Color(0xFF4B5B75),
    mono = Color(0xFF1366B5), dark = false,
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
    val danger get() = Themes.palette.red
    val amber get() = Themes.palette.amber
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
    val mono get() = Themes.palette.mono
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
