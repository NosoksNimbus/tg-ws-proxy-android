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
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.flowseal.tgwsproxy.BuildConfig
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState

/** Full-screen sub page: back arrow header (system Back does the same), then the page column (8dp below the header). */
@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        DetailHeader(title, onBack)
        TabColumn(bottom = 20.dp) {
            GapH(8.dp)
            content()
        }
    }
}

// ================================= Advanced (Advanced.dc.html) ==============================

@Composable
fun AdvancedScreen(vm: MainViewModel, onBack: () -> Unit, onOpenCheck: () -> Unit = {}) {
    val f = vm.form
    // Text boxes are saved when the page closes; toggles / stepper save at once.
    DisposableEffect(Unit) { onDispose { vm.saveQuiet() } }
    var cfPort by rememberSaveable { mutableStateOf("auto") }
    SubPage(stringResource(R.string.link_advanced), onBack) {
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 14.dp)) {
            GlassSwitchRow(stringResource(R.string.adv_cf_title), f.cfproxy, { f.cfproxy = it; vm.saveQuiet() },
                stringResource(R.string.adv_cf_sub))
            Txt(stringResource(R.string.adv_cf_port), 12f, Modifier.padding(bottom = 6.dp), G.textDim)
            GlassSegmented(
                listOf(
                    "auto" to stringResource(R.string.adv_port_auto),
                    "443" to stringResource(R.string.adv_port_443),
                    "80" to stringResource(R.string.adv_port_80)),
                cfPort, { cfPort = it })
        }

        GapH(12.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            val workers = vm.checkLines.filter { it.name.startsWith("Worker") }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Heading(stringResource(R.string.cf_worker), 15f)
                if (workers.isNotEmpty()) {
                    Txt(stringResource(R.string.adv_live, workers.count { it.ok }), 12f, color = G.okText,
                        weight = FontWeight.SemiBold)
                }
            }
            MonoInput(f.cfWorker, { f.cfWorker = it }, Modifier.padding(top = 8.dp))
            Txt(stringResource(R.string.cf_worker_hint), 12f, Modifier.padding(top = 8.dp), G.textDim, lineHeight = 17f)
            OutlineButton(stringResource(R.string.adv_check_domains), { vm.runCheck(); onOpenCheck() },
                Modifier.padding(top = 10.dp), height = 44.dp)
        }

        GapH(12.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Heading(stringResource(R.string.pool_size), 15f)
            val mobile = f.poolMobile.toIntOrNull()?.coerceIn(1, 16) ?: 8
            val less = stringResource(R.string.pool_less)
            val more = stringResource(R.string.pool_more)
            PoolStepper(
                stringResource(if (f.profiles) R.string.pool_mobile else R.string.pool_ready_title),
                if (f.profiles) null else stringResource(R.string.pool_size_hint),
                mobile, { f.poolMobile = it.toString(); f.poolMobileError = null; vm.saveQuiet() }, less, more,
                Modifier.padding(top = 8.dp))
            val total = vm.poolTotal
            val frac = if (total > 0) vm.poolHits.toFloat() / total else 0f
            BarMeter(frac, 8.dp, G.track, G.mint, Modifier.padding(top = 12.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Txt(if (vm.runState == RunState.ON) stringResource(R.string.pool_ready, mobile, mobile) else "",
                    12f, color = G.textDim)
                Txt(if (total > 0) stringResource(R.string.pool_hits, (vm.poolHits * 100 / total).toInt(), vm.poolHits, total)
                    else stringResource(R.string.pool_hits_none), 12f, color = G.textDim)
            }
            // Per-network profile (not in the concept; same row / stepper style).
            GapH(8.dp)
            GlassSwitchRow(stringResource(R.string.profile_enable), f.profiles, { f.profiles = it; vm.saveQuiet() },
                stringResource(R.string.profile_hint))
            if (f.profiles) {
                val wifi = f.poolWifi.toIntOrNull()?.coerceIn(1, 16) ?: mobile
                PoolStepper(stringResource(R.string.pool_wifi), null, wifi,
                    { f.poolWifi = it.toString(); f.poolWifiError = null; vm.saveQuiet() }, less, more,
                    Modifier.padding(top = 8.dp))
            }
        }

        GapH(12.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Heading(stringResource(R.string.dc_ip), 15f)
            MonoInput(f.dcIp, { f.dcIp = it }, Modifier.padding(top = 8.dp))
            Txt(stringResource(R.string.dc_ip_hint), 12f, Modifier.padding(top = 8.dp), G.textDim, lineHeight = 17f)
        }
    }
}

