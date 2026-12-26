package org.flowseal.tgwsproxy.ui

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.flowseal.tgwsproxy.DcRoute
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.Net
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import org.flowseal.tgwsproxy.TrafficStore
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
 * Home never scrolls. Fixed rows (header, WARP, last session, button) are measured first; the hero and the
 * tiles share the height that is left and adapt what they show to it, so tall screens have no voids and
 * short ones (or a large font scale) drop the extras.
 */
@Composable
fun HomeScreen(
    vm: MainViewModel, onOpenMenu: () -> Unit = {}, onOpenRoute: () -> Unit = {},
    onOpenTraffic: () -> Unit = {}, onOpenWarp: () -> Unit = {},
) {
    val on = vm.runState == RunState.ON
    val batteryWarn = rememberBatteryWarningNeeded()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)

    BoxWithConstraints(
        // 88 = floating bar 64 + its 16 margin + 8 of air.
        Modifier.fillMaxSize().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 88.dp),
    ) {
        // Height in "text units": text grows with the font scale, so the same screen holds less of it.
        val room = maxHeight / fontScale
        val compact = room < 560.dp
        val tiny = room < 400.dp
        val maxTiles = if (maxWidth < 320.dp) 3 else 4
        val gap = if (compact) 8.dp else 10.dp

        Column(Modifier.fillMaxSize()) {
            Header(onOpenMenu, compact)

            Column(Modifier.weight(1f).fillMaxWidth().clipToBounds(), verticalArrangement = Arrangement.spacedBy(gap)) {
                HeroCard(vm, fontScale, Modifier.fillMaxWidth().weight(1.5f))
                if (on) {
                    if (!tiny) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            StatCard(R.drawable.ic_arrow_down, G.cyan, stringResource(R.string.stat_down),
                                vm.downRate ?: stringResource(R.string.speed_idle), vm.history, compact, Modifier.weight(1f))
                            StatCard(R.drawable.ic_arrow_up, G.violet, stringResource(R.string.stat_up),
                                vm.upRate ?: stringResource(R.string.speed_idle), vm.upHistory, compact, Modifier.weight(1f))
                        }
                    }
                    RouteCard(vm, onOpenRoute, compact, maxTiles, Modifier)
                    WarpRow(vm, onOpenWarp)
                    if (room >= 700.dp) {
                        InfoTiles(vm, fontScale, onOpenTraffic, onOpenRoute, Modifier.fillMaxWidth().weight(0.7f))
                    }
                } else {
                    WarpRow(vm, onOpenWarp)
                    if (!tiny) InfoTiles(vm, fontScale, onOpenTraffic, onOpenRoute, Modifier.fillMaxWidth().weight(1f))
                    // When height is short, the battery warning matters more than history.
                    if (!tiny && !(compact && batteryWarn)) LastSessionCard(vm, compact)
                    if (batteryWarn) BatteryWarning(vm, room < 720.dp, Modifier)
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
                    stringResource(R.string.start_proxy), { vm.toggle() },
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

/** One line that shrinks (down to 60 %) instead of being cut off. */
@Composable
private fun FitText(
    text: String, size: Float, modifier: Modifier = Modifier, color: Color = G.text,
    weight: FontWeight = FontWeight.SemiBold, family: FontFamily = InterFamily,
) {
    var fitted by remember(text, size) { mutableStateOf(size) }
    Text(
        text, modifier, color = color, fontSize = fitted.sp, fontWeight = weight, fontFamily = family,
        maxLines = 1, softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && fitted > size * 0.6f) fitted -= 1f })
}

/** The power orb over a soft glow in the state colour. */
@Composable
private fun GlowOrb(vm: MainViewModel, diameter: Dp) {
    val glow = when (vm.runState) {
        RunState.ON -> G.mint
        RunState.STARTING -> G.cyan
        RunState.ERROR -> G.pink
        RunState.OFF -> G.cyan
    }
    val strength = if (vm.runState == RunState.OFF) 0.14f else 0.26f
    Box(
        Modifier.size(diameter).drawBehind {
            val r = size.minDimension * 0.75f
            // a radial gradient needs a positive radius and two colours
            if (r > 0f) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(glow.copy(alpha = strength), glow.copy(alpha = 0f)), center = center, radius = r),
                    radius = r)
            }
        },
        contentAlignment = Alignment.Center,
    ) { PowerOrb(vm.runState, onClick = { vm.toggle() }, diameter = diameter) }
}

