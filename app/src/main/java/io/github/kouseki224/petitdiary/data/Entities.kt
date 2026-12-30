package io.github.kouseki224.petitdiary.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "default") val accountHash: String = AccountUidReader.DEFAULT_ACCOUNT,
    val startedAt: Long,
    val endedAt: Long?,
    val status: String,
    val interruptionRanges: String,
)

@Entity(
    tableName = "events",
    indices = [Index("sessionId"), Index("capturedAt"), Index("status")],
)
data class HarvestEventEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(defaultValue = "default") val accountHash: String = AccountUidReader.DEFAULT_ACCOUNT,
    val sessionId: Long?,
    val speciesId: String?,
    val nameSnapshot: String,
    val category: String,
    val quantity: Int,
    val quality: String,
    val capturedAt: Long,
    val source: String,
    val status: String,
    val catalogVersion: String,
    val evidenceJson: String?,
    val note: String?,
    @ColumnInfo(defaultValue = "0") val isRadiant: Boolean = false,
)

@Entity(tableName = "revisions")
data class RevisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventId: String,
    val changedAt: Long,
    val beforeJson: String,
    val afterJson: String,
    val origin: String,
)

@Entity(tableName = "catalog_species")
data class CatalogSpeciesEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val aliasesJson: String,
    val iconPath: String?,
    val quality: String?,
    val location: String?,
    val season: String?,
    val time: String?,
    val weather: String?,
    val collection: String?,
    val source: String,
)

object EventStatus {
    const val CONFIRMED = "confirmed"
    const val PENDING = "pending"
    const val IGNORED = "ignored"
    const val DELETED = "deleted"
}

object EventSource {
    const val AUTO = "auto"
    const val MANUAL = "manual"
}

object Category {
    const val FISH = "fish"
    const val SHORE = "shore"
    const val INSECT = "insect"
    val ALL = listOf(FISH, SHORE, INSECT)

    fun label(c: String) = when (c) {
        FISH -> "鱼类"
        SHORE -> "海岸"
        INSECT -> "昆虫"
        else -> c
    }

    fun activityLabel(c: String) = when (c) {
        FISH -> "钓鱼"
        SHORE -> "赶海"
        INSECT -> "捕虫"
        else -> c
    }
}

object Quality {
    const val UNKNOWN = "unknown"
    const val GRAY = "gray"
    const val GOLD = "gold"
    const val PURPLE = "purple"
    val ALL = listOf(UNKNOWN, GRAY, GOLD, PURPLE)

    fun label(q: String) = when (q) {
        GRAY -> "灰色"
        GOLD -> "金色"
        PURPLE -> "紫色"
        else -> "未知"
    }
}
