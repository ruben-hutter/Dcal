package com.dcal.data.repository

import com.dcal.data.local.EntityMappers.toDomainEvent
import com.dcal.data.local.EntityMappers.toEntity
import com.dcal.data.local.dao.EventDao
import com.dcal.domain.model.Event
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for calendar events.
 *
 * All write operations mark the affected event [dirty] so the sync layer
 * (Phase 4) can detect local changes that need pushing to the server.
 */
@Singleton
class EventRepository @Inject constructor(
    private val eventDao: EventDao,
) {

    // --- Reads ---

    /**
     * Observe events overlapping [startMillis, endMillis) from visible
     * calendars, excluding tombstones. Drives Month/Week/Day UI (Phase 5+).
     */
    fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<Event>> =
        eventDao.observeInRange(startMillis, endMillis)
            .map { rows -> rows.map { it.toDomainEvent() } }

    suspend fun getInRange(startMillis: Long, endMillis: Long): List<Event> =
        eventDao.getInRange(startMillis, endMillis).map { it.toDomainEvent() }

    suspend fun getInRangeForCalendar(
        calendarId: Long,
        startMillis: Long,
        endMillis: Long,
    ): List<Event> =
        eventDao.getInRangeForCalendar(calendarId, startMillis, endMillis)
            .map { it.toDomainEvent() }

    suspend fun getById(id: Long): Event? =
        eventDao.getById(id)?.toDomainEvent()

    suspend fun getByUid(calendarId: Long, uid: String): Event? =
        eventDao.getByUid(calendarId, uid)?.toDomainEvent()

    suspend fun getByUrl(calendarId: Long, url: String): Event? =
        eventDao.getByUrl(calendarId, url)?.toDomainEvent()

    // --- Writes (mark dirty) ---

    /** Insert a brand-new event (local origin). Sets [dirty] = true. */
    suspend fun create(event: Event): Long {
        val dirty = event.copy(dirty = true)
        return eventDao.insert(dirty.toEntity())
    }

    /** Update an existing event. Sets [dirty] = true. */
    suspend fun update(event: Event) {
        eventDao.update(event.copy(dirty = true).toEntity())
    }

    /**
     * Soft-delete (tombstone) an event. The row stays for sync to push a
     * DELETE; [purgeTombstones] removes it after a successful sync.
     */
    suspend fun delete(id: Long) {
        eventDao.setDeleted(id, deleted = true)
    }

    suspend fun hardDelete(id: Long) {
        eventDao.hardDelete(id)
    }

    // --- Sync helpers (used by SyncCoordinator in Phase 4) ---

    /**
     * Upsert an event **without** marking it dirty — used when applying
     * server changes during pull so the event isn't immediately queued for
     * push again.
     */
    suspend fun upsertFromSync(event: Event): Long =
        eventDao.insert(event.toEntity())

    suspend fun upsertAllFromSync(events: List<Event>): List<Long> =
        eventDao.insertAll(events.map { it.toEntity() })

    suspend fun getDirty(calendarId: Long): List<Event> =
        eventDao.getDirty(calendarId).map { it.toDomainEvent() }

    suspend fun getTombstoned(calendarId: Long): List<Event> =
        eventDao.getTombstoned(calendarId).map { it.toDomainEvent() }

    suspend fun clearDirty(id: Long) {
        eventDao.setDirty(id, dirty = false)
    }

    suspend fun purgeTombstones(calendarId: Long) {
        eventDao.purgeTombstones(calendarId)
    }

    // --- Search ---

    suspend fun search(query: String): List<Event> =
        eventDao.search(query).map { it.toDomainEvent() }

    // --- Counts ---

    fun observeByCalendar(calendarId: Long): Flow<List<Event>> =
        eventDao.observeByCalendar(calendarId).map { rows -> rows.map { it.toDomainEvent() } }

    suspend fun countForCalendar(calendarId: Long): Int =
        eventDao.countForCalendar(calendarId)
}