/** Orb, status pill, title and subtitle in one card: stacked when tall, side by side when short. */
@Composable
private fun HeroCard(vm: MainViewModel, fontScale: Float, modifier: Modifier) {
    GlassCard(modifier, corner = 24.dp, padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (maxHeight / fontScale >= 205.dp) {
                // 115 = pill + title + two subtitle lines
                val d = minOf(maxHeight - 115.dp * fontScale, 156.dp).coerceAtLeast(64.dp)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    GlowOrb(vm, d)
                    HeroText(vm, centered = true, roomy = true)
                }
            } else {
                val d = minOf(maxHeight - 12.dp, 96.dp).coerceAtLeast(0.dp)
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    GlowOrb(vm, d)
                    Column(Modifier.weight(1f)) { HeroText(vm, centered = false, roomy = maxHeight / fontScale >= 140.dp) }
                }
            }
        }
    }
}

/** Status pill, title and subtitle. */
@Composable
private fun HeroText(vm: MainViewModel, centered: Boolean, roomy: Boolean) {
    val state = vm.runState
    val dcs = vm.dcRoutes.filter { it.method.isNotEmpty() }
    val best = dcs.filter { it.ms > 0 }.minByOrNull { it.ms }
    val align = if (centered) TextAlign.Center else null
    Column(horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        if (roomy) {
            val top = Modifier.padding(top = if (centered) 6.dp else 0.dp)
            when (state) {
                RunState.ON -> StatusPill(stringResource(R.string.state_on), G.okBg, G.okText, G.mint, top)
                RunState.OFF -> StatusPill(stringResource(R.string.pill_stopped), G.track, G.neutralText, G.textDim, top)
                RunState.STARTING -> StatusPill(stringResource(R.string.state_starting), G.chipBg, G.chipText, G.cyan, top)
                RunState.ERROR -> StatusPill(stringResource(R.string.state_error), G.pink.copy(alpha = 0.16f), G.dangerText, G.pink, top)
            }
        }
        FitText(
            stringResource(when (state) {
                RunState.ON -> R.string.home_title_on
                RunState.OFF -> R.string.home_title_off
                RunState.STARTING -> R.string.state_starting
                RunState.ERROR -> R.string.state_error
            }),
            if (centered) 24f else 21f, Modifier.padding(top = 4.dp),
            weight = FontWeight.ExtraBold, family = ManropeFamily)
        val sub = when {
            state == RunState.ON && best != null -> stringResource(
                when (best.method) {
                    "ws" -> R.string.home_via_ws
                    "tcp" -> R.string.home_via_tcp
                    "h2" -> R.string.home_via_h2
                    else -> R.string.home_via_cf
                }, best.ms, best.dc)
            // the hint about what to do next is more useful than a long core error alone
            state == RunState.ERROR && vm.statusHint.isEmpty() -> stringResource(R.string.error_hint)
            else -> vm.statusHint
        }
        if (sub.isNotEmpty()) {
            Txt(sub, 13f, Modifier.padding(top = 2.dp), G.textDim, lineHeight = 17f, align = align, maxLines = 2)
        }
        if (state == RunState.ERROR && vm.statusHint.isNotEmpty() && roomy) {
            Txt(stringResource(R.string.error_hint), 12f, Modifier.padding(top = 2.dp), G.textDim,
                lineHeight = 16f, align = align, maxLines = 2)
        }
    }
}

/** WARP status with the same on / off action as the button on the WARP tab; tapping the row opens it. */
@Composable
private fun WarpRow(vm: MainViewModel, onOpen: () -> Unit) {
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
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen),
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

/** "Traffic today" and "Connection check"; each opens its screen. */
@Composable
private fun InfoTiles(
    vm: MainViewModel, fontScale: Float, onOpenTraffic: () -> Unit, onOpenCheck: () -> Unit, modifier: Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TodayTile(vm, fontScale, onOpenTraffic, Modifier.weight(1f).fillMaxHeight())
        LastCheckTile(vm, fontScale, onOpenCheck, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun InfoTile(
    icon: Int, tint: Color, label: String, value: String, onClick: () -> Unit, modifier: Modifier,
    details: @Composable ColumnScope.(height: Dp) -> Unit,
) {
    GlassCard(
        modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
        padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val height = maxHeight
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(14.dp))
                    FitText(label, 12f, color = G.textDim, weight = FontWeight.Normal)
                }
                FitText(value, 21f, Modifier.padding(top = 2.dp), weight = FontWeight.Bold, family = ManropeFamily)
                details(height)
            }
        }
    }
}

