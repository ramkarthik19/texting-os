package com.texting.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object UpdateManager {
    private const val MANIFEST_URL =
        "https://github.com/ramkarthik19/texting-os/releases/latest/download/update.json"

    suspend fun checkAndInstall(activity: Activity): String = withContext(Dispatchers.IO) {
        try {
            val manifestText = readUrl(MANIFEST_URL)
            val manifest = JSONObject(manifestText)
            val remoteVersion = manifest.getLong("versionCode")
            val packageInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
            val installedVersion = if (Build.VERSION.SDK_INT >= 28) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }

            if (remoteVersion <= installedVersion) {
                return@withContext "You're up to date."
            }

            val apkUrl = manifest.getString("apkUrl")
            val expectedHash = manifest.getString("sha256").lowercase()
            val apk = File(activity.cacheDir, "texting-update.apk")
            URL(apkUrl).openConnection().apply {
                connectTimeout = 15000
                readTimeout = 60000
            }.getInputStream().use { input ->
                apk.outputStream().use { output -> input.copyTo(output) }
            }

            val actualHash = MessageDigest.getInstance("SHA-256")
                .digest(apk.readBytes())
                .joinToString("") { "%02x".format(it) }
            if (actualHash != expectedHash) {
                apk.delete()
                return@withContext "Update verification failed. The downloaded file was rejected."
            }

            withContext(Dispatchers.Main) {
                if (!activity.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                    activity.startActivity(settingsIntent)
                } else {
                    val apkUri = FileProvider.getUriForFile(
                        activity,
                        "${activity.packageName}.fileprovider",
                        apk
                    )
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(apkUri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    activity.startActivity(installIntent)
                }
            }
            if (!activity.packageManager.canRequestPackageInstalls()) {
                "Enable 'Allow from this source', return to Texting, then check for updates again."
            } else {
                "Update downloaded and verified. Complete installation in Android."
            }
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
