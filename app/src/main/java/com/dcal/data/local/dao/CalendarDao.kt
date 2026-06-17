package com.dcal.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.dcal.data.local.entity.CalendarEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(calendar: CalendarEntity): Long

    @Update
    suspend fun update(calendar: CalendarEntity)

    @Delete
    suspend fun delete(calendar: CalendarEntity)

    @Query("SELECT * FROM calendars WHERE accountId = :accountId ORDER BY displayName ASC")
    fun observeByAccount(accountId: Long): Flow<List<CalendarEntity>>

    @Query("SELECT * FROM calendars WHERE isVisible = 1 ORDER BY displayName ASC")
    fun observeVisible(): Flow<List<CalendarEntity>>

    @Query("SELECT * FROM calendars WHERE accountId = :accountId ORDER BY displayName ASC")
    suspend fun getByAccount(accountId: Long): List<CalendarEntity>

    @Query("SELECT * FROM calendars WHERE id = :id")
    suspend fun getById(id: Long): CalendarEntity?

    @Query("SELECT * FROM calendars")
    suspend fun getAll(): List<CalendarEntity>

    @Query("UPDATE calendars SET syncToken = :syncToken, ctag = :ctag, lastSyncAt = :lastSyncAt, lastSyncError = :error WHERE id = :id")
    suspend fun updateSyncState(
        id: Long,
        syncToken: String?,
        ctag: String?,
        lastSyncAt: Long?,
        error: String? = null,
    )

    @Query("UPDATE calendars SET isVisible = :visible WHERE id = :id")
    suspend fun setVisible(id: Long, visible: Boolean)
}
