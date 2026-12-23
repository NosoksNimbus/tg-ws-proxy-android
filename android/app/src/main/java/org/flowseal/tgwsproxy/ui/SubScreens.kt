package org.flowseal.tgwsproxy.ui

import android.content.Context
import android.os.PowerManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.flowseal.tgwsproxy.BuildConfig
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.R

/** Full-screen sub page: back arrow header (system Back does the same) and a scrolling body. */
@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        DetailHeader(title, onBack)
        TabColumn(content = content)
    }
}

// ================================= Advanced =================================================

@Composable
fun AdvancedScreen(vm: MainViewModel, onBack: () -> Unit) {
    val f = vm.form
    SubPage(stringResource(R.string.link_advanced), onBack) {
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.cf_worker))
            GlassField(f.cfWorker, { f.cfWorker = it }, stringResource(R.string.cf_worker),
                singleLine = false, minLines = 2, mono = true)
            Hint(stringResource(R.string.cf_worker_hint), Modifier.padding(top = 4.dp))
        }
        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.dc_ip))
            GlassField(f.dcIp, { f.dcIp = it }, stringResource(R.string.dc_ip),
                singleLine = false, minLines = 3, mono = true)
        }
        GapH(16.dp)
        GlassButton(stringResource(R.string.save), { vm.saveForm() }, Modifier.fillMaxWidth(), primary = true)
    }
}

// ================================= System ===================================================

internal fun batteryOptimizationIgnored(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false

@Composable
fun SystemScreen(vm: MainViewModel, onBack: () -> Unit) {
    val f = vm.form
    val ctx = LocalContext.current
    var ignoring by remember { mutableStateOf(batteryOptimizationIgnored(ctx)) }
    var notifOn by remember { mutableStateOf(NotificationManagerCompat.from(ctx).areNotificationsEnabled()) }
    // Re-read both when the user comes back from the system settings.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                ignoring = batteryOptimizationIgnored(ctx)
                notifOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    SubPage(stringResource(R.string.link_system), onBack) {
        GlassCard(Modifier.fillMaxWidth()) {
            GlassSwitchRow(stringResource(R.string.keep_awake), f.keepAwake, { f.keepAwake = it },
                stringResource(R.string.keep_awake_hint))
            GlassSwitchRow(stringResource(R.string.autostart), f.autostart, { f.autostart = it })
            GlassSwitchRow(stringResource(R.string.verbose), f.verbose, { f.verbose = it })
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sys_background))
            StatusLine(
                if (ignoring) G.mint else G.amber,
                stringResource(if (ignoring) R.string.sys_batt_ok else R.string.sys_batt_warn))
            GapH(10.dp)
            GlassButton(stringResource(R.string.battery), { vm.requestIgnoreBattery() },
                Modifier.fillMaxWidth(), enabled = !ignoring)
            GapH(10.dp)
            StatusLine(
                if (notifOn) G.mint else G.amber,
                stringResource(if (notifOn) R.string.sys_notif_on else R.string.sys_notif_off))
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.battery_mode))
            Hint(stringResource(R.string.battery_mode_hint), Modifier.padding(bottom = 8.dp))
            GlassSegmented(
                listOf(
                    "auto" to stringResource(R.string.battery_mode_auto),
                    "on" to stringResource(R.string.battery_mode_on),
                    "off" to stringResource(R.string.battery_mode_off)),
                vm.batteryMode, { vm.setBatteryMode(it) })
            Hint(
                stringResource(if (PowerSave.active) R.string.sys_battery_now_on else R.string.sys_battery_now_off),
                Modifier.padding(top = 8.dp))
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            GlassSwitchRow(stringResource(R.string.quiet_check), vm.quietCheck, { vm.setQuietCheck(it) },
                stringResource(R.string.quiet_check_hint))
        }

        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.sys_tile_title))
            Hint(stringResource(R.string.sys_tile_text))
        }

        GapH(16.dp)
        GlassButton(stringResource(R.string.save), { vm.saveForm() }, Modifier.fillMaxWidth(), primary = true)
    }
}

