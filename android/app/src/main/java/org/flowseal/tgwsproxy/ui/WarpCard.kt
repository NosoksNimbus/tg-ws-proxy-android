package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.lazy.LazyListState
import org.flowseal.tgwsproxy.Net
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.WarpAuto
import org.flowseal.tgwsproxy.WarpManager

// ============================ status summary ==============================================

private class StatusScheme(
    val fill: Color, val border: Color, val circle: Color, val icon: Color, val title: Color, val body: Color,
)

/**
 * Status hero in the Warp.dc.html state colours: radius 24, centred 64dp circle, title Manrope 800 22/28,
 * sub 13/18; UP adds three tiles (r12, #0B1F19, padding 7/10, label 11, value 14/600); then the main
 * on/off button. Polls tunnel statistics every 2 s while composed.
 */
@Composable
fun WarpHeroCard(on: Boolean, proxyOn: Boolean, suggest: Boolean, onToggle: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val st = WarpManager.status
    var stats by remember { mutableStateOf<WarpManager.Stats?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        WarpManager.refresh(ctx)
    }

    // Cancelled automatically when the tab leaves composition.
    LaunchedEffect(st) {
        if (st != WarpManager.Status.UP) {
            stats = null
            return@LaunchedEffect
        }
        while (true) {
            stats = withContext(Dispatchers.IO) { WarpManager.readStats() }
            now = System.currentTimeMillis()
            delay(2000)
        }
    }

    val v = WarpManager.cfgVersion
    val cfg = remember(v, st) { WarpManager.activeConfig(ctx) }
    val noHandshake = st == WarpManager.Status.UP && (stats?.handshakeMs ?: -1L) == 0L

    val ok = StatusScheme(G.okBg, G.okBorder, G.mint, G.knobOn, G.okTitle, G.okBody)
    val warn = StatusScheme(G.warnBg, G.warnBorder, G.amber, G.warnOn, G.warnTitle, G.warnBody)
    fun neutral(c: Color) = StatusScheme(G.surface, G.border, c, G.onAccent, G.text, G.textDim)
    val scheme = when (st) {
        WarpManager.Status.UP -> ok
        WarpManager.Status.WAITING, WarpManager.Status.NEED_PERMISSION, WarpManager.Status.NO_APPS -> warn
        WarpManager.Status.ERROR -> neutral(G.danger)
        WarpManager.Status.CONNECTING -> neutral(G.cyan)
        WarpManager.Status.PAUSED_VPN -> neutral(G.violet)
        WarpManager.Status.NO_CONFIG, WarpManager.Status.OFF -> neutral(G.textDim)
    }
    val verdict = stringResource(when (st) {
        WarpManager.Status.UP -> if (noHandshake) R.string.warp_v_up_wait else R.string.warp_v_up
        WarpManager.Status.ERROR -> R.string.warp_v_error
        WarpManager.Status.WAITING -> R.string.warp_v_wait
        WarpManager.Status.CONNECTING -> R.string.warp_v_connecting
        WarpManager.Status.NEED_PERMISSION -> R.string.warp_v_perm
        WarpManager.Status.PAUSED_VPN -> R.string.warp_v_paused
        WarpManager.Status.NO_APPS -> R.string.warp_v_noapps
        WarpManager.Status.NO_CONFIG -> R.string.warp_v_noconfig
        WarpManager.Status.OFF -> R.string.warp_v_off
    })
    val sub: String = when (st) {
        WarpManager.Status.UP ->
            if (cfg == null) "" else "\u00AB${cfg.name}\u00BB" + (cfg.endpoint?.let { " \u00B7 $it" } ?: "")
        WarpManager.Status.CONNECTING -> stringResource(R.string.warp_st_connecting)
        WarpManager.Status.OFF -> stringResource(if (suggest) R.string.warp_suggest_body else R.string.warp_st_off)
        WarpManager.Status.NO_CONFIG -> stringResource(R.string.warp_st_noconfig)
        WarpManager.Status.NO_APPS -> stringResource(R.string.warp_st_noapps)
        WarpManager.Status.NEED_PERMISSION -> stringResource(R.string.warp_st_permission)
        WarpManager.Status.WAITING ->
            stringResource(if (proxyOn) R.string.warp_st_waiting else R.string.warp_st_needproxy)
        WarpManager.Status.PAUSED_VPN -> stringResource(R.string.warp_st_paused)
        WarpManager.Status.ERROR -> stringResource(R.string.warp_st_error, WarpManager.lastError ?: "")
    }

    GlassCard(
        Modifier.fillMaxWidth(), 24.dp, PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        fill = scheme.fill, borderColor = scheme.border,
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(scheme.circle), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(if (st == WarpManager.Status.UP) R.drawable.ic_shield_check else R.drawable.ic_shield_22),
                    null, tint = scheme.icon, modifier = Modifier.size(34.dp))
            }
            Heading(
                verdict, 22f, Modifier.padding(top = 10.dp), color = scheme.title,
                weight = FontWeight.ExtraBold, lineHeight = 28f, align = TextAlign.Center)
            if (sub.isNotEmpty()) {
                Txt(sub, 13f, Modifier.padding(top = 2.dp), scheme.body, lineHeight = 18f, align = TextAlign.Center)
            }
        }
        val s = stats
        if (st == WarpManager.Status.UP) {
            val hs = if (s != null && s.handshakeMs > 0L) {
                stringResource(R.string.warp_ago, ageText(ctx, now - s.handshakeMs))
            } else "\u2014"
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.warp_tile_hs), hs, Modifier.weight(1f))
                StatTile(stringResource(R.string.warp_tile_rx), if (s != null) fmtBytes(ctx, s.rx) else "\u2014", Modifier.weight(1f))
                StatTile(stringResource(R.string.warp_tile_tx), if (s != null) fmtBytes(ctx, s.tx) else "\u2014", Modifier.weight(1f))
            }
        }
        if (st == WarpManager.Status.NEED_PERMISSION) {
            WarnButton(
                stringResource(R.string.warp_grant),
                { WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) } },
                Modifier.padding(top = 12.dp).fillMaxWidth())
        }
        if (on) {
            SecondaryButton(
                stringResource(R.string.warp_turn_off), { onToggle(false) },
                Modifier.padding(top = 12.dp).fillMaxWidth())
        } else {
            PrimaryButton(
                stringResource(R.string.warp_turn_on),
                {
                    onToggle(true)
                    WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) }
                },
                Modifier.padding(top = 12.dp).fillMaxWidth())
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(G.okDeep).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Txt(label, 11f, color = G.okBody)
        Txt(value, 14f, color = G.okValue, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun ageText(ctx: Context, ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return when {
        s < 60L -> ctx.getString(R.string.warp_age_s, s.toInt())
        s < 3600L -> ctx.getString(R.string.warp_age_m, (s / 60L).toInt())
        else -> ctx.getString(R.string.warp_age_h, (s / 3600L).toInt())
    }
}

// ============================ configs ======================================================

/**
 * Configs card: padding 12/16/4/16; header "Конфиги" + "Добавить" (h36, r12, #162036, #6CC0FF 13/600);
 * rows padding 10/0 with a 24dp radio (border 2, radius 10) and title 14/600 + 12px state.
 * Tap = make active; long press = rename / delete (no visible control in the concept).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WarpConfigsCard(onOpenSite: () -> Unit) {
    val ctx = LocalContext.current
    val v = WarpManager.cfgVersion
    val list = remember(v) { WarpManager.configs(ctx) }
    val activeId = remember(v) { WarpManager.activeConfigId(ctx) }
    var pasteError by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<WarpManager.ConfigInfo?>(null) }

    // System file picker: the user selects the downloaded .conf file.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = readFile(ctx, uri)
            pasteError = when {
                text == null -> "cannot read the file"
                text.isBlank() -> "the file is empty"
                else -> WarpManager.saveConfig(ctx, text, fileName(ctx, uri))
            }
        }
    }

    GlassCard(Modifier.fillMaxWidth(), 20.dp, PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Heading(stringResource(R.string.warp_cfgs_title), 15f)
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(12.dp)).background(G.raised)
                    .clickable { picker.launch(arrayOf("*/*")) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(stringResource(R.string.warp_cfg_add_short), 13f, color = G.chipText, weight = FontWeight.SemiBold) }
        }
        if (list.isEmpty()) {
            Hint(stringResource(R.string.warp_st_noconfig), Modifier.padding(vertical = 10.dp))
        }
        list.forEachIndexed { i, c ->
            val active = c.id == activeId
            Box {
                ListRow(
                    c.name,
                    subtitle = stringResource(if (active) R.string.warp_cfg_state_active else R.string.warp_cfg_state_spare),
                    subtitleColor = if (active) G.okText else G.textDim,
                    divider = i != list.lastIndex, minHeight = 0.dp, verticalPadding = 10.dp,
                    modifier = Modifier.combinedClickable(
                        onClick = { WarpManager.setActive(ctx, c.id) }, onLongClick = { menuFor = c.id }),
                    leading = {
                        Box(
                            Modifier.size(24.dp).border(
                                2.dp, if (active) G.mint else G.radioOff, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (active) Box(Modifier.size(10.dp).clip(CircleShape).background(G.mint))
                        }
                    },
                    trailing = null,
                )
                DropdownMenu(expanded = menuFor == c.id, onDismissRequest = { menuFor = null }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.warp_cfg_rename)) },
                        onClick = { menuFor = null; renaming = c },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.warp_cfg_delete)) },
                        onClick = { menuFor = null; WarpManager.deleteConfig(ctx, c.id) },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val busy = WarpAuto.busy
            OutlineButton(
                stringResource(R.string.warp_site_button), onOpenSite,
                Modifier.weight(1f), height = 44.dp, textSize = 13f, hPad = 8.dp, enabled = !busy)
            if (list.size > 1 || busy) {
                OutlineButton(
                    stringResource(R.string.warp_auto_fastest), { WarpAuto.pickFastest(ctx) },
                    Modifier.weight(1f), height = 44.dp, textSize = 13f, hPad = 8.dp, enabled = !busy)
            }
        }
        val note = WarpAuto.message
        if (note != null) Hint(stringResource(note.res, *note.args), Modifier.padding(bottom = 8.dp))
        pasteError?.let { Hint(stringResource(R.string.warp_bad_config, it), Modifier.padding(vertical = 8.dp)) }
        WarpManager.lastNote?.let { Hint(stringResource(R.string.warp_note, it), Modifier.padding(bottom = 8.dp)) }
    }

    renaming?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(R.string.warp_cfg_rename)) },
            text = { GlassField(name, { name = it.take(40) }, stringResource(R.string.warp_cfg_name)) },
            confirmButton = {
                TextButton(onClick = {
                    WarpManager.renameConfig(ctx, target.id, name)
                    renaming = null
                }) { Text(stringResource(R.string.warp_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.warp_cancel)) }
            },
        )
    }
}

