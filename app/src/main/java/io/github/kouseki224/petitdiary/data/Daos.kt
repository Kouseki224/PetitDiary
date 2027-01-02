package io.github.kouseki224.petitdiary.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Update
    suspend fun update(session: SessionEntity)

    @Query("SELECT * FROM sessions WHERE accountHash = :accountHash ORDER BY startedAt DESC LIMIT :limit")
    fun recentSessions(accountHash: String, limit: Int): Flow<List<SessionEntity>>

    @Query(
        "SELECT * FROM sessions WHERE accountHash = :accountHash AND EXISTS (" +
            "SELECT 1 FROM events WHERE events.sessionId = sessions.id AND events.accountHash = :accountHash AND events.status = 'confirmed') " +
            "ORDER BY startedAt DESC",
    )
    fun allSessionsWithConfirmed(accountHash: String): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun byId(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE accountHash = :accountHash AND endedAt IS NULL AND status = 'active' LIMIT 1")
    suspend fun activeSession(accountHash: String): SessionEntity?

    @Query("SELECT * FROM sessions WHERE accountHash = :accountHash ORDER BY startedAt")
    suspend fun allSessions(accountHash: String): List<SessionEntity>

    @Query("SELECT * FROM sessions ORDER BY startedAt")
    suspend fun allSessionsAnyAccount(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE accountHash = :accountHash AND startedAt >= :fromTs ORDER BY startedAt")
    suspend fun sessionsSince(accountHash: String, fromTs: Long): List<SessionEntity>

    @Query("SELECT DISTINCT accountHash FROM sessions")
    suspend fun sessionAccounts(): List<String>

    @Query("DELETE FROM sessions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE sessions SET accountHash = :toHash WHERE accountHash = :fromHash")
    suspend fun reassignAccount(fromHash: String, toHash: String): Int

    @Query("DELETE FROM sessions WHERE accountHash = :accountHash")
    suspend fun deleteByAccount(accountHash: String)

    @Query("SELECT COUNT(*) FROM sessions WHERE accountHash = :accountHash")
    suspend fun countByAccount(accountHash: String): Int

    @Query("DELETE FROM sessions WHERE id = :sessionId AND NOT EXISTS (SELECT 1 FROM events WHERE events.sessionId = :sessionId)")
    suspend fun deleteIfEmpty(sessionId: Long): Int

    @Query("DELETE FROM sessions WHERE id = :sessionId AND NOT EXISTS (SELECT 1 FROM events WHERE events.sessionId = :sessionId AND events.status IN ('confirmed', 'pending', 'deleted'))")
    suspend fun deleteIfInactive(sessionId: Long): Int

    @Query("DELETE FROM sessions WHERE NOT EXISTS (SELECT 1 FROM events WHERE events.sessionId = sessions.id AND events.status IN ('confirmed', 'pending'))")
    suspend fun deleteInactiveSessions(): Int
}

@Dao
interface EventDao {
    @Insert
    suspend fun insert(event: HarvestEventEntity)

    @Update
    suspend fun update(event: HarvestEventEntity)

    @Query("SELECT id, accountHash, status FROM events")
    suspend fun allIdStates(): List<EventIdState>

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun byId(id: String): HarvestEventEntity?

    @Query("SELECT * FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND capturedAt >= :fromTs ORDER BY capturedAt DESC LIMIT :limit")
    fun recentConfirmed(accountHash: String, fromTs: Long, limit: Int): Flow<List<HarvestEventEntity>>

    @Query("SELECT * FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND capturedAt >= :fromTs ORDER BY capturedAt DESC")
    suspend fun confirmedSince(accountHash: String, fromTs: Long): List<HarvestEventEntity>

    @Query("SELECT COUNT(*) FROM events WHERE accountHash = :accountHash AND status = 'pending'")
    suspend fun pendingCountNow(accountHash: String): Int

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND capturedAt >= :fromTs")
    fun todayCount(accountHash: String, fromTs: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM events WHERE accountHash = :accountHash AND status = 'confirmed'")
    fun confirmedTotal(accountHash: String): Flow<Int>

    @Query(
        "SELECT sessionId AS sessionId, " +
            "strftime('%Y-%m-%d', (capturedAt / 1000) - 21600, 'unixepoch', 'localtime') AS dayKey, " +
            "category AS category, SUM(quantity) AS n, " +
            "COALESCE(SUM(CASE WHEN isRadiant = 1 THEN quantity ELSE 0 END), 0) AS radiant " +
            "FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND sessionId IS NOT NULL " +
            "GROUP BY sessionId, dayKey, category",
    )
    fun sessionCategoryCounts(accountHash: String): Flow<List<SessionCategoryCount>>

    @Query(
        "SELECT sessionId AS sessionId, " +
            "strftime('%Y-%m-%d', (capturedAt / 1000) - 21600, 'unixepoch', 'localtime') AS dayKey, " +
            "speciesId AS speciesId, nameSnapshot AS nameSnapshot, category AS category, quality AS quality, " +
            "SUM(quantity) AS n, " +
            "COALESCE(SUM(CASE WHEN isRadiant = 1 THEN quantity ELSE 0 END), 0) AS radiant, " +
            "MIN(capturedAt) AS firstAt, MAX(capturedAt) AS lastAt " +
            "FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND sessionId IS NOT NULL " +
            "GROUP BY sessionId, dayKey, speciesId, nameSnapshot, category, quality",
    )
    fun sessionSpeciesRows(accountHash: String): Flow<List<SessionSpeciesRow>>

    @Query("SELECT * FROM events WHERE accountHash = :accountHash AND speciesId = :speciesId AND status != 'deleted' ORDER BY capturedAt DESC LIMIT 50")
    suspend fun eventsBySpecies(accountHash: String, speciesId: String): List<HarvestEventEntity>

    @Query("SELECT * FROM events WHERE evidenceJson LIKE '%' || :uri || '%'")
    suspend fun eventsWithEvidenceUri(uri: String): List<HarvestEventEntity>

    @Query("SELECT category AS k, SUM(quantity) AS n FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND capturedAt >= :fromTs GROUP BY category")
    fun todayByCategory(accountHash: String, fromTs: Long): Flow<List<CategoryCount>>

    @Query("SELECT * FROM events WHERE accountHash = :accountHash AND sessionId = :sessionId AND status = 'confirmed' ORDER BY capturedAt DESC")
    fun sessionEvents(accountHash: String, sessionId: Long): Flow<List<HarvestEventEntity>>

    @Query("SELECT * FROM events WHERE accountHash = :accountHash AND status = 'pending' ORDER BY capturedAt DESC")
    fun pendingEvents(accountHash: String): Flow<List<HarvestEventEntity>>

    @Query("SELECT COUNT(*) FROM events WHERE accountHash = :accountHash AND status = 'pending'")
    fun pendingCount(accountHash: String): Flow<Int>

    @Query(
        "SELECT speciesId AS k, SUM(quantity) AS totalQty, " +
            "COALESCE(SUM(CASE WHEN isRadiant = 1 THEN quantity ELSE 0 END), 0) AS radiantQty, " +
            "COALESCE(SUM(CASE WHEN isRadiant = 1 AND source = 'manual' THEN quantity ELSE 0 END), 0) AS manualRadiantQty, " +
            "MAX(capturedAt) AS lastAt " +
            "FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND speciesId IS NOT NULL " +
            "GROUP BY speciesId",
    )
    suspend fun bagStatsBySpecies(accountHash: String): List<SpeciesBagRow>

    @Query("SELECT MAX(capturedAt) FROM events WHERE accountHash = :accountHash AND status = 'confirmed' AND speciesId = :speciesId")
    suspend fun lastCapturedAt(accountHash: String, speciesId: String): Long?

    @Query("SELECT * FROM events WHERE accountHash = :accountHash AND status = 'deleted' ORDER BY capturedAt DESC LIMIT 1")
    suspend fun lastDeleted(accountHash: String): HarvestEventEntity?

    @Query("SELECT * FROM events WHERE accountHash = :accountHash AND status != 'deleted' ORDER BY capturedAt")
    suspend fun allForExport(accountHash: String): List<HarvestEventEntity>

    @Query("SELECT * FROM events")
    suspend fun allEvents(): List<HarvestEventEntity>

    @Query("UPDATE events SET status = 'deleted' WHERE sessionId IN (:ids)")
    suspend fun softDeleteBySessions(ids: List<Long>)

    @Query("SELECT id FROM events WHERE sessionId IN (:ids)")
    suspend fun eventIdsBySessions(ids: List<Long>): List<String>

    @Query("UPDATE events SET status = 'deleted' WHERE accountHash = :accountHash AND status = 'pending' AND nameSnapshot = :name")
    suspend fun deletePendingByName(accountHash: String, name: String)

    @Query("UPDATE events SET accountHash = :toHash WHERE accountHash = :fromHash")
    suspend fun reassignAccount(fromHash: String, toHash: String): Int

    @Query("DELETE FROM revisions WHERE eventId IN (SELECT id FROM events WHERE accountHash = :accountHash)")
    suspend fun deleteRevisionsByAccount(accountHash: String)

    @Query("DELETE FROM events WHERE accountHash = :accountHash")
    suspend fun deleteByAccount(accountHash: String)

    @Query("SELECT COUNT(*) FROM events WHERE accountHash = :accountHash AND status != 'deleted'")
    suspend fun countByAccount(accountHash: String): Int

    @Query("DELETE FROM events WHERE sessionId IS NOT NULL AND sessionId NOT IN (SELECT id FROM sessions)")
    suspend fun deleteOrphanSessionEvents(): Int

    @Query("DELETE FROM events WHERE sessionId = :sessionId AND sessionId NOT IN (SELECT id FROM sessions) AND status IN ('ignored', 'deleted')")
    suspend fun deleteOrphanInactiveEvents(sessionId: Long): Int

    @Query("DELETE FROM revisions WHERE eventId NOT IN (SELECT id FROM events)")
    suspend fun deleteOrphanRevisions(): Int
}

data class EventIdState(
    val id: String,
    val accountHash: String,
    val status: String,
)

data class CategoryCount(val k: String?, val n: Int)

data class SpeciesBagRow(val k: String?, val totalQty: Int, val radiantQty: Int, val manualRadiantQty: Int, val lastAt: Long?)

data class SessionCategoryCount(
    val sessionId: Long?,
    val category: String,
    val n: Int,
    val radiant: Int = 0,
    val dayKey: String = "",
)

data class SessionSpeciesRow(
    val sessionId: Long,
    val dayKey: String,
    val speciesId: String?,
    val nameSnapshot: String,
    val category: String,
    val quality: String,
    val n: Int,
    val radiant: Int = 0,
    val firstAt: Long? = null,
    val lastAt: Long? = null,
)

@Dao
interface RevisionDao {
    @Insert
    suspend fun insert(revision: RevisionEntity)
}

@Dao
interface CatalogDao {
    @Insert
    suspend fun insertAll(species: List<CatalogSpeciesEntity>)

    @Query("DELETE FROM catalog_species")
    suspend fun clearAll()

    @Query("SELECT * FROM catalog_species ORDER BY id")
    suspend fun all(): List<CatalogSpeciesEntity>

    @Transaction
    suspend fun replaceAll(species: List<CatalogSpeciesEntity>) {
        clearAll()
        insertAll(species)
    }
}
