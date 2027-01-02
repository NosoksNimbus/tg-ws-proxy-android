package org.flowseal.tgwsproxy.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.WarpManager
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val SITE_HOST = "warp-generation-config.github.io"
private const val SITE_URL = "https://$SITE_HOST/"
private const val MAX_CONFIG = 64 * 1024

/**
 * The site builds the file inside the page and "downloads" it as a blob: or data: link, which a
 * WebView cannot save by itself. This catches such links and hands the text to the app.
 */
private const val HOOK = """
(function () {
  if (window.__tgws) return;
  window.__tgws = true;
  var blobs = {};
  var make = URL.createObjectURL.bind(URL);
  URL.createObjectURL = function (o) {
    var u = make(o);
    if (o instanceof Blob) blobs[u] = o;
    return u;
  };
  function take(a) {
    var h = a.href || '';
    if (h.indexOf('blob:') !== 0 && h.indexOf('data:') !== 0) return false;
    var name = a.getAttribute('download') || '';
    var text = blobs[h] ? blobs[h].text() : fetch(h).then(function (r) { return r.text(); });
    text.then(function (t) { if (t.length < 65536) TgwsSite.config(name, t); });
    return true;
  }
  document.addEventListener('click', function (e) {
    var a = e.target.closest ? e.target.closest('a') : null;
    if (a && take(a)) e.preventDefault();
  }, true);
  var click = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    if (!this.isConnected && take(this)) return;
    click.call(this);
  };
})();
"""

private class Found(val name: String, val text: String)

/** The app's own lists decide which apps are tunnelled, so the file must not bring its own. */
private fun withoutAppLists(text: String) = text.lines()
    .filterNot { Regex("(?i)^\\s*(Included|Excluded)Applications\\s*=.*").matches(it) }
    .joinToString("\n")

/** The config generator site inside the app: a downloaded config is added to the list after a question. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WarpSiteScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var found by remember { mutableStateOf<Found?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val main = remember { Handler(Looper.getMainLooper()) }
    fun goBack() {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else onBack()
    }
    BackHandler { goBack() }

    Column(Modifier.fillMaxSize()) {
        DetailHeader(stringResource(R.string.warp_site_title), onBack, titleSize = 20f)
        Hint(stringResource(R.string.warp_site_hint), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun config(name: String, text: String) {
                            main.post {
                                // only the generator itself may offer a config
                                if (text.length < MAX_CONFIG && url?.startsWith(SITE_URL) == true) {
                                    found = Found(name, withoutAppLists(text))
                                }
                            }
                        }
                    }, "TgwsSite")
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) {
                            view.evaluateJavascript(HOOK, null)
                        }

                        // Telegram bot and other outside links open in their own apps.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (!request.isForMainFrame || request.url.host == SITE_HOST) return false
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                            } catch (_: Exception) {
                            }
                            return true
                        }
                    }
                    // an ordinary https download link, in case the site uses one
                    setDownloadListener { link, _, _, _, _ ->
                        if (link.startsWith("https://")) thread {
                            val text = runCatching {
                                val c = URL(link).openConnection() as HttpURLConnection
                                c.connectTimeout = 10_000
                                c.readTimeout = 10_000
                                try {
                                    c.inputStream.bufferedReader().use { r ->
                                        val buf = CharArray(MAX_CONFIG)
                                        var n = 0
                                        while (n < buf.size) {
                                            val k = r.read(buf, n, buf.size - n)
                                            if (k < 0) break
                                            n += k
                                        }
                                        String(buf, 0, n)
                                    }
                                } finally {
                                    c.disconnect()
                                }
                            }.getOrNull()
                            if (text != null) main.post {
                                found = Found(link.substringAfterLast('/').substringBefore('?'), withoutAppLists(text))
                            }
                        }
                    }
                    loadUrl(SITE_URL)
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
    }

    found?.let { config ->
        AlertDialog(
            onDismissRequest = { found = null },
            title = { Text(stringResource(R.string.warp_site_add_q)) },
            text = { Text(config.name.ifEmpty { "WARP" }) },
            confirmButton = {
                TextButton(onClick = {
                    found = null
                    val error = WarpManager.saveConfig(ctx, config.text, config.name.takeIf { it.isNotEmpty() })
                    Toast.makeText(
                        ctx,
                        if (error == null) ctx.getString(R.string.warp_site_added)
                        else ctx.getString(R.string.warp_bad_config, error),
                        Toast.LENGTH_LONG,
                    ).show()
                    if (error == null) onBack()
                }) { Text(stringResource(R.string.warp_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { found = null }) { Text(stringResource(R.string.warp_cancel)) }
            },
        )
    }
}
