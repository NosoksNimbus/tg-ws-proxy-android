package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import org.flowseal.tgwsproxy.WarpManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.text.format.DateUtils
import org.flowseal.tgwsproxy.Net
import org.flowseal.tgwsproxy.TrafficStore
import org.flowseal.tgwsproxy.BuildConfig
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import org.flowseal.tgwsproxy.Settings

@Composable
private fun TabColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        content()
        GapH(120.dp)
    }
}

// ================================= Home =====================================================

@Composable
fun HomeScreen(vm: MainViewModel, onOpenMenu: () -> Unit = {}) {
    var showShare by rememberSaveable { mutableStateOf(false) }
    if (showShare) ShareSheet(vm, onDismiss = { showShare = false })
    TabColumn {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), color = G.text, fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            IconSquareButton(R.drawable.ic_more_horiz, stringResource(R.string.menu), onOpenMenu, size = 44.dp)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PowerOrb(vm.runState, onClick = { vm.toggle() })
            GapH(8.dp)
            Text(
                stringResource(when (vm.runState) {
                    RunState.ON -> R.string.state_on
                    RunState.STARTING -> R.string.state_starting
                    RunState.ERROR -> R.string.state_error
                    RunState.OFF -> R.string.state_off
                }),
                color = G.text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Hint(vm.statusHint, Modifier.padding(top = 4.dp).fillMaxWidth(),
                center = true)
            if (vm.runState == RunState.ERROR) {
                Hint(stringResource(R.string.error_hint), Modifier.padding(top = 6.dp).fillMaxWidth(),
                    center = true)
            }
            if (vm.vpnActive) {
                GapH(8.dp)
                Text(
                    stringResource(R.string.vpn_active), color = G.mint, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold)
            }
            GapH(6.dp)
            Text(
                stringResource(R.string.chip_core, BuildConfig.CORE_VERSION),
                color = G.cyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
        GapH(20.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Rate(R.drawable.ic_arrow_down, vm.downRate, G.cyan)
                Rate(R.drawable.ic_arrow_up, vm.upRate, G.violet)
            }
            GapH(10.dp)
            Spark(vm.history, Modifier.fillMaxWidth().height(64.dp))
            GapH(8.dp)
            Hint(vm.diagLine)
        }
        if (vm.runState == RunState.ON) {
            GapH(16.dp)
            RouteCard(vm)
        }
        GapH(16.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton(
                stringResource(R.string.open_in_telegram), { vm.openInTelegram() },
                Modifier.weight(1f).height(52.dp), primary = true)
            IconSquareButton(R.drawable.ic_qr, stringResource(R.string.qr_show), {
                if (vm.prepareShare()) showShare = true
            })
            IconSquareButton(R.drawable.ic_copy, stringResource(R.string.copy_link_desc), { vm.copyLink() })
        }
    }
}

@Composable
private fun routeName(method: String): String = stringResource(when (method) {
    "ws" -> R.string.route_ws
    "worker" -> R.string.route_worker
    "cf" -> R.string.route_cf
    "tcp" -> R.string.route_tcp
    "h2" -> R.string.route_h2
    else -> R.string.route_unknown
})

private fun routeColor(method: String): androidx.compose.ui.graphics.Color = when (method) {
    "ws" -> G.mint
    "h2" -> G.seafoam
    "worker", "cf" -> G.amber
    "tcp" -> G.orange
    else -> G.textDim
}