// ================================= System (System.dc.html) ==================================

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
        ListCard(Modifier.fillMaxWidth()) {
            GlassSwitchRow(stringResource(R.string.keep_awake), f.keepAwake, { f.keepAwake = it; vm.saveQuiet() },
                stringResource(R.string.keep_awake_hint), divider = true, minHeight = 60.dp, subtitleLineHeight = 17f)
            GlassSwitchRow(stringResource(R.string.autostart), f.autostart, { f.autostart = it; vm.saveQuiet() },
                stringResource(R.string.autostart_sub), divider = true, minHeight = 60.dp, subtitleLineHeight = 17f)
            GlassSwitchRow(stringResource(R.string.verbose), f.verbose, { f.verbose = it; vm.saveQuiet() },
                stringResource(R.string.verbose_sub), divider = true, minHeight = 60.dp, subtitleLineHeight = 17f)
            // Not in the concept: the optional quiet self-check, same row style.
            GlassSwitchRow(stringResource(R.string.quiet_check), vm.quietCheck, { vm.setQuietCheck(it) },
                stringResource(R.string.quiet_check_hint), divider = false, minHeight = 60.dp, subtitleLineHeight = 17f)
        }

        GapH(12.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Heading(stringResource(R.string.sys_background), 15f)
            DotLine(
                if (ignoring) G.mint else G.amber,
                stringResource(if (ignoring) R.string.sys_batt_ok else R.string.sys_batt_warn),
                if (ignoring) G.neutralText else G.warnBody, Modifier.padding(top = 10.dp))
            if (!ignoring) {
                WarnButton(stringResource(R.string.battery), { vm.requestIgnoreBattery() },
                    Modifier.padding(top = 10.dp).fillMaxWidth())
            }
            DotLine(
                if (notifOn) G.mint else G.amber,
                stringResource(if (notifOn) R.string.sys_notif_on else R.string.sys_notif_off),
                G.neutralText, Modifier.padding(top = 12.dp))
        }

        GapH(12.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Heading(stringResource(R.string.battery_mode), 15f)
            Txt(stringResource(R.string.battery_mode_hint), 12f, Modifier.padding(top = 2.dp), G.textDim, lineHeight = 17f)
            GlassSegmented(
                listOf(
                    "auto" to stringResource(R.string.battery_mode_auto),
                    "on" to stringResource(R.string.battery_mode_on),
                    "off" to stringResource(R.string.battery_mode_off)),
                vm.batteryMode, { vm.setBatteryMode(it) }, Modifier.padding(top = 10.dp))
            Txt(
                stringResource(when {
                    PowerSave.active -> R.string.sys_battery_now_on
                    vm.batteryMode == "auto" -> R.string.sys_battery_now_off
                    else -> R.string.sys_battery_now_off_manual
                }),
                12f, Modifier.padding(top = 8.dp), G.textDim)
        }

        GapH(12.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Heading(stringResource(R.string.sys_tile_title), 15f)
            Txt(stringResource(R.string.sys_tile_text), 13f, Modifier.padding(top = 4.dp), G.textDim, lineHeight = 19f)
        }

        // Not in the concept: the two maintenance actions, as plain list rows.
        GapH(12.dp)
        ListCard(Modifier.fillMaxWidth()) {
            ListRow(stringResource(R.string.check_history_clear), minHeight = 52.dp, onClick = { vm.clearCheckHistory() })
            ListRow(stringResource(R.string.traffic_reset), divider = false, minHeight = 52.dp, onClick = { vm.resetTraffic() })
        }
    }
}

