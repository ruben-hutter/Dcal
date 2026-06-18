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
    val weekEvents: List<com.dcal.domain.model.Event> = emptyList(),
    val dayEvents: List<com.dcal.domain.model.Event> = emptyList(),
    val calendars: List<Calendar> = emptyList(),
    val isLoading: Boolean = false,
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

    private val visibleWeekStart: LocalDate
        get() = _selectedDate.value.minusDays((_selectedDate.value.dayOfWeek.value - 1).toLong())

    private val dateRangeFlow = combine(_viewMode, _visibleMonth, _selectedDate) { mode, month, date ->
        when (mode) {
            CalendarViewMode.MONTH -> {
                val (start, end) = MonthGrid.visibleRange(month, zoneId)
                Triple(start, end, "month")
            }
            CalendarViewMode.WEEK -> {
                val ws = date.minusDays((date.dayOfWeek.value - 1).toLong())
                val start = ws.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val end = ws.plusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()
                Triple(start, end, "week")
            }
            CalendarViewMode.DAY -> {
                val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                Triple(start, end, "day")
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CalendarUiState> = combine(
        _viewMode,
        _visibleMonth,
        _selectedDate,
        _calendars,
        dateRangeFlow.flatMapLatest { (start, end, _) ->
            eventRepository.observeInRange(start, end)
        },
        dateRangeFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val mode = values[0] as CalendarViewMode
        val month = values[1] as YearMonth
        val date = values[2] as LocalDate
        val calendars = values[3] as List<Calendar>
        @Suppress("UNCHECKED_CAST")
        val events = values[4] as List<com.dcal.domain.model.Event>
        @Suppress("UNCHECKED_CAST")
        val range = values[5] as Triple<Long, Long, String>

        CalendarUiState(
            viewMode = mode,
            visibleMonth = month,
            selectedDate = date,
            weekStart = visibleWeekStart,
            grid = if (mode == CalendarViewMode.MONTH) MonthGrid.build(month, events = events, zoneId = zoneId) else emptyList(),
            weekEvents = if (mode == CalendarViewMode.WEEK) events else emptyList(),
            dayEvents = if (mode == CalendarViewMode.DAY) events else emptyList(),
            calendars = calendars,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CalendarUiState(isLoading = true),
    )

    init {
        loadCalendars()
    }

    fun setViewMode(mode: CalendarViewMode) {
        _viewMode.value = mode
    }

    fun previousMonth() {
        _visibleMonth.value = _visibleMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        _visibleMonth.value = _visibleMonth.value.plusMonths(1)
    }

    fun previousDay() {
        _selectedDate.value = _selectedDate.value.minusDays(1)
    }

    fun nextDay() {
        _selectedDate.value = _selectedDate.value.plusDays(1)
    }

    fun previousWeek() {
        _selectedDate.value = _selectedDate.value.minusWeeks(1)
    }

    fun nextWeek() {
        _selectedDate.value = _selectedDate.value.plusWeeks(1)
    }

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
            calendarRepository.observeVisible().collect { calendars ->
                _calendars.value = calendars
            }
        }
    }
}
