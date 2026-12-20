package org.flowseal.tgwsproxy.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.WarpManager

private val WARP_GREEN = Color(0xFF3DDC84)
private val WARP_YELLOW = Color(0xFFFFC107)
private val WARP_RED = Color(0xFFFF5252)
private val WARP_GREY = Color(0xFF9AA0A6)

// ============================ status summary ==============================================

/** Big indicator + one-line verdict + details. Polls tunnel statistics every 2 s while composed. */
@Composable
fun WarpStatusCard() {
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

    val color: Color
    val verdict: String
    when (st) {
        WarpManager.Status.UP -> {
            color = if (noHandshake) WARP_YELLOW else WARP_GREEN
            verdict = stringResource(if (noHandshake) R.string.warp_v_up_wait else R.string.warp_v_up)
        }
        WarpManager.Status.ERROR -> { color = WARP_RED; verdict = stringResource(R.string.warp_v_error) }
        WarpManager.Status.WAITING -> { color = WARP_YELLOW; verdict = stringResource(R.string.warp_v_wait) }
        WarpManager.Status.CONNECTING -> { color = WARP_YELLOW; verdict = stringResource(R.string.warp_v_connecting) }
        WarpManager.Status.NEED_PERMISSION -> { color = WARP_YELLOW; verdict = stringResource(R.string.warp_v_perm) }
        WarpManager.Status.PAUSED_VPN -> { color = WARP_YELLOW; verdict = stringResource(R.string.warp_v_paused) }
        WarpManager.Status.NO_APPS -> { color = WARP_YELLOW; verdict = stringResource(R.string.warp_v_noapps) }
        WarpManager.Status.NO_CONFIG -> { color = WARP_GREY; verdict = stringResource(R.string.warp_v_noconfig) }
        WarpManager.Status.OFF -> { color = WARP_GREY; verdict = stringResource(R.string.warp_v_off) }
    }
    val detail: String? = when (st) {
        WarpManager.Status.UP, WarpManager.Status.CONNECTING -> null
        WarpManager.Status.OFF -> stringResource(R.string.warp_st_off)
        WarpManager.Status.NO_CONFIG -> stringResource(R.string.warp_st_noconfig)
        WarpManager.Status.NO_APPS -> stringResource(R.string.warp_st_noapps)
        WarpManager.Status.NEED_PERMISSION -> stringResource(R.string.warp_st_permission)
        WarpManager.Status.WAITING -> stringResource(R.string.warp_st_waiting)
        WarpManager.Status.PAUSED_VPN -> stringResource(R.string.warp_st_paused)
        WarpManager.Status.ERROR -> stringResource(R.string.warp_st_error, WarpManager.lastError ?: "")
    }

    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(color.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(color))
            }
            GapW(14.dp)
            Text(verdict, color = G.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (detail != null) Hint(detail, Modifier.padding(top = 10.dp))
        if (st == WarpManager.Status.ERROR) Hint(stringResource(R.string.warp_err_hint), Modifier.padding(top = 4.dp))
        WarpManager.failoverNote?.let {
            Hint(stringResource(R.string.warp_failover, it), Modifier.padding(top = 4.dp))
        }
        if (cfg != null && st != WarpManager.Status.OFF && st != WarpManager.Status.NO_CONFIG) {
            GapH(10.dp)
            Text(stringResource(R.string.warp_lbl_config, cfg.name), color = G.textDim, fontSize = 13.sp)
            cfg.endpoint?.let {
                Text(stringResource(R.string.warp_lbl_server, it), color = G.textDim, fontSize = 13.sp)
            }
        }
        val s = stats
        if (st == WarpManager.Status.UP && s != null) {
            val hs = if (s.handshakeMs > 0L) {
                stringResource(R.string.warp_lbl_handshake, ageText(ctx, now - s.handshakeMs))
            } else {
                stringResource(R.string.warp_lbl_handshake_none)
            }
            Text(hs, color = G.textDim, fontSize = 13.sp)
            Text(
                stringResource(
                    R.string.warp_lbl_traffic,
                    Formatter.formatShortFileSize(ctx, s.tx), Formatter.formatShortFileSize(ctx, s.rx)),
                color = G.textDim, fontSize = 13.sp)
        }
        if (st == WarpManager.Status.NEED_PERMISSION) {
            GapH(12.dp)
            GlassButton(
                stringResource(R.string.warp_grant),
                { WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) } },
                Modifier.fillMaxWidth(), primary = true,
            )
        }
        if (st == WarpManager.Status.UP || st == WarpManager.Status.ERROR || st == WarpManager.Status.CONNECTING) {
            GapH(12.dp)
            GlassButton(stringResource(R.string.warp_restart), { WarpManager.restart(ctx) }, Modifier.fillMaxWidth())
        }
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

