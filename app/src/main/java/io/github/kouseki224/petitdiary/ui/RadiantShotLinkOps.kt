package io.github.kouseki224.petitdiary.ui

import android.content.Context
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.HarvestRepository
import io.github.kouseki224.petitdiary.recognition.ManualRadiantAnalysis
import io.github.kouseki224.petitdiary.util.RadiantQuote
import io.github.kouseki224.petitdiary.util.RadiantShot
import io.github.kouseki224.petitdiary.util.RadiantSupport
import org.json.JSONArray
import org.json.JSONObject

private val SHOT_EVIDENCE_KEYS = listOf(
    "radiantShotUri",
    "radiantShotFileName",
    "radiantShotAt",
    "radiantShotSource",
    "radiantShotNote",
)

internal fun evidenceWithoutShotLink(existingJson: String?): String? {
    if (existingJson.isNullOrBlank()) return existingJson
    val obj = runCatching { JSONObject(existingJson) }.getOrNull() ?: return existingJson
    var changed = false
    SHOT_EVIDENCE_KEYS.forEach { key ->
        if (obj.has(key)) {
            obj.remove(key)
            changed = true
        }
    }
    if (!changed) return existingJson
    return obj.takeIf { it.length() > 0 }?.toString()
}

internal fun evidenceWithShotLink(
    existingJson: String?,
    shot: RadiantShot,
    source: String,
    note: String = shot.note,
    analysis: ManualRadiantAnalysis? = null,
): String {
    val obj = runCatching { JSONObject(existingJson ?: "{}") }.getOrNull() ?: JSONObject()
    obj.put("radiant", true)
    obj.put("radiantShotUri", shot.uri)
    obj.put("radiantShotFileName", shot.fileName)
    obj.put("radiantShotAt", shot.capturedAt)
    obj.put("radiantShotSource", source)
    if (note.isNotBlank()) obj.put("radiantShotNote", note) else obj.remove("radiantShotNote")
    analysis?.let { a ->
        obj.put("radiantCue", a.radiant)
        obj.put("radiantRecognizedName", a.recognizedName ?: "")
        obj.put("quote", RadiantQuote.resolve(shot.speciesName, a.rawLines, a.recognizedName))
        if (a.rawLines.isNotEmpty()) obj.put("texts", JSONArray(a.rawLines))
    }
    return obj.toString()
}

// 编辑留影时间/备注/绑定记录；旧事件关联会被清理，旧留影文件仍保留在留影列表
internal suspend fun saveRadiantShotMetadata(
    context: Context,
    harvest: HarvestRepository,
    original: RadiantShot,
    capturedAt: Long,
    note: String,
    targetEvent: HarvestEventEntity?,
    syncRecordTime: Boolean,
    source: String,
    analysis: ManualRadiantAnalysis? = null,
): RadiantShot {
    val targetId = targetEvent?.id
    val linkedEvents = LinkedHashMap<String, HarvestEventEntity>()
    harvest.eventsWithEvidenceUri(original.uri).forEach { linkedEvents[it.id] = it }
    original.eventId?.let { oldId ->
        if (oldId != targetId) {
            harvest.eventById(oldId)?.let { linkedEvents.putIfAbsent(it.id, it) }
        }
    }
    linkedEvents.values.forEach { event ->
        if (event.id == targetId || event.status == EventStatus.DELETED) return@forEach
        val evUri = eventLinkedShotUri(event)
        if (evUri == original.uri || event.id == original.eventId) {
            val cleared = evidenceWithoutShotLink(event.evidenceJson)
            harvest.updateEvent(event.copy(evidenceJson = cleared), "$source-unbind")
        }
    }

    val updatedShot = original.copy(capturedAt = capturedAt, note = note, eventId = targetId)
    if (targetEvent != null) {
        val oldUri = eventLinkedShotUri(targetEvent)
        if (oldUri != null && oldUri != original.uri) {
            RadiantSupport.clearEventIdByUri(context, oldUri)
        }
        RadiantSupport.detachShotsFromEvent(context, targetEvent.id, exceptUri = original.uri)
        RadiantSupport.updateShot(context, updatedShot)
        val evidence = evidenceWithShotLink(targetEvent.evidenceJson, updatedShot, source, note, analysis)
        val updatedEvent = targetEvent.copy(
            isRadiant = true,
            evidenceJson = evidence,
            capturedAt = if (syncRecordTime) capturedAt else targetEvent.capturedAt,
        )
        harvest.updateEvent(updatedEvent, source)
    } else {
        RadiantSupport.updateShot(context, updatedShot)
    }
    return updatedShot
}

internal suspend fun deleteRadiantShotFully(
    context: Context,
    harvest: HarvestRepository,
    shot: RadiantShot,
) {
    val linkedEvents = LinkedHashMap<String, HarvestEventEntity>()
    harvest.eventsWithEvidenceUri(shot.uri).forEach { linkedEvents[it.id] = it }
    shot.eventId?.let { id -> harvest.eventById(id)?.let { linkedEvents.putIfAbsent(it.id, it) } }
    linkedEvents.values.forEach { event ->
        if (event.status == EventStatus.DELETED) return@forEach
        val evUri = eventLinkedShotUri(event)
        if (evUri == shot.uri || event.id == shot.eventId) {
            val cleared = evidenceWithoutShotLink(event.evidenceJson)
            harvest.updateEvent(event.copy(evidenceJson = cleared), "shot-delete")
        }
    }
    RadiantSupport.deleteShot(context, shot, deleteMedia = true)
}
