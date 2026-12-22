package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState

// Home tab. Numbers follow Main.dc.html (running) and HomeOff.dc.html (stopped) 1:1.

private fun routeShort(m: String) = when (m) {
    "ws" -> "WebSocket"; "worker" -> "Worker"; "cf" -> "Cloudflare"; "tcp" -> "TCP"; "h2" -> "HTTP/2"; else -> "—"
}

private fun routeCode(m: String) = when (m) {
    "ws" -> "WS"; "worker", "cf" -> "CF"; "tcp" -> "TCP"; "h2" -> "H2"; else -> "—"
}

/** Direct routes are drawn green, everything that detours is amber. */
private fun routeGood(m: String) = m == "ws" || m == "h2"

@Composable
fun HomeScreen(vm: MainViewModel, onOpenMenu: () -> Unit = {}, onOpenNetwork: () -> Unit = {}) {
    var showShare by rememberSaveable { mutableStateOf(false) }
    if (showShare) ShareSheet(vm, onDismiss = { showShare = false })
    val on = vm.runState == RunState.ON
    TabColumn {
        // Header: height 56, padding 16 20 0 20; logo tile 32 r10, name Manrope 700 17, menu button 44 r14.
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(top = 16.dp),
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

        Hero(vm)

        if (on) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(R.drawable.ic_arrow_down, G.cyan, stringResource(R.string.stat_down),
                    vm.downRate ?: stringResource(R.string.speed_idle), vm.history, Modifier.weight(1f))
                StatCard(R.drawable.ic_arrow_up, G.violet, stringResource(R.string.stat_up),
                    vm.upRate ?: stringResource(R.string.speed_idle), vm.upHistory, Modifier.weight(1f))
            }
            RouteCard(vm, onOpenNetwork, Modifier.padding(top = 12.dp))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(stringResource(R.string.open_in_telegram), { vm.openInTelegram() }, Modifier.weight(1f))
                IconSquareButton(R.drawable.ic_qr, stringResource(R.string.qr_show), {
                    if (vm.prepareShare()) showShare = true
                })
                IconSquareButton(R.drawable.ic_copy, stringResource(R.string.copy_link_desc), { vm.copyLink() })
            }
        } else {
            LastSessionCard(vm, Modifier.padding(top = 16.dp))
            BatteryWarning(vm, Modifier.padding(top = 12.dp))
            PrimaryButton(
                stringResource(R.string.start_proxy), { vm.toggle() },
                Modifier.fillMaxWidth().padding(top = 12.dp), enabled = vm.runState != RunState.STARTING)
        }
    }
}

/** Power orb, status pill, title and subtitle (margin-top 8 / 12 / 8 / 4). */
@Composable
private fun Hero(vm: MainViewModel) {
    val state = vm.runState
    val dcs = vm.dcRoutes.filter { it.method.isNotEmpty() }
    val best = dcs.filter { it.ms > 0 }.minByOrNull { it.ms }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PowerOrb(state, onClick = { vm.toggle() })
        Spacer(Modifier.height(12.dp))
        when (state) {
            RunState.ON -> StatusPill(stringResource(R.string.state_on), G.okBg, G.okText, G.mint)
            RunState.OFF -> StatusPill(stringResource(R.string.pill_stopped), G.track, G.neutralText, G.textDim)
            RunState.STARTING -> StatusPill(stringResource(R.string.state_starting), G.chipBg, G.chipText, G.cyan)
            RunState.ERROR -> StatusPill(stringResource(R.string.state_error), G.pink.copy(alpha = 0.16f), G.dangerText, G.pink)
        }
        Heading(
            stringResource(when (state) {
                RunState.ON -> R.string.home_title_on
                RunState.OFF -> R.string.home_title_off
                RunState.STARTING -> R.string.state_starting
                RunState.ERROR -> R.string.state_error
            }),
            26f, Modifier.padding(top = 8.dp), weight = FontWeight.ExtraBold, lineHeight = 32f, align = TextAlign.Center)
        val sub = if (state == RunState.ON && best != null) stringResource(
            when (best.method) {
                "ws" -> R.string.home_via_ws
                "tcp" -> R.string.home_via_tcp
                "h2" -> R.string.home_via_h2
                else -> R.string.home_via_cf
            }, best.ms, best.dc) else vm.statusHint
        if (sub.isNotEmpty()) {
            Txt(sub, 14f, Modifier.padding(top = 4.dp).then(if (state == RunState.ON) Modifier else Modifier.padding(horizontal = 20.dp)),
                G.textDim, lineHeight = 20f, align = TextAlign.Center)
        }
        if (state == RunState.ERROR) {
            Txt(stringResource(R.string.error_hint), 14f, Modifier.padding(top = 4.dp, start = 20.dp, end = 20.dp),
                G.textDim, lineHeight = 20f, align = TextAlign.Center)
        }
    }
}

