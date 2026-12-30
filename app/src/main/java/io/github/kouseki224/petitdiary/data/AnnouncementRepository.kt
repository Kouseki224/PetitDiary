package io.github.kouseki224.petitdiary.data

import android.content.Context
import io.github.kouseki224.petitdiary.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

data class Announcement(
    val id: String,
    val revision: Int,
    val title: String,
    val summary: String,
    val body: String,
    val severity: String,
    val pinned: Boolean,
    val popup: Boolean,
    val publishedAt: Long?,
    val expiresAt: Long?,
    val actionLabel: String?,
    val actionUrl: String?,
) {
    val key: String get() = "$id@$revision"
    val isCritical: Boolean get() = severity == "critical"
    val isWarning: Boolean get() = severity == "warning" || severity == "critical"
}

data class AnnouncementLoadResult(
    val items: List<Announcement>,
    val fromCache: Boolean,
    val error: String? = null,
)

// 轻量静态公告：仓库根目录 announcements.json → GitHub raw；本地缓存、已读与弹窗确认均在本机保存
object AnnouncementRepository {
    private const val MANIFEST_URL =
        "https://raw.githubusercontent.com/Kouseki224/PetitDiary/main/announcements.json"
    private const val PREFS = "petitdiary-announcements"
    private const val KEY_CACHE = "cached_json"
    private const val KEY_READ = "read_keys"
    private const val KEY_POPUP_ACK = "popup_ack_keys"
    private const val KEY_LAST_SYNC = "last_sync_ms"
    private const val AUTO_SYNC_COOLDOWN_MS = 15L * 60L * 1000L
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_BYTES = 128 * 1024
    private const val MAX_ITEMS = 30

    fun cached(context: Context): List<Announcement> {
        val raw = prefs(context).getString(KEY_CACHE, null) ?: return emptyList()
        return activeItems(parse(raw), System.currentTimeMillis())
    }

    suspend fun load(context: Context, force: Boolean = false): AnnouncementLoadResult =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val cached = cached(appContext)
            val lastSync = prefs(appContext).getLong(KEY_LAST_SYNC, 0L)
            if (!force && cached.isNotEmpty() &&
                lastSync > 0L && System.currentTimeMillis() - lastSync < AUTO_SYNC_COOLDOWN_MS
            ) {
                return@withContext AnnouncementLoadResult(cached, fromCache = true)
            }
            try {
                val raw = fetch()
                parse(raw) // validate before replacing cache
                prefs(appContext).edit()
                    .putString(KEY_CACHE, raw)
                    .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
                    .apply()
                AnnouncementLoadResult(
                    items = activeItems(parse(raw), System.currentTimeMillis()),
                    fromCache = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                AnnouncementLoadResult(
                    items = cached,
                    fromCache = true,
                    error = if (cached.isEmpty()) friendlyError(t) else null,
                )
            }
        }

    fun isRead(context: Context, item: Announcement): Boolean =
        prefs(context).getStringSet(KEY_READ, emptySet())?.contains(item.key) == true

    fun markRead(context: Context, item: Announcement) {
        val prefs = prefs(context)
        val keys = (prefs.getStringSet(KEY_READ, emptySet()) ?: emptySet()).toMutableSet()
        if (keys.add(item.key)) {
            prefs.edit().putStringSet(KEY_READ, trimKeys(keys)).apply()
        }
    }

    fun isPopupAcked(context: Context, item: Announcement): Boolean =
        prefs(context).getStringSet(KEY_POPUP_ACK, emptySet())?.contains(item.key) == true

    fun markPopupAcked(context: Context, item: Announcement) {
        val prefs = prefs(context)
        val keys = (prefs.getStringSet(KEY_POPUP_ACK, emptySet()) ?: emptySet()).toMutableSet()
        if (keys.add(item.key)) {
            prefs.edit().putStringSet(KEY_POPUP_ACK, trimKeys(keys)).apply()
        }
    }

    fun isTrustedActionUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("https://")) return false
        val host = runCatching { java.net.URI(clean).host?.lowercase() }.getOrNull() ?: return false
        return host == "github.com" || host == "www.github.com"
    }

    fun isValidActionUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("https://")) return false
        return runCatching {
            val parsed = java.net.URI(clean)
            parsed.host?.isNotBlank() == true
        }.getOrDefault(false)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun trimKeys(keys: Set<String>): Set<String> =
        keys.toList().takeLast(300).toSet()

    private fun parse(raw: String): List<Announcement> {
        val root = JSONObject(raw)
        val schema = root.optInt("schemaVersion", 1)
        if (schema != 1) throw IOException("不支持的公告格式")
        val array: JSONArray = root.optJSONArray("items") ?: JSONArray()
        val byId = LinkedHashMap<String, Announcement>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isEmpty() || id.length > 64) continue
            val title = obj.optString("title", "").trim()
            if (title.isEmpty()) continue
            val revision = obj.optInt("revision", 1).coerceAtLeast(1)
            val current = byId[id]
            if (current != null && current.revision >= revision) continue
            val body = obj.optString("body", "").trim().ifEmpty { obj.optString("content", "").trim() }
            val summary = obj.optString("summary", "").trim()
            val actionUrl = obj.optString("actionUrl", "").trim()
                .takeIf { isValidActionUrl(it) }
            byId[id] = Announcement(
                id = id,
                revision = revision,
                title = title,
                summary = summary,
                body = body.ifEmpty { summary },
                severity = when (obj.optString("severity", "info").trim().lowercase()) {
                    "critical" -> "critical"
                    "warning" -> "warning"
                    else -> "info"
                },
                pinned = obj.optBoolean("pinned", false),
                popup = obj.optBoolean("popup", false),
                publishedAt = parseTime(obj.optString("publishedAt")),
                expiresAt = parseTime(obj.optString("expiresAt")),
                actionLabel = obj.optString("actionLabel", "").trim().takeIf { it.isNotEmpty() },
                actionUrl = actionUrl,
            )
        }
        return byId.values.toList()
    }

    private fun activeItems(items: List<Announcement>, now: Long): List<Announcement> =
        items.filter { item ->
            val expired = item.expiresAt != null && now > item.expiresAt
            val notYet = item.publishedAt != null && now < item.publishedAt
            !expired && !notYet
        }.sortedWith(
            compareByDescending<Announcement> { it.pinned }
                .thenByDescending { it.publishedAt ?: 0L }
                .thenByDescending { it.revision }
        ).take(MAX_ITEMS)

    private fun parseTime(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return try {
            OffsetDateTime.parse(text).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun fetch(): String {
        val separator = if (MANIFEST_URL.contains('?')) '&' else '?'
        val url = URL("$MANIFEST_URL${separator}ts=${System.currentTimeMillis()}")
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
                throw IOException("公告服务暂时不可用（$code）")
            }
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) throw IOException("公告内容过大")
                }
                return out.toByteArray().toString(Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun friendlyError(t: Throwable): String = when (t) {
        is UnknownHostException, is ConnectException, is SocketTimeoutException -> "网络连接失败，请稍后重试"
        is IOException -> t.message?.takeIf { it.isNotBlank() } ?: "公告获取失败，请稍后重试"
        else -> "公告格式异常，请稍后重试"
    }
}
