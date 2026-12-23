package org.flowseal.tgwsproxy.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.flowseal.tgwsproxy.CheckRun
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.Net
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import org.flowseal.tgwsproxy.Settings
import org.flowseal.tgwsproxy.TrafficStore
import org.flowseal.tgwsproxy.WarpManager

@Composable
internal fun TabColumn(bottom: Dp = 120.dp, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        content()
        GapH(bottom)
    }
}

/** Bytes as in the concept: one decimal, locale decimal separator, unit GB / MB / KB / B. */
internal fun fmtBytes(ctx: Context, b: Long): String {
    val loc = java.util.Locale.getDefault()
    return when {
        b >= 1L shl 30 -> String.format(loc, "%.1f %s", b / 1073741824.0, ctx.getString(R.string.unit_gb))
        b >= 1L shl 20 -> String.format(loc, "%.1f %s", b / 1048576.0, ctx.getString(R.string.unit_mb))
        b >= 1L shl 10 -> String.format(loc, "%.0f %s", b / 1024.0, ctx.getString(R.string.unit_kb))
        else -> "$b ${ctx.getString(R.string.unit_b)}"
    }
}

/**
 * Detail page header: h56, padding 16/20/0/12, gap 8; back button 44x44 r14 (icon 22, stroke 2.2),
 * title Manrope 800 [titleSize] (22 default, 20 on WARP pages) flex 1, optional [trailing].
 */
@Composable
fun DetailHeader(
    title: String, onBack: () -> Unit, modifier: Modifier = Modifier,
    titleSize: Float = 22f, trailing: (@Composable () -> Unit)? = null,
) {
    val back = stringResource(R.string.back)
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(start = 12.dp, end = 20.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.requiredSize(44.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack)
                .semantics { contentDescription = back },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_back), null, tint = G.text, modifier = Modifier.size(22.dp))
        }
        Heading(title, titleSize, Modifier.weight(1f), weight = FontWeight.ExtraBold)
        if (trailing != null) trailing()
    }
}

/** 40x40 r12 raised tile with a 20dp icon (Network link rows). */
@Composable
private fun IconTile(icon: Int, tint: Color) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(G.raised), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** A tappable list row, at least 64dp tall, with a chevron on the right. */
@Composable
internal fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = G.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = G.textDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        GapW(8.dp)
        Text("›", color = G.textDim, fontSize = 26.sp)
    }
}


// ================================= Network ==================================================

