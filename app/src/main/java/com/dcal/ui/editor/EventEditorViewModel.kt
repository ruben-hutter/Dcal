package com.dcal.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dcal.data.local.EntityMappers
import com.dcal.data.ical.ICalendarMapper
import com.dcal.data.remote.CalDavXml
import com.dcal.data.repository.CalendarRepository
import com.dcal.data.repository.EventRepository
import com.dcal.domain.model.Calendar
import com.dcal.domain.model.Event
import com.dcal.workers.SyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject

data class EventEditorState(
    val eventId: Long? = null,
    val summary: String = "",
    val description: String = "",
    val location: String = "",
    val allDay: Boolean = false,
    val startDate: LocalDate = LocalDate.now(),
    val endDate: LocalDate = LocalDate.now(),
    val startTime: LocalTime = LocalTime.of(10, 0),
    val endTime: LocalTime = LocalTime.of(11, 0),
    val selectedCalendarId: Long = 0,
    val calendars: List<Calendar> = emptyList(),
    val isSaving: Boolean = false,
    val saved: Boolean = false,
)

@HiltViewModel
class EventEditorViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val calendarRepository: CalendarRepository,
    @ApplicationContext private val appContext: android.content.Context,
) : ViewModel() {

    private val _state = MutableStateFlow(EventEditorState())
    val state: StateFlow<EventEditorState> = _state.asStateFlow()

    init {
        loadCalendars()
    }

    private fun loadCalendars() {
        viewModelScope.launch {
            calendarRepository.observeVisible().collect { calendars ->
                if (calendars.isNotEmpty() && _state.value.selectedCalendarId == 0L) {
                    _state.value = _state.value.copy(
                        calendars = calendars,
                        selectedCalendarId = calendars.first().id,
                    )
                } else {
                    _state.value = _state.value.copy(calendars = calendars)
                }
            }
        }
    }

    fun loadExistingEvent(eventId: Long) {
        viewModelScope.launch {
            val event = eventRepository.getById(eventId) ?: return@launch
            val zone = ZoneId.systemDefault()
            val startZdt = java.time.Instant.ofEpochMilli(event.dtStart).atZone(zone)
            val endZdt = java.time.Instant.ofEpochMilli(event.dtEnd).atZone(zone)

            _state.value = _state.value.copy(
                eventId = event.id,
                summary = event.summary,
                description = event.description ?: "",
                location = event.location ?: "",
                allDay = event.allDay,
                startDate = startZdt.toLocalDate(),
                endDate = endZdt.toLocalDate(),
                startTime = startZdt.toLocalTime(),
                endTime = endZdt.toLocalTime(),
                selectedCalendarId = event.calendarId,
            )
        }
    }

    fun updateSummary(v: String) { _state.value = _state.value.copy(summary = v) }
    fun updateDescription(v: String) { _state.value = _state.value.copy(description = v) }
    fun updateLocation(v: String) { _state.value = _state.value.copy(location = v) }
    fun updateAllDay(v: Boolean) { _state.value = _state.value.copy(allDay = v) }
    fun updateStartDate(v: LocalDate) { _state.value = _state.value.copy(startDate = v) }
    fun updateEndDate(v: LocalDate) { _state.value = _state.value.copy(endDate = v) }
    fun updateStartTime(v: LocalTime) { _state.value = _state.value.copy(startTime = v) }
    fun updateEndTime(v: LocalTime) { _state.value = _state.value.copy(endTime = v) }
    fun updateCalendar(v: Long) { _state.value = _state.value.copy(selectedCalendarId = v) }

    fun save() {
        val state = _state.value
        if (state.summary.isBlank()) {
            _state.value = state.copy(summary = "(no title)")
        }
        if (state.selectedCalendarId == 0L) return

        viewModelScope.launch {
            _state.value = state.copy(isSaving = true)

            val zone = ZoneId.systemDefault()
            val dtStart = if (state.allDay) {
                state.startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            } else {
                state.startDate.atTime(state.startTime).atZone(zone).toInstant().toEpochMilli()
            }
            val dtEnd = if (state.allDay) {
                state.endDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            } else {
                state.endDate.atTime(state.endTime).atZone(zone).toInstant().toEpochMilli()
            }

            val tzId = if (state.allDay) null else zone.id

            val event = Event(
                id = state.eventId ?: 0,
                calendarId = state.selectedCalendarId,
                uid = if (state.eventId != null) {
                    eventRepository.getById(state.eventId)?.uid ?: UUID.randomUUID().toString()
                } else {
                    UUID.randomUUID().toString()
                },
                url = if (state.eventId != null) {
                    eventRepository.getById(state.eventId)?.url ?: "${UUID.randomUUID()}.ics"
                } else {
                    "${UUID.randomUUID()}.ics"
                },
                summary = state.summary.ifBlank { "(no title)" },
                description = state.description.ifBlank { null },
                location = state.location.ifBlank { null },
                dtStart = dtStart,
                dtEnd = dtEnd,
                allDay = state.allDay,
                tzId = tzId,
            )

            try {
                if (state.eventId != null) {
                    eventRepository.update(event)
                } else {
                    eventRepository.create(event)
                }
                SyncWorker.syncNow(appContext)
                _state.value = state.copy(isSaving = false, saved = true)
            } catch (e: Exception) {
                Timber.e(e, "Failed to save event")
                _state.value = state.copy(isSaving = false)
            }
        }
    }

    fun delete() {
        val eventId = _state.value.eventId ?: return
        viewModelScope.launch {
            eventRepository.delete(eventId)
            SyncWorker.syncNow(appContext)
            _state.value = _state.value.copy(saved = true)
        }
    }
}
