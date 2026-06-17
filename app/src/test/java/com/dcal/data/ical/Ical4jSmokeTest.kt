package com.dcal.data.ical

import net.fortuna.ical4j.model.Calendar
import net.fortuna.ical4j.model.Property
import net.fortuna.ical4j.model.PropertyList
import net.fortuna.ical4j.model.component.VEvent
import net.fortuna.ical4j.model.property.DtEnd
import net.fortuna.ical4j.model.property.DtStart
import net.fortuna.ical4j.model.property.Summary
import net.fortuna.ical4j.model.property.Uid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class Ical4jSmokeTest {

    @Test
    fun `can create and read back a VEvent`() {
        val vevent = VEvent()
        Ical4jExtensions.addProperty(vevent, Uid("test-uid-123"))
        Ical4jExtensions.addProperty(vevent, Summary("Test Event"))
        Ical4jExtensions.addProperty(vevent, DtStart<Instant>("20240115T100000Z"))
        Ical4jExtensions.addProperty(vevent, DtEnd<Instant>("20240115T110000Z"))

        val uid: Uid = Ical4jExtensions.getRequiredProperty(vevent, Property.UID)
        val summary: Summary = Ical4jExtensions.getRequiredProperty(vevent, Property.SUMMARY)
        assertEquals("test-uid-123", uid.value)
        assertEquals("Test Event", summary.value)
    }

    @Test
    fun `can serialize Calendar to ICS text`() {
        val vevent = VEvent()
        Ical4jExtensions.addProperty(vevent, Uid("serialize-test"))
        Ical4jExtensions.addProperty(vevent, Summary("Serialization Test"))
        Ical4jExtensions.addProperty(vevent, DtStart<Instant>("20240115T100000Z"))
        Ical4jExtensions.addProperty(vevent, DtEnd<Instant>("20240115T110000Z"))

        val template = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Dcal//Test//EN
            END:VCALENDAR
        """.trimIndent()
        val calendar = net.fortuna.ical4j.data.CalendarBuilder().build(template.byteInputStream())
        calendar.setComponentList(calendar.getComponentList().add(vevent))

        val outputter = net.fortuna.ical4j.data.CalendarOutputter()
        val sw = java.io.StringWriter()
        outputter.output(calendar, sw)
        val ics = sw.toString()

        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("UID:serialize-test"))
        assertTrue(ics.contains("SUMMARY:Serialization Test"))
    }

    @Test
    fun `can parse ICS text into Calendar`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Dcal//Test//EN
            BEGIN:VEVENT
            UID:parse-test
            SUMMARY:Parsed Event
            DTSTART:20240115T100000Z
            DTEND:20240115T110000Z
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val calendar = net.fortuna.ical4j.data.CalendarBuilder().build(ics.byteInputStream())
        val events = calendar.getComponentList().getAll()
        assertEquals(1, events.size)

        val event = events.first() as VEvent
        val uid: Uid = Ical4jExtensions.getRequiredProperty(event, Property.UID)
        val summary: Summary = Ical4jExtensions.getRequiredProperty(event, Property.SUMMARY)
        assertEquals("parse-test", uid.value)
        assertEquals("Parsed Event", summary.value)
    }
}
