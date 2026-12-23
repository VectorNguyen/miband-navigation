package com.vector.mibandnav.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val releaseNotes: String,
    val htmlUrl: String
)

/**
 * Lightweight self-updater that checks GitHub Releases for a newer signed MiBandNav APK,
 * downloads it into app cache, and opens Android's native update dialog via FileProvider.
 */
object GitHubReleaseUpdater {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/VectorNguyen/miband-navigation/releases/latest"

    fun checkLatestRelease(currentVersionName: String): Result<GitHubReleaseInfo?> {
        return runCatching {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MiBandNav/$currentVersionName")
            }
            try {
                if (conn.responseCode == 404) {
                    return@runCatching null
                }
                if (conn.responseCode !in 200..299) {
                    error("GitHub API HTTP ${conn.responseCode}")
                }
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseLatestReleaseJson(raw)
            } finally {
                conn.disconnect()
            }
        }
    }

    internal fun parseLatestReleaseJson(rawJson: String): GitHubReleaseInfo? {
        val root = JSONObject(rawJson)
        val tagName = root.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null
        val releaseName = root.optString("name", tagName).trim()
        val releaseNotes = root.optString("body", "").trim()
        val htmlUrl = root.optString("html_url", "https://github.com/VectorNguyen/miband-navigation/releases")

        val assets = root.optJSONArray("assets") ?: return null
        var preferredUrl = ""
        var preferredSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val url = asset.optString("browser_download_url", "")
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotEmpty()) {
                val isReleaseApk = name.contains("release", ignoreCase = true) ||
                    !name.contains("debug", ignoreCase = true)
                if (preferredUrl.isEmpty() || isReleaseApk) {
                    preferredUrl = url
                    preferredSize = asset.optLong("size", 0L)
                    if (isReleaseApk) break
                }
            }
        }
        if (preferredUrl.isEmpty()) return null

        return GitHubReleaseInfo(
            tagName = tagName,
            releaseName = releaseName,
            apkDownloadUrl = preferredUrl,
            apkSizeBytes = preferredSize,
            releaseNotes = releaseNotes,
            htmlUrl = htmlUrl
        )
    }

    fun isNewerVersion(currentVersion: String, latestTag: String): Boolean {
        val curParts = parseVersionParts(currentVersion)
        val newParts = parseVersionParts(latestTag)
        val maxLen = maxOf(curParts.size, newParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val n = newParts.getOrElse(i) { 0 }
            if (n > c) return true
            if (n < c) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".").map { part ->
            part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun downloadApkToCache(context: Context, downloadUrl: String): Result<File> {
        return runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "mibandnav-latest.apk")
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "MiBandNav-Updater")
            }
            try {
                if (conn.responseCode !in 200..299) {
                    error("Tải APK thất bại (HTTP ${conn.responseCode})")
                }
                conn.inputStream.use { input ->
                    targetFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            } finally {
                conn.disconnect()
            }
            targetFile
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { context.startActivity(permIntent) }
            return false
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
        return true
    }
}
