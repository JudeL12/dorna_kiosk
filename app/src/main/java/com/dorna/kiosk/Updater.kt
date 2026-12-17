package com.dorna.kiosk

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Self-update from this repo's main branch.
 *
 * `version.json` at the root of https://github.com/JudeL12/dorna_kiosk says
 * which version is current and which APK file in the repo holds it:
 *
 *     {"version": "1.5", "apk": "DornaKiosk-v1.5.apk"}
 *
 * To ship an update: bump versionCode/versionName, build, commit the APK at
 * the repo root and update version.json. The kiosk compares that version with
 * its own and, if newer, downloads the APK and hands it to Android's
 * PackageInstaller. The APK must be signed with the same keystore, or Android
 * refuses to install it over the old version.
 *
 * If version.json is missing, the latest GitHub Release (tag vX.Y with an APK
 * attached) is used instead.
 */
object Updater {

    private const val RAW_BASE = "https://raw.githubusercontent.com/JudeL12/dorna_kiosk/main/"
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/JudeL12/dorna_kiosk/releases/latest"

    data class Release(val version: String, val apkUrl: String)

    /**
     * True while Android's update confirmation may be on screen: the kiosk
     * stays unpinned so that screen is not blocked. Cleared when the install
     * fails or is cancelled ([InstallStatusReceiver]); a successful update
     * restarts the app, which starts with this false.
     */
    @Volatile
    var updateInProgress = false

    fun currentVersion(context: Context): String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"

    /** Blocking: call off the main thread. Returns null when nothing is published. */
    fun fetchLatest(): Release? = fromVersionFile() ?: fromReleases()

    private fun fromVersionFile(): Release? {
        // The timestamp keeps caches from serving an old version.json.
        val url = RAW_BASE + "version.json?t=" + System.currentTimeMillis()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "DornaKiosk")
        }
        try {
            if (conn.responseCode == 404) return null
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val version = json.getString("version").trim().removePrefix("v").removePrefix("V")
            val apk = json.getString("apk").trim()
            val apkUrl = if (apk.startsWith("http")) apk else RAW_BASE + apk
            return Release(version, apkUrl)
        } finally {
            conn.disconnect()
        }
    }

    private fun fromReleases(): Release? {
        val conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "DornaKiosk")
        }
        try {
            if (conn.responseCode == 404) return null
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name").trim().removePrefix("v").removePrefix("V")
            val assets = json.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.getString("name").endsWith(".apk", ignoreCase = true)) {
                    return Release(tag, asset.getString("browser_download_url"))
                }
            }
            error("release $tag has no .apk attached")
        } finally {
            conn.disconnect()
        }
    }

    /** True when [candidate] (e.g. "1.10") is a higher version than [current] (e.g. "1.9"). */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Blocking: downloads the APK into the app's cache folder. */
    fun download(context: Context, url: String): File {
        val out = File(context.cacheDir, "update.apk")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "DornaKiosk")
        }
        try {
            if (conn.responseCode != 200) error("download HTTP ${conn.responseCode}")
            conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
        return out
    }

    /**
     * Hands the APK to PackageInstaller. As device owner this installs silently;
     * otherwise Android shows its own "Update this app?" confirmation, launched
     * by [InstallStatusReceiver]. After the install, [BootReceiver] relaunches
     * the kiosk (MY_PACKAGE_REPLACED).
     */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("update.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val status = PendingIntent.getBroadcast(
                context, sessionId,
                Intent(context, InstallStatusReceiver::class.java),
                flags
            )
            session.commit(status.intentSender)
        }
    }
}
