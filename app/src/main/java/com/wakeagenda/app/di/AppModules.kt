package com.wakeagenda.app.di

import android.content.Context
import androidx.room.Room
import com.wakeagenda.app.agenda.EventReminderSchedulerImpl
import com.wakeagenda.app.alarm.AlarmSchedulerImpl
import com.wakeagenda.app.data.local.AlarmDao
import com.wakeagenda.app.data.local.AppDatabase
import com.wakeagenda.app.data.local.EventDao
import com.wakeagenda.app.data.repository.AlarmRepositoryImpl
import com.wakeagenda.app.data.repository.EventRepositoryImpl
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.scheduling.AlarmScheduler
import com.wakeagenda.app.domain.scheduling.EventReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "wakeagenda.db")
            .addMigrations(
                com.wakeagenda.app.data.local.MIGRATION_1_2,
                com.wakeagenda.app.data.local.MIGRATION_2_3,
                com.wakeagenda.app.data.local.MIGRATION_3_4,
                com.wakeagenda.app.data.local.MIGRATION_4_5,
                com.wakeagenda.app.data.local.MIGRATION_5_6,
                com.wakeagenda.app.data.local.MIGRATION_6_7,
                com.wakeagenda.app.data.local.MIGRATION_7_8,
                com.wakeagenda.app.data.local.MIGRATION_8_9,
                com.wakeagenda.app.data.local.MIGRATION_9_10,
                com.wakeagenda.app.data.local.MIGRATION_10_11,
                com.wakeagenda.app.data.local.MIGRATION_11_12,
                com.wakeagenda.app.data.local.MIGRATION_12_13,
            )
            .build()

    @Provides fun provideAlarmDao(db: AppDatabase): AlarmDao = db.alarmDao()
    @Provides fun provideEventDao(db: AppDatabase): EventDao = db.eventDao()
    @Provides fun provideNoteDao(db: AppDatabase): com.wakeagenda.app.data.local.NoteDao = db.noteDao()
    @Provides fun provideAnswerDao(db: AppDatabase): com.wakeagenda.app.data.local.AnswerDao = db.answerDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds @Singleton abstract fun bindAlarmRepository(impl: AlarmRepositoryImpl): AlarmRepository
    @Binds @Singleton abstract fun bindEventRepository(impl: EventRepositoryImpl): EventRepository
    @Binds @Singleton abstract fun bindAlarmScheduler(impl: AlarmSchedulerImpl): AlarmScheduler
    @Binds @Singleton abstract fun bindEventScheduler(impl: EventReminderSchedulerImpl): EventReminderScheduler
}
