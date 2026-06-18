package com.dcal.ui.editor

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorScreen(
    eventId: Long? = null,
    onNavigateBack: () -> Unit,
    viewModel: EventEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    androidx.compose.runtime.LaunchedEffect(eventId) {
        if (eventId != null && eventId > 0) {
            viewModel.loadExistingEvent(eventId)
        }
    }

    androidx.compose.runtime.LaunchedEffect(state.saved) {
        if (state.saved) onNavigateBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.eventId != null) "Edit Event" else "New Event") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.eventId != null) {
                        IconButton(onClick = { viewModel.delete() }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Title
            OutlinedTextField(
                value = state.summary,
                onValueChange = viewModel::updateSummary,
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // All-day toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("All-day", modifier = Modifier.weight(1f))
                Switch(
                    checked = state.allDay,
                    onCheckedChange = viewModel::updateAllDay,
                )
            }

            // Start date/time
            Text("Starts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> viewModel.updateStartDate(LocalDate.of(y, m + 1, d)) },
                            state.startDate.year,
                            state.startDate.monthValue - 1,
                            state.startDate.dayOfMonth,
                        ).show()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(state.startDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())))
                }
                if (!state.allDay) {
                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> viewModel.updateStartTime(LocalTime.of(h, m)) },
                                state.startTime.hour,
                                state.startTime.minute,
                                true,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(state.startTime.format(DateTimeFormatter.ofPattern("HH:mm")))
                    }
                }
            }

            // End date/time
            Text("Ends", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> viewModel.updateEndDate(LocalDate.of(y, m + 1, d)) },
                            state.endDate.year,
                            state.endDate.monthValue - 1,
                            state.endDate.dayOfMonth,
                        ).show()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(state.endDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())))
                }
                if (!state.allDay) {
                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> viewModel.updateEndTime(LocalTime.of(h, m)) },
                                state.endTime.hour,
                                state.endTime.minute,
                                true,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(state.endTime.format(DateTimeFormatter.ofPattern("HH:mm")))
                    }
                }
            }

            // Calendar selector
            if (state.calendars.isNotEmpty()) {
                Text("Calendar", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.calendars.forEach { cal ->
                        FilterChip(
                            selected = state.selectedCalendarId == cal.id,
                            onClick = { viewModel.updateCalendar(cal.id) },
                            label = { Text(cal.displayName, maxLines = 1) },
                        )
                    }
                }
            }

            // Location
            OutlinedTextField(
                value = state.location,
                onValueChange = viewModel::updateLocation,
                label = { Text("Location") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Description
            OutlinedTextField(
                value = state.description,
                onValueChange = viewModel::updateDescription,
                label = { Text("Description") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(16.dp))

            // Save button
            Button(
                onClick = viewModel::save,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
            ) {
                Text(if (state.eventId != null) "Update" else "Create")
            }
        }
    }
}
