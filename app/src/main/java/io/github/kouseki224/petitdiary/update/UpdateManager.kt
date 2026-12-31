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
    val versionName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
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

internal object ReleaseUpdateParser {
    data class Asset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val sha256: String,
    )

    data class Release(
        val tagName: String,
        val versionName: String,
        val body: String,
        val assets: List<Asset>,
        val prerelease: Boolean,
        val draft: Boolean,
    )

    private val SHA256_PATTERN = Regex("^[0-9a-f]{64}$")

    fun parseRelease(raw: String): Release {
        val root = runCatching { JSONObject(raw) }.getOrElse { throw UpdateException("更新信息格式错误") }
        val tag = root.optString("tag_name", "").trim()
        if (tag.isEmpty()) throw UpdateException("更新信息缺少版本标签")
        val assets = ArrayList<Asset>()
        val array = root.optJSONArray("assets")
        if (array != null) {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name", "").trim()
                val url = item.optString("browser_download_url", "").trim()
                if (name.isEmpty() || url.isEmpty()) continue
                assets += Asset(
                    name = name,
                    downloadUrl = url,
                    sizeBytes = item.optLong("size", 0L).coerceAtLeast(0L),
                    sha256 = parseDigest(item.optString("digest", "")),
                )
            }
        }
        return Release(
            tagName = tag,
            versionName = normalizeVersion(tag),
            body = root.optString("body", ""),
            assets = assets,
            prerelease = root.optBoolean("prerelease", false),
            draft = root.optBoolean("draft", false),
        )
    }

    fun normalizeVersion(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

    fun parseVersion(raw: String): List<Int>? {
        val core = normalizeVersion(raw).substringBefore('-').substringBefore('+')
        if (core.isBlank()) return null
        val parts = core.split('.')
        if (parts.size > 4) return null
        val numbers = parts.map { it.toIntOrNull() ?: return null }
        return if (numbers.any { it < 0 }) null else numbers
    }

    fun compareVersions(a: List<Int>, b: List<Int>): Int {
        val count = maxOf(a.size, b.size)
        for (i in 0 until count) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun selectApkAsset(assets: List<Asset>, versionName: String): Asset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        return apks.firstOrNull { it.name == "PetitDiary-$versionName-arm64-v8a.apk" }
            ?: apks.firstOrNull {
                it.name.contains("-$versionName-") && it.name.contains("arm64-v8a", ignoreCase = true)
            }
    }

    fun selectChecksumsAsset(assets: List<Asset>): Asset? =
        assets.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }

    fun parseShaForApk(text: String, apkName: String): String? {
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) continue
            val hash = parts[0].trim().lowercase()
            if (!SHA256_PATTERN.matches(hash)) continue
            val fileName = parts[1].trim().trimStart('*').substringAfterLast('/')
            if (fileName == apkName) return hash
        }
        return null
    }

    fun parseNotes(body: String): List<String> {
        val notes = ArrayList<String>()
        var inUpdates = false
        for (raw in body.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("## ")) {
                if (inUpdates) break
                continue
            }
            if (line.startsWith("### ")) {
                if (inUpdates) break
                val title = line.removePrefix("### ").trim()
                inUpdates = title == "更新内容" || title == "更新日志"
                continue
            }
            if (!inUpdates || line.startsWith("#### ")) continue
            if (line.startsWith("- ") || line.startsWith("* ")) {
                val note = line.substring(2).replace("**", "").replace("`", "").trim()
                if (note.isNotEmpty()) notes += note
            }
        }
        return notes.take(12)
    }

    private fun parseDigest(raw: String): String {
        val value = raw.trim().lowercase()
        val hash = if (value.startsWith("sha256:")) value.removePrefix("sha256:") else value
        return if (SHA256_PATTERN.matches(hash)) hash else ""
    }
}

object UpdateManager {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    private const val MAX_RELEASE_BYTES = 512 * 1024
    private const val MAX_CHECKSUM_BYTES = 16 * 1024
    private const val MAX_APK_BYTES = 300L * 1024L * 1024L
    private const val BUFFER_SIZE = 64 * 1024
    private const val PROGRESS_STEP_BYTES = 256L * 1024L
    private val REPOSITORY_PATTERN = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

