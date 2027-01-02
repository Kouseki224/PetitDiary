package io.github.kouseki224.petitdiary.data

import android.content.Context
import androidx.room.withTransaction
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.RadiantSupport
import io.github.kouseki224.petitdiary.util.TimeUtil
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RecordImportResult(
    val sessionsAdded: Int,
    val eventsAdded: Int,
    val eventsSkipped: Int,
)

data class RecordImportPreview(
    val sourceUid: String,
    val exportedAt: Long,
    val catalogVersion: String,
    val sessions: Int,
    val events: Int,
)

enum class ImportOwnerRelation {
    MATCH,
    MISMATCH,
    UNSPECIFIED,
}

fun importOwnerRelation(sourceUid: String, targetUid: String): ImportOwnerRelation {
    val source = sourceUid.trim()
    if (!AccountUidReader.isValidUid(source)) return ImportOwnerRelation.UNSPECIFIED
    return if (source == targetUid.trim()) ImportOwnerRelation.MATCH else ImportOwnerRelation.MISMATCH
}

private fun JSONObject.cleanString(key: String, fallback: String = ""): String {
    val raw = opt(key) ?: return fallback
    return if (raw == JSONObject.NULL) fallback else raw.toString()
}

data class SpeciesBagStat(
    val total: Int,
    val radiant: Int,
    val manualRadiant: Int = 0,
    val lastAt: Long?,
)

class HarvestRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val db = AppDatabase.get(context)
    private val sessionDao = db.sessionDao()
    private val eventDao = db.eventDao()
    private val revisionDao = db.revisionDao()
    private val accountHash: String get() = ServiceLocator.accounts.activeAccount
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun <T> scoped(query: (String) -> Flow<T>): Flow<T> =
        ServiceLocator.accounts.activeAccountFlow.flatMapLatest(query)

    @Volatile private var lastUndoable: List<HarvestEventEntity>? = null

    private fun currentCatalogVersion(): String =
        CatalogRepository.normalizeCatalogVersion(ServiceLocator.catalog.catalogVersion)

    private val _eventsVersion = MutableStateFlow(0L)
    val eventsVersion: StateFlow<Long> = _eventsVersion

    private fun bumpEventsVersion() {
        _eventsVersion.value = _eventsVersion.value + 1L
    }

    suspend fun startSession(): Long {
        sessionDao.activeSession(accountHash)?.let { closeSessionInternal(it) }
        return sessionDao.insert(
            SessionEntity(
                accountHash = accountHash,
                startedAt = System.currentTimeMillis(),
                endedAt = null,
                status = "active",
                interruptionRanges = "[]",
            )
        )
    }

    suspend fun closeSession(sessionId: Long, interruptions: List<Pair<Long, Long>> = emptyList()) {
        sessionDao.byId(sessionId)?.let { closeSessionInternal(it, interruptions) }
    }

    private suspend fun closeSessionInternal(
        session: SessionEntity,
        interruptions: List<Pair<Long, Long>> = emptyList(),
    ) {
        val merged = mergeInterruptions(session.interruptionRanges, interruptions)
        sessionDao.update(
            session.copy(
                endedAt = System.currentTimeMillis(),
                status = "finished",
                interruptionRanges = merged,
            )
        )
        sessionDao.deleteIfEmpty(session.id)
        if (sessionDao.byId(session.id) != null) {
            splitCrossGameDaySessionsInTransaction(session.accountHash, setOf(session.id))
        }
    }

    suspend fun cleanupInactiveSession(sessionId: Long?) {
        if (sessionId == null) return
        db.withTransaction {
            sessionDao.deleteIfInactive(sessionId)
            eventDao.deleteOrphanInactiveEvents(sessionId)
            eventDao.deleteOrphanRevisions()
        }
    }

    // 启动时清理 0 记录场次及其已删除/忽略的遗留事件，并清掉孤立修订
    suspend fun pruneEmptySessions() {
        db.withTransaction {
            sessionDao.deleteInactiveSessions()
            eventDao.deleteOrphanSessionEvents()
            eventDao.deleteOrphanRevisions()
        }
    }

    suspend fun repairEventDataIfNeeded() {
        val catalog = ServiceLocator.catalog
        val species = catalog.all()
        if (species.isEmpty()) return
        val prefs = appContext.getSharedPreferences("petitdiary-data-repair", Context.MODE_PRIVATE)
        val marker = "event_consistency_${catalog.catalogVersion}_${species.size}"
        if (prefs.getBoolean(marker, false)) return
        var changed = 0
        db.withTransaction {
            val sessionAccounts = sessionDao.allSessionsAnyAccount()
                .associate { it.id to it.accountHash }
                .toMutableMap()
            val events = eventDao.allEvents()
            for (e in events) {
                val byId = e.speciesId?.let { catalog.byId(it) }
                val rawName = e.nameSnapshot.trim()
                val byName = rawName.takeIf { it.isNotEmpty() }?.let { catalog.exactMatch(it) }
                val canonical = when {
                    byName != null && (byId == null || byName.id != byId.id) -> byName
                    byId != null -> byId
                    else -> byName
                }
                var updated = e
                if (canonical != null) {
                    val catalogQuality = canonical.quality?.takeIf { it in Quality.ALL && it != Quality.UNKNOWN }
                    updated = e.copy(
                        speciesId = canonical.id,
                        nameSnapshot = canonical.name,
                        category = canonical.category,
                        quality = catalogQuality ?: e.quality,
                    )
                }
                // 确认记录必须挂在同账号的场次下，否则历史页会漏记而统计页仍计入
                if (updated.status == EventStatus.CONFIRMED &&
                    updated.sessionId?.let { sessionAccounts[it] == updated.accountHash } != true
                ) {
                    val sid = sessionDao.insert(
                        SessionEntity(
                            accountHash = updated.accountHash,
                            startedAt = updated.capturedAt,
                            endedAt = updated.capturedAt,
                            status = "finished",
                            interruptionRanges = "[]",
                        )
                    )
                    sessionAccounts[sid] = updated.accountHash
                    updated = updated.copy(sessionId = sid)
                }
                if (updated != e) {
                    eventDao.update(updated)
                    changed++
                }
            }
        }
        prefs.edit().putBoolean(marker, true).apply()
        if (changed > 0) bumpEventsVersion()
    }

    // 旧版本或导入数据里跨 06:00 的已结束场次：按游戏日拆成独立场次，避免历史出现两张卡却打开同一份记录
    suspend fun repairCrossGameDaySessionsIfNeeded() {
        val prefs = appContext.getSharedPreferences("petitdiary-data-repair", Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SESSION_DAY_SPLIT, false)) return
        val summary = db.withTransaction { splitCrossGameDaySessionsInTransaction(null, null) }
        prefs.edit().putBoolean(KEY_SESSION_DAY_SPLIT, true).apply()
        if (summary.hasChanges) bumpEventsVersion()
    }

    private data class SplitSummary(
        val created: Int = 0,
        val removedIds: List<Long> = emptyList(),
        val changedEvents: Int = 0,
    ) {
        val hasChanges: Boolean get() = created > 0 || removedIds.isNotEmpty() || changedEvents > 0
    }

    private suspend fun splitCrossGameDaySessionsInTransaction(
        targetAccount: String?,
        onlySessionIds: Set<Long>?,
    ): SplitSummary {
        val sessions = (if (targetAccount == null) sessionDao.allSessionsAnyAccount() else sessionDao.allSessions(targetAccount))
            .filter { onlySessionIds == null || it.id in onlySessionIds }
        val eventsBySession = eventDao.allEvents()
            .filter { it.sessionId != null && (targetAccount == null || it.accountHash == targetAccount) }
            .groupBy { it.sessionId!! }
        var created = 0
        var changedEvents = 0
        val removedIds = ArrayList<Long>()
        for (s in sessions) {
            val ended = s.endedAt ?: continue
            if (s.status == "active") continue
            val ranges = SessionGameDay.ranges(s.startedAt, ended)
            val sessionEvents = eventsBySession[s.id].orEmpty()
            val coveredDays = ranges.map { it.dayKey }.toSet()
            val extraRanges = sessionEvents
                .groupBy { TimeUtil.gameDayKey(it.capturedAt) }
                .filterKeys { it !in coveredDays }
                .map { (day, evs) ->
                    val ts = evs.minOf { it.capturedAt }
                    SessionDayRange(day, ts, ts)
                }
            val slices = (ranges + extraRanges).sortedBy { it.startedAt }
            if (slices.size <= 1) continue
            sessionDao.update(
                s.copy(
                    startedAt = slices.first().startedAt,
                    endedAt = slices.first().endedAt,
                    status = "finished",
                    interruptionRanges = clipInterruptions(s.interruptionRanges, slices.first().startedAt, slices.first().endedAt),
                )
            )
            val dayToId = LinkedHashMap<String, Long>()
            dayToId[slices.first().dayKey] = s.id
            val sliceIds = ArrayList<Long>()
            sliceIds.add(s.id)
            for (slice in slices.drop(1)) {
                val newId = sessionDao.insert(
                    SessionEntity(
                        accountHash = s.accountHash,
                        startedAt = slice.startedAt,
                        endedAt = slice.endedAt,
                        status = "finished",
                        interruptionRanges = clipInterruptions(s.interruptionRanges, slice.startedAt, slice.endedAt),
                    )
                )
                dayToId[slice.dayKey] = newId
                sliceIds.add(newId)
                created++
            }
            for (ev in sessionEvents) {
                val targetId = dayToId[TimeUtil.gameDayKey(ev.capturedAt)] ?: s.id
                if (targetId != ev.sessionId) {
                    eventDao.update(ev.copy(sessionId = targetId))
                    changedEvents++
                }
            }
            for (id in sliceIds) {
                if (sessionDao.deleteIfEmpty(id) > 0) removedIds.add(id)
            }
        }
        return SplitSummary(created, removedIds, changedEvents)
    }

    private fun clipInterruptions(raw: String?, start: Long, end: Long): String {
        if (raw.isNullOrBlank()) return "[]"
        if (end <= start) return "[]"
        return try {
            val arr = JSONArray(raw)
            val ranges = ArrayList<Pair<Long, Long>>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val s = maxOf(o.optLong("start", -1L), start)
                val e = minOf(o.optLong("end", -1L), end)
                if (e > s && s >= 0L) ranges.add(s to e)
            }
            if (ranges.isEmpty()) return "[]"
            ranges.sortBy { it.first }
            val merged = ArrayList<Pair<Long, Long>>()
            var curS = ranges.first().first
            var curE = ranges.first().second
            for (i in 1 until ranges.size) {
                val (s, e) = ranges[i]
                if (s <= curE) {
                    if (e > curE) curE = e
                } else {
                    merged.add(curS to curE)
                    curS = s
                    curE = e
                }
            }
            merged.add(curS to curE)
            val out = JSONArray()
            merged.forEach { (s, e) -> out.put(JSONObject().put("start", s).put("end", e)) }
            out.toString()
        } catch (_: Exception) {
            raw
        }
    }

    private fun mergeInterruptions(existing: String, extra: List<Pair<Long, Long>>): String {
        return try {
            val arr = JSONArray(existing)
            extra.forEach { (s, e) -> arr.put(JSONObject().put("start", s).put("end", e)) }
            arr.toString()
        } catch (_: Exception) {
            JSONArray().toString()
        }
    }

    suspend fun addAutoEvent(
        sessionId: Long,
        species: Species,
        quality: String,
        capturedAt: Long,
        evidenceJson: String,
        isRadiant: Boolean = false,
    ): String {
        val id = UUID.randomUUID().toString()
        eventDao.insert(
            HarvestEventEntity(
                id = id,
                accountHash = accountHash,
                sessionId = sessionId,
                speciesId = species.id,
                nameSnapshot = species.name,
                category = species.category,
                quantity = 1,
                quality = quality,
                capturedAt = capturedAt,
                source = EventSource.AUTO,
                status = EventStatus.CONFIRMED,
                catalogVersion = currentCatalogVersion(),
                evidenceJson = evidenceJson,
                note = null,
                isRadiant = isRadiant,
            )
        )
        bumpEventsVersion()
        return id
    }

    // 特写对话晚于普通吐司到达时，把刚写入的自动记录补升为焕彩，而不是丢弃或新增重复记录
    suspend fun markEventRadiant(eventId: String): Boolean {
        val event = eventDao.byId(eventId) ?: return false
        if (event.isRadiant) return false
        eventDao.update(event.copy(isRadiant = true))
        bumpEventsVersion()
        return true
    }

    suspend fun addPendingEvent(
        sessionId: Long?,
        nameSnapshot: String,
        category: String,
        capturedAt: Long,
        evidenceJson: String,
        isRadiant: Boolean = false,
    ) {
        eventDao.insert(
            HarvestEventEntity(
                id = UUID.randomUUID().toString(),
                accountHash = accountHash,
                sessionId = sessionId,
                speciesId = null,
                nameSnapshot = nameSnapshot,
                category = category,
                quantity = 1,
                quality = Quality.UNKNOWN,
                capturedAt = capturedAt,
                source = EventSource.AUTO,
                status = EventStatus.PENDING,
                catalogVersion = "",
                evidenceJson = evidenceJson,
                note = null,
                isRadiant = isRadiant,
            )
        )
    }

    suspend fun addManualEvent(
        species: Species?,
        nameSnapshot: String,
        category: String,
        quantity: Int,
        quality: String,
        capturedAt: Long,
        isRadiant: Boolean = false,
        note: String? = null,
        evidenceJson: String? = null,
        accountHashOverride: String? = null,
    ): String {
        val targetHash = AccountUidReader.sanitizeAccountHash(accountHashOverride ?: accountHash)
        val eventId = UUID.randomUUID().toString()
        val targetSessionId = sessionDao.activeSession(targetHash)?.id ?: sessionDao.insert(
            SessionEntity(
                accountHash = targetHash,
                startedAt = capturedAt,
                endedAt = capturedAt,
                status = "finished",
                interruptionRanges = "[]",
            )
        )
        eventDao.insert(
            HarvestEventEntity(
                id = eventId,
                accountHash = targetHash,
                sessionId = targetSessionId,
                speciesId = species?.id,
                nameSnapshot = nameSnapshot,
                category = category,
                quantity = quantity,
                quality = species?.quality ?: quality,
                capturedAt = capturedAt,
                source = EventSource.MANUAL,
                status = EventStatus.CONFIRMED,
                catalogVersion = currentCatalogVersion(),
                evidenceJson = evidenceJson,
                note = note,
                isRadiant = isRadiant,
            )
        )
        bumpEventsVersion()
        return eventId
    }

    suspend fun eventById(eventId: String): HarvestEventEntity? = eventDao.byId(eventId)

    suspend fun eventsWithEvidenceUri(uri: String): List<HarvestEventEntity> =
        eventDao.eventsWithEvidenceUri(uri)

    suspend fun updateEvent(event: HarvestEventEntity, origin: String) {
        val before = eventDao.byId(event.id) ?: return
        val updated = if (event.status == EventStatus.CONFIRMED && event.sessionId == null) {
            val sid = sessionDao.insert(
                SessionEntity(
                    accountHash = event.accountHash,
                    startedAt = event.capturedAt,
                    endedAt = event.capturedAt,
                    status = "finished",
                    interruptionRanges = "[]",
                )
            )
            event.copy(sessionId = sid)
        } else {
            event
        }
        revisionDao.insert(
            RevisionEntity(
                eventId = updated.id,
                changedAt = System.currentTimeMillis(),
                beforeJson = toJson(before).toString(),
                afterJson = toJson(updated).toString(),
                origin = origin,
            )
        )
        eventDao.update(updated)
        bumpEventsVersion()
    }

    suspend fun deleteEvent(eventId: String): HarvestEventEntity? {
        val event = eventDao.byId(eventId) ?: return null
        revisionDao.insert(
            RevisionEntity(
                eventId = event.id,
                changedAt = System.currentTimeMillis(),
                beforeJson = toJson(event).toString(),
                afterJson = event.copy(status = EventStatus.DELETED).let { toJson(it).toString() },
                origin = "delete",
            )
        )
        eventDao.update(event.copy(status = EventStatus.DELETED))
        runCatching { RadiantSupport.detachShotsFromEvent(appContext, eventId) }
        bumpEventsVersion()
        lastUndoable = listOf(event)
        return event
    }

    suspend fun deleteEvents(ids: List<String>): Int {
        val originals = mutableListOf<HarvestEventEntity>()
        for (id in ids) {
            val event = eventDao.byId(id) ?: continue
            revisionDao.insert(
                RevisionEntity(
                    eventId = event.id,
                    changedAt = System.currentTimeMillis(),
                    beforeJson = toJson(event).toString(),
                    afterJson = event.copy(status = EventStatus.DELETED).let { toJson(it).toString() },
                    origin = "delete_batch",
                )
            )
            eventDao.update(event.copy(status = EventStatus.DELETED))
            runCatching { RadiantSupport.detachShotsFromEvent(appContext, event.id) }
            originals += event
        }
        if (originals.isNotEmpty()) {
            lastUndoable = originals
            bumpEventsVersion()
        }
        return originals.size
    }

    suspend fun deletePendingByName(name: String) {
        eventDao.deletePendingByName(accountHash, name)
    }

    suspend fun deleteSessions(ids: List<Long>): Int {
        if (ids.isEmpty()) return 0
        val linkedEventIds = runCatching { eventDao.eventIdsBySessions(ids) }.getOrDefault(emptyList())
        eventDao.softDeleteBySessions(ids)
        sessionDao.deleteByIds(ids)
        linkedEventIds.forEach { eventId ->
            runCatching { RadiantSupport.detachShotsFromEvent(appContext, eventId) }
        }
        bumpEventsVersion()
        return ids.size
    }

    suspend fun undoLastDelete(): Boolean {
        val remembered = lastUndoable
        val targets = remembered ?: listOfNotNull(
            eventDao.lastDeleted(accountHash)?.copy(status = EventStatus.CONFIRMED),
        )
        if (targets.isEmpty()) return false
        for (restored in targets) {
            eventDao.update(restored)
            revisionDao.insert(
                RevisionEntity(
                    eventId = restored.id,
                    changedAt = System.currentTimeMillis(),
                    beforeJson = restored.copy(status = EventStatus.DELETED).let { toJson(it).toString() },
                    afterJson = toJson(restored).toString(),
                    origin = "undo",
                )
            )
        }
        lastUndoable = null
        bumpEventsVersion()
        return true
    }

    fun todayCount(fromTs: Long): Flow<Int> = scoped { eventDao.todayCount(it, fromTs) }
    fun confirmedTotal(): Flow<Int> = scoped { eventDao.confirmedTotal(it) }
    fun sessionCategoryCounts(): Flow<List<SessionCategoryCount>> = scoped { eventDao.sessionCategoryCounts(it) }

    fun sessionSpeciesRows(): Flow<List<SessionSpeciesRow>> = scoped { eventDao.sessionSpeciesRows(it) }
    suspend fun eventsBySpecies(speciesId: String): List<HarvestEventEntity> = eventDao.eventsBySpecies(accountHash, speciesId)

    suspend fun eventsBySpecies(speciesId: String, accountHashOverride: String): List<HarvestEventEntity> =
        eventDao.eventsBySpecies(
            AccountUidReader.sanitizeAccountHash(accountHashOverride),
            speciesId,
        )
    fun todayByCategory(fromTs: Long): Flow<List<CategoryCount>> = scoped { eventDao.todayByCategory(it, fromTs) }
    fun recentConfirmed(fromTs: Long, limit: Int): Flow<List<HarvestEventEntity>> = scoped { eventDao.recentConfirmed(it, fromTs, limit) }
    fun recentSessions(limit: Int): Flow<List<SessionEntity>> = scoped { sessionDao.recentSessions(it, limit) }
    fun allSessionsWithConfirmed(): Flow<List<SessionEntity>> = scoped { sessionDao.allSessionsWithConfirmed(it) }
    suspend fun sessionById(id: Long): SessionEntity? = sessionDao.byId(id)
    suspend fun allSessions(): List<SessionEntity> = sessionDao.allSessions(accountHash)
    suspend fun sessionsSince(fromTs: Long): List<SessionEntity> = sessionDao.sessionsSince(accountHash, fromTs)
    suspend fun confirmedSince(fromTs: Long): List<HarvestEventEntity> = eventDao.confirmedSince(accountHash, fromTs)
    suspend fun pendingCountNow(): Int = eventDao.pendingCountNow(accountHash)
    suspend fun allForExport(): List<HarvestEventEntity> = eventDao.allForExport(accountHash)
    fun sessionEvents(sessionId: Long): Flow<List<HarvestEventEntity>> = scoped { eventDao.sessionEvents(it, sessionId) }
    fun pendingEvents(): Flow<List<HarvestEventEntity>> = scoped { eventDao.pendingEvents(it) }
    fun pendingCount(): Flow<Int> = scoped { eventDao.pendingCount(it) }

    suspend fun claimDefaultAccount(newHash: String): Boolean {
        val target = AccountUidReader.sanitizeAccountHash(newHash)
        if (target == AccountUidReader.DEFAULT_ACCOUNT) return false
        val moved = db.withTransaction {
            val sessions = sessionDao.reassignAccount(AccountUidReader.DEFAULT_ACCOUNT, target)
            val events = eventDao.reassignAccount(AccountUidReader.DEFAULT_ACCOUNT, target)
            sessions + events > 0
        }
        if (moved) bumpEventsVersion()
        return moved
    }

    suspend fun reassignAccountData(fromHash: String, toHash: String) {
        val from = AccountUidReader.sanitizeAccountHash(fromHash)
        val to = AccountUidReader.sanitizeAccountHash(toHash)
        if (from == to) return
        db.withTransaction {
            sessionDao.reassignAccount(from, to)
            eventDao.reassignAccount(from, to)
        }
        lastUndoable = null
        bumpEventsVersion()
    }

    suspend fun deleteAccountData(accountHash: String) {
        val target = AccountUidReader.sanitizeAccountHash(accountHash)
        db.withTransaction {
            eventDao.deleteRevisionsByAccount(target)
            eventDao.deleteByAccount(target)
            sessionDao.deleteByAccount(target)
        }
        lastUndoable = null
        bumpEventsVersion()
    }

    suspend fun accountDataCounts(accountHash: String): Pair<Int, Int> {
        val target = AccountUidReader.sanitizeAccountHash(accountHash)
        return eventDao.countByAccount(target) to sessionDao.countByAccount(target)
    }

    suspend fun speciesBagStats(): Map<String, SpeciesBagStat> =
        eventDao.bagStatsBySpecies(accountHash)
            .filterNotNull()
            .associate { row ->
                (row.k ?: "") to SpeciesBagStat(
                    total = row.totalQty,
                    radiant = row.radiantQty,
                    manualRadiant = row.manualRadiantQty,
                    lastAt = row.lastAt,
                )
            }

    suspend fun lastCapturedAt(speciesId: String): Long? = eventDao.lastCapturedAt(accountHash, speciesId)

    fun parseImportPreview(json: String): RecordImportPreview {
        val root = try {
            JSONObject(json)
        } catch (_: Exception) {
            throw IllegalArgumentException("不是有效的 JSON 文件")
        }
        val sessionsArr = root.optJSONArray("sessions") ?: JSONArray()
        val eventsArr = root.optJSONArray("events")
            ?: throw IllegalArgumentException("不是收获记录 JSON：缺少 events 字段")
        val sourceUid = root.cleanString("sourceUid").trim()
            .takeIf { AccountUidReader.isValidUid(it) }
            .orEmpty()
        return RecordImportPreview(
            sourceUid = sourceUid,
            exportedAt = root.optLong("exportedAt", 0L),
            catalogVersion = root.cleanString("catalogVersion").trim(),
            sessions = sessionsArr.length(),
            events = eventsArr.length(),
        )
    }

    suspend fun exportJson(catalogVersion: String): String {
        val sourceAccount = accountHash
        val (sessions, events) = db.withTransaction {
            sessionDao.allSessions(sourceAccount) to eventDao.allForExport(sourceAccount)
        }
        val sourceUid = ServiceLocator.accounts.uidOf(sourceAccount).trim()
            .takeIf { AccountUidReader.isValidUid(it) }
        val root = JSONObject()
            .put("schemaVersion", 1)
            .put("app", "PetitDiary")
            .put("catalogVersion", CatalogRepository.normalizeCatalogVersion(catalogVersion))
            .put("exportedAt", System.currentTimeMillis())
        if (sourceUid != null) root.put("sourceUid", sourceUid)
        val sArr = JSONArray()
        sessions.forEach { sArr.put(toJson(it)) }
        val eArr = JSONArray()
        events.forEach { eArr.put(toJson(it, normalizeCatalogVersion = true)) }
        root.put("sessions", sArr).put("events", eArr)
        return root.toString(2)
    }

    suspend fun importJson(
        json: String,
        fallbackCatalogVersion: String = "",
        targetAccountHash: String? = null,
    ): RecordImportResult {
        val targetAccount = AccountUidReader.sanitizeAccountHash(targetAccountHash ?: accountHash)
        val root = JSONObject(json)
        val sessionsArr = root.optJSONArray("sessions") ?: JSONArray()
        val eventsArr = root.optJSONArray("events")
            ?: throw IllegalArgumentException("不是收获记录 JSON：缺少 events 字段")
        val catalog = ServiceLocator.catalog
        val currentVersion = catalog.catalogVersion.ifBlank { fallbackCatalogVersion }
        var sessionsAdded = 0
        var eventsAdded = 0
        var eventsSkipped = 0
        db.withTransaction {
            val existingSessions = sessionDao.allSessions(targetAccount).toMutableList()
            val sessionMap = mutableMapOf<Long, Long>()
            val insertedSessionIds = ArrayList<Long>()
            for (i in 0 until sessionsArr.length()) {
                val o = sessionsArr.optJSONObject(i) ?: continue
                val oldId = o.optLong("id", -1L)
                val started = o.optLong("startedAt", 0L)
                if (started <= 0L) continue
                val ended = if (o.has("endedAt") && !o.isNull("endedAt")) o.optLong("endedAt", started) else null
                val rawStatus = o.cleanString("status", "finished").ifBlank { "finished" }
                val status = if (rawStatus == "active") "finished" else rawStatus
                val interruptions = o.cleanString("interruptionRanges", "[]").ifBlank { "[]" }
                val match = existingSessions.firstOrNull {
                    it.startedAt == started && it.endedAt == ended && it.status == status && it.interruptionRanges == interruptions
                }
                val localId = if (match != null) {
                    match.id
                } else {
                    val newId = sessionDao.insert(
                        SessionEntity(
                            accountHash = targetAccount,
                            startedAt = started,
                            endedAt = ended,
                            status = status,
                            interruptionRanges = interruptions,
                        )
                    )
                    existingSessions.add(
                        SessionEntity(
                            id = newId,
                            accountHash = targetAccount,
                            startedAt = started,
                            endedAt = ended,
                            status = status,
                            interruptionRanges = interruptions,
                        )
                    )
                    sessionsAdded++
                    insertedSessionIds.add(newId)
                    newId
                }
                if (oldId >= 0L) sessionMap[oldId] = localId
            }
            val existingEventStates = eventDao.allIdStates().associateBy { it.id }.toMutableMap()
            for (i in 0 until eventsArr.length()) {
                val o = eventsArr.optJSONObject(i) ?: continue
                val id = o.cleanString("id").ifBlank { UUID.randomUUID().toString() }
                val existingState = existingEventStates[id]
                if (existingState != null &&
                    (existingState.accountHash != targetAccount || existingState.status != EventStatus.DELETED)
                ) {
                    eventsSkipped++
                    continue
                }
                val name = o.cleanString("nameSnapshot").trim()
                if (name.isEmpty()) {
                    eventsSkipped++
                    continue
                }
                val rawCategory = o.cleanString("category")
                val rawSpeciesId = o.cleanString("speciesId").takeIf { it.isNotBlank() }
                val byId = rawSpeciesId?.let { catalog.byId(it) }
                val byName = catalog.exactMatch(name)
                val catalogSpecies = when {
                    byName != null && (byId == null || byName.id != byId.id) -> byName
                    byId != null -> byId
                    else -> null
                }
                val category = catalogSpecies?.category ?: rawCategory.takeIf { it in Category.ALL }
                    ?: run { eventsSkipped++; continue }
                val capturedAt = o.optLong("capturedAt", 0L)
                if (capturedAt <= 0L) {
                    eventsSkipped++
                    continue
                }
                val oldSession = if (o.has("sessionId") && !o.isNull("sessionId")) o.optLong("sessionId", -1L) else null
                val quantity = o.optInt("quantity", 1).coerceAtLeast(1)
                val importedQuality = o.cleanString("quality", Quality.UNKNOWN).takeIf { it in Quality.ALL } ?: Quality.UNKNOWN
                val quality = catalogSpecies?.quality?.takeIf { it in Quality.ALL && it != Quality.UNKNOWN }
                    ?: importedQuality
                val source = o.cleanString("source", EventSource.MANUAL)
                    .takeIf { it == EventSource.AUTO || it == EventSource.MANUAL } ?: EventSource.MANUAL
                val status = o.cleanString("status", EventStatus.CONFIRMED).let {
                    if (it == EventStatus.CONFIRMED || it == EventStatus.PENDING || it == EventStatus.IGNORED) it
                    else EventStatus.CONFIRMED
                }
                val catalogVersion = CatalogRepository.normalizeCatalogVersion(
                    o.cleanString("catalogVersion").ifBlank {
                        catalogSpecies?.source ?: currentVersion
                    },
                )
                val evidence = o.optJSONObject("evidence")?.toString()
                    ?: o.cleanString("evidence").takeIf { it.isNotBlank() }
                val note = o.cleanString("note").takeIf { it.isNotBlank() }
                var linkedSessionId = oldSession?.let { sessionMap[it] }
                if (linkedSessionId == null) {
                    linkedSessionId = sessionDao.insert(
                        SessionEntity(
                            accountHash = targetAccount,
                            startedAt = capturedAt,
                            endedAt = capturedAt,
                            status = "finished",
                            interruptionRanges = "[]",
                        )
                    )
                    sessionsAdded++
                }
                val event = HarvestEventEntity(
                    id = id,
                    accountHash = targetAccount,
                    sessionId = linkedSessionId,
                    speciesId = catalogSpecies?.id ?: rawSpeciesId,
                    nameSnapshot = catalogSpecies?.name ?: name,
                    category = category,
                    quantity = quantity,
                    quality = quality,
                    capturedAt = capturedAt,
                    source = source,
                    status = status,
                    catalogVersion = catalogVersion,
                    evidenceJson = evidence,
                    note = note,
                    isRadiant = o.optBoolean("isRadiant", false),
                )
                if (existingState != null) {
                    eventDao.update(event)
                } else {
                    eventDao.insert(event)
                }
                existingEventStates[id] = EventIdState(id, targetAccount, status)
                eventsAdded++
            }
            if (insertedSessionIds.isNotEmpty()) {
                var removed = 0
                for (id in insertedSessionIds) {
                    if (sessionDao.deleteIfEmpty(id) > 0) removed++
                }
                sessionsAdded -= removed
            }
            // 导入旧数据时也拆开跨 06:00 场次，保证历史与详情按游戏日独立
            val touchedIds = insertedSessionIds.toSet() + sessionMap.values.toSet()
            if (touchedIds.isNotEmpty()) {
                val split = splitCrossGameDaySessionsInTransaction(targetAccount, touchedIds)
                sessionsAdded += split.created
                sessionsAdded -= split.removedIds.count { it in insertedSessionIds }
            }
        }
        if (eventsAdded > 0 || sessionsAdded > 0) bumpEventsVersion()
        return RecordImportResult(sessionsAdded, eventsAdded, eventsSkipped)
    }

    private fun toJson(s: SessionEntity) = JSONObject()
        .put("id", s.id)
        .put("startedAt", s.startedAt)
        .put("endedAt", s.endedAt)
        .put("status", s.status)
        .put("interruptionRanges", s.interruptionRanges)

    private fun toJson(e: HarvestEventEntity, normalizeCatalogVersion: Boolean = false) = JSONObject()
        .put("id", e.id)
        .put("sessionId", e.sessionId)
        .put("speciesId", e.speciesId)
        .put("nameSnapshot", e.nameSnapshot)
        .put("category", e.category)
        .put("quantity", e.quantity)
        .put("quality", e.quality)
        .put("capturedAt", e.capturedAt)
        .put("source", e.source)
        .put("status", e.status)
        .put("catalogVersion", if (normalizeCatalogVersion) CatalogRepository.normalizeCatalogVersion(e.catalogVersion) else e.catalogVersion)
        .put("evidence", e.evidenceJson?.let { runCatching { JSONObject(it) }.getOrNull() })
        .put("note", e.note)
        .put("isRadiant", e.isRadiant)

    companion object {
        private const val KEY_SESSION_DAY_SPLIT = "session_game_day_split_v1"
        @Volatile private var instance: HarvestRepository? = null
        fun get(context: Context): HarvestRepository = instance ?: synchronized(this) {
            instance ?: HarvestRepository(context).also { instance = it }
        }
    }
}
