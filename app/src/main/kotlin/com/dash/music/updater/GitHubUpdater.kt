package com.dash.music.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.dash.music.BuildConfig
import com.dash.music.debug.DebugLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateStatus {
    data object Idle : UpdateStatus()
    data object Checking : UpdateStatus()
    data class Downloading(val percent: Int, val version: String) : UpdateStatus()
    data class UpToDate(val currentVersion: String) : UpdateStatus()
    data class Installing(val version: String) : UpdateStatus()
    data class Error(val message: String) : UpdateStatus()
}

/**
 * Downloads the latest APK from GitHub Releases (Dashu4/Dash-Player) and hands it
 * straight to Android's package installer via FileProvider.
 * Note: Non-root Android always requires one user tap on the system "Install" dialog.
 */
object GitHubUpdater {
    private const val REPO = "Dashu4/Dash-Player"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"

    suspend fun checkAndDownloadLatest(
        context: Context,
        githubToken: String,
        onStatus: (UpdateStatus) -> Unit
    ) {
        onStatus(UpdateStatus.Checking)
        withContext(Dispatchers.IO) {
            try {
                val conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "DashPlayer/${BuildConfig.VERSION_NAME}")
                    if (githubToken.isNotBlank()) {
                        setRequestProperty("Authorization", "Bearer ${githubToken.trim()}")
                    }
                }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                    val hint = if (githubToken.isBlank()) {
                        "Repo is private or has no release. Make repo public or enter a GitHub token in Settings."
                    } else {
                        "No release found (HTTP $code). Check your GitHub token."
                    }
                    onStatus(UpdateStatus.Error(hint))
                    conn.disconnect()
                    return@withContext
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    onStatus(UpdateStatus.Error("GitHub error (HTTP $code)"))
                    conn.disconnect()
                    return@withContext
                }

                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim().removePrefix("v")
                if (tag.isNotEmpty() && !isNewerVersion(tag, BuildConfig.VERSION_NAME)) {
                    onStatus(UpdateStatus.UpToDate(BuildConfig.VERSION_NAME))
                    return@withContext
                }

                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                var apkAssetApiUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            apkAssetApiUrl = asset.optString("url")
                            break
                        }
                    }
                }

                val downloadUrl = if (githubToken.isNotBlank() && !apkAssetApiUrl.isNullOrBlank()) {
                    apkAssetApiUrl
                } else {
                    apkUrl
                }

                if (downloadUrl.isNullOrBlank()) {
                    onStatus(UpdateStatus.Error("No .apk asset found in release v$tag"))
                    return@withContext
                }

                onStatus(UpdateStatus.Downloading(0, tag))
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updatesDir, "DashPlayer-latest.apk")

                val dlConn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 10000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "DashPlayer/${BuildConfig.VERSION_NAME}")
                    if (githubToken.isNotBlank()) {
                        setRequestProperty("Authorization", "Bearer ${githubToken.trim()}")
                        setRequestProperty("Accept", "application/octet-stream")
                    }
                }
                if (dlConn.responseCode != HttpURLConnection.HTTP_OK) {
                    onStatus(UpdateStatus.Error("Download failed (HTTP ${dlConn.responseCode})"))
                    dlConn.disconnect()
                    return@withContext
                }

                val total = dlConn.contentLengthLong.coerceAtLeast(1L)
                var downloaded = 0L
                var lastPct = -1
                dlConn.inputStream.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onStatus(UpdateStatus.Downloading(pct, tag))
                            }
                        }
                    }
                }
                dlConn.disconnect()

                DebugLogger.log("Updater", "Downloaded v$tag (${apkFile.length()} bytes)")
                onStatus(UpdateStatus.Installing(tag))
                withContext(Dispatchers.Main) {
                    launchInstaller(context, apkFile, onStatus)
                }
            } catch (e: Exception) {
                DebugLogger.log("Updater", "Update failed: ${e.message}")
                onStatus(UpdateStatus.Error(e.message ?: "Update failed"))
            }
        }
    }

    private fun launchInstaller(
        context: Context,
        apkFile: File,
        onStatus: (UpdateStatus) -> Unit
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
                onStatus(UpdateStatus.Error("Allow 'Install unknown apps' then tap Update again."))
                return
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        } catch (e: Exception) {
            onStatus(UpdateStatus.Error("Could not launch installer: ${e.message}"))
        }
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.toIntOrNull() ?: 0 }
        val max = maxOf(rParts.size, lParts.size)
        for (i in 0 until max) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
