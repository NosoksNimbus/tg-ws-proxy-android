package org.flowseal.tgwsproxy.ui

import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.flowseal.tgwsproxy.DcRoute
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.Net
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import org.flowseal.tgwsproxy.WarpManager

// Home tab. Numbers follow Main.dc.html (running) and HomeOff.dc.html (stopped) 1:1.

private fun routeShort(m: String) = when (m) {
    "ws" -> "WebSocket"; "worker" -> "Worker"; "cf" -> "Cloudflare"; "tcp" -> "TCP"; "h2" -> "HTTP/2"; else -> "—"
}

private fun routeCode(m: String) = when (m) {
    "ws" -> "WS"; "worker", "cf" -> "CF"; "tcp" -> "TCP"; "h2" -> "H2"; else -> "—"
}

/** Direct routes are drawn green, everything that detours is amber. */
private fun routeGood(m: String) = m == "ws" || m == "h2"

/**
 * Home never scrolls. The header and the button row are measured first, so the buttons always have their
 * space; the cards have fixed content and the power orb takes whatever height is left. Short screens (or a
 * large font scale) get compact cards: no sparklines, no route diagram, a one-line battery warning.
 */
@Composable
fun HomeScreen(
    vm: MainViewModel, onOpenMenu: () -> Unit = {}, onOpenRoute: () -> Unit = {}, onOpenWarp: () -> Unit = {},
) {
    // the running layout stays until the proxy has really stopped
    val on = vm.runState == RunState.ON || vm.runState == RunState.STOPPING
    val batteryWarn = rememberBatteryWarningNeeded()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)

    BoxWithConstraints(
        // 88 = floating bar 64 + its 16 margin + 8 of air.
        Modifier.fillMaxSize().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 88.dp),
    ) {
        // Height in "text units": text grows with the font scale, so the same screen holds less of it.
        val room = maxHeight / fontScale
        val compact = room < 545.dp
        val tiny = room < 400.dp
        val maxTiles = if (maxWidth < 320.dp) 3 else 4
        val gap = if (compact) 8.dp else 10.dp

        Column(Modifier.fillMaxSize()) {
            Header(onOpenMenu, compact)

            Column(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                // Flexible part: the orb and its text stay together, centred in the height the cards leave.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // pill + title + subtitle (+ error hint)
                    val textHeight = (if (vm.runState == RunState.ERROR) 170.dp else 128.dp) * fontScale
                    val d = minOf(maxHeight - textHeight, if (compact) 170.dp else 190.dp).coerceAtLeast(0.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PowerOrb(vm.runState, onClick = { vm.toggle() }, diameter = d)
                        Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                        HeroText(vm, compact)
                    }
                }

                // cards of different height slide into place, and the orb above them glides instead of jumping
                Column(Modifier.fillMaxWidth().animateContentSize(motion(300))) {
                    if (on) {
                        if (!tiny) {
                            Row(Modifier.appear().fillMaxWidth().padding(top = gap), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StatCard(R.drawable.ic_arrow_down, G.cyan, stringResource(R.string.stat_down),
                                    vm.downRate ?: stringResource(R.string.speed_idle), vm.history, compact, Modifier.weight(1f))
                                StatCard(R.drawable.ic_arrow_up, G.violet, stringResource(R.string.stat_up),
                                    vm.upRate ?: stringResource(R.string.speed_idle), vm.upHistory, compact, Modifier.weight(1f))
                            }
                        }
                        RouteCard(vm, onOpenRoute, compact, maxTiles, Modifier.appear(60).padding(top = gap))
                        if (room >= 680.dp) WarpRow(vm, onOpenWarp, Modifier.appear(120).padding(top = gap))
                    } else {
                        if (!tiny) WarpRow(vm, onOpenWarp, Modifier.appear().padding(top = gap))
                        // When height is short, the error text and the battery warning matter more than history.
                        val error = vm.runState == RunState.ERROR
                        // the WARP row takes about 70dp, so short screens give up the history first
                        val showSession = !tiny && room >= when {
                            error && batteryWarn -> 800.dp
                            batteryWarn -> 660.dp
                            else -> 560.dp
                        }
                        if (showSession) LastSessionCard(vm, compact, Modifier.appear(60).padding(top = gap))
                        if (batteryWarn) BatteryWarning(vm, room < 720.dp, Modifier.padding(top = gap))
                    }
                }
            }

            val top = if (compact) 8.dp else 12.dp
            if (on) {
                Row(Modifier.fillMaxWidth().padding(top = top), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(stringResource(R.string.open_in_telegram), { vm.openInTelegram() }, Modifier.weight(1f))
                    IconSquareButton(R.drawable.ic_copy, stringResource(R.string.copy_link_desc), { vm.copyLink() })
                }
            } else {
                PrimaryButton(
                    stringResource(
                        if (vm.runState == RunState.STARTING) R.string.state_starting else R.string.start_proxy),
                    { vm.toggle() },
                    Modifier.fillMaxWidth().padding(top = top), enabled = vm.runState != RunState.STARTING)
            }
        }
    }
}

