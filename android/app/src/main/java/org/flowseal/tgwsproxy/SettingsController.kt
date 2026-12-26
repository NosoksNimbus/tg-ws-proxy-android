package org.flowseal.tgwsproxy

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.flowseal.tgwsproxy.ui.AppTheme
import org.flowseal.tgwsproxy.ui.PowerSave
import org.flowseal.tgwsproxy.ui.Themes

/** The settings form: load, validate and save, backup, and the switches applied at once. */
internal class SettingsController(
    ctx: Application, private val scope: CoroutineScope, private val form: FormState,
) : Controller(ctx) {
    var batteryMode by mutableStateOf("auto"); private set
    var quietCheck by mutableStateOf(false); private set

    fun loadForm() {
        form.port = Settings.port(ctx).toString()
        form.secret = Settings.secret(ctx)
        form.dcIp = Settings.dcIp(ctx)
        form.cfWorker = Settings.cfWorker(ctx)
        form.fakeTls = Settings.fakeTls(ctx)
        form.h2Media = Settings.h2Media(ctx)
        form.tlsFragment = Settings.tlsFragment(ctx)
        form.poolMobile = Settings.poolMobile(ctx).toString()
        form.poolWifi = Settings.poolWifi(ctx).toString()
        form.profiles = Settings.profiles(ctx)
        form.cfproxy = Settings.cfproxy(ctx)
        form.keepAwake = Settings.keepAwake(ctx)
        form.autostart = Settings.autostart(ctx)
        form.verbose = Settings.verbose(ctx)
        form.autoUpdate = Settings.autoUpdate(ctx)
        form.wifiOnly = Settings.updateWifiOnly(ctx)
        batteryMode = Settings.batteryMode(ctx)
        quietCheck = Settings.quietCheck(ctx)
        PowerSave.active = Settings.batterySaving(ctx)
    }

    fun applyQuietCheck(v: Boolean) {
        Settings.setQuietCheck(ctx, v)
        quietCheck = v
    }

    /** Battery saving mode: "auto", "on" or "off"; applied immediately (no restart needed). */
    fun applyBatteryMode(mode: String) {
        Settings.setBatteryMode(ctx, mode)
        batteryMode = Settings.batteryMode(ctx)
        PowerSave.active = Settings.batterySaving(ctx)
    }

    fun newSecret() {
        form.secret = Settings.newSecret()
        form.secretError = null
    }

    /** Accepts a bare 32-hex secret as well as a pasted "dd…"/"ee…" proxy secret. */
    private fun normalizeSecret(raw: String): String {
        val t = raw.filter { !it.isWhitespace() }.lowercase()
        return if (t.length > 32 && (t.startsWith("dd") || t.startsWith("ee"))) t.substring(2, 34) else t
    }

    /**
     * Validates and stores the form. Returns false (with field errors set) if invalid.
     * A running proxy is restarted when the connection settings changed, so the link given
     * to Telegram always matches what the proxy really uses.
     */
    fun saveForm(toastErrors: Boolean = true): Boolean {
        val p = form.port.trim().toIntOrNull()
        if (p == null || p !in 1024..65535) {
            form.portError = str(R.string.invalid_port)
            if (toastErrors) toast(R.string.invalid_port)
            return false
        }
        form.portError = null
        val s = normalizeSecret(form.secret)
        if (!Regex("[0-9a-f]{32}").matches(s)) {
            form.secretError = str(R.string.invalid_secret)
            if (toastErrors) toast(R.string.invalid_secret)
            return false
        }
        form.secretError = null
        if (form.secret != s) form.secret = s
        val pm = form.poolMobile.trim().toIntOrNull()
        if (pm == null || pm !in 1..16) {
            if (toastErrors) toast(R.string.invalid_pool)
            return false
        }
        val pw = form.poolWifi.trim().toIntOrNull() ?: pm
        if (pw !in 1..16) {
            if (toastErrors) toast(R.string.invalid_pool)
            return false
        }

        val before = Settings.restartSignature(ctx)
        Settings.setFakeTls(ctx, form.fakeTls)
        Settings.setH2Media(ctx, form.h2Media)
        Settings.setTlsFragment(ctx, form.tlsFragment)
        Settings.save(
            ctx, p, s, form.dcIp, form.cfWorker, pm, pw, form.profiles, form.cfproxy,
            form.autostart, form.verbose, form.keepAwake, form.autoUpdate, form.wifiOnly,
        )
        if (ProxyService.running && Settings.restartSignature(ctx) != before) {
            ctx.startService(
                Intent(ctx, ProxyService::class.java).setAction(ProxyService.ACTION_RESTART))
            toast(R.string.restarted_applied)
        }
        return true
    }

    fun exportTo(uri: Uri) {
        if (!saveForm()) return
        scope.launch(Dispatchers.IO) {
            val err = try {
                ctx.contentResolver.openOutputStream(uri, "wt")?.use {
                    it.write(Settings.exportJson(ctx).toByteArray())
                }
                null
            } catch (e: Exception) {
                e.message ?: "I/O"
            }
            withContext(Dispatchers.Main) {
                if (err == null) toast(R.string.export_done) else toast(R.string.import_failed, err)
            }
        }
    }

    fun importFrom(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val text = try {
                ctx.contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } ?: ""
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast(R.string.import_failed, e.message ?: "I/O") }
                return@launch
            }
            withContext(Dispatchers.Main) {
                val before = Settings.restartSignature(ctx)
                val err = Settings.importJson(ctx, text)
                if (err != null) {
                    toast(R.string.import_failed, err)
                    return@withContext
                }
                loadForm()
                Themes.current = AppTheme.of(Settings.theme(ctx))
                if (ProxyService.running && Settings.restartSignature(ctx) != before) {
                    ctx.startService(
                        Intent(ctx, ProxyService::class.java).setAction(ProxyService.ACTION_RESTART))
                }
                toast(R.string.import_done)
            }
        }
    }
}