@Composable
fun NetworkScreen(vm: MainViewModel, onOpenWarp: () -> Unit, onOpenCheck: () -> Unit, onOpenTraffic: () -> Unit) {
    val ctx = LocalContext.current
    val net = remember(vm.runState, vm.routesActive, vm.vpnActive) { Net.current(ctx) }
    val netName = stringResource(when (net) {
        Net.WIFI -> R.string.traffic_wifi
        Net.MOBILE -> R.string.traffic_mobile
        else -> R.string.net_other
    }) + if (vm.vpnActive) " + VPN" else ""
    val badgeBg = when (net) { Net.WIFI -> G.wifiBg; Net.MOBILE -> G.mobBg; else -> G.raised }
    val badgeFg = when (net) { Net.WIFI -> G.wifiFg; Net.MOBILE -> G.mobFg; else -> G.textDim }

    // Current route, in plain words: live counters first, then the last known per-DC route.
    val a = vm.routesActive
    val method = when {
        a.ws > 0 -> "ws"
        a.worker > 0 -> "worker"
        a.cf > 0 -> "cf"
        a.tcp > 0 -> "tcp"
        a.h2 > 0 -> "h2"
        else -> vm.dcRoutes.firstOrNull { it.method.isNotEmpty() }?.method ?: ""
    }
    val title: String
    var body: String? = null
    val tone: NoticeTone
    when (vm.runState) {
        RunState.OFF -> { title = stringResource(R.string.net_sum_off); tone = NoticeTone.NEUTRAL }
        RunState.STARTING -> { title = stringResource(R.string.state_starting); tone = NoticeTone.NEUTRAL }
        RunState.ERROR -> { title = stringResource(R.string.state_error); tone = NoticeTone.WARN }
        RunState.ON -> when (method) {
            "ws" -> { title = stringResource(R.string.net_sum_ws); tone = NoticeTone.OK }
            "worker", "cf" -> {
                title = stringResource(R.string.net_cf_title); body = stringResource(R.string.net_cf_body)
                tone = NoticeTone.WARN
            }
            "tcp" -> { title = stringResource(R.string.route_sum_tcp); tone = NoticeTone.WARN }
            "h2" -> { title = stringResource(R.string.route_sum_h2); tone = NoticeTone.WARN }
            else -> { title = stringResource(R.string.net_sum_idle); tone = NoticeTone.NEUTRAL }
        }
    }

    val last = vm.checkHistory.lastOrNull()
    val checkSub = if (last == null) stringResource(R.string.check_row_never) else {
        val fmt = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
        val fmtDay = remember { java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()) }
        val whenText = if (DateUtils.isToday(last.time)) {
            stringResource(R.string.check_row_today, fmt.format(java.util.Date(last.time)))
        } else {
            fmtDay.format(java.util.Date(last.time))
        }
        stringResource(R.string.check_row_sub, last.reachable, 3, whenText)
    }
    val week = remember(vm.totals) { TrafficStore.week(ctx) }
    val trafficSub = stringResource(
        R.string.traffic_row_sub, fmtBytes(ctx, week.mobDown + week.mobUp + week.wifiDown + week.wifiUp))

    val suggestWarp = remember(vm.checkHistory) {
        val l = vm.checkHistory.lastOrNull()
        l != null && !WarpManager.enabled(ctx) &&
            ((l.ws == null && l.tcp == null) || (l.reachable < 3 && !WarpManager.hasConfig(ctx)))
    }

    TabColumn {
        ScreenHeader(stringResource(R.string.tab_network), trailing = { TagBadge(netName, badgeBg, badgeFg) })

        GapH(12.dp)
        NoticeCard(title, body, tone, Modifier.fillMaxWidth())

        GapH(12.dp)
        ListCard(Modifier.fillMaxWidth(), verticalPadding = 2.dp) {
            ListRow(
                stringResource(R.string.sec_check), subtitle = checkSub, minHeight = 64.dp, onClick = onOpenCheck,
                leading = { IconTile(R.drawable.ic_pulse, G.chipText) }, trailing = { ChevronIcon() })
            ListRow(
                stringResource(R.string.net_row_traffic), subtitle = trafficSub, divider = false, minHeight = 64.dp,
                onClick = onOpenTraffic,
                leading = { IconTile(R.drawable.ic_bars, G.violet) }, trailing = { ChevronIcon() })
        }

        if (suggestWarp) {
            GapH(12.dp)
            InfoCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Heading(stringResource(R.string.warp_suggest), 15f, color = G.mono)
                        Txt(stringResource(R.string.warp_suggest_body), 12f, Modifier.padding(top = 2.dp),
                            G.neutralText, lineHeight = 17f)
                    }
                    AccentButton(
                        stringResource(R.string.warp_suggest_open), onOpenWarp,
                        height = 44.dp, textSize = 14f, horizontalPadding = 16.dp)
                }
            }
        }
    }
}

// ================================= Check ====================================================

private fun routeSub(name: String): Int? = when {
    name.startsWith("WS") -> R.string.check_sub_ws
    name.startsWith("CF") || name.startsWith("Worker") -> R.string.check_sub_cf
    name.startsWith("TCP") -> R.string.check_sub_tcp
    name.startsWith("NET") -> R.string.check_sub_net
    else -> null
}

