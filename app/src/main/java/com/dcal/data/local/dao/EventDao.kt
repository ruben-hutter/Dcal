package com.dcal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.dcal.data.local.entity.EventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: EventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<EventEntity>): List<Long>

    @Update
    suspend fun update(event: EventEntity)

    // --- Range queries ---

    /**
     * Events that overlap [startMillis, endMillis).
     *
     * An event overlaps the window when its start is before the window end AND
     * its end is after the window start. Tombstoned (deleted) events are
     * excluded from UI queries. Only events from visible calendars are
     * returned.
     */
    @Query(
        """
        SELECT e.* FROM events e
        INNER JOIN calendars c ON e.calendarId = c.id
        WHERE e.deleted = 0
          AND c.isVisible = 1
          AND e.dtStart < :endMillis
          AND e.dtEnd > :startMillis
        ORDER BY e.dtStart ASC
        """,
    )
    fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<EventEntity>>

    @Query(
        """
        SELECT e.* FROM events e
        INNER JOIN calendars c ON e.calendarId = c.id
        WHERE e.deleted = 0
          AND c.isVisible = 1
          AND e.dtStart < :endMillis
          AND e.dtEnd > :startMillis
        ORDER BY e.dtStart ASC
        """,
    )
    suspend fun getInRange(startMillis: Long, endMillis: Long): List<EventEntity>

    @Query(
        """
        SELECT e.* FROM events e
        WHERE e.calendarId = :calendarId
          AND e.deleted = 0
          AND e.dtStart < :endMillis
          AND e.dtEnd > :startMillis
        ORDER BY e.dtStart ASC
        """,
    )
    suspend fun getInRangeForCalendar(
        calendarId: Long,
        startMillis: Long,
        endMillis: Long,
    ): List<EventEntity>

    // --- Lookup by identity ---

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun getById(id: Long): EventEntity?

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND uid = :uid LIMIT 1")
    suspend fun getByUid(calendarId: Long, uid: String): EventEntity?

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND url = :url LIMIT 1")
    suspend fun getByUrl(calendarId: Long, url: String): EventEntity?

    // --- Sync helpers ---

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND dirty = 1")
    suspend fun getDirty(calendarId: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND dirty = 1")
    fun observeDirty(calendarId: Long): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND deleted = 1")
    suspend fun getTombstoned(calendarId: Long): List<EventEntity>

    @Query("UPDATE events SET dirty = :dirty WHERE id = :id")
    suspend fun setDirty(id: Long, dirty: Boolean)

    @Query("UPDATE events SET deleted = :deleted, dirty = 1 WHERE id = :id")
    suspend fun setDeleted(id: Long, deleted: Boolean)

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun hardDelete(id: Long)

    @Query("DELETE FROM events WHERE calendarId = :calendarId AND deleted = 1")
    suspend fun purgeTombstones(calendarId: Long)

    // --- Search ---

    @Query(
        """
        SELECT e.* FROM events e
        INNER JOIN calendars c ON e.calendarId = c.id
        WHERE e.deleted = 0
          AND c.isVisible = 1
          AND (e.summary LIKE '%' || :query || '%'
            OR e.description LIKE '%' || :query || '%'
            OR e.location LIKE '%' || :query || '%')
        ORDER BY e.dtStart DESC
        """,
    )
    suspend fun search(query: String): List<EventEntity>

    // --- Observe all (for debugging / sync status) ---

    @Query("SELECT * FROM events WHERE calendarId = :calendarId ORDER BY dtStart ASC")
    fun observeByCalendar(calendarId: Long): Flow<List<EventEntity>>

    @Query("SELECT COUNT(*) FROM events WHERE calendarId = :calendarId")
    suspend fun countForCalendar(calendarId: Long): Int
}
