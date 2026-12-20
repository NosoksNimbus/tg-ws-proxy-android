package org.flowseal.tgwsproxy

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * In-app updater: looks at the latest GitHub release of [BuildConfig.UPDATE_REPO],
 * downloads its .apk and hands it to the system PackageInstaller.
 *
 * Android always asks the user to confirm an install, and the new APK must be
 * signed with the same key as the installed one, otherwise the system refuses.
 */
object Updater {

    data class Info(
        val version: String, val url: String, val size: Long, val notes: String,
        /** Lower-case hex SHA-256 from the release asset's "digest" field, or "". */
        val sha256: String = "",
    ) {
        fun toJson(): String = JSONObject()
            .put("version", version).put("url", url)
            .put("size", size).put("notes", notes).put("sha256", sha256).toString()

        companion object {
            fun fromJson(s: String): Info? = try {
                val o = JSONObject(s)
                Info(o.getString("version"), o.getString("url"), o.optLong("size"), o.optString("notes"),
                    o.optString("sha256"))
            } catch (_: Exception) {
                null
            }
        }
    }

    const val ACTION_INSTALL_RESULT = "org.flowseal.tgwsproxy.INSTALL_RESULT"
    private const val UA = "TgWsProxy-Android"

    /** Newer release or null. Throws IOException on network/API problems. */
    fun check(ctx: Context): Info? {
        val api = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"
        val body = httpGet(api, "application/vnd.github+json")
        val rel = JSONObject(body)
        val tag = rel.optString("tag_name").removePrefix("v")
        if (tag.isEmpty() || !isNewer(tag, BuildConfig.VERSION_NAME)) return null
        val assets = rel.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            val url = a.optString("browser_download_url")
            if (name.endsWith(".apk") && url.startsWith("https://")) {
                // GitHub provides "digest": "sha256:<hex>"; ignored when absent or malformed.
                val digest = a.optString("digest").lowercase()
                val sha = if (digest.startsWith("sha256:")) digest.removePrefix("sha256:") else ""
                return Info(tag, url, a.optLong("size"), rel.optString("body"),
                    if (Regex("[0-9a-f]{64}").matches(sha)) sha else "")
            }
        }
        return null
    }

    /** Segment-wise numeric compare: "1.11.4.1" > "1.11.4", "1.12" > "1.11.9". */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toInt() }
        val r = parts(remote)
        val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    fun apkFile(ctx: Context, info: Info): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        return File(dir, "TgWsProxy-${info.version}.apk")
    }

    fun isDownloaded(ctx: Context, info: Info): Boolean {
        val f = apkFile(ctx, info)
        return f.exists() && (info.size <= 0 || f.length() == info.size)
    }

    private val downloadLock = Any()

    /** Downloads the APK, resuming a partial file when the server allows; [onProgress] gets 0..100. */
    fun download(ctx: Context, info: Info, onProgress: (Int) -> Unit = {}): File =
        synchronized(downloadLock) { downloadLocked(ctx, info, onProgress) }

    private fun downloadLocked(ctx: Context, info: Info, onProgress: (Int) -> Unit): File {
        val target = apkFile(ctx, info)
        if (isDownloaded(ctx, info)) return target
        val part = File(target.path + ".part")
        // Drop other (older) downloads; downloads are serialised, so nothing else is writing.
        target.parentFile?.listFiles()?.forEach {
            if (it.name != target.name && it.name != part.name) it.delete()
        }

        var offset = if (part.exists()) part.length() else 0L
        if (offset > 0 && info.size > 0 && offset >= info.size) {
            part.delete()
            offset = 0L
        }
        val conn = try {
            open(info.url, null, offset)
        } catch (e: IOException) {
            if (offset > 0 && e.message == "HTTP 416") {
                part.delete()
                offset = 0L
                open(info.url, null, 0L)
            } else {
                throw e
            }
        }
        try {
            val resumed = offset > 0 && conn.responseCode == 206
            if (!resumed) offset = 0L
            val len = conn.contentLengthLong
            val total = if (info.size > 0) info.size else if (len > 0) len + offset else 0L
            var done = offset
            var last = -1
            conn.inputStream.use { input ->
                FileOutputStream(part, resumed).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done * 100 / total).toInt()
                            if (p != last) { last = p; onProgress(p) }
                        }
                    }
                }
            }
            if (info.size > 0 && part.length() != info.size) {
                // Too long = garbage; too short is kept so the next try can resume.
                if (part.length() > info.size) part.delete()
                throw IOException("Incomplete download")
            }
        } finally {
            conn.disconnect()
        }
        if (info.sha256.isNotEmpty() && sha256Of(part) != info.sha256) {
            part.delete()
            throw IOException("Checksum mismatch")
        }
        if (!part.renameTo(target)) throw IOException("Cannot save APK")
        return target
    }

    private fun sha256Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(f).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Removes downloaded APKs (after a successful install). Partial files are left alone. */
    fun clearDownloads(ctx: Context) {
        File(ctx.cacheDir, "updates").listFiles()?.forEach {
            if (it.name.endsWith(".apk")) it.delete()
        }
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    /** Streams the APK into a PackageInstaller session; result goes to [InstallReceiver]. */
    fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                FileInputStream(apk).use { input ->
                    session.openWrite("update.apk", 0, apk.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(ctx, InstallReceiver::class.java).setAction(ACTION_INSTALL_RESULT)
                // Must be mutable: the system fills in the status extras.
                val pi = PendingIntent.getBroadcast(
                    ctx, id, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                session.commit(pi.intentSender)
            }
        } catch (e: Exception) {
            try {
                installer.abandonSession(id)
            } catch (_: Exception) {
            }
            throw e
        }
    }

    fun isUnmetered(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        return !cm.isActiveNetworkMetered
    }

    private fun open(url: String, accept: String?, rangeFrom: Long = 0L): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        if (accept != null) c.setRequestProperty("Accept", accept)
        if (rangeFrom > 0) c.setRequestProperty("Range", "bytes=$rangeFrom-")
        val code = c.responseCode
        if (code !in 200..299) {
            c.disconnect()
            throw IOException("HTTP $code")
        }
        return c
    }

    private fun httpGet(url: String, accept: String): String {
        val c = open(url, accept)
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
