package com.example.engine

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val body: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val publishedAt: String,
    val isNewer: Boolean,
)

/**
 * Pemeriksa rilis terbaru langsung dari GitHub Releases API publik (tanpa API key).
 */
object GitHubReleaseChecker {

    private val REPO_RE = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

    fun normalizeRepo(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix("/")
            .removeSuffix(".git")
        return cleaned
    }

    fun isValidRepoSlug(slug: String): Boolean = REPO_RE.matches(slug.trim())

    fun fetchLatestRelease(repoSlug: String, currentVersion: String): GitHubReleaseInfo {
        val clean = normalizeRepo(repoSlug)
        require(isValidRepoSlug(clean)) { "Format repo tidak valid. Gunakan format: owner/repo" }

        val url = URL("https://api.github.com/repos/$clean/releases/latest")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "FotoTiangStudio-Android")
        }
        try {
            val code = conn.responseCode
            if (code == 404) {
                throw IllegalStateException("Belum ada rilis publik di repository $clean.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API mengembalikan status $code.")
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(text)
            val tag = json.optString("tag_name").trim()
            val name = json.optString("name").ifBlank { tag }
            val body = json.optString("body").trim()
            val htmlUrl = json.optString("html_url").ifBlank { "https://github.com/$clean/releases/latest" }
            val publishedAt = json.optString("published_at").take(10)

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name").lowercase()
                    if (assetName.endsWith(".apk")) {
                        apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                        break
                    }
                }
            }

            return GitHubReleaseInfo(
                tagName = tag,
                title = name,
                body = body,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                publishedAt = publishedAt,
                isNewer = isVersionNewer(tag, currentVersion),
            )
        } finally {
            conn.disconnect()
        }
    }

    /** Bandingkan versi semantik (misal: "v1.0.4" > "1.0" atau "v1.2" > "1.1.9"). */
    fun isVersionNewer(remoteTag: String, localVersion: String): Boolean {
        val rParts = parseVersionParts(remoteTag)
        val lParts = parseVersionParts(localVersion)
        if (rParts.isEmpty()) return false
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+").findAll(clean).mapNotNull { it.value.toIntOrNull() }.take(4).toList()
    }
}