@Composable
private fun StatusLine(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        GapW(10.dp)
        Text(text, color = G.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

// ================================= More =====================================================

@Composable
fun MoreScreen(
    vm: MainViewModel, onBack: () -> Unit, onExport: () -> Unit, onImport: () -> Unit,
    onOpenLog: () -> Unit, onHelp: () -> Unit,
) {
    val f = vm.form
    SubPage(stringResource(R.string.tab_more), onBack) {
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
        GlassCard(Modifier.fillMaxWidth(), padding = 10.dp) {
            LinkRow(stringResource(R.string.more_log), stringResource(R.string.more_log_sub), onOpenLog)
            LinkRow(stringResource(R.string.more_report), stringResource(R.string.more_report_sub),
                { vm.shareReport() })
            LinkRow(stringResource(R.string.more_howto), stringResource(R.string.more_howto_sub), onHelp)
        }

        GapH(16.dp)
        Hint(stringResource(R.string.more_footer, BuildConfig.VERSION_NAME, BuildConfig.CORE_VERSION),
            Modifier.fillMaxWidth(), center = true)
    }
}

// ================================= Log ======================================================

private val LOG_FILTERS = listOf(
    R.string.log_all to emptyList<String>(),
    R.string.log_errors to listOf("error", "warn", "fail", "timeout", "panic", "ошибк"),
    R.string.log_routes to listOf("route", "->", "worker", "cf ", "tcp", "h2", "ws "),
    R.string.log_warp to listOf("warp"),
)

private fun lineMatches(line: String, keys: List<String>): Boolean {
    if (keys.isEmpty()) return true
    val l = line.lowercase()
    return keys.any { l.contains(it) }
}

@Composable
fun LogScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var filter by rememberSaveable { mutableStateOf(0) }
    val keys = LOG_FILTERS[filter].second
    val lines = vm.logText.lines().filter { it.isNotBlank() && lineMatches(it, keys) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DetailHeader(stringResource(R.string.logs), onBack, Modifier.weight(1f))
            Dot(G.mint)
            GapW(6.dp)
            Text(stringResource(R.string.log_live), color = G.textDim, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LOG_FILTERS.forEachIndexed { i, (label, _) ->
                val on = i == filter
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier.weight(1f).heightIn(min = 40.dp).clip(shape)
                        .background(if (on) G.chipBg else G.raised)
                        .border(1.dp, if (on) G.chipBg else G.border, shape)
                        .clickable { filter = i },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(label), color = if (on) G.chipText else G.textDim, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        GapH(12.dp)
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier.weight(1f).fillMaxWidth().clip(shape).background(G.surface)
                .border(1.dp, G.border, shape).verticalScroll(rememberScrollState()).padding(12.dp),
        ) {
            if (lines.isEmpty()) {
                Text(
                    stringResource(if (vm.logText.isBlank()) R.string.logs_empty else R.string.log_no_match),
                    color = G.textDim, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            } else {
                lines.forEach { l ->
                    val low = l.lowercase()
                    val c = when {
                        low.contains("error") || low.contains("panic") -> G.danger
                        low.contains("warn") || low.contains("fail") || low.contains("timeout") -> G.amber
                        else -> G.textDim
                    }
                    Text(l, color = c, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(bottom = 3.dp))
                }
            }
        }
        GapH(12.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(stringResource(R.string.log_share), { vm.shareLog() }, Modifier.weight(1f), primary = true)
            GlassButton(stringResource(R.string.log_copy), { vm.copyLog() }, Modifier.weight(1f))
            GlassButton(stringResource(R.string.log_clear), { vm.clearLog() }, Modifier.weight(1f))
        }
        Hint(stringResource(R.string.log_secret_hint), Modifier.fillMaxWidth().padding(vertical = 10.dp), center = true)
    }
}

// ================================= WARP states ==============================================

/** WarpStates.dc.html: static list of the seven states as drawn in the concept. */
@Composable
fun WarpStatesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val rows = listOf(
        Triple(G.textDim, R.string.warp_x_off_t, R.string.warp_x_off_d),
        Triple(G.amber, R.string.warp_x_wait_t, R.string.warp_x_wait_d),
        Triple(G.cyan, R.string.warp_x_conn_t, R.string.warp_x_conn_d),
        Triple(G.mint, R.string.warp_x_up_t, R.string.warp_x_up_d),
        Triple(G.violet, R.string.warp_x_pause_t, R.string.warp_x_pause_d),
        Triple(G.danger, R.string.warp_x_err_t, R.string.warp_x_err_d),
        Triple(G.amber, R.string.warp_x_none_t, R.string.warp_x_none_d),
    )
    Column(Modifier.fillMaxSize()) {
        DetailHeader(stringResource(R.string.warp_states_title), onBack, titleSize = 20f)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { (color, title, text) ->
                    GlassCard(Modifier.fillMaxWidth(), 18.dp, PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.padding(top = 5.dp).size(12.dp).clip(CircleShape).background(color))
                            Column(Modifier.weight(1f)) {
                                Txt(stringResource(title), 14f, color = color, weight = FontWeight.SemiBold)
                                Txt(stringResource(text), 12f, Modifier.padding(top = 2.dp), G.textDim, lineHeight = 17f)
                            }
                        }
                    }
                }
            }
            Hint(stringResource(R.string.warp_x_foot), Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp))
        }
    }
}
