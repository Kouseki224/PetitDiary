package io.github.kouseki224.petitdiary.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import io.github.kouseki224.petitdiary.MainActivity
import io.github.kouseki224.petitdiary.data.AccountUidReader
import io.github.kouseki224.petitdiary.di.ServiceLocator
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RadiantShot(
    val uri: String,
    val fileName: String,
    val speciesId: String?,
    val speciesName: String,
    val capturedAt: Long,
    val accountHash: String = "",
    val eventId: String? = null,
    val note: String = "",
)

// 焕彩提示通知 + 整屏特写截图保存（原样保存，输出到系统相册 Pictures/种星日记）
object RadiantSupport {
    private const val TAG = "RadiantSupport"
    private const val CHANNEL_ID = "radiant-alert"
    private const val NOTIFICATION_TAG = "radiant-alert"
    private const val NOTIFICATION_ID = 5
    const val EXTRA_OPEN_RADIANT = "io.github.kouseki224.petitdiary.extra.OPEN_RADIANT"
    const val EXTRA_RADIANT_SPECIES_ID = "radiant_species_id"
    const val EXTRA_RADIANT_SPECIES_NAME = "radiant_species_name"
    private const val ALBUM_DIR = "种星日记"
    private const val SHOT_PREFS = "petitdiary-radiant-shots"
    private const val KEY_SHOTS = "shots"
    private const val KEY_DELETED_SHOTS = "deleted_shots_v1"
    private const val KEY_LEGACY_MIGRATED = "legacy_shots_migrated_v1"
    private const val MAX_INDEX = 300
    private val indexLock = Any()
    private val NEW_SHOT_NAME = Regex("^焕彩_.+_([0-9a-fA-F]{12}|default)_(\\d{8}-\\d{6}-\\d{3})\\.png$")
    private val LEGACY_SHOT_NAME = Regex("^焕彩_(.+)_(\\d{8}-\\d{6}-\\d{3})\\.png$")

