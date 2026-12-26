package org.flowseal.tgwsproxy

import android.content.Context
import android.content.pm.PackageManager

/** Which apps go into the WARP tunnel. Used through [WarpManager]. */
internal object WarpApps {
    /** Telegram clients routed through the tunnel (only those that are installed are used). */
    val telegram = listOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.telegram.messenger.beta",
        "org.telegram.plus",
        "org.thunderdog.challegram",
        "com.exteragram.messenger",
        "tw.nekomimi.nekogram",
        "app.nicegram",
        "org.forkgram.messenger",
    )
    /** YouTube clients (official apps and the common patched builds). */
    val youtube = listOf(
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        "com.google.android.apps.youtube.kids",
        "com.google.android.apps.youtube.creator",
        "app.revanced.android.youtube",
        "app.revanced.android.apps.youtube.music",
        "app.rvx.android.youtube",
        "com.vanced.android.youtube",
    )

    private fun installed(pm: PackageManager, pkg: String): Boolean =
        try { pm.getApplicationInfo(pkg, 0); true } catch (_: Exception) { false }

    /**
     * Packages the user wants in the tunnel. On first call the old behaviour is migrated once:
     * installed Telegram clients, YouTube apps if the old YouTube switch was on, and this app.
     */
    fun selectedApps(ctx: Context): Set<String> {
        val p = warpPrefs(ctx)
        p.getStringSet("apps", null)?.let { return HashSet(it) }
        val pm = ctx.packageManager
        val set = HashSet<String>()
        for (pkg in telegram) if (installed(pm, pkg)) set.add(pkg)
        val yt = p.getBoolean("youtube", false)
        if (yt) for (pkg in youtube) if (installed(pm, pkg)) set.add(pkg)
        set.add(ctx.packageName)
        val e = p.edit().putStringSet("apps", HashSet(set)).remove("youtube")
        // The old YouTube switch kept the tunnel up on its own; keep that working.
        if (yt && !WarpManager.enabled(ctx) && !WarpManager.wifiEnabled(ctx)) e.putBoolean("enabled", true)
        e.apply()
        return set
    }

    /** Selected packages that are installed right now (this is what goes into IncludedApplications). */
    fun effectivePackages(ctx: Context): List<String> {
        val pm = ctx.packageManager
        return selectedApps(ctx).filter { it == ctx.packageName || installed(pm, it) }.sorted()
    }
}
