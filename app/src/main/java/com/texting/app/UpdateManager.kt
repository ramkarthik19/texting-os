package com.texting.app

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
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
    private const val PREFS = "texting_updates"
    private const val DOWNLOAD_ID = "download_id"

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
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().remove(DOWNLOAD_ID).apply()
                return@withContext "You're up to date."
            }

            val existingStatus = getDownloadStatus(activity)
            if (existingStatus != null) return@withContext existingStatus

            val apkUrl = manifest.getString("apkUrl")
            val versionName = manifest.getString("versionName")
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("Texting update $versionName")
                .setDescription("Downloading update.")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "Texting-$versionName.apk"
                )

            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = manager.enqueue(request)
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong(DOWNLOAD_ID, id).apply()
            "Update downloading..."
        } catch (e: Exception) {
            "Couldn't check for updates: ${e.localizedMessage ?: "network or release error"}"
        }
    }

    fun getDownloadStatus(context: Context): String? {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(DOWNLOAD_ID, -1L)
        if (id == -1L) return null

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(id)
        manager.query(query).use { cursor ->
            if (!cursor.moveToFirst()) return "Update download not found. Check for updates again."
            return when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> "Update downloaded. Tap Install update."
                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_RUNNING,
                DownloadManager.STATUS_PAUSED -> "Update downloading..."
                else -> {
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().remove(DOWNLOAD_ID).apply()
                    "Update download failed. Check for updates again."
                }
            }
        }
    }

    fun installDownloadedUpdate(context: Context) {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(DOWNLOAD_ID, -1L)
        require(id != -1L) { "No downloaded update is available." }
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return
        }

        val downloadedUri = requireNotNull(manager.getUriForDownloadedFile(id)) {
            "The update APK is not ready yet."
        }
        val updateDirectory = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updateDirectory, "Texting-update.apk")
        context.contentResolver.openInputStream(downloadedUri).use { input ->
            requireNotNull(input) { "Unable to read the downloaded update." }
            apkFile.outputStream().use { output -> input.copyTo(output) }
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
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