/** Logo tile 32 r10, name Manrope 700 17, menu button 44 r14. */
@Composable
private fun Header(onOpenMenu: () -> Unit, compact: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(if (compact) 48.dp else 56.dp).padding(top = if (compact) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(G.cyan),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_app_logo), null, tint = G.onAccent, modifier = Modifier.size(18.dp))
            }
            Heading(stringResource(R.string.app_name), 17f)
        }
        IconSquareButton(R.drawable.ic_more_horiz, stringResource(R.string.menu), onOpenMenu, size = 44.dp)
    }
}

/** Status pill, title and subtitle under the orb. */
@Composable
private fun HeroText(vm: MainViewModel, compact: Boolean) {
    val state = vm.runState
    val dcs = vm.dcRoutes.filter { it.method.isNotEmpty() }
    val best = dcs.filter { it.ms > 0 }.minByOrNull { it.ms }
    val subSize = if (compact) 13f else 14f
    val subLine = if (compact) 18f else 20f
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // the old text leaves before the new one arrives, so the two never overlap
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                fadeIn(motion(160, delay = 90)) togetherWith fadeOut(motion(90))
            },
            label = "hero",
        ) { shown ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                when (shown) {
                    RunState.ON -> StatusPill(stringResource(R.string.state_on), G.okBg, G.okText, G.mint)
                    RunState.OFF -> StatusPill(stringResource(R.string.pill_stopped), G.track, G.neutralText, G.textDim)
                    RunState.STARTING -> StatusPill(stringResource(R.string.state_starting), G.chipBg, G.chipText, G.cyan)
                    RunState.STOPPING -> StatusPill(stringResource(R.string.state_stopping), G.chipBg, G.chipText, G.amber)
                    RunState.ERROR -> StatusPill(stringResource(R.string.state_error), G.pink.copy(alpha = 0.16f), G.dangerText, G.pink)
                }
                Heading(
                    stringResource(when (shown) {
                        RunState.ON -> R.string.home_title_on
                        RunState.OFF -> R.string.home_title_off
                        RunState.STARTING -> R.string.state_starting
                        RunState.STOPPING -> R.string.state_stopping
                        RunState.ERROR -> R.string.state_error
                    }),
                    if (compact) 22f else 26f, Modifier.padding(top = if (compact) 4.dp else 6.dp),
                    weight = FontWeight.ExtraBold, lineHeight = if (compact) 28f else 32f, align = TextAlign.Center)
            }
        }
        val sub = if (state == RunState.ON && best != null) stringResource(
            when (best.method) {
                "ws" -> R.string.home_via_ws
                "tcp" -> R.string.home_via_tcp
                "h2" -> R.string.home_via_h2
                else -> R.string.home_via_cf
            }, best.ms, best.dc) else vm.statusHint
        if (sub.isNotEmpty()) {
            Txt(sub, subSize, Modifier.padding(top = 2.dp), G.textDim, lineHeight = subLine,
                align = TextAlign.Center, maxLines = 2)
        }
        if (state == RunState.ERROR) {
            Txt(stringResource(R.string.error_hint), subSize, Modifier.padding(top = 2.dp), G.textDim,
                lineHeight = subLine, align = TextAlign.Center, maxLines = 2)
        }
    }
}

