package io.github.kouseki224.petitdiary.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.github.kouseki224.petitdiary.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest

data class UpdateInfo(
    val channel: String,
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val minSupportedVersionCode: Int,
    val force: Boolean,
    val publishedAt: String,
    val notes: List<String>,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class Available(val info: UpdateInfo) : UpdateCheckResult
}

enum class UpdateInstallStart {
    STARTED,
    NEEDS_PERMISSION,
}

class UpdateException(message: String) : Exception(message)

object UpdateManager {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    private const val MAX_MANIFEST_BYTES = 256 * 1024
    private const val MAX_APK_BYTES = 300L * 1024L * 1024L
    private const val BUFFER_SIZE = 64 * 1024
    private const val PROGRESS_STEP_BYTES = 256L * 1024L
    private val SHA256_PATTERN = Regex("^[0-9a-f]{64}$")

    val manifestUrl: String get() = BuildConfig.UPDATE_MANIFEST_URL.trim()
    val isConfigured: Boolean get() = manifestUrl.isNotEmpty()
    val currentVersionName: String get() = BuildConfig.VERSION_NAME
    val currentVersionCode: Int get() = BuildConfig.VERSION_CODE

    suspend fun checkForUpdate(): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        try {
            if (!isConfigured) throw UpdateException("更新源尚未配置")
            val raw = readManifest(manifestUrl)
            val info = parseManifest(raw)
            val result = if (info.versionCode <= BuildConfig.VERSION_CODE) {
                UpdateCheckResult.UpToDate
            } else {
                UpdateCheckResult.Available(info)
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun parseManifest(raw: String): UpdateInfo {
        val root = runCatching { JSONObject(raw) }
            .getOrElse { throw UpdateException("更新清单格式错误") }
        val versionCode = root.optInt("versionCode", 0)
        val versionName = root.optString("versionName", "").trim()
        val apkUrl = root.optString("apkUrl", "").trim()
        if (versionCode <= 0 || versionName.isEmpty() || apkUrl.isEmpty()) {
            throw UpdateException("更新清单缺少必要字段")
        }
        if (!apkUrl.startsWith("https://") && !(BuildConfig.DEBUG && apkUrl.startsWith("http://"))) {
            throw UpdateException("更新地址必须使用 HTTPS")
        }
        val sha256 = root.optString("sha256", "").trim().lowercase()
        if (!SHA256_PATTERN.matches(sha256)) {
            throw UpdateException("更新清单校验值格式错误")
        }
        val minSupported = root.optInt("minSupportedVersionCode", 0).coerceAtLeast(0)
        val size = root.optLong("size", root.optLong("sizeBytes", 0L)).coerceAtLeast(0L)
        if (size > MAX_APK_BYTES) throw UpdateException("安装包大小超出限制")
        val notes = ArrayList<String>()
        val notesArr = root.optJSONArray("notes")
        if (notesArr is JSONArray) {
            for (i in 0 until notesArr.length()) {
                val line = notesArr.optString(i, "").trim()
                if (line.isNotEmpty()) notes.add(line)
            }
        } else {
            root.optString("notes", "").lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { notes.add(it) }
        }
        return UpdateInfo(
            channel = root.optString("channel", "stable").trim().ifEmpty { "stable" },
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            sizeBytes = size,
            sha256 = sha256,
            minSupportedVersionCode = minSupported,
            force = root.optBoolean("force", false) || BuildConfig.VERSION_CODE < minSupported,
            publishedAt = root.optString("publishedAt", "").trim(),
            notes = notes.take(12),
        )
    }

    private fun readManifest(urlText: String): String {
        val separator = if (urlText.contains('?')) '&' else '?'
        val url = URL("$urlText${separator}ts=${System.currentTimeMillis()}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "PetitDiary/${BuildConfig.VERSION_NAME} (Android)")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw UpdateException("更新服务暂时不可用（$code）")
            }
            val bytes = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_MANIFEST_BYTES) throw UpdateException("更新清单过大")
                }
                out.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw UpdateException(networkMessage(e))
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float, Long, Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "updates").apply { mkdirs() }
            val target = File(dir, "update-${info.versionCode}.apk")
            val part = File(dir, "update-${info.versionCode}.apk.part")
            if (target.exists() && verifyApk(context, target, info, reportSha = true)) {
                withContext(Dispatchers.Main.immediate) { onProgress(1f, target.length(), target.length()) }
                return@withContext Result.success(target)
            }
            if (target.exists()) target.delete()
            part.delete()

            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                useCaches = false
                instanceFollowRedirects = true
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "PetitDiary/${BuildConfig.VERSION_NAME} (Android)")
            }
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    throw UpdateException("安装包下载失败（$code）")
                }
                val contentLength = conn.contentLengthLong
                val total = if (contentLength > 0) contentLength else info.sizeBytes
                if (total > MAX_APK_BYTES) throw UpdateException("安装包大小超出限制")
                if (contentLength > 0 && info.sizeBytes > 0 && contentLength != info.sizeBytes) {
                    throw UpdateException("安装包大小与更新清单不一致")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastReported = 0L
                conn.inputStream.use { input ->
                    java.io.FileOutputStream(part).use { output ->
                        val buf = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            downloaded += n
                            if (downloaded > MAX_APK_BYTES) throw UpdateException("安装包大小超出限制")
                            if (downloaded - lastReported >= PROGRESS_STEP_BYTES) {
                                lastReported = downloaded
                                val fraction = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                                withContext(Dispatchers.Main.immediate) {
                                    onProgress(fraction, downloaded, total)
                                }
                            }
                        }
                        output.flush()
                    }
                }
                if (total > 0 && downloaded != total) {
                    throw UpdateException("安装包下载不完整，请重试")
                }
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha.equals(info.sha256, ignoreCase = true)) {
                    throw UpdateException("安装包校验失败，请重试")
                }
                if (!verifyApk(context, part, info, reportSha = false)) {
                    throw UpdateException("安装包信息与更新清单不一致")
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                withContext(Dispatchers.Main.immediate) { onProgress(1f, downloaded, downloaded) }
                cleanOldUpdates(dir, keep = target)
                Result.success(target)
            } catch (e: CancellationException) {
                runCatching { part.delete() }
                throw e
            } catch (e: UpdateException) {
                runCatching { part.delete() }
                Result.failure(e)
            } catch (e: IOException) {
                runCatching { part.delete() }
                Result.failure(UpdateException(networkMessage(e)))
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun cleanOldUpdates(dir: File, keep: File) {
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.name.startsWith("update-") && file.name != keep.name) file.delete()
            }
        }
    }

    private fun verifyApk(context: Context, file: File, info: UpdateInfo, reportSha: Boolean = true): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        if (info.sizeBytes > 0 && file.length() != info.sizeBytes) return false
        if (reportSha) {
            val sha = sha256Of(file)
            if (!sha.equals(info.sha256, ignoreCase = true)) return false
        }
        val archive = archiveInfo(context, file) ?: return false
        return archive.packageName == context.packageName &&
            archive.longVersionCode == info.versionCode.toLong()
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(BUFFER_SIZE)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun archiveInfo(context: Context, file: File): android.content.pm.PackageInfo? =
        if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageArchiveInfo(
                file.absolutePath,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun installApk(context: Context, file: File, info: UpdateInfo): UpdateInstallStart {
        if (!file.exists()) throw UpdateException("安装包不存在，请重新下载")
        if (!canInstallPackages(context)) return UpdateInstallStart.NEEDS_PERMISSION
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("base.apk", 0, file.length()).use { output ->
                        input.copyTo(output, BUFFER_SIZE)
                        session.fsync(output)
                    }
                }
                val resultIntent = Intent(context, UpdateInstallReceiver::class.java)
                    .setAction(UpdateInstallReceiver.ACTION_INSTALL_RESULT)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(context, sessionId, resultIntent, flags)
                session.commit(pending.intentSender)
            }
        } catch (t: Throwable) {
            runCatching { installer.abandonSession(sessionId) }
            throw UpdateException("无法启动安装：${t.message ?: "未知错误"}")
        }
        return UpdateInstallStart.STARTED
    }

    private fun networkMessage(e: IOException): String = when (e) {
        is UnknownHostException, is ConnectException, is SocketTimeoutException -> "网络连接失败，请检查网络后重试"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "网络请求失败，请稍后重试"
    }
}
