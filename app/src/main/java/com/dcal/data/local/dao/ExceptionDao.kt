package com.dcal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dcal.data.local.entity.ExceptionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExceptionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(exception: ExceptionEntity): Long

    @Query("SELECT * FROM event_exceptions WHERE parentEventId = :parentEventId")
    suspend fun getByParent(parentEventId: Long): List<ExceptionEntity>

    @Query("SELECT * FROM event_exceptions WHERE parentEventId = :parentEventId")
    fun observeByParent(parentEventId: Long): Flow<List<ExceptionEntity>>

    @Query("DELETE FROM event_exceptions WHERE parentEventId = :parentEventId")
    suspend fun deleteByParent(parentEventId: Long)

    @Query("DELETE FROM event_exceptions WHERE parentEventId = :parentEventId AND recurrenceIdMillis = :recurrenceIdMillis")
    suspend fun delete(parentEventId: Long, recurrenceIdMillis: Long)
}
