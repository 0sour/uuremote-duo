package com.sour.duoremote.data.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.sour.duoremote.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Downloads and verifies an update APK.
 *
 * The download uses its own client, never UuApiClient, so update requests cannot carry login
 * cookies or UU signing headers.
 */
class UpdateDownloader(private val context: Context) {

    companion object {
        private const val FILE_PREFIX = "duo-remote-"

        /** Builds a safe, versioned APK filename for the update directory. */
        fun apkFileName(tag: String): String {
            val safe = tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
            return "$FILE_PREFIX$safe.apk"
        }

        /** A local APK is reusable only when it exists, is non-empty and matches the size. */
        fun isValidApk(file: File, expectedSize: Long): Boolean {
            if (expectedSize <= 0) return false
            return file.exists() && file.isFile && file.length() == expectedSize && file.length() > 0
        }

        /**
         * Identity check for a locally parsed APK archive. Kept as a pure helper for tests and
         * diagnostics; the full versionCode/package/signature check runs in [verifyApk].
         */
        fun matchesRelease(
            pkg: String?,
            versionName: String?,
            expectedPackage: String,
            tag: String,
        ): Boolean {
            if (pkg == null || versionName == null) return false
            return pkg == expectedPackage && versionName == tag.removePrefix("v")
        }

        /** Pure versionCode gate used before/alongside the PackageManager archive check. */
        fun acceptsVersionCode(
            archiveVersionCode: Long,
            manifestVersionCode: Long,
            currentVersionCode: Int,
        ): Boolean = archiveVersionCode == manifestVersionCode &&
            archiveVersionCode > currentVersionCode.toLong()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun download(
        info: UpdateInfo,
        source: UpdateSource,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val url = info.downloadUrl(source)
            ?: return@withContext Result.failure(IOException("该下载源不可用"))
        val dir = updatesDir()
        dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) }
            ?.forEach { runCatching { it.delete() } }
        val target = File(dir, apkFileName(info.tag))
        target.delete()

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "DuoRemote/${BuildConfig.VERSION_NAME}")
                .build()
            val call = client.newCall(request)
            val job = currentCoroutineContext()[Job]
            val cancelHandle = job?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("空响应")
                    val contentLength = body.contentLength()
                    val total = info.size
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    var lastEmit = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 150L || downloaded >= total) {
                                    lastEmit = now
                                    onProgress(downloaded, total)
                                }
                            }
                            output.flush()
                        }
                    }
                    if (contentLength >= 0 && downloaded != contentLength) {
                        throw IOException("下载长度不一致：$downloaded/$contentLength 字节")
                    }
                    if (target.length() != info.size) {
                        throw IOException("安装包大小不一致")
                    }
                    val actualSha = digest.digest().toHex()
                    if (!actualSha.equals(info.sha256, ignoreCase = true)) {
                        throw IOException("SHA-256 校验失败")
                    }
                    verifyApk(target, info)
                    Result.success(target)
                }
            } finally {
                cancelHandle?.dispose()
            }
        } catch (e: CancellationException) {
            target.delete()
            throw e
        } catch (e: Exception) {
            target.delete()
            Result.failure(e)
        }
    }

    /**
     * Verifies package name, versionCode and the signing certificate. The Android installer
     * enforces the signature too; failing early gives a useful message instead of a generic
     * "应用未安装".
     */
    private fun verifyApk(file: File, info: UpdateInfo) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IOException("无法解析安装包")
        if (archive.packageName != context.packageName) {
            throw IOException("安装包包名不匹配")
        }
        val archiveCode = versionCodeOf(archive)
        if (!acceptsVersionCode(archiveCode, info.versionCode, BuildConfig.VERSION_CODE)) {
            when {
                archiveCode != info.versionCode -> throw IOException("安装包版本号与清单不一致")
                else -> throw IOException("安装包版本不高于当前版本")
            }
        }
        val expected = signaturesOf(pm.getPackageInfo(context.packageName, flags))
        val actual = signaturesOf(archive)
        if (expected.isEmpty() || actual.isEmpty() || expected.intersect(actual).isEmpty()) {
            throw IOException("安装包签名与当前应用不一致")
        }
    }

    fun hasInstallPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        } catch (_: Exception) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    fun install(apkFile: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        // Some Android 14 package-installer trampolines only inherit the URI grant when the
        // intent also carries ClipData; grant explicitly to the known installer packages too.
        runCatching { context.grantUriPermission("com.android.packageinstaller", uri, flags) }
        runCatching { context.grantUriPermission("com.google.android.packageinstaller", uri, flags) }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newUri(context.contentResolver, "duoremote-update", uri)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or flags)
        }
        context.startActivity(intent)
    }

    private fun updatesDir(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "updates").apply { mkdirs() }
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }

    @Suppress("DEPRECATION")
    private fun signaturesOf(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { it.toCharsString() }.toSet()
    }

    private fun ByteArray.toHex(): String {
        val digits = "0123456789abcdef"
        return buildString(size * 2) {
            for (byte in this@toHex) {
                val value = byte.toInt() and 0xff
                append(digits[value ushr 4])
                append(digits[value and 0x0f])
            }
        }
    }
}
