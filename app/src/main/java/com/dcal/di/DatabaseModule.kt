package com.dcal.di

import android.content.Context
import androidx.room.Room
import com.dcal.data.local.DcalDatabase
import com.dcal.data.local.dao.AccountDao
import com.dcal.data.local.dao.CalendarDao
import com.dcal.data.local.dao.EventDao
import com.dcal.data.local.dao.ExceptionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Provides the Room [DcalDatabase] and all DAOs as singletons.
 *
 * When a schema migration is needed (version bump), add a [Migration] to the
 * `addMigrations(...)` list here and write a matching migration test.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): DcalDatabase =
        Room.databaseBuilder(ctx, DcalDatabase::class.java, DcalDatabase.DATABASE_NAME)
            .fallbackToDestructiveMigration(dropAllTables = false)
            .build()

    @Provides
    fun provideAccountDao(db: DcalDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideCalendarDao(db: DcalDatabase): CalendarDao = db.calendarDao()

    @Provides
    fun provideEventDao(db: DcalDatabase): EventDao = db.eventDao()

    @Provides
    fun provideExceptionDao(db: DcalDatabase): ExceptionDao = db.exceptionDao()
}
