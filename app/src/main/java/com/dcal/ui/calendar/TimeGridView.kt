package com.dcal.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcal.domain.model.Event
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HOUR_HEIGHT = 56.dp
private val HOUR_LABEL_WIDTH = 40.dp

/**
 * A scrollable time grid showing events for one or more days.
 * Used by both WeekView (7 columns) and DayView (1 column).
 */
@Composable
fun TimeGridView(
    days: List<LocalDate>,
    events: List<Event>,
    zoneId: ZoneId,
    onEventClick: (Event) -> Unit,
    onEmptySlotClick: (LocalDate, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val today = LocalDate.now()

    Row(modifier.fillMaxSize()) {
        // Hour labels column
        Column(
            modifier = Modifier
                .width(HOUR_LABEL_WIDTH)
                .verticalScroll(scrollState),
        ) {
            for (hour in 0..23) {
                Box(
                    modifier = Modifier
                        .height(HOUR_HEIGHT)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Text(
                        text = if (hour == 0) "" else "${hour}:00",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 4.dp, top = 2.dp),
                    )
                }
            }
        }

        // Day columns
        days.forEach { day ->
            val dayEvents = remember(events, day) {
                events.filter { event ->
                    val eventDate = Instant.ofEpochMilli(event.dtStart).atZone(zoneId).toLocalDate()
                    eventDate == day
                }
            }

            // Box overlays events on top of hour rows (not stacked below)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState),
            ) {
                // Hour rows (background grid)
                Column {
                    for (hour in 0..23) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HOUR_HEIGHT)
                                .clickable {
                                    onEmptySlotClick(day, LocalTime.of(hour, 0))
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            )
                        }
                    }
                }

                // Event overlays — positioned on top of the grid via offset
                dayEvents.forEach { event ->
                    val eventBox = remember(event, zoneId) {
                        computeEventBox(event, day, zoneId)
                    }
                    if (eventBox != null) {
                        EventBlock(
                            event = event,
                            yOffset = eventBox.startOffset,
                            height = eventBox.durationHeight,
                            onClick = { onEventClick(event) },
                            modifier = Modifier.offset(y = eventBox.startOffset),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EventBlock(
    event: Event,
    yOffset: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = event.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .padding(start = 2.dp, end = 2.dp)
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(start = 4.dp, top = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxSize()
                .background(color),
        )
        Text(
            text = event.summary.ifEmpty { "(no title)" },
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

private data class EventBox(
    val startOffset: androidx.compose.ui.unit.Dp,
    val durationHeight: androidx.compose.ui.unit.Dp,
)

private fun computeEventBox(
    event: Event,
    day: LocalDate,
    zoneId: ZoneId,
): EventBox? {
    val startInstant = Instant.ofEpochMilli(event.dtStart)
    val endInstant = Instant.ofEpochMilli(event.dtEnd)
    val startZdt = startInstant.atZone(zoneId)
    val endZdt = endInstant.atZone(zoneId)

    val startDay = startZdt.toLocalDate()
    val endDay = endZdt.toLocalDate()
    if (day < startDay || day > endDay) return null

    val startHour = if (day == startDay) startZdt.hour + startZdt.minute / 60f else 0f
    val endHour = if (day == endDay) endZdt.hour + endZdt.minute / 60f else 24f
    if (endHour <= startHour) return null

    val startOffset = (startHour * HOUR_HEIGHT.value).dp
    val heightDp = ((endHour - startHour) * HOUR_HEIGHT.value).dp
    return EventBox(startOffset, heightDp)
}

@Composable
fun WeekView(
    weekStart: LocalDate,
    events: List<Event>,
    zoneId: ZoneId,
    onEventClick: (Event) -> Unit,
    onEmptySlotClick: (LocalDate, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val days = (0..6).map { weekStart.plusDays(it.toLong()) }
    val today = LocalDate.now()

    Column(modifier) {
        // Day header row
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Spacer(Modifier.width(HOUR_LABEL_WIDTH))
            days.forEach { day ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = day.dayOfWeek.getDisplayName(
                            java.time.format.TextStyle.NARROW,
                            Locale.getDefault(),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val isToday = day == today
                    Text(
                        text = day.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        TimeGridView(
            days = days,
            events = events,
            zoneId = zoneId,
            onEventClick = onEventClick,
            onEmptySlotClick = onEmptySlotClick,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun DayView(
    date: LocalDate,
    events: List<Event>,
    zoneId: ZoneId,
    onEventClick: (Event) -> Unit,
    onEmptySlotClick: (LocalDate, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = date.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(8.dp),
        )

        TimeGridView(
            days = listOf(date),
            events = events,
            zoneId = zoneId,
            onEventClick = onEventClick,
            onEmptySlotClick = onEmptySlotClick,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
