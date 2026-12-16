package com.sour.duoremote.protocol.api

import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Result of checking GitHub Releases for a newer DuoRemote build. */
sealed interface UpdateResult {
    data class Available(val version: String, val url: String, val notes: String) : UpdateResult
    data object UpToDate : UpdateResult
    data class Failed(val message: String) : UpdateResult
}

data class ReleaseInfo(
    val tagName: String,
    val version: String,
    val htmlUrl: String,
    val notes: String,
)

/**
 * Lightweight update checker against the public GitHub Releases API.
 * It only reports a newer tagged release and its download page; it never installs files.
 */
object UpdateChecker {

    const val REPO = "0sour/uuremote-duo"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun check(currentVersion: String): UpdateResult {
        return runCatching {
            val request = Request.Builder()
                .url(LATEST_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "DuoRemote/$currentVersion")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.code == 404 -> UpdateResult.Failed("仓库尚未发布 Release")
                    !response.isSuccessful -> UpdateResult.Failed("检查更新失败（HTTP ${response.code}）")
                    else -> {
                        val info = parseRelease(body)
                            ?: return@use UpdateResult.Failed("更新信息格式无效")
                        if (info.version.isBlank()) {
                            UpdateResult.Failed("Release 缺少版本号")
                        } else if (isNewerVersion(info.version, currentVersion)) {
                            UpdateResult.Available(info.version, info.htmlUrl, info.notes)
                        } else {
                            UpdateResult.UpToDate
                        }
                    }
                }
            }
        }.getOrElse { error ->
            UpdateResult.Failed("检查更新失败：${error.message ?: "网络不可用"}")
        }
    }

    internal fun parseRelease(json: String): ReleaseInfo? {
        return runCatching {
            val obj = JsonParser.parseString(json).asJsonObject
            val tag = obj.get("tag_name")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val url = obj.get("html_url")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val notes = obj.get("body")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            ReleaseInfo(
                tagName = tag,
                version = normalizeVersion(tag),
                htmlUrl = url,
                notes = notes,
            )
        }.getOrNull()
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')

    /** Numeric dotted-version comparison: v0.4.1 is newer than 0.4.0; suffixes are ignored. */
    fun isNewerVersion(latest: String, current: String): Boolean {
        val left = versionParts(latest)
        val right = versionParts(current)
        val size = maxOf(left.size, right.size)
        for (i in 0 until size) {
            val a = left.getOrElse(i) { 0 }
            val b = right.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun versionParts(value: String): List<Int> =
        normalizeVersion(value)
            .split('.', '_')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
}
