package org.flowseal.tgwsproxy.ui

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.Net
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import org.flowseal.tgwsproxy.TrafficStore
import org.flowseal.tgwsproxy.WarpManager

/** Current network ("Wi-Fi", "Мобильная", "+ VPN"), shown in the WARP header. */
@Composable
internal fun NetworkBadge(vm: MainViewModel) {
    val ctx = LocalContext.current
    val net = remember(vm.runState, vm.routesActive, vm.vpnActive, WarpManager.status) { Net.current(ctx) }
    val name = stringResource(when (net) {
        Net.WIFI -> R.string.traffic_wifi
        Net.MOBILE -> R.string.traffic_mobile
        else -> R.string.net_other
    }) + if (vm.vpnActive) " + VPN" else ""
    val bg = when (net) { Net.WIFI -> G.wifiBg; Net.MOBILE -> G.mobBg; else -> G.raised }
    val fg = when (net) { Net.WIFI -> G.wifiFg; Net.MOBILE -> G.mobFg; else -> G.textDim }
    TagBadge(name, bg, fg)
}

/** "Связь": the current route in plain words, then the connection check and traffic tiles. */
@Composable
internal fun LinkSection(vm: MainViewModel, onOpenCheck: () -> Unit, onOpenTraffic: () -> Unit) {
    Heading(stringResource(R.string.link_section), 15f)
    RouteLine(vm)
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CheckTile(vm, onOpenCheck, Modifier.weight(1f).fillMaxHeight())
        TrafficTile(vm, onOpenTraffic, Modifier.weight(1f).fillMaxHeight())
    }
}

/** Live counters first, then the last known per-DC route. */
@Composable
private fun RouteLine(vm: MainViewModel) {
    val a = vm.routesActive
    val method = when {
        a.ws > 0 -> "ws"
        a.worker > 0 -> "worker"
        a.cf > 0 -> "cf"
        a.tcp > 0 -> "tcp"
        a.h2 > 0 -> "h2"
        else -> vm.dcRoutes.firstOrNull { it.method.isNotEmpty() }?.method ?: ""
    }
    var body: Int? = null
    val title: Int
    val color: Color
    when (vm.runState) {
        RunState.OFF -> { title = R.string.net_sum_off; color = G.textDim }
        RunState.STARTING -> { title = R.string.state_starting; color = G.cyan }
        RunState.STOPPING -> { title = R.string.state_stopping; color = G.amber }
        RunState.ERROR -> { title = R.string.state_error; color = G.danger }
        RunState.ON -> when (method) {
            "ws" -> { title = R.string.net_sum_ws; color = G.mint }
            "worker", "cf" -> { title = R.string.net_cf_title; body = R.string.net_cf_body; color = G.amber }
            "tcp" -> { title = R.string.route_sum_tcp; color = G.amber }
            "h2" -> { title = R.string.route_sum_h2; color = G.amber }
            else -> { title = R.string.net_sum_idle; color = G.textDim }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Dot(color)
        Txt(stringResource(title), 13f, Modifier.weight(1f), G.neutralText, lineHeight = 18f)
    }
    body?.let { Txt(stringResource(it), 12f, Modifier.padding(start = 16.dp), G.textDim, lineHeight = 17f) }
}

@Composable
private fun LinkTile(
    icon: Int, tint: Color, label: String, value: String, sub: String, onClick: () -> Unit, modifier: Modifier,
    action: @Composable ColumnScope.() -> Unit = {},
) {
    GlassCard(
        modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
        padding = PaddingValues(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(14.dp))
            Txt(label, 12f, color = G.textDim, maxLines = 1)
        }
        Heading(value, 21f, Modifier.padding(top = 6.dp))
        Txt(sub, 12f, color = G.textDim, lineHeight = 17f)
        Spacer(Modifier.weight(1f))
        action()
    }
}

@Composable
private fun CheckTile(vm: MainViewModel, onOpen: () -> Unit, modifier: Modifier) {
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
    LinkTile(R.drawable.ic_pulse, tint, stringResource(R.string.sec_check), value, sub, onOpen, modifier) {
        OutlineButton(
            stringResource(if (vm.checkRunning) R.string.check_running else R.string.check_run),
            { vm.runCheck() }, Modifier.padding(top = 8.dp).fillMaxWidth(), height = 40.dp, textSize = 13f,
            enabled = !vm.checkRunning)
    }
}

@Composable
private fun TrafficTile(vm: MainViewModel, onOpen: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val days = remember(vm.totalsVersion) { TrafficStore.days(ctx, 7) }
    val today = days.lastOrNull()?.let { it.wifi + it.mobile } ?: 0L
    val week = days.sumOf { it.wifi + it.mobile }
    LinkTile(
        R.drawable.ic_bars, G.violet, stringResource(R.string.traffic_tile_title), fmtBytes(ctx, today),
        stringResource(R.string.traffic_row_sub, fmtBytes(ctx, week)), onOpen, modifier)
}