@Composable
fun WarpConfigsCard() {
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

    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.warp_cfgs_title))
        if (list.isEmpty()) {
            Hint(stringResource(R.string.warp_st_noconfig))
        } else {
            for (c in list) {
                val active = c.id == activeId
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .clickable { WarpManager.setActive(ctx, c.id) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Dot(if (active) WARP_GREEN else G.tint.copy(alpha = 0.3f))
                    GapW(12.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            c.name, color = G.text, fontSize = 15.5.sp, maxLines = 1,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                        val sub = listOfNotNull(
                            if (active) stringResource(R.string.warp_cfg_active) else null, c.endpoint,
                        ).joinToString(" · ")
                        if (sub.isNotEmpty()) Hint(sub)
                    }
                    Box {
                        Box(
                            Modifier.clip(CircleShape).clickable { menuFor = c.id }.padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text("\u22EE", color = G.textDim, fontSize = 20.sp)
                        }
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
            }
            Hint(stringResource(R.string.warp_cfgs_hint), Modifier.padding(top = 4.dp))
        }
        GapH(12.dp)
        GlassButton(
            stringResource(R.string.warp_cfg_add),
            { picker.launch(arrayOf("*/*")) },
            Modifier.fillMaxWidth(), primary = list.isEmpty(),
        )
        pasteError?.let { Hint(stringResource(R.string.warp_bad_config, it), Modifier.padding(top = 8.dp)) }
        WarpManager.lastNote?.let { Hint(stringResource(R.string.warp_note, it), Modifier.padding(top = 4.dp)) }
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

private val iconCache = LruCache<String, ImageBitmap>(150)

private fun loadApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

/** App icon downsized to 96 px, cached per package; call off the main thread. */
private fun loadIcon(ctx: Context, pkg: String): ImageBitmap? {
    iconCache.get(pkg)?.let { return it }
    return try {
        val d = ctx.packageManager.getApplicationIcon(pkg)
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 96, 96)
        d.draw(Canvas(bmp))
        val img = bmp.asImageBitmap()
        iconCache.put(pkg, img)
        img
    } catch (_: Exception) {
        null
    }
}

@Composable
fun WarpAppsCard() {
    val ctx = LocalContext.current
    val v = WarpManager.cfgVersion
    val count = remember(v) { WarpManager.effectivePackages(ctx).size }
    var picking by remember { mutableStateOf(false) }

    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.warp_apps_title))
        Text(stringResource(R.string.warp_apps_count, count), color = G.text, fontSize = 15.5.sp)
        Hint(stringResource(R.string.warp_apps_hint), Modifier.padding(top = 2.dp))
        GapH(12.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton(
                stringResource(R.string.warp_preset_tg),
                { WarpManager.applyPreset(ctx, youtube = false) }, Modifier.weight(1f))
            GlassButton(
                stringResource(R.string.warp_preset_yt),
                { WarpManager.applyPreset(ctx, youtube = true) }, Modifier.weight(1f))
        }
        GapH(10.dp)
        GlassButton(
            stringResource(R.string.warp_apps_choose), { picking = true },
            Modifier.fillMaxWidth(), primary = count == 0)
    }

    if (picking) {
        AppPickerDialog(
            initial = WarpManager.selectedApps(ctx),
            onDone = { WarpManager.setSelectedApps(ctx, it); picking = false },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun AppPickerDialog(initial: Set<String>, onDone: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(initial) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }

    fun toggleGroup(group: List<String>) {
        val present = group.filter { p -> apps?.any { it.pkg == p } == true }
        if (present.isEmpty()) return
        sel = if (sel.containsAll(present)) sel - present.toSet() else sel + present
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f)
                .clip(shape).background(G.bg).border(1.dp, G.tint.copy(alpha = 0.25f), shape)
                .padding(16.dp),
        ) {
            SectionTitle(stringResource(R.string.warp_apps_title))
            GlassField(query, { query = it }, stringResource(R.string.warp_apps_search))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassButton(
                    stringResource(R.string.warp_preset_tg),
                    { toggleGroup(WarpManager.telegramPackages()) }, Modifier.weight(1f))
                GlassButton(
                    stringResource(R.string.warp_preset_yt),
                    { toggleGroup(WarpManager.youtubePackages()) }, Modifier.weight(1f))
            }
            val all = apps
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (all == null) {
                    Hint(stringResource(R.string.warp_apps_loading), Modifier.padding(8.dp))
                } else {
                    val q = query.trim()
                    val shown = if (q.isEmpty()) all else all.filter {
                        it.label.contains(q, ignoreCase = true) || it.pkg.contains(q, ignoreCase = true)
                    }
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(shown, key = { it.pkg }) { app ->
                            val checked = app.pkg in sel
                            val icon by produceState<ImageBitmap?>(null, app.pkg) {
                                value = withContext(Dispatchers.IO) { loadIcon(ctx, app.pkg) }
                            }
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { sel = if (checked) sel - app.pkg else sel + app.pkg }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val ic = icon
                                if (ic != null) {
                                    Image(bitmap = ic, contentDescription = null, modifier = Modifier.size(36.dp))
                                } else {
                                    Box(Modifier.size(36.dp))
                                }
                                GapW(12.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(app.label, color = G.text, fontSize = 15.sp, maxLines = 1)
                                    Hint(app.pkg)
                                }
                                Checkbox(
                                    checked = checked, onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = G.cyan,
                                        uncheckedColor = G.tint.copy(alpha = 0.5f),
                                        checkmarkColor = G.onAccent,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            GapH(8.dp)
            GlassButton(
                stringResource(R.string.warp_apps_done), { onDone(sel) },
                Modifier.fillMaxWidth(), primary = true)
        }
    }
}

// ============================ switches =====================================================

/** Automatic WARP on mobile data / on Wi-Fi. Applies immediately, no "Save" needed. */
@Composable
fun WarpSwitchesCard() {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(WarpManager.enabled(ctx)) }
    var wifi by remember { mutableStateOf(WarpManager.wifiEnabled(ctx)) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        WarpManager.refresh(ctx)
    }

    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.sec_warp))
        GlassSwitchRow(
            stringResource(R.string.warp_auto), enabled,
            { v ->
                enabled = v
                WarpManager.setEnabled(ctx, v)
                if (v) WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) }
            },
            stringResource(R.string.warp_auto_hint),
        )
        GlassSwitchRow(
            stringResource(R.string.warp_wifi), wifi,
            { v ->
                wifi = v
                WarpManager.setWifiEnabled(ctx, v)
                if (v) WarpManager.vpnPermissionIntent(ctx)?.let { consent.launch(it) }
            },
            stringResource(R.string.warp_wifi_hint),
        )
    }
}
