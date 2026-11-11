package com.dcal.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.dcal.data.local.converter.Converters
import com.dcal.data.local.dao.AccountDao
import com.dcal.data.local.dao.CalendarDao
import com.dcal.data.local.dao.EventDao
import com.dcal.data.local.dao.ExceptionDao
import com.dcal.data.local.entity.AccountEntity
import com.dcal.data.local.entity.CalendarEntity
import com.dcal.data.local.entity.EventEntity
import com.dcal.data.local.entity.ExceptionEntity

/**
 * The single Room database for Dcal.
 *
 * Schema version history:
 * - **1** — Phase 1: accounts, calendars, events, event_exceptions.
 *
 * Migrations are added per schema change (see TESTING.md §Testing
 * strategy). Export JSON lives under `app/schemas/` for migration testing.
 */
@Database(
    entities = [
        AccountEntity::class,
        CalendarEntity::class,
        EventEntity::class,
        ExceptionEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class DcalDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun calendarDao(): CalendarDao
    abstract fun eventDao(): EventDao
    abstract fun exceptionDao(): ExceptionDao

    companion object {
        const val DATABASE_NAME = "dcal.db"
    }
}