/** Stat card: radius 18, padding 12/14, label 12 dim + 14dp icon, value Manrope 700 21, sparkline 18dp high. */
@Composable
private fun StatCard(icon: Int, tint: Color, label: String, value: String, history: List<Float>, modifier: Modifier) {
    GlassCard(modifier, corner = 18.dp, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(14.dp))
            Txt(label, 12f, color = G.textDim)
        }
        Heading(value, 21f, Modifier.padding(top = 4.dp))
        Spark(history, Modifier.padding(top = 4.dp).fillMaxWidth().height(18.dp), tint)
    }
}

/** "Маршрут" card: title row, Telegram -> DC diagram, per-DC tiles. */
@Composable
private fun RouteCard(vm: MainViewModel, onMore: () -> Unit, modifier: Modifier) {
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
    GlassCard(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Heading(stringResource(R.string.route_title), 15f)
            Txt(stringResource(R.string.route_more), 13f, Modifier.clickableNoRipple(onMore), G.chipText, FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            DiagramNode("Telegram", 68)
            Column(
                Modifier.weight(1f).padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Txt(label, 11f, color = if (good) G.okText else G.warnText, weight = FontWeight.SemiBold, maxLines = 1)
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (good) G.mint else G.amber))
            }
            DiagramNode(if (best != null) "DC${best.dc}" else "DC", 56)
        }
        dcs.chunked(3).forEachIndexed { row, chunk ->
            Row(Modifier.fillMaxWidth().padding(top = if (row == 0) 12.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chunk.forEach { r -> DcTile(r, Modifier.weight(1f)) }
                repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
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

@Composable
private fun DcTile(r: DcRoute, modifier: Modifier) {
    val good = routeGood(r.method)
    val line2 = routeCode(r.method) + if (r.ms >= 0) " · " + stringResource(R.string.check_ms, r.ms) else ""
    TintTile("DC${r.dc}", line2, if (good) G.okBg else G.warnBg, if (good) G.okText else G.warnText, modifier)
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(
        interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource(),
        indication = null, onClick = onClick))

/** "Прошлый сеанс": card padding 14/16, tiles flex 1, radius 12, raised fill, padding 7/10, gap 8. */
@Composable
private fun LastSessionCard(vm: MainViewModel, modifier: Modifier) {
    val s = vm.lastSession
    GlassCard(modifier.fillMaxWidth()) {
        Heading(stringResource(R.string.sess_title), 15f)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SessionTile(stringResource(R.string.sess_len), if (s == null) "—" else fmtDuration(s.durationMs), Modifier.weight(1f))
            SessionTile(stringResource(R.string.sess_traffic), if (s == null) "—" else fmtSize(s.bytes), Modifier.weight(1f))
            SessionTile(stringResource(R.string.sess_errors), if (s == null) "—" else s.errors.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun SessionTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(G.raised).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Txt(label, 11f, color = G.textDim)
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

/** Amber "Android may stop the proxy" card; only shown while battery optimization still applies. */
@Composable
private fun BatteryWarning(vm: MainViewModel, modifier: Modifier) {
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
    if (ignoring) return
    WarnCard(
        stringResource(R.string.battery_warn_title), stringResource(R.string.battery_warn_body),
        stringResource(R.string.battery_warn_btn), { vm.requestIgnoreBattery() }, modifier.fillMaxWidth())
}
