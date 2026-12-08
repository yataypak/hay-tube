package com.liskovsoft.smartyoutubetv2.mobile.update

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.liskovsoft.sharedutils.helpers.MessageHelpers
import com.liskovsoft.smartyoutubetv2.mobile.BuildConfig
import com.liskovsoft.smartyoutubetv2.mobile.R
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * HayTube release updater for phone/tablet builds.
 * Automatic checks notify once per release; manual checks show the full release dialog.
 */
object UpdateChecker {
    private const val LATEST_RELEASE = "https://gitlab.com/api/v4/projects/89992085/releases"
    private const val PREFS = "haytube_update"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_LAST_NOTIFIED = "last_notified_version"
    private const val KEY_PENDING_VERSION = "pending_version"
    private const val KEY_PENDING_NOTES = "pending_notes"
    private const val KEY_PENDING_URL = "pending_url"
    private const val KEY_PERMISSION_REQUESTED = "notification_permission_requested"
    const val NOTIFICATION_PERMISSION_REQUEST = 8412
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val CHANNEL_ID = "haytube_updates"
    private const val NOTIFICATION_ID = 4101
    private val main by lazy { Handler(Looper.getMainLooper()) }

    private class Release(val version: String, val notes: String, val apkUrl: String)

    fun checkOnStart(activity: Activity) {
        deliverPendingIfAllowed(activity)
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - prefs.getLong(KEY_LAST_CHECK, 0) < DAY_MS) return
        check(activity, manual = false)
    }

    fun onNotificationPermissionResult(activity: Activity, requestCode: Int, grantResults: IntArray) {
        if (requestCode != NOTIFICATION_PERMISSION_REQUEST) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            deliverPendingIfAllowed(activity)
        }
    }

    private fun deliverPendingIfAllowed(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val version = prefs.getString(KEY_PENDING_VERSION, null) ?: return
        val notes = prefs.getString(KEY_PENDING_NOTES, "").orEmpty()
        val url = prefs.getString(KEY_PENDING_URL, "") ?: ""
        if (prefs.getString(KEY_LAST_NOTIFIED, null) == version) return
        if (showUpdateNotification(activity, Release(version, notes, url))) {
            prefs.edit().putString(KEY_LAST_NOTIFIED, version)
                .remove(KEY_PENDING_VERSION).remove(KEY_PENDING_NOTES).remove(KEY_PENDING_URL).apply()
        }
    }

    private fun queueUpdateNotification(activity: Activity, release: Release) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PENDING_VERSION, release.version)
            .putString(KEY_PENDING_NOTES, release.notes).putString(KEY_PENDING_URL, release.apkUrl).apply()
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (!prefs.getBoolean(KEY_PERMISSION_REQUESTED, false)) {
                prefs.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()
                activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
            }
            return
        }
        deliverPendingIfAllowed(activity)
    }

    fun check(activity: Activity, manual: Boolean, onResult: ((String, String, (() -> Unit)?) -> Unit)? = null) {
        if (manual) MessageHelpers.showMessage(activity, activity.getString(R.string.mobile_update_checking))
        Thread {
            val result: Any? = try { fetchLatest() } catch (e: Exception) { e }
            main.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                if (result !is Exception) {
                    activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                }
                val release = result as? Release
                when {
                    result is Exception -> { onResult?.invoke(activity.getString(R.string.mobile_update_error), "", null); if (manual && onResult == null) MessageHelpers.showMessage(activity, activity.getString(R.string.mobile_update_error)) }
                    release != null && isNewer(release.version, BuildConfig.VERSION_NAME) -> {
                        if (onResult != null) {
                            onResult.invoke(activity.getString(R.string.mobile_update_available, release.version), release.notes) { download(activity, release) }
                        } else if (manual) {
                            showDialog(activity, release)
                        } else {
                            val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                            if (prefs.getString(KEY_LAST_NOTIFIED, null) != release.version) {
                                queueUpdateNotification(activity, release)
                            }
                        }
                    }
                    manual -> { val message = activity.getString(R.string.mobile_update_latest, BuildConfig.VERSION_NAME); onResult?.invoke(message, "", null); if (onResult == null) MessageHelpers.showMessage(activity, message) }
                }
            }
        }.start()
    }

    private fun fetchLatest(): Release? {
        val connection = (URL(LATEST_RELEASE).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "HayTube-Android-Updater")
            connectTimeout = 10_000
            readTimeout = 15_000
        }
        try {
            val responseCode = connection.responseCode
            if (responseCode == 404) return null
            if (responseCode != 200) {
                throw IOException("Güncelleme sunucusu HTTP $responseCode")
            }

            val releases = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            if (releases.length() == 0) return null

            // GitLab may contain TV-only releases between mobile releases.
            // Skip those instead of failing before checking older compatible releases.
            for (index in 0 until releases.length()) {
                val json = releases.optJSONObject(index) ?: continue
                val tag = json.optString("tag_name").removePrefix("v").trim()
                if (tag.isBlank()) continue

                val assets = json.optJSONObject("assets")?.optJSONArray("links") ?: continue
                val apk = (0 until assets.length())
                    .mapNotNull { assets.optJSONObject(it) }
                    .firstOrNull { isPhoneApk(it.optString("name")) }
                    ?: continue

                val downloadUrl = apk.optString("direct_asset_url")
                    .takeIf { it.startsWith("https://") }
                    ?: apk.optString("url").takeIf { it.startsWith("https://") }
                    ?: continue

                return Release(
                    version = tag,
                    notes = json.optString("description")
                        .replace(Regex("(?m)^#+\\s*|[*>\\x60]"), "")
                        .trim(),
                    apkUrl = downloadUrl,
                )
            }

            throw IOException("Sürümlerde telefon/tablet APK dosyası bulunamadı")
        } finally {
            connection.disconnect()
        }
    }

    internal fun isPhoneApk(name: String): Boolean = name.startsWith("HayTube_") && name.endsWith(".apk")

    internal fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".", "-").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = local.split(".", "-").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun showUpdateNotification(activity: Activity, release: Release): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = activity.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, activity.getString(R.string.mobile_update_channel), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = activity.getString(R.string.mobile_update_channel_desc) }
            )
        }
        val launchIntent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
            ?: Intent(activity, activity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            activity, NOTIFICATION_ID, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val notification = NotificationCompat.Builder(activity, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(activity.getString(R.string.mobile_update_notification_title, release.version))
            .setContentText(activity.getString(R.string.mobile_update_notification_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(release.notes.ifBlank { activity.getString(R.string.mobile_update_notification_text) }))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(activity).notify(NOTIFICATION_ID, notification)
            return true
        } catch (_: SecurityException) {
            return false
        }
    }

    private fun showDialog(activity: Activity, release: Release) {
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(activity.getString(R.string.mobile_update_available, release.version))
            .setMessage(release.notes.take(2500).ifBlank { activity.getString(R.string.mobile_update_notification_text) })
            .setPositiveButton(R.string.mobile_update_install) { _, _ -> download(activity, release) }
            .setNegativeButton(R.string.mobile_update_later, null)
            .show()
    }

    private fun download(activity: Activity, release: Release) {
        MessageHelpers.showMessage(activity, activity.getString(R.string.mobile_update_downloading))
        val context = activity.applicationContext
        Thread {
            try {
                val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                val file = File(dir, "HayTube-${release.version}.apk")
                val connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                }
                try {
                    if (connection.responseCode != 200) throw IOException("APK indirme hatası: HTTP ${connection.responseCode}")
                    connection.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
                } finally {
                    connection.disconnect()
                }

                // Never send an unrelated or corrupted APK to Android's installer.
                if (!file.isFile || file.length() <= 0L) {
                    throw IOException("İndirilen APK dosyası boş veya eksik")
                }
                val archive = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
                    ?: throw IOException("İndirilen dosya geçerli bir APK değil")
                if (archive.packageName != context.packageName) {
                    throw IOException("İndirilen APK bu HayTube uygulamasıyla eşleşmiyor")
                }

                main.post { if (!activity.isFinishing && !activity.isDestroyed) install(activity, file) }
            } catch (_: Exception) {
                main.post { if (!activity.isFinishing && !activity.isDestroyed) MessageHelpers.showMessage(activity, context.getString(R.string.mobile_update_error)) }
            }
        }.start()
    }

    private fun install(activity: Activity, file: File) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            MessageHelpers.showLongMessage(activity, activity.getString(R.string.mobile_update_permission))
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", file)
        activity.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