@Composable
private fun TodayTile(vm: MainViewModel, fontScale: Float, onOpen: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    // Re-read when the counters are reset, the proxy changes state or the speed changes.
    val days = remember(vm.totalsVersion, vm.runState, vm.downRate, vm.upRate) { TrafficStore.days(ctx, 7) }
    val today = days.lastOrNull()?.let { it.wifi + it.mobile } ?: 0L
    val week = days.sumOf { it.wifi + it.mobile }
    InfoTile(R.drawable.ic_bars, G.violet, stringResource(R.string.traffic_tile_title), fmtBytes(ctx, today),
        onOpen, modifier) { height ->
        if (height / fontScale >= 74.dp) {
            FitText(stringResource(R.string.traffic_row_sub, fmtBytes(ctx, week)), 12f,
                color = G.textDim, weight = FontWeight.Normal)
        }
        // bars for the last 7 days, only when something was counted
        if (height / fontScale >= 108.dp && week > 0L) {
            val bar = G.violet
            val max = days.maxOf { it.wifi + it.mobile }.coerceAtLeast(1L)
            Canvas(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
                val slot = size.width / days.size
                days.forEachIndexed { i, d ->
                    val h = (size.height * ((d.wifi + d.mobile).toFloat() / max)).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(
                        bar.copy(alpha = if (i == days.lastIndex) 1f else 0.45f),
                        topLeft = Offset(i * slot + slot * 0.18f, size.height - h),
                        size = Size(slot * 0.64f, h), cornerRadius = CornerRadius(3.dp.toPx()))
                }
            }
        }
    }
}

@Composable
private fun LastCheckTile(vm: MainViewModel, fontScale: Float, onOpen: () -> Unit, modifier: Modifier) {
    val last = vm.checkHistory.lastOrNull()
    val time = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
    val dayTime = remember { java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()) }
    val sub = when {
        last == null -> stringResource(R.string.check_row_never)
        DateUtils.isToday(last.time) -> stringResource(R.string.check_row_today, time.format(java.util.Date(last.time)))
        else -> dayTime.format(java.util.Date(last.time))
    }
    val value = if (last == null) "\u2014" else stringResource(R.string.check_tile_value, last.reachable, 3)
    val tint = when (last?.reachable) { null -> G.chipText; 3 -> G.mint; 0 -> G.danger; else -> G.amber }
    InfoTile(R.drawable.ic_pulse, tint, stringResource(R.string.sec_check), value, onOpen, modifier) { height ->
        if (height / fontScale >= 74.dp) FitText(sub, 12f, color = G.textDim, weight = FontWeight.Normal)
        if (last != null && height / fontScale >= 124.dp) {
            // spread the three routes over the height that is left
            Column(Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                listOf("WS" to last.ws, "CF" to last.cf, "TCP" to last.tcp).forEach { (name, ms) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Dot(if (ms != null) G.mint else G.danger)
                        Txt(name, 12f, Modifier.weight(1f), G.neutralText, maxLines = 1)
                        Txt(if (ms != null) stringResource(R.string.check_ms, ms) else "\u2014", 12f,
                            weight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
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

/** "Прошлый сеанс": three tiles; one summary line when height is short. Hidden until a session exists. */
@Composable
private fun LastSessionCard(vm: MainViewModel, compact: Boolean) {
    val s = vm.lastSession ?: return
    val padding = PaddingValues(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp)
    GlassCard(Modifier.fillMaxWidth(), padding = padding) {
        if (compact) {
            Heading(stringResource(R.string.sess_title), 14f)
            FitText(
                fmtDuration(s.durationMs) + " \u00B7 " + fmtSize(s.bytes) + " \u00B7 " +
                    stringResource(R.string.sess_errors_n, s.errors),
                13f, Modifier.padding(top = 2.dp), color = G.textDim, weight = FontWeight.Normal)
        } else {
            Heading(stringResource(R.string.sess_title), 15f)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SessionTile(stringResource(R.string.sess_len), fmtDuration(s.durationMs), Modifier.weight(1f))
                SessionTile(stringResource(R.string.sess_traffic), fmtSize(s.bytes), Modifier.weight(1f))
                SessionTile(stringResource(R.string.sess_errors), s.errors.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SessionTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(G.raised).padding(horizontal = 10.dp, vertical = 7.dp)) {
        FitText(label, 11f, color = G.textDim, weight = FontWeight.Normal)
        FitText(value, 14f)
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