/** Which upstream path the traffic takes right now, in plain words. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RouteCard(vm: MainViewModel) {
    val a = vm.routesActive
    val methods = listOf("ws" to a.ws, "worker" to a.worker, "cf" to a.cf, "tcp" to a.tcp, "h2" to a.h2)
        .filter { it.second > 0 }
    val summary = when {
        a.ws > 0 -> R.string.route_sum_ws
        a.worker > 0 -> R.string.route_sum_worker
        a.cf > 0 -> R.string.route_sum_cf
        a.tcp > 0 -> R.string.route_sum_tcp
        a.h2 > 0 -> R.string.route_sum_h2
        else -> R.string.route_sum_idle
    }
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.route_title))
        if (methods.isNotEmpty()) {
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                methods.forEach { (m, n) -> GlassChip("${routeName(m)} $n", routeColor(m)) }
            }
            GapH(10.dp)
        }
        Text(stringResource(summary), color = G.text, fontSize = 14.sp)
        val dcs = vm.dcRoutes.filter { it.method.isNotEmpty() }
        if (dcs.isNotEmpty()) {
            GapH(10.dp)
            dcs.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(routeColor(r.method))
                    GapW(8.dp)
                    Text("DC${r.dc}", color = G.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(48.dp))
                    Text(routeName(r.method), color = G.textDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (r.ms >= 0) {
                        Text(stringResource(R.string.check_ms, r.ms), color = G.textDim, fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
private fun Rate(icon: Int, value: String?, tint: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            value ?: stringResource(R.string.speed_idle),
            color = G.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp))
    }
}

// ================================= Network ==================================================

@Composable
fun NetworkScreen(vm: MainViewModel, onOpenWarp: () -> Unit = {}) {
    // 0 = overview, 1 = connectivity check, 2 = traffic
    var detail by rememberSaveable { mutableStateOf(0) }
    BackHandler(enabled = detail != 0) { detail = 0 }
    when (detail) {
        1 -> CheckDetail(vm, onBack = { detail = 0 })
        2 -> TrafficDetail(vm, onBack = { detail = 0 })
        else -> NetworkOverview(vm, onOpenWarp, onOpenCheck = { detail = 1 }, onOpenTraffic = { detail = 2 })
    }
}

@Composable
fun DetailHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val back = stringResource(R.string.back)
    Row(modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(CircleShape)
                .clickable(onClick = onBack)
                .semantics { contentDescription = back },
            contentAlignment = Alignment.Center,
        ) {
            Text("←", color = G.text, fontSize = 24.sp)
        }
        GapW(8.dp)
        Text(title, color = G.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** A tappable list row, at least 64dp tall, with a chevron on the right. */
@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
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

