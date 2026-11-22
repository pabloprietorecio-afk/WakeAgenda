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

    // Las series que se repiten cuentan siempre: su primera fecha puede estar ya en el pasado.
    @Query("SELECT * FROM events WHERE startMillis >= :from OR repeatUnit != 'NONE' ORDER BY startMillis")
    suspend fun getUpcoming(from: Long): List<EventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EventEntity): Long

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM events WHERE externalId IS NOT NULL")
    suspend fun getImported(): List<EventEntity>

    @Query("SELECT * FROM events WHERE calendarLinks != ''")
    suspend fun getLinked(): List<EventEntity>
}

@Dao
interface AnswerDao {
    @Insert
    suspend fun insert(entity: AnswerRecordEntity)

    @Query("SELECT * FROM answer_records ORDER BY timestamp, id")
    fun observeAll(): Flow<List<AnswerRecordEntity>>
}

@Dao
interface NoteDao {
    // Primero las fijadas; dentro de cada grupo, la última tocada arriba.
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT COUNT(*) FROM notes")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NoteEntity): Long

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(
    entities = [AlarmEntity::class, EventEntity::class, AnswerRecordEntity::class, NoteEntity::class],
    version = 13,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun eventDao(): EventDao
    abstract fun answerDao(): AnswerDao
    abstract fun noteDao(): NoteDao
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

/** v3 -> v4: respuestas (XP y estadísticas) e identificador externo de eventos importados del calendario. */
val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN externalId TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS answer_records (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "timestamp INTEGER NOT NULL, " +
                "category TEXT NOT NULL, " +
                "correct INTEGER NOT NULL, " +
                "source TEXT NOT NULL, " +
                "points INTEGER NOT NULL)",
        )
    }
}

/** v4 -> v5: repetición de eventos (unidad, cada N y fecha de fin). */
val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN repeatUnit TEXT NOT NULL DEFAULT 'NONE'")
        db.execSQL("ALTER TABLE events ADD COLUMN repeatEvery INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE events ADD COLUMN repeatUntilEpochDay INTEGER")
    }
}

/** v5 -> v6: alarmas periódicas (cada N días/semanas/meses/años, con fecha de fin). */
val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarms ADD COLUMN repeatUnit TEXT NOT NULL DEFAULT 'NONE'")
        db.execSQL("ALTER TABLE alarms ADD COLUMN repeatEvery INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE alarms ADD COLUMN repeatUntilEpochDay INTEGER")
    }
}

/** v6 -> v7: copias de cada evento en los calendarios del móvil (sincronización en los dos sentidos). */
val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN calendarLinks TEXT NOT NULL DEFAULT ''")
    }
}

/** v7 -> v8: hora de fin de los eventos, varios avisos por evento y días borrados de una serie. */
val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN endMillis INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE events ADD COLUMN reminders TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE events ADD COLUMN excludedDays TEXT NOT NULL DEFAULT ''")
        // El aviso único que tenía cada evento pasa a ser el primer aviso de la lista.
        db.execSQL("UPDATE events SET reminders = CAST(reminderMinutes AS TEXT)")
    }
}

/** v8 -> v9: «Recordatorio con alarma» en los eventos. */
val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN alarmReminder INTEGER NOT NULL DEFAULT 0")
    }
}

/** v9 -> v10: eventos de todo el día (de uno o varios días) y color propio del evento. */
val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN allDay INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE events ADD COLUMN colorArgb INTEGER")
    }
}

/** v10 -> v11: zona horaria del evento en su calendario original (los existentes quedan con la del móvil). */
val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN timeZone TEXT")
    }
}

/** v11 -> v12: zona horaria del fin (la de llegada de un vuelo), si es otra que la del inicio. */
val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN endTimeZone TEXT")
    }
}

/** v12 -> v13: notas sin fecha (pósits de colores). */
val MIGRATION_12_13 = object : androidx.room.migration.Migration(12, 13) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
                "`color` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
        )
    }
}