@Composable
fun CheckScreen(vm: MainViewModel, onBack: () -> Unit, onOpenWarp: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    val lines = vm.checkLines
    val ws = lines.any { it.ok && it.name.startsWith("WS") }
    val cf = lines.any { it.ok && (it.name.startsWith("CF") || it.name.startsWith("Worker")) }
    val tcp = lines.any { it.ok && it.name.startsWith("TCP") }
    val net = lines.any { it.ok && it.name.startsWith("NET") }
    val verdict = vm.checkVerdict
    val showWarp = lines.isNotEmpty() && !ws && !vm.checkRunning && !WarpManager.enabled(ctx)

    Column(Modifier.fillMaxSize()) {
        DetailHeader(stringResource(R.string.sec_check), onBack, trailing = {
            OutlineButton(
                stringResource(if (vm.checkRunning) R.string.check_running else R.string.check_again),
                { vm.runCheck() }, height = 40.dp, textSize = 13f, hPad = 15.dp, fill = G.surface,
                enabled = !vm.checkRunning)
        })
        TabColumn(bottom = 20.dp) {
            GapH(12.dp)
            if (lines.isNotEmpty()) {
                when {
                    ws -> NoticeCard(stringResource(R.string.check_t_ws), verdict, NoticeTone.OK, Modifier.fillMaxWidth())
                    cf -> NoticeCard(stringResource(R.string.check_t_cf), stringResource(R.string.check_b_cf),
                        NoticeTone.WARN, Modifier.fillMaxWidth())
                    tcp -> NoticeCard(stringResource(R.string.check_t_tcp), verdict, NoticeTone.WARN, Modifier.fillMaxWidth())
                    net -> NoticeCard(stringResource(R.string.check_t_filtered), verdict, NoticeTone.WARN, Modifier.fillMaxWidth())
                    else -> NoticeCard(stringResource(R.string.check_t_none), verdict, NoticeTone.WARN, Modifier.fillMaxWidth())
                }
                GapH(12.dp)
                ListCard(Modifier.fillMaxWidth(), verticalPadding = 6.dp) {
                    lines.forEachIndexed { i, l ->
                        val isTcp = l.name.startsWith("TCP")
                        val sub = if (!l.ok) l.detail else routeSub(l.name)?.let { stringResource(it) }
                        val (tile, icon, tint, valueColor) = when {
                            !l.ok -> RouteStyle(G.redBg, R.drawable.ic_cross_3, G.danger, G.dangerText)
                            isTcp -> RouteStyle(G.warnBg, R.drawable.ic_alert_3, G.amber, G.warnText)
                            else -> RouteStyle(G.okBg, R.drawable.ic_check_3, G.mint, G.okText)
                        }
                        ListRow(
                            l.name, subtitle = sub, divider = i != lines.lastIndex, minHeight = 0.dp,
                            verticalPadding = 11.dp,
                            leading = {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(tile), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(14.dp))
                                }
                            },
                            trailing = {
                                Txt(if (l.ok) l.detail else stringResource(R.string.check_closed), 13f,
                                    color = valueColor, weight = FontWeight.SemiBold)
                            })
                    }
                }
                if (showWarp) {
                    GapH(12.dp)
                    InfoCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painterResource(R.drawable.ic_shield_22), null, tint = G.mono, modifier = Modifier.size(18.dp))
                            Heading(stringResource(R.string.check_warp_title), 15f, color = G.mono)
                        }
                        Txt(stringResource(R.string.check_warp_body), 13f, Modifier.padding(top = 6.dp),
                            G.neutralText, lineHeight = 19f)
                        AccentButton(
                            stringResource(R.string.check_warp_open), onOpenWarp,
                            Modifier.padding(top = 12.dp).fillMaxWidth(), height = 48.dp)
                    }
                }
            } else if (verdict != null) {
                NoticeCard(stringResource(R.string.check_t_failed), verdict, NoticeTone.WARN, Modifier.fillMaxWidth())
            } else {
                Hint(stringResource(R.string.check_hint))
            }
        }
    }
}

private data class RouteStyle(val tile: Color, val icon: Int, val tint: Color, val value: Color)

// ================================= Traffic ==================================================