    fun notifyRadiant(
        context: Context,
        name: String,
        speciesId: String? = null,
        screenshotSaved: Boolean = false,
        screenshotRequested: Boolean = false,
    ) {
        val suffix = when {
            screenshotSaved -> " · 截图已保存到相册"
            screenshotRequested -> " · 截图保存失败"
            else -> ""
        }
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "焕彩提醒",
                    NotificationManager.IMPORTANCE_HIGH,
                )
                channel.description = "识别到焕彩个体时的提醒"
                manager.createNotificationChannel(channel)
            }
            val openIntent = PendingIntent.getActivity(
                context,
                4100,
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_OPEN_RADIANT, true)
                    speciesId?.let { putExtra(EXTRA_RADIANT_SPECIES_ID, it) }
                    putExtra(EXTRA_RADIANT_SPECIES_NAME, name)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val builder = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(io.github.kouseki224.petitdiary.R.drawable.ic_stat_radiant)
                .setContentTitle("焕彩个体出现了！")
                .setContentText("$name · 已记录$suffix")
                .setContentIntent(openIntent)
                .setAutoCancel(true)
            AppNotificationIcons.largeIcon(context)?.let { builder.setLargeIcon(it) }
            manager.notify(NOTIFICATION_TAG, NOTIFICATION_ID, builder.build())
        }.onFailure { Log.w(TAG, "radiant notify failed", it) }
        val toastText = "焕彩个体出现了：$name$suffix"
        Handler(Looper.getMainLooper()).post {
            runCatching {
                Toast.makeText(context.applicationContext, toastText, Toast.LENGTH_SHORT).show()
            }.onFailure { Log.w(TAG, "radiant toast failed", it) }
        }
    }

    // PNG 压缩 + MediaStore 写入，调用方需在 IO 线程执行并自行回收 bitmap
    fun saveScreenshot(
        context: Context,
        bitmap: Bitmap,
        name: String,
        speciesId: String? = null,
        capturedAt: Long = System.currentTimeMillis(),
        accountHash: String = ServiceLocator.accounts.activeAccount,
    ): Boolean = saveScreenshotShot(context, bitmap, name, speciesId, capturedAt, accountHash) != null

    fun saveScreenshotShot(
        context: Context,
        bitmap: Bitmap,
        name: String,
        speciesId: String? = null,
        capturedAt: Long = System.currentTimeMillis(),
        accountHash: String = ServiceLocator.accounts.activeAccount,
        fileStampAt: Long = capturedAt,
    ): RadiantShot? {
        return try {
            val safeAccount = AccountUidReader.sanitizeAccountHash(accountHash)
            val safeName = safeName(name)
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.CHINA).format(Date(fileStampAt))
            val fileName = "焕彩_${safeName}_${accountTag(safeAccount)}_$stamp.png"
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM_DIR")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                val ok = resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: false
                if (!ok) {
                    runCatching { resolver.delete(uri, null, null) }
                    return null
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                val shot = RadiantShot(
                    uri = uri.toString(),
                    fileName = fileName,
                    speciesId = speciesId,
                    speciesName = name,
                    capturedAt = capturedAt,
                    accountHash = safeAccount,
                )
                recordShot(context, shot)
                shot
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                Log.w(TAG, "radiant screenshot save failed", t)
                null
            }
        } catch (t: Throwable) {
            Log.w(TAG, "radiant screenshot prepare failed", t)
            null
        }
    }

    fun loadShots(
        context: Context,
        speciesId: String,
        speciesName: String,
        accountHash: String = ServiceLocator.accounts.activeAccount,
    ): List<RadiantShot> {
        val safeAccount = AccountUidReader.sanitizeAccountHash(accountHash)
        migrateLegacyShots(context, safeAccount)
        val index = runCatching { readIndex(context) }.getOrDefault(emptyList())
        val wantedSafe = safeName(speciesName)
        val fromIndex = index.filter { shot ->
            shot.accountHash == safeAccount &&
                ((shot.speciesId != null && shot.speciesId == speciesId) ||
                    shot.speciesName == speciesName ||
                    safeName(shot.speciesName) == wantedSafe)
        }
        // 索引已归属其他档案的 URI 不再从相册前缀回捞，避免改 UID/重建档案后串档
        val foreignUris = index
            .filter { it.accountHash.isNotBlank() && it.accountHash != safeAccount }
            .mapTo(HashSet()) { it.uri }
        val fromMedia = queryMedia(context, speciesName, safeAccount).filterNot { it.uri in foreignUris }
        return (fromIndex + fromMedia)
            .distinctBy { it.uri }
            .sortedByDescending { it.capturedAt }
    }

    fun removeShotsForAccount(context: Context, accountHash: String) {
        val safeAccount = AccountUidReader.sanitizeAccountHash(accountHash)
        synchronized(indexLock) {
            val kept = readIndex(context).filterNot { it.accountHash == safeAccount }
            writeIndex(context, kept)
        }
    }

    fun reassignShotsAccount(context: Context, fromHash: String, toHash: String) {
        val from = AccountUidReader.sanitizeAccountHash(fromHash)
        val to = AccountUidReader.sanitizeAccountHash(toHash)
        if (from == to) return
        synchronized(indexLock) {
            val list = readIndex(context)
            if (list.none { it.accountHash == from }) return
            val fromTag = accountTag(from)
            val toTag = accountTag(to)
            val moved = list.map { shot ->
                if (shot.accountHash != from) {
                    shot
                } else {
                    val newName = retagFileName(shot.fileName, fromTag, toTag)
                    val finalName = if (newName != shot.fileName) {
                        renameMediaDisplayName(context, shot.uri, newName) ?: shot.fileName
                    } else shot.fileName
                    shot.copy(accountHash = to, fileName = finalName)
                }
            }
            writeIndex(context, moved)
        }
    }

    fun migrateLegacyShotsTo(context: Context, accountHash: String) {
        val safeAccount = AccountUidReader.sanitizeAccountHash(accountHash)
        val prefs = context.getSharedPreferences(SHOT_PREFS, Context.MODE_PRIVATE)
        synchronized(indexLock) {
            val list = readIndex(context).toMutableList()
            var changed = false
            val bound = list.map { shot ->
                if (shot.accountHash.isBlank()) {
                    changed = true
                    shot.copy(accountHash = safeAccount)
                } else shot
            }
            if (changed) list.clear().also { list.addAll(bound) }
            if (!prefs.getBoolean(KEY_LEGACY_MIGRATED, false)) {
                val adopted = adoptLegacyMedia(context, safeAccount, list)
                if (adopted.isNotEmpty()) {
                    list.addAll(adopted)
                    changed = true
                }
                prefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
            }
            if (changed) writeIndex(context, list)
        }
    }

    private fun adoptLegacyMedia(context: Context, accountHash: String, existing: List<RadiantShot>): List<RadiantShot> {
        val deleted = deletedKeys(context)
        val knownUris = existing.mapTo(HashSet()) { it.uri }
        val knownNames = existing.mapTo(HashSet()) { it.fileName }
        val result = ArrayList<RadiantShot>()
        runCatching {
            val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
            )
            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%$ALBUM_DIR%", "焕彩_%")
            context.contentResolver.query(collection, projection, selection, args, "${MediaStore.Images.Media.DATE_ADDED} DESC")
                ?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        val fileName = cursor.getString(nameIdx) ?: continue
                        if (NEW_SHOT_NAME.matches(fileName)) continue
                        val legacy = LEGACY_SHOT_NAME.matchEntire(fileName) ?: continue
                        val uri = ContentUris.withAppendedId(collection, cursor.getLong(idIdx)).toString()
                        if (uri in knownUris || fileName in knownNames || uri in deleted || fileName in deleted) continue
                        val stampAt = parseStamp(fileName) ?: (cursor.getLong(dateIdx) * 1000L)
                        result.add(
                            RadiantShot(
                                uri = uri,
                                fileName = fileName,
                                speciesId = null,
                                speciesName = legacy.groupValues[1],
                                capturedAt = stampAt,
                                accountHash = accountHash,
                            ),
                        )
                    }
                }
        }
        return result
    }

    private fun retagFileName(fileName: String, fromTag: String, toTag: String): String {
        val marker = "_${fromTag}_"
        if (!fileName.contains(marker)) return fileName
        return fileName.replaceFirst(marker, "_${toTag}_")
    }

    private fun renameMediaDisplayName(context: Context, uri: String, newName: String): String? {
        return runCatching {
            val values = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, newName) }
            val updated = context.contentResolver.update(Uri.parse(uri), values, null, null)
            if (updated > 0) newName else null
        }.getOrNull()
    }

    private fun migrateLegacyShots(context: Context, accountHash: String) {
        synchronized(indexLock) {
            val list = readIndex(context)
            if (list.none { it.accountHash.isBlank() }) return
            writeIndex(
                context,
                list.map { if (it.accountHash.isBlank()) it.copy(accountHash = accountHash) else it },
            )
        }
    }

    private fun accountTag(accountHash: String): String =
        if (accountHash == AccountUidReader.DEFAULT_ACCOUNT) "default" else accountHash.take(12)

    private fun safeName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(24).ifEmpty { "radiant" }

    private fun writeIndex(context: Context, list: List<RadiantShot>) {
        val arr = JSONArray()
        list.take(MAX_INDEX).forEach { item ->
            arr.put(
                JSONObject()
                    .put("uri", item.uri)
                    .put("fileName", item.fileName)
                    .put("speciesId", item.speciesId ?: JSONObject.NULL)
                    .put("speciesName", item.speciesName)
                    .put("capturedAt", item.capturedAt)
                    .put("accountHash", item.accountHash)
                    .put("eventId", item.eventId ?: JSONObject.NULL)
                    .put("note", item.note),
            )
        }
        context.getSharedPreferences(SHOT_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SHOTS, arr.toString())
            .apply()
    }

    private fun recordShot(context: Context, shot: RadiantShot) {
        synchronized(indexLock) {
            val list = readIndex(context).toMutableList()
            list.removeAll { it.uri == shot.uri || it.fileName == shot.fileName }
            list.add(0, shot)
            writeIndex(context, list)
        }
    }

    private fun readIndex(context: Context): List<RadiantShot> {
        val prefs = context.getSharedPreferences(SHOT_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SHOTS, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val deleted = deletedKeys(context)
        val out = ArrayList<RadiantShot>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val uri = obj.optString("uri", "")
            val fileName = obj.optString("fileName", "")
            if (uri.isBlank() || fileName.isBlank()) continue
            if (uri in deleted || fileName in deleted) continue
            val speciesId = if (obj.isNull("speciesId")) null else obj.optString("speciesId", "").takeIf { it.isNotBlank() }
            val eventId = if (obj.isNull("eventId")) null else obj.optString("eventId", "").takeIf { it.isNotBlank() }
            out.add(
                RadiantShot(
                    uri = uri,
                    fileName = fileName,
                    speciesId = speciesId,
                    speciesName = obj.optString("speciesName", ""),
                    capturedAt = obj.optLong("capturedAt", 0L),
                    accountHash = obj.optString("accountHash", ""),
                    eventId = eventId,
                    note = obj.optString("note", ""),
                ),
            )
        }
        return out
    }

    private fun deletedKeys(context: Context): Set<String> =
        context.getSharedPreferences(SHOT_PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_DELETED_SHOTS, emptySet())?.toSet() ?: emptySet()

    private fun markDeleted(context: Context, shot: RadiantShot) {
        val prefs = context.getSharedPreferences(SHOT_PREFS, Context.MODE_PRIVATE)
        val next = deletedKeys(context).toMutableSet()
        next.add(shot.uri)
        next.add(shot.fileName)
        prefs.edit().putStringSet(KEY_DELETED_SHOTS, next).apply()
    }

    fun updateShot(context: Context, shot: RadiantShot) {
        synchronized(indexLock) {
            val list = readIndex(context).toMutableList()
            val idx = list.indexOfFirst { it.uri == shot.uri || it.fileName == shot.fileName }
            if (idx >= 0) list[idx] = shot else list.add(0, shot)
            writeIndex(context, list)
        }
    }

    fun rebindShotSpecies(context: Context, uri: String, speciesId: String?, speciesName: String) {
        if (uri.isBlank()) return
        synchronized(indexLock) {
            val list = readIndex(context)
            var changed = false
            val updated = list.map { shot ->
                if (shot.uri == uri && (shot.speciesId != speciesId || shot.speciesName != speciesName)) {
                    changed = true
                    shot.copy(speciesId = speciesId, speciesName = speciesName)
                } else shot
            }
            if (changed) writeIndex(context, updated)
        }
    }

    fun detachShotsFromEvent(context: Context, eventId: String, exceptUri: String? = null) {
        synchronized(indexLock) {
            val list = readIndex(context)
            var changed = false
            val updated = list.map { shot ->
                if (shot.eventId == eventId && shot.uri != exceptUri) {
                    changed = true
                    shot.copy(eventId = null)
                } else shot
            }
            if (changed) writeIndex(context, updated)
        }
    }

    fun clearEventIdByUri(context: Context, uri: String) {
        if (uri.isBlank()) return
        synchronized(indexLock) {
            val list = readIndex(context)
            var changed = false
            val updated = list.map { shot ->
                if (shot.uri == uri && shot.eventId != null) {
                    changed = true
                    shot.copy(eventId = null)
                } else shot
            }
            if (changed) writeIndex(context, updated)
        }
    }

    fun deleteShot(context: Context, shot: RadiantShot, deleteMedia: Boolean = true): Boolean {
        synchronized(indexLock) {
            markDeleted(context, shot)
            val list = readIndex(context).filterNot { it.uri == shot.uri || it.fileName == shot.fileName }
            writeIndex(context, list)
        }
        if (!deleteMedia) return true
        return runCatching {
            val uri = Uri.parse(shot.uri)
            val deleted = context.contentResolver.delete(uri, null, null)
            if (deleted > 0) return@runCatching true
            val path = uri.path
            if (path != null) {
                val file = java.io.File(path)
                file.delete()
            } else false
        }.getOrDefault(false)
    }

    private fun queryMedia(context: Context, speciesName: String, accountHash: String): List<RadiantShot> = runCatching {
        val safe = safeName(speciesName)
        val prefix = "焕彩_${safe}_${accountTag(accountHash)}_"
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
        )
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$ALBUM_DIR%", "$prefix%")
        context.contentResolver.query(
            collection,
            projection,
            selection,
            args,
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val result = ArrayList<RadiantShot>()
            val deleted = deletedKeys(context)
            while (cursor.moveToNext()) {
                val fileName = cursor.getString(nameIdx) ?: continue
                if (!fileName.startsWith(prefix)) continue
                val id = cursor.getLong(idIdx)
                val mediaUri = ContentUris.withAppendedId(collection, id).toString()
                if (mediaUri in deleted || fileName in deleted) continue
                val addedAt = cursor.getLong(dateIdx) * 1000L
                val stampAt = parseStamp(fileName) ?: addedAt
                result.add(
                    RadiantShot(
                        uri = mediaUri,
                        fileName = fileName,
                        speciesId = null,
                        speciesName = speciesName,
                        capturedAt = stampAt,
                        accountHash = accountHash,
                    ),
                )
            }
            result
        } ?: emptyList()
    }.getOrElse { emptyList() }

    private fun parseStamp(fileName: String): Long? {
        val match = Regex("_(\\d{8}-\\d{6}-\\d{3})\\.png$").find(fileName) ?: return null
        return runCatching {
            SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.CHINA).parse(match.groupValues[1])?.time
        }.getOrNull()
    }
}
