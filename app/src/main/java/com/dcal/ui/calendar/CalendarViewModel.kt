package com.dcal.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dcal.data.repository.CalendarRepository
import com.dcal.data.repository.EventRepository
import com.dcal.domain.model.Calendar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

enum class CalendarViewMode { MONTH, WEEK, DAY }

data class CalendarUiState(
    val viewMode: CalendarViewMode = CalendarViewMode.MONTH,
    val visibleMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val weekStart: LocalDate = LocalDate.now(),
    val grid: List<DayCell> = emptyList(),
    val timedEvents: List<com.dcal.domain.model.Event> = emptyList(),
    val calendars: List<Calendar> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val calendarRepository: CalendarRepository,
) : ViewModel() {

    private val zoneId = ZoneId.systemDefault()

    private val _viewMode = MutableStateFlow(CalendarViewMode.MONTH)
    private val _visibleMonth = MutableStateFlow(YearMonth.now())
    private val _selectedDate = MutableStateFlow(LocalDate.now())
    private val _calendars = MutableStateFlow<List<Calendar>>(emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val eventsState = combine(_viewMode, _visibleMonth, _selectedDate) { mode, month, date ->
        val (start, end) = when (mode) {
            CalendarViewMode.MONTH -> MonthGrid.visibleRange(month, zoneId)
            CalendarViewMode.WEEK -> {
                val ws = date.minusDays((date.dayOfWeek.value - 1).toLong())
                ws.atStartOfDay(zoneId).toInstant().toEpochMilli() to
                    ws.plusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
            CalendarViewMode.DAY -> {
                date.atStartOfDay(zoneId).toInstant().toEpochMilli() to
                    date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
        }
        Triple(mode, date to month, start to end)
    }.flatMapLatest { (mode, dates, range) ->
        val (date, month) = dates
        val (start, end) = range
        eventRepository.observeInRange(start, end).map { events ->
            CalendarUiState(
                viewMode = mode,
                visibleMonth = month,
                selectedDate = date,
                weekStart = date.minusDays((date.dayOfWeek.value - 1).toLong()),
                grid = if (mode == CalendarViewMode.MONTH) {
                    MonthGrid.build(month, events = events, zoneId = zoneId)
                } else emptyList(),
                timedEvents = events,
                isLoading = false,
            )
        }
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        eventsState,
        _calendars,
    ) { state, calendars ->
        state.copy(calendars = calendars)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CalendarUiState(isLoading = true),
    )

    init {
        loadCalendars()
    }

    fun setViewMode(mode: CalendarViewMode) { _viewMode.value = mode }
    fun previousMonth() { _visibleMonth.value = _visibleMonth.value.minusMonths(1) }
    fun nextMonth() { _visibleMonth.value = _visibleMonth.value.plusMonths(1) }
    fun previousDay() { _selectedDate.value = _selectedDate.value.minusDays(1) }
    fun nextDay() { _selectedDate.value = _selectedDate.value.plusDays(1) }
    fun previousWeek() { _selectedDate.value = _selectedDate.value.minusWeeks(1) }
    fun nextWeek() { _selectedDate.value = _selectedDate.value.plusWeeks(1) }

    fun goToToday() {
        val today = LocalDate.now()
        _selectedDate.value = today
        _visibleMonth.value = YearMonth.from(today)
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        _visibleMonth.value = YearMonth.from(date)
    }

    private fun loadCalendars() {
        viewModelScope.launch {
            calendarRepository.observeVisible().collect { _calendars.value = it }
        }
    }
}