@Composable
fun TrafficScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    var range by rememberSaveable { mutableStateOf("7") }
    val days = remember(vm.totals) { TrafficStore.days(ctx, 30) }
    val sel = days.takeLast(range.toInt())
    val wifi = sel.sumOf { it.wifi }
    val mob = sel.sumOf { it.mobile }
    val week = days.takeLast(7)
    val dayFmt = remember { java.text.SimpleDateFormat("EE", java.util.Locale.getDefault()) }
    val chartDesc = stringResource(R.string.traffic_chart_desc)

    Column(Modifier.fillMaxSize()) {
        DetailHeader(stringResource(R.string.traffic_screen_title), onBack)
        TabColumn(bottom = 20.dp) {
            GapH(8.dp)
            GlassCard(Modifier.fillMaxWidth()) {
                GlassSegmented(
                    listOf("1" to stringResource(R.string.traffic_today), "7" to stringResource(R.string.range_7d),
                        "30" to stringResource(R.string.range_30d)),
                    range, { range = it })
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Dot(G.cyan)
                            Txt(stringResource(R.string.traffic_wifi), 12f, color = G.textDim)
                        }
                        Heading(fmtBytes(ctx, wifi), 22f, weight = FontWeight.ExtraBold)
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Dot(G.violet)
                            Txt(stringResource(R.string.traffic_mobile_net), 12f, color = G.textDim)
                        }
                        Heading(fmtBytes(ctx, mob), 22f, weight = FontWeight.ExtraBold)
                    }
                }
                Row(Modifier.padding(top = 10.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                    val total = wifi + mob
                    if (total <= 0L) {
                        Box(Modifier.weight(1f).fillMaxSize().background(G.track))
                    } else {
                        if (wifi > 0L) Box(Modifier.weight(wifi.toFloat()).fillMaxSize().background(G.cyan))
                        if (mob > 0L) Box(Modifier.weight(mob.toFloat()).fillMaxSize().background(G.violet))
                    }
                }
                GapH(14.dp)
                val blue = G.cyan
                val violet = G.violet
                Canvas(Modifier.fillMaxWidth().height(84.dp).semantics { contentDescription = chartDesc }) {
                    // viewBox 0 0 320 84, preserveAspectRatio none; bars 30 wide every 45 from x=8, baseline y=76.
                    val sx = size.width / 320f
                    val sy = size.height / 84f
                    val maxTotal = week.maxOfOrNull { it.wifi + it.mobile } ?: 0L
                    if (maxTotal > 0L) {
                        val k = 68f / maxTotal
                        week.forEachIndexed { i, d ->
                            val x = 8f + 45f * i
                            val hb = d.wifi * k
                            val hv = d.mobile * k
                            if (hb > 0f) {
                                val rx = minOf(6f, hb / 2f)
                                drawRoundRect(blue, Offset(x * sx, (76f - hb) * sy), Size(30f * sx, hb * sy),
                                    CornerRadius(rx * sx, rx * sy))
                            }
                            if (hv > 0f) {
                                val rx = minOf(4f, hv / 2f)
                                drawRoundRect(violet, Offset(x * sx, (76f - hb - hv) * sy), Size(30f * sx, hv * sy),
                                    CornerRadius(rx * sx, rx * sy))
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    week.forEach { d ->
                        Txt(dayFmt.format(java.util.Date(d.time)).replaceFirstChar { it.uppercase() }, 11f, color = G.textDim)
                    }
                }
            }

            GapH(12.dp)
            GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Heading(stringResource(R.string.check_history), 15f)
                    Txt(stringResource(R.string.hist_last), 12f, color = G.textDim)
                }
                val hist = vm.checkHistory.reversed()
                if (hist.isEmpty()) {
                    Hint(stringResource(R.string.check_history_empty), Modifier.padding(vertical = 10.dp))
                } else {
                    hist.forEachIndexed { i, r -> HistoryItem(r, divider = i != hist.lastIndex) }
                }
            }
        }
    }
}

