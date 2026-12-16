package com.sour.duoremote.data.update

import android.os.Build
import com.sour.duoremote.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Reads the DuoRemote update manifest from the domestic primary source and the GitHub raw
 * fallback. It uses its own OkHttpClient so UU API cookies, Authorization headers and signing
 * interceptors can never leak into update checks.
 */
class UpdateClient(
    private val client: OkHttpClient = defaultClient(),
    private val manifestUrls: List<String> = MANIFEST_URLS,
    private val versionName: String = BuildConfig.VERSION_NAME,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) {

    suspend fun check(currentVersionCode: Int): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (url in manifestUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache")
                    .header("User-Agent", "DuoRemote/$versionName")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body?.string()
                        ?: throw IOException("empty response")
                    val info = UpdateManifestParser.parse(body)
                        ?: throw IOException("invalid manifest")
                    if (info.minSdk != null && info.minSdk > sdkInt) {
                        return@withContext Result.failure(
                            IOException("当前系统版本过低，无法安装新版本"),
                        )
                    }
                    return@withContext Result.success(
                        info.takeIf { it.isNewerThan(currentVersionCode) },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IOException("无法连接更新服务器"))
    }

    companion object {
        const val SERVER_MANIFEST_URL = "https://duo-remote.sourden.xyz/update-beta.json"
        const val GITHUB_MANIFEST_URL =
            "https://raw.githubusercontent.com/0sour/uuremote-duo/main/update-beta.json"

        val MANIFEST_URLS = listOf(SERVER_MANIFEST_URL, GITHUB_MANIFEST_URL)

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(16, TimeUnit.SECONDS)
                .build()
    }
}
