package com.dcal.ui.calendar

import com.dcal.domain.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class MonthGridTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun `grid always has 42 cells`() {
        val grid = MonthGrid.build(YearMonth.of(2024, 1), zoneId = zone)
        assertEquals(42, grid.size)
    }

    @Test
    fun `grid starts on Monday`() {
        val grid = MonthGrid.build(YearMonth.of(2024, 1), zoneId = zone)
        // 2024-01-01 is a Monday, so the first cell should be Jan 1
        assertEquals(LocalDate.of(2024, 1, 1), grid[0].date)
    }

    @Test
    fun `grid includes leading days when month doesn't start on Monday`() {
        // February 2024 starts on Thursday
        val grid = MonthGrid.build(YearMonth.of(2024, 2), zoneId = zone)
        // First cell should be Monday Jan 29
        assertEquals(LocalDate.of(2024, 1, 29), grid[0].date)
        assertFalse(grid[0].isCurrentMonth)
    }

    @Test
    fun `grid marks today correctly`() {
        val today = LocalDate.of(2024, 1, 15)
        val grid = MonthGrid.build(
            month = YearMonth.of(2024, 1),
            today = today,
            zoneId = zone,
        )
        val todayCell = grid.find { it.date == today }
        assertTrue(todayCell?.isToday == true)
    }

    @Test
    fun `grid assigns events to correct days`() {
        // Event on Jan 15, 2024, 10:00-11:00 UTC
        val event = Event(
            id = 1,
            calendarId = 1,
            uid = "test-1",
            url = "test-1.ics",
            summary = "Meeting",
            dtStart = 1_705_312_800_000L, // 2024-01-15T10:00:00Z
            dtEnd = 1_705_316_400_000L,   // 2024-01-15T11:00:00Z
        )

        val grid = MonthGrid.build(
            month = YearMonth.of(2024, 1),
            events = listOf(event),
            zoneId = zone,
        )

        val jan15 = grid.find { it.date == LocalDate.of(2024, 1, 15) }
        assertEquals(1, jan15?.events?.size)
        assertEquals("Meeting", jan15?.events?.first()?.title)
    }

    @Test
    fun `multi-day event spans multiple cells`() {
        // Event Jan 15-17, 2024
        val event = Event(
            id = 1,
            calendarId = 1,
            uid = "multi",
            url = "multi.ics",
            summary = "Conference",
            dtStart = 1_705_312_800_000L, // Jan 15 10:00 UTC
            dtEnd = 1_705_485_600_000L,   // Jan 17 10:00 UTC
        )

        val grid = MonthGrid.build(
            month = YearMonth.of(2024, 1),
            events = listOf(event),
            zoneId = zone,
        )

        assertTrue(grid.find { it.date == LocalDate.of(2024, 1, 15) }?.events?.isNotEmpty() == true)
        assertTrue(grid.find { it.date == LocalDate.of(2024, 1, 16) }?.events?.isNotEmpty() == true)
        assertTrue(grid.find { it.date == LocalDate.of(2024, 1, 17) }?.events?.isNotEmpty() == true)
    }

    @Test
    fun `visibleRange includes leading and trailing days`() {
        val (start, end) = MonthGrid.visibleRange(YearMonth.of(2024, 2), zone)
        // Feb 2024: grid starts Mon Jan 29, ends Sun Mar 3 + 1 day boundary
        val expectedStart = LocalDate.of(2024, 1, 29).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(expectedStart, start)
    }

    @Test
    fun `empty events produce empty chips`() {
        val grid = MonthGrid.build(YearMonth.of(2024, 1), zoneId = zone)
        grid.forEach { cell ->
            assertTrue(cell.events.isEmpty())
        }
    }
}
