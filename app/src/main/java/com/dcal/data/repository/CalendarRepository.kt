package com.dcal.data.repository

import com.dcal.data.local.EntityMappers.toDomainCalendar
import com.dcal.data.local.EntityMappers.toEntity
import com.dcal.data.local.dao.CalendarDao
import com.dcal.domain.model.Calendar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarRepository @Inject constructor(
    private val calendarDao: CalendarDao,
) {

    fun observeByAccount(accountId: Long): Flow<List<Calendar>> =
        calendarDao.observeByAccount(accountId).map { rows -> rows.map { it.toDomainCalendar() } }

    fun observeVisible(): Flow<List<Calendar>> =
        calendarDao.observeVisible().map { rows -> rows.map { it.toDomainCalendar() } }

    suspend fun getByAccount(accountId: Long): List<Calendar> =
        calendarDao.getByAccount(accountId).map { it.toDomainCalendar() }

    suspend fun getAll(): List<Calendar> =
        calendarDao.getAll().map { it.toDomainCalendar() }

    suspend fun getById(id: Long): Calendar? =
        calendarDao.getById(id)?.toDomainCalendar()

    suspend fun insert(calendar: Calendar): Long =
        calendarDao.insert(calendar.toEntity())

    suspend fun update(calendar: Calendar) {
        calendarDao.update(calendar.toEntity())
    }

    suspend fun delete(calendar: Calendar) {
        calendarDao.delete(calendar.toEntity())
    }

    suspend fun setVisible(id: Long, visible: Boolean) {
        calendarDao.setVisible(id, visible)
    }

    suspend fun updateSyncState(
        id: Long,
        syncToken: String?,
        ctag: String?,
        lastSyncAt: Long?,
        error: String? = null,
    ) {
        calendarDao.updateSyncState(id, syncToken, ctag, lastSyncAt, error)
    }
}
