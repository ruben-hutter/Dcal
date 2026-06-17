package com.dcal.data.ical

import com.dcal.data.local.converter.Converters
import com.dcal.data.local.entity.EventEntity
import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import com.dcal.domain.model.EventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ICalendarMapperTest {

    private val converters = Converters()

    // ─── Parse: ICS → Entity ───────────────────────────────────────

    @Test
    fun `parse simple event from ICS`() {
        val ics = sampleEvent(summary = "Team Meeting")
        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        assertEquals("event-001", entity.uid)
        assertEquals("Team Meeting", entity.summary)
        assertEquals(false, entity.allDay)
        assertEquals("UTC", entity.tzId)
    }

    @Test
    fun `parse all-day event`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Test//EN
            BEGIN:VEVENT
            UID:allday-001
            SUMMARY:Holiday
            DTSTART;VALUE=DATE:20240115
            DTEND;VALUE=DATE:20240116
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        assertEquals("allday-001", entity.uid)
        assertTrue(entity.allDay)
        assertNull(entity.tzId)
    }

    @Test
    fun `parse event with timezone`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Test//EN
            BEGIN:VEVENT
            UID:tz-001
            SUMMARY:TZ Event
            DTSTART;TZID=Europe/Amsterdam:20240115T100000
            DTEND;TZID=Europe/Amsterdam:20240115T110000
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        assertEquals("Europe/Amsterdam", entity.tzId)
        assertEquals(false, entity.allDay)
    }

    @Test
    fun `parse event with RRULE`() {
        val ics = sampleEvent(
            extraLines = listOf("RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR;UNTIL=20241231T235959Z"),
        )

        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        assertNotNull(entity.rrule)
        assertTrue(entity.rrule!!.contains("FREQ=WEEKLY"))
        assertTrue(entity.rrule!!.contains("BYDAY=MO,WE,FR"))
    }

    @Test
    fun `parse event with description and location`() {
        val ics = sampleEvent(
            summary = "Conf",
            extraLines = listOf(
                "DESCRIPTION:Quarterly review meeting",
                "LOCATION:Amsterdam\\, NL",
            ),
        )

        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        assertEquals("Quarterly review meeting", entity.description)
        assertEquals("Amsterdam, NL", entity.location)
    }

    @Test
    fun `parse event with GEO coordinates`() {
        val ics = sampleEvent(
            extraLines = listOf("GEO:52.3676;4.9041"),
        )

        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        assertNotNull(entity.geoLat)
        assertNotNull(entity.geoLng)
        assertEquals(52.3676, entity.geoLat!!, 0.0001)
        assertEquals(4.9041, entity.geoLng!!, 0.0001)
    }

    @Test
    fun `parse event with STATUS`() {
        val ics = sampleEvent(extraLines = listOf("STATUS:TENTATIVE"))
        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()
        assertEquals(EventStatus.TENTATIVE, entity.status)

        val ics2 = sampleEvent(extraLines = listOf("STATUS:CANCELLED"))
        val entity2 = ICalendarMapper.parseEvents(ics2, calendarId = 1).first()
        assertEquals(EventStatus.CANCELLED, entity2.status)
    }

    @Test
    fun `parse event with VALARM`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Test//EN
            BEGIN:VEVENT
            UID:alarm-001
            SUMMARY:Event with Alarm
            DTSTART:20240115T100000Z
            DTEND:20240115T110000Z
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER:-PT15M
            DESCRIPTION:Reminder
            END:VALARM
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        val alarms = converters.stringToAlarmList(entity.alarmsJson)
        assertEquals(1, alarms.size)
        assertEquals(15, alarms[0].minutesBefore)
        assertEquals(AlarmMethod.DISPLAY, alarms[0].method)
    }

    @Test
    fun `parse event with EXDATE`() {
        val ics = sampleEvent(
            extraLines = listOf("EXDATE:20240122T100000Z"),
        )

        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        val exdates = converters.stringToLongList(entity.exdatesJson)
        assertEquals(1, exdates.size)
    }

    @Test
    fun `parse preserves rawIcs`() {
        val ics = sampleEvent(summary = "Raw Test")
        val entity = ICalendarMapper.parseEvents(ics, calendarId = 1).first()

        assertNotNull(entity.rawIcs)
        assertTrue(entity.rawIcs!!.contains("BEGIN:VEVENT"))
        assertTrue(entity.rawIcs!!.contains("Raw Test"))
    }

    // ─── Serialize: Entity → ICS ───────────────────────────────────

    @Test
    fun `serialize simple event to ICS`() {
        val entity = testEntity(summary = "Serialized Event")
        val ics = ICalendarMapper.serializeEvent(entity)

        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("UID:test-uid"))
        assertTrue(ics.contains("SUMMARY:Serialized Event"))
        assertTrue(ics.contains("END:VEVENT"))
        assertTrue(ics.contains("END:VCALENDAR"))
    }

    @Test
    fun `serialize all-day event`() {
        val entity = testEntity(
            allDay = true,
            dtStart = 1_705_226_400_000L,  // 2024-01-14
            dtEnd = 1_705_312_800_000L,    // 2024-01-15
        )
        val ics = ICalendarMapper.serializeEvent(entity)

        assertTrue(ics.contains("VALUE=DATE"))
    }

    @Test
    fun `serialize event with RRULE`() {
        val entity = testEntity(rrule = "FREQ=DAILY;COUNT=10")
        val ics = ICalendarMapper.serializeEvent(entity)

        assertTrue(ics.contains("RRULE:FREQ=DAILY;COUNT=10"))
    }

    @Test
    fun `serialize event with status`() {
        val entity = testEntity(status = EventStatus.CANCELLED)
        val ics = ICalendarMapper.serializeEvent(entity)
        assertTrue(ics.contains("STATUS:CANCELLED"))
    }

    @Test
    fun `serialize event with alarm`() {
        val entity = testEntity(
            alarmsJson = """[{"minutesBefore":30,"method":"DISPLAY"}]""",
        )
        val ics = ICalendarMapper.serializeEvent(entity)

        assertTrue(ics.contains("BEGIN:VALARM"))
        assertTrue(ics.contains("ACTION:DISPLAY"))
        assertTrue(ics.contains("TRIGGER"))
    }

    // ─── Round-trip: Entity → VEvent → Entity ─────────────────────

    @Test
    fun `round-trip preserves core fields`() {
        val original = testEntity(
            uid = "roundtrip-core",
            summary = "Round Trip",
            description = "Test description",
            location = "Office",
            status = EventStatus.TENTATIVE,
        )

        val vevent = ICalendarMapper.toVEvent(original)
        val parsed = ICalendarMapper.toEventEntity(vevent, calendarId = 1)

        assertEquals(original.uid, parsed.uid)
        assertEquals(original.summary, parsed.summary)
        assertEquals(original.description, parsed.description)
        assertEquals(original.location, parsed.location)
        assertEquals(original.status, parsed.status)
    }

    @Test
    fun `round-trip preserves UTC timestamps`() {
        val original = testEntity(
            dtStart = 1_705_312_800_000L,  // 2024-01-15T10:00:00Z
            dtEnd = 1_705_316_400_000L,    // 2024-01-15T11:00:00Z
        )

        val vevent = ICalendarMapper.toVEvent(original)
        val parsed = ICalendarMapper.toEventEntity(vevent, calendarId = 1)

        assertEquals(original.dtStart, parsed.dtStart)
        assertEquals(original.dtEnd, parsed.dtEnd)
    }

    @Test
    fun `round-trip preserves RRULE`() {
        val original = testEntity(rrule = "FREQ=WEEKLY;BYDAY=MO,WE,FR")

        val vevent = ICalendarMapper.toVEvent(original)
        val parsed = ICalendarMapper.toEventEntity(vevent, calendarId = 1)

        assertNotNull(parsed.rrule)
        assertTrue(parsed.rrule!!.contains("FREQ=WEEKLY"))
        assertTrue(parsed.rrule!!.contains("BYDAY=MO,WE,FR"))
    }

    @Test
    fun `round-trip preserves alarms`() {
        val original = testEntity(
            alarmsJson = """[{"minutesBefore":15,"method":"DISPLAY"},{"minutesBefore":1440,"method":"AUDIO"}]""",
        )

        val vevent = ICalendarMapper.toVEvent(original)
        val parsed = ICalendarMapper.toEventEntity(vevent, calendarId = 1)

        val originalAlarms = converters.stringToAlarmList(original.alarmsJson)
        val parsedAlarms = converters.stringToAlarmList(parsed.alarmsJson)

        assertEquals(originalAlarms.size, parsedAlarms.size)
        // First alarm should round-trip (DISPLAY, 15 min)
        assertEquals(originalAlarms[0].minutesBefore, parsedAlarms[0].minutesBefore)
        assertEquals(originalAlarms[0].method, parsedAlarms[0].method)
    }

    @Test
    fun `round-trip preserves GEO`() {
        val original = testEntity(geoLat = 52.3676, geoLng = 4.9041)

        val vevent = ICalendarMapper.toVEvent(original)
        val parsed = ICalendarMapper.toEventEntity(vevent, calendarId = 1)

        assertEquals(original.geoLat!!, parsed.geoLat!!, 0.001)
        assertEquals(original.geoLng!!, parsed.geoLng!!, 0.001)
    }

    // ─── Status parsing ────────────────────────────────────────────

    @Test
    fun `parseStatus handles all values`() {
        assertEquals(EventStatus.TENTATIVE, ICalendarMapper.parseStatus("TENTATIVE"))
        assertEquals(EventStatus.CONFIRMED, ICalendarMapper.parseStatus("CONFIRMED"))
        assertEquals(EventStatus.CANCELLED, ICalendarMapper.parseStatus("CANCELLED"))
        assertEquals(EventStatus.CANCELLED, ICalendarMapper.parseStatus("CANCELED"))
        assertEquals(EventStatus.CONFIRMED, ICalendarMapper.parseStatus("UNKNOWN"))
    }

    @Test
    fun `statusToString is correct`() {
        assertEquals("TENTATIVE", ICalendarMapper.statusToString(EventStatus.TENTATIVE))
        assertEquals("CONFIRMED", ICalendarMapper.statusToString(EventStatus.CONFIRMED))
        assertEquals("CANCELLED", ICalendarMapper.statusToString(EventStatus.CANCELLED))
    }

    // ─── Helpers ───────────────────────────────────────────────────

    private fun sampleEvent(
        summary: String = "Test Event",
        extraLines: List<String> = emptyList(),
    ): String {
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Test//EN",
            "BEGIN:VEVENT",
            "UID:event-001",
            "SUMMARY:$summary",
            "DTSTART:20240115T100000Z",
            "DTEND:20240115T110000Z",
        )
        lines.addAll(extraLines)
        lines.add("END:VEVENT")
        lines.add("END:VCALENDAR")
        return lines.joinToString("\r\n")
    }

    private fun testEntity(
        uid: String = "test-uid",
        summary: String = "Test Event",
        description: String? = null,
        location: String? = null,
        dtStart: Long = 1_705_312_800_000L,
        dtEnd: Long = 1_705_316_400_000L,
        allDay: Boolean = false,
        tzId: String? = "UTC",
        rrule: String? = null,
        status: EventStatus = EventStatus.CONFIRMED,
        geoLat: Double? = null,
        geoLng: Double? = null,
        alarmsJson: String = "[]",
        exdatesJson: String = "[]",
        rdatesJson: String = "[]",
    ) = EventEntity(
        calendarId = 1,
        uid = uid,
        url = "$uid.ics",
        summary = summary,
        description = description,
        location = location,
        dtStart = dtStart,
        dtEnd = dtEnd,
        allDay = allDay,
        tzId = tzId,
        rrule = rrule,
        status = status,
        geoLat = geoLat,
        geoLng = geoLng,
        alarmsJson = alarmsJson,
        exdatesJson = exdatesJson,
        rdatesJson = rdatesJson,
    )
}