    val repository: String get() = BuildConfig.UPDATE_REPOSITORY.trim()
    val apiBaseUrl: String get() = BuildConfig.UPDATE_API_BASE.trim().trimEnd('/')
    val isConfigured: Boolean get() = REPOSITORY_PATTERN.matches(repository) && isAllowedUrl(apiBaseUrl)
    val currentVersionName: String get() = BuildConfig.VERSION_NAME
    val currentVersionCode: Int get() = BuildConfig.VERSION_CODE

    private fun isAllowedUrl(url: String): Boolean =
        url.startsWith("https://") || (BuildConfig.DEBUG && url.startsWith("http://"))

    suspend fun checkForUpdate(): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        try {
            if (!isConfigured) throw UpdateException("更新源尚未配置")
            val raw = readText(
                url = "$apiBaseUrl/repos/$repository/releases/latest",
                maxBytes = MAX_RELEASE_BYTES,
                accept = "application/vnd.github+json",
                notFoundMessage = "暂无可用的正式版本",
            )
            val release = ReleaseUpdateParser.parseRelease(raw)
            if (release.draft || release.prerelease) throw UpdateException("暂无可用的正式版本")
            val current = ReleaseUpdateParser.parseVersion(BuildConfig.VERSION_NAME)
                ?: throw UpdateException("当前版本号格式异常")
            val latest = ReleaseUpdateParser.parseVersion(release.tagName)
                ?: throw UpdateException("发布版本号格式异常")
            val result = if (ReleaseUpdateParser.compareVersions(latest, current) <= 0) {
                UpdateCheckResult.UpToDate
            } else {
                val apk = ReleaseUpdateParser.selectApkAsset(release.assets, release.versionName)
                    ?: throw UpdateException("发布页中未找到可用安装包")
                if (apk.sizeBytes <= 0L || apk.sizeBytes > MAX_APK_BYTES) {
                    throw UpdateException("安装包大小异常")
                }
                if (!isAllowedUrl(apk.downloadUrl)) {
                    throw UpdateException("更新地址必须使用 HTTPS")
                }
                val sha = apk.sha256.ifEmpty { fetchChecksum(release.assets, apk.name) }
                    ?: throw UpdateException("安装包缺少校验信息")
                UpdateCheckResult.Available(
                    UpdateInfo(
                        versionName = release.versionName,
                        apkUrl = apk.downloadUrl,
                        sizeBytes = apk.sizeBytes,
                        sha256 = sha,
                        notes = ReleaseUpdateParser.parseNotes(release.body),
                    )
                )
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun fetchChecksum(assets: List<ReleaseUpdateParser.Asset>, apkName: String): String? {
        val sums = ReleaseUpdateParser.selectChecksumsAsset(assets) ?: return null
        if (!isAllowedUrl(sums.downloadUrl)) return null
        val text = readText(
            url = sums.downloadUrl,
            maxBytes = MAX_CHECKSUM_BYTES,
            accept = "text/plain",
            notFoundMessage = "校验文件不存在",
        )
        return ReleaseUpdateParser.parseShaForApk(text, apkName)
    }

    private fun readText(url: String, maxBytes: Int, accept: String, notFoundMessage: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "PetitDiary/${BuildConfig.VERSION_NAME} (Android)")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                val message = when (code) {
                    HttpURLConnection.HTTP_NOT_FOUND -> notFoundMessage
                    HttpURLConnection.HTTP_FORBIDDEN, 429 -> "检查更新过于频繁，请稍后重试"
                    else -> "更新服务暂时不可用（$code）"
                }
                throw UpdateException(message)
            }
            val bytes = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw UpdateException("更新信息过大")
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
            val cacheName = info.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
            val target = File(dir, "update-$cacheName.apk")
            val part = File(dir, "update-$cacheName-${System.nanoTime()}.apk.part")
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
                    throw UpdateException("安装包大小与更新信息不一致")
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
                    throw UpdateException("安装包信息与更新内容不一致")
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
            archive.versionName == info.versionName &&
            archive.longVersionCode > BuildConfig.VERSION_CODE.toLong()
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

    suspend fun installApk(context: Context, file: File, info: UpdateInfo): UpdateInstallStart = withContext(Dispatchers.IO) {
        if (!file.exists()) throw UpdateException("安装包不存在，请重新下载")
        if (!canInstallPackages(context)) return@withContext UpdateInstallStart.NEEDS_PERMISSION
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
        UpdateInstallStart.STARTED
    }

    private fun networkMessage(e: IOException): String = when (e) {
        is UnknownHostException, is ConnectException, is SocketTimeoutException -> "网络连接失败，请检查网络后重试"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "网络请求失败，请稍后重试"
    }
}