@Composable
private fun NetworkOverview(vm: MainViewModel, onOpenWarp: () -> Unit, onOpenCheck: () -> Unit, onOpenTraffic: () -> Unit) {
    val f = vm.form
    val ctx = LocalContext.current
    val net = remember(vm.runState, vm.routesActive, vm.vpnActive) { Net.current(ctx) }
    val netName = stringResource(when (net) {
        Net.WIFI -> R.string.traffic_wifi
        Net.MOBILE -> R.string.traffic_mobile
        else -> R.string.net_other
    }) + if (vm.vpnActive) " + VPN" else ""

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
    val summary = when (vm.runState) {
        RunState.OFF -> R.string.net_sum_off
        RunState.STARTING -> R.string.state_starting
        RunState.ERROR -> R.string.state_error
        RunState.ON -> when (method) {
            "ws" -> R.string.net_sum_ws
            "worker", "cf" -> R.string.net_sum_cf
            "tcp" -> R.string.route_sum_tcp
            "h2" -> R.string.route_sum_h2
            else -> R.string.net_sum_idle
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
        R.string.traffic_row_sub,
        TrafficStore.format(week.mobDown + week.wifiDown), TrafficStore.format(week.mobUp + week.wifiUp))

    val suggestWarp = remember(vm.checkHistory) {
        val l = vm.checkHistory.lastOrNull()
        l != null && !WarpManager.enabled(ctx) &&
            ((l.ws == null && l.tcp == null) || (l.reachable < 3 && !WarpManager.hasConfig(ctx)))
    }

    TabColumn {
        ScreenTitle(stringResource(R.string.tab_network))

        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(stringResource(R.string.net_summary_title), Modifier.weight(1f))
                GlassChip(netName, G.cyan)
            }
            Text(stringResource(summary), color = G.text, fontSize = 15.sp, lineHeight = 21.sp)
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth(), padding = 10.dp) {
            LinkRow(stringResource(R.string.sec_check), checkSub, onOpenCheck)
            LinkRow(stringResource(R.string.net_row_traffic), trafficSub, onOpenTraffic)
        }

        if (suggestWarp) {
            GapH(16.dp)
            GlassCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.warp_suggest), color = G.text, fontSize = 14.sp,
                        modifier = Modifier.weight(1f))
                    GapW(8.dp)
                    GlassButton(stringResource(R.string.warp_suggest_open), onOpenWarp)
                }
            }
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_profiles))
            GlassField(
                f.poolMobile, { f.poolMobile = it; f.poolMobileError = null },
                stringResource(R.string.pool_mobile), number = true, error = f.poolMobileError)
            GlassSwitchRow(stringResource(R.string.profile_enable), f.profiles, { f.profiles = it })
            if (f.profiles) {
                GlassField(
                    f.poolWifi, { f.poolWifi = it; f.poolWifiError = null },
                    stringResource(R.string.pool_wifi), number = true, error = f.poolWifiError)
            }
            Hint(stringResource(R.string.pool_size_hint), Modifier.padding(top = 4.dp))
            Hint(stringResource(R.string.profile_hint), Modifier.padding(top = 4.dp))
            GapH(10.dp)
            GlassButton(stringResource(R.string.save), { vm.saveForm() }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CheckDetail(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val warpConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.enableWarpAndRecheck()
    }
    TabColumn {
        DetailHeader(stringResource(R.string.sec_check), onBack)

        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_check))
            Hint(stringResource(R.string.check_hint))
            GapH(12.dp)
            GlassButton(
                stringResource(if (vm.checkRunning) R.string.check_running else R.string.check_run),
                { vm.runCheck() }, Modifier.fillMaxWidth(), primary = true, enabled = !vm.checkRunning)
            vm.checkLines.forEach { l ->
                // Long details (e.g. "ip tcp ok (443:y 80:y), handshake: timeout") go under the name;
                // otherwise the name column gets squeezed to nothing and wraps letter by letter.
                val long = l.detail.length > 14
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(if (l.ok) G.mint else G.danger)
                    GapW(10.dp)
                    Column(Modifier.weight(1f)) {
                        Text(l.name, color = G.text, fontSize = 14.sp)
                        if (long) {
                            Text(l.detail, color = G.textDim, fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    if (!long) {
                        GapW(8.dp)
                        Text(l.detail, color = G.textDim, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
            vm.checkVerdict?.let {
                Text(it, color = G.cyan, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            }
            if (vm.checkFiltered && !vm.checkRunning) {
                GapH(10.dp)
                if (WarpManager.hasConfig(ctx)) {
                    GlassButton(stringResource(R.string.check_enable_warp), {
                        val i = WarpManager.vpnPermissionIntent(ctx)
                        if (i != null) warpConsent.launch(i) else vm.enableWarpAndRecheck()
                    }, Modifier.fillMaxWidth(), primary = true)
                } else {
                    Hint(stringResource(R.string.check_warp_no_config))
                }
            }
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.check_history))
            if (vm.checkHistory.isEmpty()) {
                Hint(stringResource(R.string.check_history_empty))
            } else {
                Hint(stringResource(R.string.check_history_graph))
                Spark(vm.checkHistory.map { it.reachable.toFloat() + 0.2f },
                    Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp))
                vm.checkHistory.takeLast(8).reversed().forEach { r -> HistoryRow(r) }
                GapH(10.dp)
                GlassButton(stringResource(R.string.check_history_clear), { vm.clearCheckHistory() },
                    Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TrafficDetail(vm: MainViewModel, onBack: () -> Unit) {
    TabColumn {
        DetailHeader(stringResource(R.string.sec_traffic), onBack)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_traffic))
            val t = vm.totals
            TrafficRow(stringResource(R.string.traffic_today), stringResource(R.string.traffic_mobile), t.todayMobile)
            TrafficRow("", stringResource(R.string.traffic_wifi), t.todayWifi)
            TrafficRow(stringResource(R.string.traffic_month), stringResource(R.string.traffic_mobile), t.monthMobile)
            TrafficRow("", stringResource(R.string.traffic_wifi), t.monthWifi)
            GapH(10.dp)
            GlassButton(stringResource(R.string.traffic_reset), { vm.resetTraffic() }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TrafficRow(period: String, kind: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(period, color = G.textDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(kind, color = G.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = G.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

// ================================= Settings =================================================

@Composable
fun SettingsScreen(vm: MainViewModel) {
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
            GlassField(f.dcIp, { f.dcIp = it }, stringResource(R.string.dc_ip),
                singleLine = false, minLines = 3, mono = true)
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_fallback))
            GlassSwitchRow(stringResource(R.string.cfproxy), f.cfproxy, { f.cfproxy = it })
            GlassField(f.cfWorker, { f.cfWorker = it }, stringResource(R.string.cf_worker),
                singleLine = false, minLines = 2, mono = true)
            Hint(stringResource(R.string.cf_worker_hint), Modifier.padding(top = 4.dp))
            GlassSwitchRow(stringResource(R.string.h2_media), f.h2Media, { f.h2Media = it })
            Hint(stringResource(R.string.h2_media_hint), Modifier.padding(top = 4.dp))
            GlassSwitchRow(stringResource(R.string.tls_fragment), f.tlsFragment, { f.tlsFragment = it })
            Hint(stringResource(R.string.tls_fragment_hint), Modifier.padding(top = 4.dp))
            GlassField(f.fakeTls, { f.fakeTls = it }, stringResource(R.string.fake_tls),
                singleLine = true, mono = true)
            Hint(stringResource(R.string.fake_tls_hint), Modifier.padding(top = 4.dp))
        }


        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_system))
            GlassSwitchRow(stringResource(R.string.keep_awake), f.keepAwake, { f.keepAwake = it },
                stringResource(R.string.keep_awake_hint))
            GlassSwitchRow(stringResource(R.string.autostart), f.autostart, { f.autostart = it })
            GlassSwitchRow(stringResource(R.string.verbose), f.verbose, { f.verbose = it })
            GapH(8.dp)
            Text(stringResource(R.string.battery_mode), color = G.text, fontSize = 15.5.sp)
            Hint(stringResource(R.string.battery_mode_hint), Modifier.padding(top = 2.dp, bottom = 8.dp))
            GlassSegmented(
                listOf(
                    "auto" to stringResource(R.string.battery_mode_auto),
                    "on" to stringResource(R.string.battery_mode_on),
                    "off" to stringResource(R.string.battery_mode_off)),
                vm.batteryMode, { vm.setBatteryMode(it) })
            GapH(8.dp)
            GlassButton(stringResource(R.string.battery), { vm.requestIgnoreBattery() },
                Modifier.fillMaxWidth())
        }

        GapH(16.dp)
        GlassButton(stringResource(R.string.save), { vm.saveForm() },
            Modifier.fillMaxWidth(), primary = true)
    }
}

// ================================= More =====================================================

@Composable
fun MoreScreen(vm: MainViewModel, onExport: () -> Unit, onImport: () -> Unit, onHelp: () -> Unit = {}) {
    val f = vm.form
    TabColumn {

        GlassButton(stringResource(R.string.help_button), onHelp, Modifier.fillMaxWidth())
        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_updates))
            Text(vm.updVersionLine, color = G.text, fontSize = 14.sp)
            Text(vm.updStatus, color = G.textDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            GapH(10.dp)
            val info = vm.updInfo
            if (info != null && vm.updInstallLabel.isNotEmpty()) {
                GlassButton(vm.updInstallLabel, { vm.downloadAndInstall(info) },
                    Modifier.fillMaxWidth(), primary = true, enabled = !vm.updBusy)
                GapH(8.dp)
            }
            GlassButton(stringResource(R.string.update_check), { vm.checkForUpdates(manual = true) },
                Modifier.fillMaxWidth(), enabled = !vm.updBusy)
            GlassSwitchRow(stringResource(R.string.update_auto), f.autoUpdate,
                { f.autoUpdate = it; vm.saveQuiet() })
            GlassSwitchRow(stringResource(R.string.update_wifi_only), f.wifiOnly,
                { f.wifiOnly = it; vm.saveQuiet() })
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sec_backup))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassButton(stringResource(R.string.export_settings), onExport, Modifier.weight(1f))
                GlassButton(stringResource(R.string.import_settings), onImport, Modifier.weight(1f))
            }
            Hint(stringResource(R.string.backup_hint), Modifier.padding(top = 8.dp))
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.logs))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassButton(stringResource(R.string.logs_copy), { vm.copyLog() }, Modifier.weight(1f))
                GlassButton(stringResource(R.string.logs_share), { vm.shareLog() }, Modifier.weight(1f))
            }
            GapH(10.dp)
            Text(
                vm.logText.ifEmpty { stringResource(R.string.logs_empty) },
                color = G.textDim, fontSize = 11.sp, lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun HistoryRow(r: org.flowseal.tgwsproxy.CheckRun) {
    val fmt = remember { java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()) }
    val net = stringResource(when (r.net) {
        "WIFI" -> R.string.traffic_wifi
        "MOBILE" -> R.string.traffic_mobile
        else -> R.string.net_other
    })
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(fmt.format(java.util.Date(r.time)), color = G.textDim, fontSize = 12.sp,
                modifier = Modifier.weight(1f))
            Text(net + if (r.vpn) " + VPN" else "", color = G.textDim, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Route("WS", r.ws)
            Route("CF", r.cf)
            Route("TCP", r.tcp)
        }
    }
}

@Composable
private fun Route(name: String, ms: Int?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(if (ms != null) G.mint else G.danger)
        GapW(6.dp)
        Text(if (ms != null) "$name ${ms}ms" else name, color = G.text, fontSize = 13.sp)
    }
}
