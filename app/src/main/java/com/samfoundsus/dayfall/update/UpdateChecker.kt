package com.samfoundsus.dayfall.update

import android.util.Log
import com.example.BuildConfig
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val apkDownloadUrl: String,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

/**
 * Checks the public GitHub Releases API using standard [HttpURLConnection] with zero extra
 * networking dependencies.
 */
object UpdateChecker {

    private const val TAG = "Dayfall"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    fun checkForUpdate(
        repo: String = BuildConfig.GITHUB_REPO,
        currentVersionName: String = BuildConfig.VERSION_NAME,
    ): UpdateCheckResult {
        val endpoint = "https://api.github.com/repos/$repo/releases/latest"
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Dayfall/$currentVersionName")
            }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return UpdateCheckResult.Failed
            }

            val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            val release = parseLatestReleaseJson(body) ?: return UpdateCheckResult.Failed

            if (isNewerVersion(release.versionName, currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(release)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (e: Exception) {
            Log.d(TAG, "Update check skipped/failed: ${e.message}")
            UpdateCheckResult.Failed
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseLatestReleaseJson(jsonBody: String): ReleaseInfo? {
        return try {
            val root = JSONObject(jsonBody)
            val rawTag = root.optString("tag_name", "").trim()
            if (rawTag.isEmpty()) return null
            val version = rawTag.removePrefix("v").removePrefix("V")

            val assets = root.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                    apkUrl = url
                    break
                }
            }
            if (apkUrl == null) return null

            ReleaseInfo(versionName = version, apkDownloadUrl = apkUrl)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Compares major.minor.patch tuples. Returns true if [candidateVersion] is strictly newer than
     * [currentVersion]. Pre-release suffixes (e.g. `-dev.abc1234`) are considered older than the
     * matching release version.
     */
    internal fun isNewerVersion(candidateVersion: String, currentVersion: String): Boolean {
        val candidateClean = candidateVersion.trim().removePrefix("v").removePrefix("V")
        val currentClean = currentVersion.trim().removePrefix("v").removePrefix("V")

        val candidateIsPreRelease = candidateClean.contains('-')
        val currentIsPreRelease = currentClean.contains('-')

        val candidateParts = parseSemVerParts(candidateClean)
        val currentParts = parseSemVerParts(currentClean)

        for (i in 0..2) {
            if (candidateParts[i] != currentParts[i]) {
                return candidateParts[i] > currentParts[i]
            }
        }
        return currentIsPreRelease && !candidateIsPreRelease
    }

    private fun parseSemVerParts(version: String): IntArray {
        val core = version.substringBefore('-')
        val segments = core.split('.')
        return IntArray(3) { index ->
            segments.getOrNull(index)?.toIntOrNull() ?: 0
        }
    }
}