// ================================= More (More.dc.html) ======================================

@Composable
fun MoreScreen(
    vm: MainViewModel, onBack: () -> Unit, onExport: () -> Unit, onImport: () -> Unit,
    onOpenLog: () -> Unit, onHelp: () -> Unit,
) {
    val f = vm.form
    val ctx = LocalContext.current
    SubPage(stringResource(R.string.tab_more), onBack) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Heading(stringResource(R.string.sec_updates), 15f)
                Txt(stringResource(R.string.upd_now, BuildConfig.VERSION_NAME), 12f, color = G.textDim)
            }
            val info = vm.updInfo
            if (info == null) {
                Txt(vm.updStatus, 12f, Modifier.padding(top = 4.dp), G.textDim)
            } else {
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.padding(top = 10.dp).fillMaxWidth().clip(shape).background(G.infoBg)
                        .border(1.dp, G.infoBorder, shape).padding(1.dp).padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Heading(stringResource(R.string.update_available_short, info.version), 17f,
                            color = G.mono, weight = FontWeight.ExtraBold)
                        if (info.size > 0) {
                            Txt("${Math.round(info.size / 1048576.0)} ${stringResource(R.string.unit_mb)}", 12f,
                                color = G.neutralText)
                        }
                    }
                    if (info.notes.isNotBlank()) {
                        Txt(info.notes.trim(), 13f, Modifier.padding(top = 4.dp), G.neutralText, lineHeight = 19f, maxLines = 4)
                    }
                    if (vm.updProgress >= 0) {
                        BarMeter(vm.updProgress / 100f, 6.dp, G.track, G.cyan, Modifier.padding(top = 10.dp))
                        Txt(stringResource(R.string.upd_downloaded, vm.updProgress), 12f, Modifier.padding(top = 4.dp), G.textDim)
                    }
                    if (vm.updInstallLabel.isNotEmpty()) {
                        AccentButton(vm.updInstallLabel, { vm.downloadAndInstall(info) },
                            Modifier.padding(top = 10.dp).fillMaxWidth(), height = 48.dp, radius = 14.dp, textSize = 15f)
                    }
                }
            }
            ListRow(stringResource(R.string.update_auto), Modifier.padding(top = 6.dp),
                subtitle = stringResource(R.string.update_auto_sub), divider = false, minHeight = 52.dp) {
                GlassToggle(f.autoUpdate, { f.autoUpdate = it; vm.saveQuiet() })
            }
            // Not in the concept: Wi-Fi-only downloads, same row style.
            ListRow(stringResource(R.string.update_wifi_only), divider = false, minHeight = 52.dp) {
                GlassToggle(f.wifiOnly, { f.wifiOnly = it; vm.saveQuiet() })
            }
            OutlineButton(stringResource(R.string.update_check), { vm.checkForUpdates(manual = true) },
                Modifier.fillMaxWidth(), height = 44.dp, enabled = !vm.updBusy)
        }

        GapH(12.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Heading(stringResource(R.string.sec_backup), 15f)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(stringResource(R.string.export_settings), onExport, Modifier.weight(1f))
                SecondaryButton(stringResource(R.string.import_settings), onImport, Modifier.weight(1f))
            }
            Hint(stringResource(R.string.backup_hint), Modifier.padding(top = 8.dp))
        }

        GapH(12.dp)
        ListCard(Modifier.fillMaxWidth(), verticalPadding = 2.dp) {
            ListRow(stringResource(R.string.more_log), subtitle = stringResource(R.string.more_log_sub),
                minHeight = 56.dp, onClick = onOpenLog, trailing = { ChevronIcon() })
            ListRow(stringResource(R.string.more_report), subtitle = stringResource(R.string.more_report_sub),
                minHeight = 56.dp, onClick = { vm.shareReport() }, trailing = { ChevronIcon() })
            ListRow(stringResource(R.string.more_howto), subtitle = stringResource(R.string.more_howto_sub),
                divider = false, minHeight = 56.dp, onClick = onHelp, trailing = { ChevronIcon() })
        }

        Hint(stringResource(R.string.more_footer, BuildConfig.VERSION_NAME, BuildConfig.CORE_VERSION),
            Modifier.fillMaxWidth().padding(top = 14.dp), center = true)
    }
}

