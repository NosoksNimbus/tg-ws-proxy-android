package org.flowseal.tgwsproxy.ui

import android.content.Context
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ICON_PX = 96

/** Icons already decoded in this process (96x96 ARGB, 36 KB each). */
private val iconCache = LruCache<String, ImageBitmap>(200)

/** Call off the main thread. Null when the app is gone or its icon cannot be drawn. */
private fun loadIcon(ctx: Context, pkg: String): ImageBitmap? = try {
    ctx.packageManager.getApplicationIcon(pkg).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
        .also { iconCache.put(pkg, it) }
} catch (_: PackageManager.NameNotFoundException) {
    null
} catch (_: Exception) {
    null
}

/** Avatar palette from WarpApps.dc.html: fill / letter colour pairs (fallback without an icon). */
private val AvatarColors = listOf(
    Color(0xFF3AA6FF) to Color(0xFF06101F), Color(0xFFA78BFA) to Color(0xFF12082B),
    Color(0xFFF87171) to Color(0xFF2A0A0A), Color(0xFF34D399) to Color(0xFF06241A),
    Color(0xFFF5B84A) to Color(0xFF2A1D04), Color(0xFF6CC0FF) to Color(0xFF06101F),
    Color(0xFFC4B5FD) to Color(0xFF1B1236),
)

/** The app's launcher icon; a plain circle while it loads, the first letter of [label] if there is none. */
@Composable
fun AppIcon(pkg: String, label: String, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    var icon by remember(pkg) { mutableStateOf(iconCache.get(pkg)) }
    var missing by remember(pkg) { mutableStateOf(false) }
    LaunchedEffect(pkg) {
        if (icon == null) {
            val loaded = withContext(Dispatchers.IO) { loadIcon(ctx, pkg) }
            icon = loaded
            missing = loaded == null
        }
    }
    val bitmap = icon
    if (bitmap != null) {
        Image(bitmap, null, modifier.size(size))
    } else {
        val (bg, fg) = AvatarColors[(pkg.hashCode() and 0x7fffffff) % AvatarColors.size]
        Box(
            modifier.size(size).clip(CircleShape).background(if (missing) bg else G.raised),
            contentAlignment = Alignment.Center,
        ) {
            if (missing) Txt(label.take(1).uppercase(), 15f, color = fg, weight = FontWeight.Bold)
        }
    }
}