/** WARP status with the same on / off action as the button on the WARP tab; tapping the row opens it. */
@Composable
private fun WarpRow(vm: MainViewModel, onOpen: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val switches = WarpManager.switchVersion
    var on by remember(switches) { mutableStateOf(WarpManager.enabled(ctx) || WarpManager.wifiEnabled(ctx)) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        WarpManager.refresh(ctx)
    }
    val status = WarpManager.status
    val proxyUp = vm.runState == RunState.ON || vm.runState == RunState.STARTING
    val (text, color) = when {
        !on -> R.string.widget_off to G.textDim
        status == WarpManager.Status.UP -> R.string.widget_on to G.mint
        status == WarpManager.Status.ERROR -> R.string.widget_error to G.dangerText
        status == WarpManager.Status.CONNECTING -> R.string.widget_connecting to G.amber
        status == WarpManager.Status.PAUSED_VPN -> R.string.widget_paused to G.amber
        status == WarpManager.Status.NEED_PERMISSION -> R.string.widget_perm to G.amber
        status == WarpManager.Status.NO_CONFIG -> R.string.widget_noconfig to G.amber
        status == WarpManager.Status.NO_APPS -> R.string.widget_noapps to G.amber
        !proxyUp -> R.string.widget_wait_proxy to G.amber
        WarpManager.enabled(ctx) -> R.string.widget_wait_mobile to G.amber
        else -> R.string.widget_wait_wifi to G.amber
    }
    GlassCard(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen),
        padding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_shield_22), null, tint = color, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Txt(stringResource(R.string.tab_warp), 14f, weight = FontWeight.SemiBold, maxLines = 1)
                Txt(stringResource(text), 12f, color = color, maxLines = 1)
            }
            GlassToggle(on, { want ->
                WarpManager.setMaster(ctx, want, Net.current(ctx) == Net.WIFI)
                on = WarpManager.enabled(ctx) || WarpManager.wifiEnabled(ctx)
                if (want) WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) }
            })
        }
    }
}

/**
 * Stat card: radius 18, padding 12/14, label 12 dim + 14dp icon, value Manrope 700 21, sparkline 18dp high.
 * Compact: one line, icon + value.
 */
@Composable
private fun StatCard(
    icon: Int, tint: Color, label: String, value: String, history: List<Float>, compact: Boolean, modifier: Modifier,
) {
    GlassCard(modifier, corner = 18.dp, padding = PaddingValues(horizontal = 14.dp, vertical = if (compact) 8.dp else 12.dp)) {
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(icon), label, tint = tint, modifier = Modifier.size(14.dp))
                Txt(value, 16f, weight = FontWeight.Bold, family = ManropeFamily, maxLines = 1)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(14.dp))
                Txt(label, 12f, color = G.textDim, maxLines = 1)
            }
            Txt(value, 21f, Modifier.padding(top = 4.dp), weight = FontWeight.Bold, family = ManropeFamily, maxLines = 1)
            Spark(history, Modifier.padding(top = 4.dp).fillMaxWidth().height(18.dp), tint)
        }
    }
}

/**
 * "Маршрут" card: title row, Telegram -> DC diagram, one row of DC tiles (at most [maxTiles], the last
 * one "+N" when there are more). Compact: the diagram folds into the title row.
 */