// ================================= Log (Log.dc.html) ========================================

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

private val LOG_TIME = Regex("""^\S*\d{1,2}:\d{2}:\d{2}\S*""")
private val LOG_TAG = Regex("""(?<![\p{L}\d])(ws|cf|worker|tcp|h2|warp)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)

/** Concept log line: time #8FA1BC, route tag coloured by severity (ok #6EE7B7, warn #F5C86B, error #FCA5A5), rest #B7C6DD. */
private fun styledLogLine(line: String): AnnotatedString {
    val low = line.lowercase()
    val tagColor = when {
        low.contains("error") || low.contains("panic") || low.contains("reset") || low.contains("сброс") -> G.dangerText
        low.contains("warn") || low.contains("fail") || low.contains("timeout") || low.contains("таймаут") -> G.warnText
        else -> G.okText
    }
    val timeEnd = LOG_TIME.find(line)?.range?.last?.plus(1) ?: 0
    val tag = LOG_TAG.find(line, timeEnd)?.range
    return buildAnnotatedString {
        append(line)
        if (timeEnd > 0) addStyle(SpanStyle(color = G.textDim), 0, timeEnd)
        if (tag != null) addStyle(SpanStyle(color = tagColor), tag.first, tag.last + 1)
    }
}

@Composable
fun LogScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var filter by rememberSaveable { mutableStateOf(0) }
    val keys = LOG_FILTERS[filter].second
    val lines = vm.logText.lines().filter { it.isNotBlank() && lineMatches(it, keys) }
    Column(Modifier.fillMaxSize()) {
        DetailHeader(stringResource(R.string.logs), onBack, trailing = {
            Txt(stringResource(R.string.log_live), 12f, color = G.textDim)
        })
        // Filter chips: padding 8/20/0, gap 8, h36, padding 0 14, radius 12, 13px / 600.
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LOG_FILTERS.forEachIndexed { i, (label, _) ->
                val on = i == filter
                val shape = RoundedCornerShape(12.dp)
                Box(
                    Modifier.height(36.dp).clip(shape)
                        .background(if (on) G.chipBg else Color.Transparent)
                        .then(if (on) Modifier else Modifier.border(1.dp, G.border, shape))
                        .clickable { filter = i }
                        .padding(horizontal = if (on) 14.dp else 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(stringResource(label), 13f, color = if (on) G.chipText else G.textDim,
                        weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        // Log box: margin 12/20, height 560 (shrinks on short screens), #0A101C, border, r16, padding 12, mono 11.5 / 18.
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp).weight(1f)
                .heightIn(max = 560.dp).fillMaxWidth().clip(shape)
                .background(if (Themes.palette.dark) Color(0xFF0A101C) else G.raised)
                .border(1.dp, G.border, shape).padding(1.dp).verticalScroll(rememberScrollState()).padding(12.dp),
        ) {
            if (lines.isEmpty()) {
                Text(
                    stringResource(if (vm.logText.isBlank()) R.string.logs_empty else R.string.log_no_match),
                    color = G.neutralText, fontSize = 11.5.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace)
            } else {
                lines.forEach { l ->
                    Text(styledLogLine(l), color = G.neutralText, fontSize = 11.5.sp, lineHeight = 18.sp,
                        fontFamily = FontFamily.Monospace)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AccentButton(stringResource(R.string.log_share), { vm.shareLog() }, Modifier.weight(1f),
                height = 48.dp, radius = 14.dp, textSize = 14f)
            SecondaryButton(stringResource(R.string.log_copy), { vm.copyLog() }, Modifier.weight(1f))
            SecondaryButton(stringResource(R.string.log_clear), { vm.clearLog() }, Modifier.weight(1f))
        }
        Txt(stringResource(R.string.log_secret_hint), 12f,
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), G.textDim, align = TextAlign.Center)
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
