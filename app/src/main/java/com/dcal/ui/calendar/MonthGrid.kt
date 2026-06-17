package com.dcal.ui.calendar

import com.dcal.domain.model.Event
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Immutable model for a single cell in the month grid.
 */
data class DayCell(
    val date: LocalDate,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val events: List<EventChip>,
)

data class EventChip(
    val id: Long,
    val title: String,
    val color: Long?,
)

/**
 * Computes the 6×7 grid (42 cells) for a given month.
 *
 * The grid always starts on the configured [weekStart] day-of-week and includes
 * leading/trailing days from adjacent months for visual continuity.
 */
object MonthGrid {

    fun build(
        month: YearMonth,
        today: LocalDate = LocalDate.now(),
        events: List<Event> = emptyList(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        weekStart: DayOfWeek = DayOfWeek.MONDAY,
    ): List<DayCell> {
        val eventsByDay = groupEventsByDay(events, zoneId)
        val firstOfMonth = month.atDay(1)
        val gridStart = firstOfMonth.with(weekStart)
        // Ensure gridStart is on or before the 1st
        val adjustedStart = if (gridStart > firstOfMonth) gridStart.minusWeeks(1) else gridStart

        return (0 until 42).map { offset ->
            val date = adjustedStart.plusDays(offset.toLong())
            DayCell(
                date = date,
                isCurrentMonth = date.year == month.year && date.month == month.month,
                isToday = date == today,
                events = eventsByDay[date]?.sortedBy { chip -> chip.title } ?: emptyList(),
            )
        }
    }

    /**
     * Convert events to chips and group by their start date in [zoneId].
     */
    private fun groupEventsByDay(
        events: List<Event>,
        zoneId: ZoneId,
    ): Map<LocalDate, List<EventChip>> {
        return events.flatMap { event ->
            val startDate = epochMillisToLocalDate(event.dtStart, zoneId)
            val endDate = epochMillisToLocalDate(event.dtEnd - 1, zoneId)
            // Event may span multiple days — create a chip for each day
            val chips = mutableListOf<Pair<LocalDate, EventChip>>()
            var current = startDate
            while (current <= endDate) {
                chips.add(current to EventChip(
                    id = event.id,
                    title = event.summary.ifEmpty { "(no title)" },
                    color = event.color,
                ))
                current = current.plusDays(1)
            }
            chips
        }.groupBy({ it.first }, { it.second })
    }

    private fun epochMillisToLocalDate(millis: Long, zoneId: ZoneId): LocalDate =
        java.time.Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    /**
     * The visible time range for a month grid (includes leading/trailing days).
     * Used to query the right events from the repository.
     */
    fun visibleRange(
        month: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault(),
        weekStart: DayOfWeek = DayOfWeek.MONDAY,
    ): Pair<Long, Long> {
        val firstOfMonth = month.atDay(1)
        val gridStart = firstOfMonth.with(weekStart)
        val adjustedStart = if (gridStart > firstOfMonth) gridStart.minusWeeks(1) else gridStart
        val gridEnd = adjustedStart.plusDays(41)

        val startMillis = adjustedStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = gridEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return startMillis to endMillis
    }
}
