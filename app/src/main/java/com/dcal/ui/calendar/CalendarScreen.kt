package com.dcal.ui.calendar

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dcal.domain.model.Event
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SWIPE_THRESHOLD = 100f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToEditor: (Long?) -> Unit,
    onNavigateToSearch: () -> Unit,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val zoneId = ZoneId.systemDefault()

    val title = when (uiState.viewMode) {
        CalendarViewMode.MONTH -> uiState.visibleMonth.format(
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()),
        )
        CalendarViewMode.WEEK -> {
            val ws = uiState.weekStart
            val we = ws.plusDays(6)
            "${ws.format(DateTimeFormatter.ofPattern("MMM d"))} – ${we.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}"
        }
        CalendarViewMode.DAY -> uiState.selectedDate.format(
            DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = {
                        when (uiState.viewMode) {
                            CalendarViewMode.MONTH -> viewModel.previousMonth()
                            CalendarViewMode.WEEK -> viewModel.previousWeek()
                            CalendarViewMode.DAY -> viewModel.previousDay()
                        }
                    }) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.goToToday() }) {
                        Text("Today", fontWeight = FontWeight.Medium)
                    }
                    IconButton(onClick = onNavigateToSearch) {
                        Icon(Icons.Filled.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = {
                        when (uiState.viewMode) {
                            CalendarViewMode.MONTH -> viewModel.nextMonth()
                            CalendarViewMode.WEEK -> viewModel.nextWeek()
                            CalendarViewMode.DAY -> viewModel.nextDay()
                        }
                    }) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Next")
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onNavigateToEditor(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add event")
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .pointerInput(uiState.viewMode) {
                    var totalDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onDragEnd = {
                            when {
                                totalDrag > SWIPE_THRESHOLD -> when (uiState.viewMode) {
                                    CalendarViewMode.MONTH -> viewModel.previousMonth()
                                    CalendarViewMode.WEEK -> viewModel.previousWeek()
                                    CalendarViewMode.DAY -> viewModel.previousDay()
                                }
                                totalDrag < -SWIPE_THRESHOLD -> when (uiState.viewMode) {
                                    CalendarViewMode.MONTH -> viewModel.nextMonth()
                                    CalendarViewMode.WEEK -> viewModel.nextWeek()
                                    CalendarViewMode.DAY -> viewModel.nextDay()
                                }
                            }
                        },
                    ) { _, dragAmount -> totalDrag += dragAmount }
                },
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                return@Box
            }

            if (uiState.calendars.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "No calendars configured",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Add a CalDAV account in Settings →",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                return@Box
            }

            // View toggle row
            ViewToggle(
                selected = uiState.viewMode,
                onSelect = viewModel::setViewMode,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(8.dp),
            )

            // Content
            Box(modifier = Modifier.padding(top = 48.dp)) {
                when (uiState.viewMode) {
                    CalendarViewMode.MONTH -> {
                        MonthView(
                            grid = uiState.grid,
                            onDayClick = { date ->
                                viewModel.selectDate(date)
                                viewModel.setViewMode(CalendarViewMode.DAY)
                            },
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                        )
                    }
                    CalendarViewMode.WEEK -> {
                        WeekView(
                            weekStart = uiState.weekStart,
                            events = uiState.weekEvents,
                            zoneId = zoneId,
                            onEventClick = { event -> onNavigateToEditor(event.id) },
                            onEmptySlotClick = { _, _ -> onNavigateToEditor(null) },
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                        )
                    }
                    CalendarViewMode.DAY -> {
                        DayView(
                            date = uiState.selectedDate,
                            events = uiState.dayEvents,
                            zoneId = zoneId,
                            onEventClick = { event -> onNavigateToEditor(event.id) },
                            onEmptySlotClick = { _, _ -> onNavigateToEditor(null) },
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewToggle(
    selected: CalendarViewMode,
    onSelect: (CalendarViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CalendarViewMode.entries.forEach { mode ->
                TextButton(
                    onClick = { onSelect(mode) },
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Text(
                        when (mode) {
                            CalendarViewMode.MONTH -> "Month"
                            CalendarViewMode.WEEK -> "Week"
                            CalendarViewMode.DAY -> "Day"
                        },
                        fontWeight = if (mode == selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (mode == selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
