package com.dcal.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SWIPE_THRESHOLD = 80f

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
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val title = when (uiState.viewMode) {
        CalendarViewMode.MONTH -> uiState.visibleMonth.format(
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()),
        )
        CalendarViewMode.WEEK -> {
            val ws = uiState.weekStart
            val we = ws.plusDays(6)
            "${ws.format(DateTimeFormatter.ofPattern("MMM d"))} – ${we.format(DateTimeFormatter.ofPattern("MMM d"))}"
        }
        CalendarViewMode.DAY -> uiState.selectedDate.format(
            DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()),
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            CalendarDrawer(
                calendars = uiState.calendars,
                onViewSelected = { mode ->
                    viewModel.setViewMode(mode)
                    scope.launch { drawerState.close() }
                },
                currentView = uiState.viewMode,
                onSettingsClick = {
                    scope.launch { drawerState.close() }
                    onNavigateToSettings()
                },
            )
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title, fontWeight = FontWeight.Normal, maxLines = 1, fontSize = 20.sp)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu")
                        }
                    },
                    actions = {
                        // Today icon (calendar icon)
                        IconButton(onClick = { viewModel.goToToday() }) {
                            Icon(Icons.Filled.CalendarToday, contentDescription = "Today")
                        }
                        // Search
                        IconButton(onClick = onNavigateToSearch) {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        }
                        // View selector inline
                        ViewSegmentedButton(
                            current = uiState.viewMode,
                            onSelected = viewModel::setViewMode,
                        )
                    },
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { onNavigateToEditor(null) },
                    containerColor = MaterialTheme.colorScheme.primary,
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
                        Text("No calendars configured", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Open the menu → Settings to add an account",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    return@Box
                }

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
                            events = uiState.timedEvents,
                            zoneId = zoneId,
                            onEventClick = { event -> onNavigateToEditor(event.id) },
                            onEmptySlotClick = { _, _ -> onNavigateToEditor(null) },
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                        )
                    }
                    CalendarViewMode.DAY -> {
                        DayView(
                            date = uiState.selectedDate,
                            events = uiState.timedEvents,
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
private fun ViewSegmentedButton(
    current: CalendarViewMode,
    onSelected: (CalendarViewMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        CalendarViewMode.entries.forEach { mode ->
            TextButton(
                onClick = { onSelected(mode) },
                modifier = Modifier.padding(horizontal = 2.dp),
            ) {
                Text(
                    when (mode) {
                        CalendarViewMode.MONTH -> "M"
                        CalendarViewMode.WEEK -> "W"
                        CalendarViewMode.DAY -> "D"
                    },
                    fontSize = 13.sp,
                    fontWeight = if (mode == current) FontWeight.Bold else FontWeight.Normal,
                    color = if (mode == current) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarDrawer(
    calendars: List<com.dcal.domain.model.Calendar>,
    currentView: CalendarViewMode,
    onViewSelected: (CalendarViewMode) -> Unit,
    onSettingsClick: () -> Unit,
) {
    ModalDrawerSheet {
        // Header
        Column(modifier = Modifier.padding(24.dp)) {
            Text("Dcal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Self-contained CalDAV",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()

        // Views section
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                "Views",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            CalendarViewMode.entries.forEach { mode ->
                NavigationDrawerItem(
                    label = {
                        Text(when (mode) {
                            CalendarViewMode.MONTH -> "Month"
                            CalendarViewMode.WEEK -> "Week"
                            CalendarViewMode.DAY -> "Day"
                        })
                    },
                    selected = mode == currentView,
                    onClick = { onViewSelected(mode) },
                    icon = {
                        if (mode == currentView) Icon(Icons.Filled.Check, contentDescription = null)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }

        HorizontalDivider()

        // Calendars section
        if (calendars.isNotEmpty()) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    "Calendars",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                calendars.forEach { cal ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(cal.color ?: 0xFF2196F3)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(cal.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            HorizontalDivider()
        }

        // Settings
        NavigationDrawerItem(
            label = { Text("Settings") },
            selected = false,
            onClick = onSettingsClick,
            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