@Composable
private fun RouteCard(vm: MainViewModel, onMore: () -> Unit, compact: Boolean, maxTiles: Int, modifier: Modifier) {
    val a = vm.routesActive
    val dcs = vm.dcRoutes.filter { it.method.isNotEmpty() }
    val (method, count) = when {
        a.ws > 0 -> "ws" to a.ws
        a.worker > 0 -> "worker" to a.worker
        a.cf > 0 -> "cf" to a.cf
        a.tcp > 0 -> "tcp" to a.tcp
        a.h2 > 0 -> "h2" to a.h2
        else -> (dcs.firstOrNull()?.method ?: "") to 0
    }
    val best = dcs.filter { it.ms > 0 }.minByOrNull { it.ms } ?: dcs.firstOrNull()
    val good = routeGood(method)
    val label = routeShort(method) + if (count > 0) " · $count" else ""
    val labelColor = if (good) G.okText else G.warnText
    val padding = PaddingValues(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp)
    GlassCard(modifier.fillMaxWidth(), padding = padding) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading(stringResource(R.string.route_title), 15f)
            Txt(if (compact) label else "", 12f, Modifier.weight(1f), labelColor, FontWeight.SemiBold, maxLines = 1)
            Txt(stringResource(R.string.route_more), 13f, Modifier.clickableNoRipple(onMore), G.chipText, FontWeight.SemiBold)
        }
        if (!compact) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                DiagramNode("Telegram", 68)
                Column(
                    Modifier.weight(1f).padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Txt(label, 11f, color = labelColor, weight = FontWeight.SemiBold, maxLines = 1)
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (good) G.mint else G.amber))
                }
                DiagramNode(if (best != null) "DC${best.dc}" else "DC", 56)
            }
        }
        if (dcs.isNotEmpty()) {
            val shown = if (dcs.size <= maxTiles) dcs else dcs.take(maxTiles - 1)
            Row(Modifier.fillMaxWidth().padding(top = if (compact) 8.dp else 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { r -> DcTile(r, Modifier.weight(1f)) }
                if (shown.size < dcs.size) {
                    TintTile("+${dcs.size - shown.size}", "DC", G.raised, G.textDim, Modifier.weight(1f))
                }
                repeat(maxOf(0, 3 - dcs.size)) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DiagramNode(text: String, width: Int) {
    Box(
        Modifier.size(width = width.dp, height = 36.dp).clip(RoundedCornerShape(12.dp)).background(G.raised),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 12f, weight = FontWeight.SemiBold, maxLines = 1) }
}

/** "DC2 WS" over the latency; four of them fit in one row. */
@Composable
private fun DcTile(r: DcRoute, modifier: Modifier) {
    val good = routeGood(r.method)
    val ms = if (r.ms >= 0) stringResource(R.string.check_ms, r.ms) else "—"
    TintTile("DC${r.dc} ${routeCode(r.method)}", ms, if (good) G.okBg else G.warnBg, if (good) G.okText else G.warnText, modifier)
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(
        interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource(),
        indication = null, onClick = onClick))

/** "Прошлый сеанс": card padding 14/16, tiles flex 1, radius 12, raised fill, padding 7/10, gap 8. */
@Composable
private fun LastSessionCard(vm: MainViewModel, compact: Boolean, modifier: Modifier) {
    val s = vm.lastSession
    val padding = PaddingValues(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp)
    GlassCard(modifier.fillMaxWidth(), padding = padding) {
        Heading(stringResource(R.string.sess_title), 15f)
        Row(Modifier.fillMaxWidth().padding(top = if (compact) 6.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SessionTile(stringResource(R.string.sess_len), if (s == null) "—" else fmtDuration(s.durationMs), Modifier.weight(1f))
            SessionTile(stringResource(R.string.sess_traffic), if (s == null) "—" else fmtSize(s.bytes), Modifier.weight(1f))
            SessionTile(stringResource(R.string.sess_errors), if (s == null) "—" else s.errors.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun SessionTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(G.raised).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Txt(label, 11f, color = G.textDim, maxLines = 1)
        Txt(value, 14f, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun fmtDuration(ms: Long): String {
    val min = ms / 60_000
    return when {
        min >= 60 -> stringResource(R.string.dur_h_m, min / 60, min % 60)
        min >= 1 -> stringResource(R.string.dur_m, min)
        else -> stringResource(R.string.dur_s)
    }
}

@Composable
private fun fmtSize(b: Long): String = when {
    b >= 1L shl 30 -> stringResource(R.string.size_gb, b / (1024.0 * 1024 * 1024))
    b >= 1L shl 20 -> stringResource(R.string.size_mb, b / (1024.0 * 1024))
    b >= 1L shl 10 -> stringResource(R.string.size_kb, b / 1024.0)
    else -> stringResource(R.string.size_b, b)
}

/** True while battery optimization still applies to the app; re-read on every resume. */
@Composable
private fun rememberBatteryWarningNeeded(): Boolean {
    val ctx = LocalContext.current
    var ignoring by remember { mutableStateOf(batteryOptimizationIgnored(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) ignoring = batteryOptimizationIgnored(ctx)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return !ignoring
}

/** Amber "Android may stop the proxy" card; [short] is a single row with the title and the button. */
@Composable
private fun BatteryWarning(vm: MainViewModel, short: Boolean, modifier: Modifier) {
    if (!short) {
        WarnCard(
            stringResource(R.string.battery_warn_title), stringResource(R.string.battery_warn_body),
            stringResource(R.string.battery_warn_btn), { vm.requestIgnoreBattery() }, modifier.fillMaxWidth())
        return
    }
    GlassCard(
        modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        fill = G.warnBg, borderColor = G.warnBorder,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Txt(stringResource(R.string.battery_warn_title), 13f, Modifier.weight(1f), G.warnTitle,
                FontWeight.SemiBold, lineHeight = 17f, maxLines = 2)
            WarnButton(stringResource(R.string.battery_warn_short_btn), { vm.requestIgnoreBattery() })
        }
    }
}
