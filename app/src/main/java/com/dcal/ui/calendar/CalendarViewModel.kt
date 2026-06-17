package com.dcal.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dcal.data.repository.CalendarRepository
import com.dcal.data.repository.EventRepository
import com.dcal.domain.model.Calendar
import com.dcal.domain.model.Event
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

data class CalendarUiState(
    val visibleMonth: YearMonth,
    val grid: List<DayCell>,
    val calendars: List<Calendar>,
    val isLoading: Boolean,
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val calendarRepository: CalendarRepository,
) : ViewModel() {

    private val zoneId = ZoneId.systemDefault()

    private val _visibleMonth = MutableStateFlow(YearMonth.now())
    val visibleMonth: StateFlow<YearMonth> = _visibleMonth.asStateFlow()

    private val _calendars = MutableStateFlow<List<Calendar>>(emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CalendarUiState> = combine(
        _visibleMonth,
        _visibleMonth.flatMapLatest { month ->
            val (start, end) = MonthGrid.visibleRange(month, zoneId)
            eventRepository.observeInRange(start, end)
        },
        _calendars,
    ) { month, events, calendars ->
        CalendarUiState(
            visibleMonth = month,
            grid = MonthGrid.build(month, events = events, zoneId = zoneId),
            calendars = calendars,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CalendarUiState(
            visibleMonth = YearMonth.now(),
            grid = emptyList(),
            calendars = emptyList(),
            isLoading = true,
        ),
    )

    init {
        loadCalendars()
    }

    fun previousMonth() {
        _visibleMonth.value = _visibleMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        _visibleMonth.value = _visibleMonth.value.plusMonths(1)
    }

    fun goToToday() {
        _visibleMonth.value = YearMonth.now()
    }

    fun goToMonth(month: YearMonth) {
        _visibleMonth.value = month
    }

    private fun loadCalendars() {
        viewModelScope.launch {
            calendarRepository.observeVisible().collect { calendars ->
                _calendars.value = calendars
            }
        }
    }
}