/** Reads a small text file chosen in the system picker (configs are well under 64 KB). */
private fun readFile(ctx: Context, uri: Uri): String? = try {
    ctx.contentResolver.openInputStream(uri)?.use { input ->
        val bytes = input.readBytes()
        if (bytes.size > 64 * 1024) null else String(bytes, Charsets.UTF_8)
    }
} catch (_: Exception) {
    null
}

private fun fileName(ctx: Context, uri: Uri): String? = try {
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
} catch (_: Exception) {
    null
}

// ============================ apps in the tunnel ===========================================

private class AppEntry(val pkg: String, val label: String)

private fun loadApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

private fun appLabel(ctx: Context, pkg: String): String = try {
    ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
} catch (_: Exception) {
    pkg
}

/** Apps card: padding 12/16; header title + count; a row of the selected apps' icons (40dp, gap 8) + "Выбрать". */
@Composable
fun WarpAppsCard(onOpenApps: () -> Unit) {
    val ctx = LocalContext.current
    val v = WarpManager.cfgVersion
    // the card shows the list of the network the phone is on now
    val wifi = Net.current(ctx) == Net.WIFI
    val pkgs = remember(v, wifi) { WarpManager.effectivePackages(ctx, wifi) }

    GlassCard(Modifier.fillMaxWidth(), 20.dp, PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Heading(stringResource(R.string.warp_apps_title), 15f)
            Txt(
                stringResource(if (wifi) R.string.warp_apps_wifi else R.string.warp_apps_mobile) + ": " + pkgs.size,
                13f, color = G.textDim, weight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // As many icons as fit next to the button; the last slot becomes "+N" when some do not.
            BoxWithConstraints(Modifier.weight(1f)) {
                val slots = ((maxWidth + 8.dp) / 48.dp).toInt().coerceAtLeast(1)
                val shown = if (pkgs.size <= slots) pkgs else pkgs.take(slots - 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEach { pkg ->
                        key(pkg) { AppIcon(pkg, remember(pkg) { appLabel(ctx, pkg) }, 40.dp) }
                    }
                    if (shown.size < pkgs.size) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(G.raised), contentAlignment = Alignment.Center) {
                            Txt("+${pkgs.size - shown.size}", 13f, color = G.chipText, weight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            OutlineButton(stringResource(R.string.warp_apps_pick), onOpenApps, height = 44.dp, textSize = 14f, hPad = 17.dp)
        }
    }
}

/** Full screen app picker with separate lists for mobile data and Wi-Fi: search, reset chip, list, "Готово". */
@Composable
fun WarpAppsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(if (Net.current(ctx) == Net.WIFI) "wifi" else "mobile") }
    val savedMobile = remember { WarpManager.selectedApps(ctx, wifi = false) }
    val savedWifi = remember { WarpManager.selectedApps(ctx, wifi = true) }
    var selMobile by remember { mutableStateOf(savedMobile) }
    var selWifi by remember { mutableStateOf(savedWifi) }
    val sel = if (tab == "wifi") selWifi else selMobile
    fun select(v: Set<String>) {
        if (tab == "wifi") selWifi = v else selMobile = v
    }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }
    // Apps already in the tunnel come first. The order follows the saved list, so rows do not jump on tap.
    val ordered = remember(apps, tab) {
        val saved = if (tab == "wifi") savedWifi else savedMobile
        apps?.sortedByDescending { it.pkg in saved }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            DetailHeader(stringResource(R.string.warp_apps_title), onBack, titleSize = 20f, trailing = {
                Txt(stringResource(R.string.warp_apps_selected, sel.size), 13f, color = G.chipText, weight = FontWeight.SemiBold)
            })
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                val field = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(field).background(G.surface).border(1.dp, G.border, field)
                        .padding(horizontal = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_search), null, tint = G.textDim, modifier = Modifier.size(18.dp))
                    BasicTextField(
                        query, { query = it }, Modifier.weight(1f), singleLine = true,
                        textStyle = TextStyle(color = G.text, fontSize = 14.sp, fontFamily = InterFamily),
                        cursorBrush = SolidColor(G.cyan),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                // Browser default placeholder colour (the concept does not set one).
                                if (query.isEmpty()) Text(
                                    stringResource(R.string.warp_apps_search_ph), color = Color(0xFF757575),
                                    fontSize = 14.sp, fontFamily = InterFamily)
                                inner()
                            }
                        },
                    )
                }
                GlassSegmented(
                    listOf(
                        "mobile" to stringResource(R.string.warp_apps_mobile),
                        "wifi" to stringResource(R.string.warp_apps_wifi)),
                    tab, { tab = it }, Modifier.padding(top = 10.dp))
                if (tab == "wifi" && !WarpManager.wifiEnabled(ctx)) {
                    Txt(stringResource(R.string.warp_apps_wifi_off), 12f, Modifier.padding(top = 8.dp), G.textDim,
                        lineHeight = 17f)
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PresetChip(stringResource(R.string.warp_preset_reset), false) { select(emptySet()) }
                }
            }
            val all = ordered
            if (all == null) {
                Hint(stringResource(R.string.warp_apps_loading), Modifier.padding(start = 20.dp, top = 12.dp))
            } else {
                val q = query.trim()
                val list = if (q.isEmpty()) all else all.filter {
                    it.label.contains(q, ignoreCase = true) || it.pkg.contains(q, ignoreCase = true)
                }
                val shape = RoundedCornerShape(20.dp)
                Box(
                    Modifier.weight(1f, fill = false).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 84.dp)
                        .clip(shape).background(G.surface).border(1.dp, G.border, shape).padding(1.dp),
                ) {
                    // each tab starts from the top of its own list
                    val listState = remember(tab) { LazyListState() }
                    LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                        itemsIndexed(list, key = { _, a -> a.pkg }) { i, app ->
                            val checked = app.pkg in sel
                            ListRow(
                                app.label, divider = i != list.lastIndex,
                                minHeight = 60.dp,
                                onClick = { select(if (checked) sel - app.pkg else sel + app.pkg) },
                                leading = { AppIcon(app.pkg, app.label, 36.dp) },
                                trailing = {
                                    val box = RoundedCornerShape(7.dp)
                                    if (checked) {
                                        Box(Modifier.size(24.dp).clip(box).background(G.cyan), contentAlignment = Alignment.Center) {
                                            Icon(painterResource(R.drawable.ic_check_34), null, tint = G.onAccent,
                                                modifier = Modifier.size(14.dp))
                                        }
                                    } else {
                                        Box(Modifier.size(24.dp).border(2.dp, G.radioOff, box))
                                    }
                                })
                        }
                    }
                }
            }
        }
        PrimaryButton(
            stringResource(R.string.warp_apps_done),
            { WarpManager.setSelectedApps(ctx, selMobile, selWifi); onBack() },
            Modifier.align(Alignment.BottomCenter).padding(start = 20.dp, end = 20.dp, bottom = 20.dp).fillMaxWidth())
    }
}

