package io.github.kouseki224.petitdiary.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SessionEntity::class,
        HarvestEventEntity::class,
        RevisionEntity::class,
        CatalogSpeciesEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun eventDao(): EventDao
    abstract fun revisionDao(): RevisionDao
    abstract fun catalogDao(): CatalogDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN isRadiant INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN accountHash TEXT NOT NULL DEFAULT 'default'")
                db.execSQL("ALTER TABLE events ADD COLUMN accountHash TEXT NOT NULL DEFAULT 'default'")
            }
        }

        private fun backupLegacyDatabaseIfNeeded(context: Context) {
            runCatching {
                val dbFile = context.getDatabasePath("petitdiary.db")
                if (!dbFile.exists() || dbFile.length() == 0L) return@runCatching
                val backup = File(dbFile.parentFile, "petitdiary-v2.bak")
                if (backup.exists()) return@runCatching
                val sqlite = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
                val version = try { sqlite.version } finally { sqlite.close() }
                if (version !in 1..2) return@runCatching
                dbFile.copyTo(backup, overwrite = true)
                listOf("-wal", "-shm").forEach { suffix ->
                    val part = File(dbFile.path + suffix)
                    if (part.exists()) part.copyTo(File(backup.path + suffix), overwrite = true)
                }
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: run {
                backupLegacyDatabaseIfNeeded(context)
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "petitdiary.db",
                // 升级缺迁移时不静默清空记录，仅降级时允许重建
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
