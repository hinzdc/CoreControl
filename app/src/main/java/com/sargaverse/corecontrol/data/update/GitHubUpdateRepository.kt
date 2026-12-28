package com.sargaverse.corecontrol.data.update

import com.sargaverse.corecontrol.domain.model.AppUpdate
import com.sargaverse.corecontrol.domain.repository.UpdateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update checker backed by the public GitHub Releases API.
 *
 * The repository is public, so no token or API key is needed (and none must
 * ever be embedded in the APK). Unauthenticated requests are limited to
 * 60/hour per IP; callers throttle checks to once per day, which stays far
 * below that. Pre-releases are ignored by the `latest` endpoint, so beta
 * builds never notify stable users.
 */
class GitHubUpdateRepository(
    private val latestReleaseUrl: String = LATEST_RELEASE_URL
) : UpdateRepository {

    override suspend fun checkForUpdate(currentVersion: String): Result<AppUpdate?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = fetchLatestReleaseJson()
                parseUpdate(json, currentVersion)
            }
        }

    private fun fetchLatestReleaseJson(): JSONObject {
        val connection = (URL(latestReleaseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            // GitHub rejects API requests without a User-Agent.
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            val code = connection.responseCode
            check(code == HttpURLConnection.HTTP_OK) { "GitHub API returned HTTP $code" }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/hinzdc/CoreControl/releases/latest"

        /** Minimum time between automatic checks. */
        const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val FAILURE_RETRY_MS = 60L * 60L * 1000L

        private const val TIMEOUT_MS = 10_000
        private const val USER_AGENT = "CoreControl-Android"

        /**
         * Parses a GitHub "latest release" payload. Returns an [AppUpdate]
         * only when the release tag is a strictly newer version than
         * [currentVersion]; otherwise null.
         */
        fun parseUpdate(json: JSONObject, currentVersion: String): AppUpdate? {
            val tag = json.optString("tag_name").trim()
            val version = tag.removePrefix("v").removePrefix("V")
            if (version.isEmpty() || compareVersions(version, currentVersion) <= 0) {
                return null
            }

            val releaseUrl = json.optString("html_url").trim()
            val downloadUrl = findApkDownloadUrl(json) ?: releaseUrl
            if (downloadUrl.isEmpty()) return null

            return AppUpdate(
                version = version,
                releaseUrl = releaseUrl,
                downloadUrl = downloadUrl,
                releaseNotes = json.optString("body").trim()
            )
        }

        private fun findApkDownloadUrl(json: JSONObject): String? {
            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    val url = asset.optString("browser_download_url").trim()
                    if (url.isNotEmpty()) return url
                }
            }
            return null
        }

        /**
         * Compares dotted numeric versions ("1.2.0" vs "1.10.0").
         * A leading "v" and any "-suffix" (pre-release marker) are ignored.
         * Returns a negative value when [a] is older, 0 when equal and a
         * positive value when [a] is newer than [b].
         */
        fun compareVersions(a: String, b: String): Int {
            val partsA = versionParts(a)
            val partsB = versionParts(b)
            val length = maxOf(partsA.size, partsB.size)
            for (i in 0 until length) {
                val diff = partsA.getOrElse(i) { 0 } - partsB.getOrElse(i) { 0 }
                if (diff != 0) return diff
            }
            return 0
        }

        private fun versionParts(version: String): List<Int> =
            version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .split(".")
                .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

        /** True when an automatic check is due (never checked, or interval elapsed). */
        fun isCheckDue(lastCheckMs: Long, nowMs: Long): Boolean =
            lastCheckMs <= 0L || nowMs - lastCheckMs >= CHECK_INTERVAL_MS

        /**
         * Timestamp to store as "last check" after an attempt. A successful
         * check waits the full interval; a failed one (offline, GitHub
         * unreachable) is backdated so the next check is due after
         * [FAILURE_RETRY_MS] instead of a full day.
         */
        fun lastCheckTimestampFor(nowMs: Long, success: Boolean): Long =
            if (success) nowMs else nowMs - (CHECK_INTERVAL_MS - FAILURE_RETRY_MS)
    }
}
