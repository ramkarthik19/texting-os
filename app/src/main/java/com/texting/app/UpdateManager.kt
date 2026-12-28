package com.texting.app

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object UpdateManager {
    private const val MANIFEST_URL =
        "https://github.com/ramkarthik19/texting-os/releases/latest/download/update.json"

    suspend fun checkAndInstall(activity: Activity): String = withContext(Dispatchers.IO) {
        try {
            val manifestText = readUrl(MANIFEST_URL)
            val manifest = JSONObject(manifestText)
            val remoteVersion = manifest.getLong("versionCode")
            val packageInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
            val installedVersion = if (android.os.Build.VERSION.SDK_INT >= 28) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }

            if (remoteVersion <= installedVersion) {
                return@withContext "You're up to date."
            }

            val apkUrl = manifest.getString("apkUrl")
            val versionName = manifest.getString("versionName")
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("Texting update $versionName")
                .setDescription("Downloading update. Tap the completed download to install.")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "Texting-$versionName.apk"
                )

            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            "Update download started. Android will notify you when it's ready. Open the downloaded APK to apply the update."
        } catch (e: Exception) {
            "Couldn't check for updates: ${e.localizedMessage ?: "network or release error"}"
        }
    }

    private fun readUrl(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.setRequestProperty("Accept", "application/json")
        return try {
            if (connection.responseCode !in 200..299) {
                error("Update server returned HTTP ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
