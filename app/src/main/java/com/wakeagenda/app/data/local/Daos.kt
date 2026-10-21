package com.wakeagenda.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun getById(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE enabled = 1")
    suspend fun getEnabled(): List<AlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AlarmEntity): Long

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY startMillis")
    fun observeAll(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun getById(id: Long): EventEntity?

    @Query("SELECT * FROM events WHERE startMillis >= :from ORDER BY startMillis")
    suspend fun getUpcoming(from: Long): List<EventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EventEntity): Long

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [AlarmEntity::class, EventEntity::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun eventDao(): EventDao
}

/** v1 -> v2: fecha concreta opcional para alarmas de una sola vez. */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarms ADD COLUMN dateEpochDay INTEGER")
    }
}

/** v2 -> v3: volumen progresivo en alarmas y datos del tiempo (código, temperatura, coordenadas) en eventos. */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarms ADD COLUMN gradualVolume INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE events ADD COLUMN latitude REAL")
        db.execSQL("ALTER TABLE events ADD COLUMN longitude REAL")
        db.execSQL("ALTER TABLE events ADD COLUMN weatherCode INTEGER")
        db.execSQL("ALTER TABLE events ADD COLUMN weatherTempC INTEGER")
        db.execSQL("ALTER TABLE events ADD COLUMN weatherUpdatedAt INTEGER NOT NULL DEFAULT 0")
    }
}