@Composable
private fun HistoryItem(r: CheckRun, divider: Boolean) {
    val timeFmt = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
    val dayFmt = remember { java.text.SimpleDateFormat("dd.MM, HH:mm", java.util.Locale.getDefault()) }
    val d = java.util.Date(r.time)
    val title = when {
        DateUtils.isToday(r.time) -> stringResource(R.string.hist_today, timeFmt.format(d))
        DateUtils.isToday(r.time + DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.hist_yesterday, timeFmt.format(d))
        else -> dayFmt.format(d)
    }
    val best = listOf(
        R.string.hist_r_ws to r.ws, R.string.hist_r_cf to r.cf, R.string.hist_r_tcp to r.tcp,
    ).filter { it.second != null }.minByOrNull { it.second!! }
    val sub = if (best == null) stringResource(R.string.hist_none)
    else stringResource(R.string.hist_sub, r.reachable, 3, stringResource(best.first), best.second!!)
    val dot = when (r.reachable) { 3 -> G.mint; 0 -> G.danger; else -> G.amber }
    val (badgeText, bg, fg) = when (r.net) {
        "WIFI" -> Triple(stringResource(R.string.traffic_wifi), G.wifiBg, G.wifiFg)
        "MOBILE" -> Triple(stringResource(R.string.traffic_mobile), G.mobBg, G.mobFg)
        else -> Triple(stringResource(R.string.net_other), G.raised, G.textDim)
    }
    ListRow(
        title, subtitle = sub, divider = divider, minHeight = 0.dp, verticalPadding = 10.dp,
        leading = { Box(Modifier.size(10.dp).clip(CircleShape).background(dot)) },
        trailing = {
            TagBadge(badgeText + if (r.vpn) " + VPN" else "", bg, fg, size = 11f, h = 8.dp, v = 3.dp, radius = 8.dp)
        })
}

// ================================= Settings =================================================

@Composable
fun SettingsScreen(vm: MainViewModel, onOpenAdvanced: () -> Unit = {}, onOpenSystem: () -> Unit = {}) {
    val f = vm.form
    TabColumn {
        ScreenTitle(stringResource(R.string.tab_settings))

        val ctx = androidx.compose.ui.platform.LocalContext.current
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.theme_title))
            val themes = listOf(
                AppTheme.GLASS to R.string.theme_glass, AppTheme.GTA to R.string.theme_gta,
                AppTheme.AMOLED to R.string.theme_amoled, AppTheme.LIGHT to R.string.theme_light)
            themes.chunked(2).forEachIndexed { i, rowItems ->
                if (i > 0) GapH(10.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowItems.forEach { (t, label) ->
                        GlassButton(stringResource(label),
                            { Themes.current = t; Settings.setTheme(ctx, t.key) },
                            Modifier.weight(1f), primary = Themes.current == t)
                    }
                }
            }
        }
        GapH(16.dp)

        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_connection))
            GlassField(f.port, { f.port = it; f.portError = null },
                stringResource(R.string.port), number = true, error = f.portError)
            GlassField(f.secret, { f.secret = it; f.secretError = null },
                stringResource(R.string.secret), error = f.secretError, mono = true)
            GlassButton(stringResource(R.string.secret_new), { vm.newSecret() },
                Modifier.padding(top = 6.dp))
            GapH(8.dp)
            GlassField(f.fakeTls, { f.fakeTls = it }, stringResource(R.string.fake_tls),
                singleLine = true, mono = true)
            Hint(stringResource(R.string.fake_tls_hint), Modifier.padding(top = 4.dp))
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_bypass))
            GlassSwitchRow(stringResource(R.string.cfproxy), f.cfproxy, { f.cfproxy = it })
            GlassSwitchRow(stringResource(R.string.h2_media), f.h2Media, { f.h2Media = it })
            Hint(stringResource(R.string.h2_media_hint), Modifier.padding(top = 2.dp))
            GlassSwitchRow(stringResource(R.string.tls_fragment), f.tlsFragment, { f.tlsFragment = it })
            Hint(stringResource(R.string.tls_fragment_hint), Modifier.padding(top = 2.dp))
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth(), padding = 10.dp) {
            LinkRow(stringResource(R.string.link_advanced), stringResource(R.string.link_advanced_sub), onOpenAdvanced)
            LinkRow(stringResource(R.string.link_system), stringResource(R.string.link_system_sub), onOpenSystem)
        }

        GapH(16.dp)
        GlassButton(stringResource(R.string.save), { vm.saveForm() },
            Modifier.fillMaxWidth(), primary = true)
    }
}