/** 40dp chip, radius 12, text 13/600. On: #1B2A47 / #6CC0FF (padding 14); off: 1dp border, dim (padding 14 + 1). */
@Composable
private fun PresetChip(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.height(40.dp).clip(shape)
            .then(if (on) Modifier.background(G.chipBg) else Modifier.border(1.dp, G.border, shape))
            .clickable(onClick = onClick).padding(horizontal = if (on) 14.dp else 15.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 13f, color = if (on) G.chipText else G.textDim, weight = FontWeight.SemiBold) }
}

// ============================ switches =====================================================

/** Automatic WARP on mobile data / on Wi-Fi. Applies immediately. Card padding 4/16, rows min 56. */
@Composable
fun WarpSwitchesCard(mobile: Boolean, wifi: Boolean, onMobile: (Boolean) -> Unit, onWifi: (Boolean) -> Unit) {
    val ctx = LocalContext.current

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        WarpManager.refresh(ctx)
    }

    ListCard(Modifier.fillMaxWidth()) {
        GlassSwitchRow(
            stringResource(R.string.warp_auto), mobile,
            { v ->
                onMobile(v)
                if (v) WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) }
            },
            stringResource(R.string.warp_auto_hint), divider = true,
        )
        GlassSwitchRow(
            stringResource(R.string.warp_wifi), wifi,
            { v ->
                onWifi(v)
                if (v) WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) }
            },
            stringResource(R.string.warp_wifi_hint),
        )
    }
}
