package com.dcal.data.local.converter

import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import com.dcal.domain.model.AuthType
import com.dcal.domain.model.EventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConvertersTest {

    private val c = Converters()

    @Test
    fun `alarm list round-trips through JSON`() {
        val alarms = listOf(
            Alarm(15, AlarmMethod.DISPLAY),
            Alarm(0, AlarmMethod.AUDIO),
            Alarm(1440, AlarmMethod.EMAIL),
        )
        val json = c.alarmListToString(alarms)
        val back = c.stringToAlarmList(json)
        assertEquals(alarms, back)
    }

    @Test
    fun `empty alarm list produces compact JSON`() {
        assertEquals("[]", c.alarmListToString(emptyList()))
        assertEquals("[]", c.alarmListToString(null))
        assertTrue(c.stringToAlarmList(null).isEmpty())
        assertTrue(c.stringToAlarmList("").isEmpty())
    }

    @Test
    fun `alarm defaults to DISPLAY when method omitted`() {
        val json = """[{"minutesBefore":30}]"""
        val alarms = c.stringToAlarmList(json)
        assertEquals(1, alarms.size)
        assertEquals(30, alarms[0].minutesBefore)
        assertEquals(AlarmMethod.DISPLAY, alarms[0].method)
    }

    @Test
    fun `corrupt alarm JSON returns empty list instead of crashing`() {
        assertTrue(c.stringToAlarmList("{not json").isEmpty())
    }

    @Test
    fun `long list round-trips through JSON`() {
        val values = listOf(1000L, 2000L, 3000L)
        val json = c.longListToString(values)
        assertEquals(values, c.stringToLongList(json))
    }

    @Test
    fun `empty long list produces compact JSON`() {
        assertEquals("[]", c.longListToString(emptyList()))
        assertEquals("[]", c.longListToString(null))
        assertTrue(c.stringToLongList(null).isEmpty())
    }

    @Test
    fun `corrupt long list JSON returns empty list`() {
        assertTrue(c.stringToLongList("garbage").isEmpty())
    }

    @Test
    fun `AuthType round-trips`() {
        for (type in AuthType.entries) {
            val stored = c.authTypeToString(type)
            assertEquals(type, c.stringToAuthType(stored))
        }
        assertEquals(null, c.authTypeToString(null))
        assertEquals(null, c.stringToAuthType(null))
    }

    @Test
    fun `unknown AuthType string maps to null`() {
        assertEquals(null, c.stringToAuthType("OAUTH3"))
    }

    @Test
    fun `EventStatus round-trips`() {
        for (status in EventStatus.entries) {
            val stored = c.eventStatusToString(status)
            assertEquals(status, c.stringToEventStatus(stored))
        }
    }

    @Test
    fun `AlarmMethod round-trips`() {
        for (method in AlarmMethod.entries) {
            val stored = c.alarmMethodToString(method)
            assertEquals(method, c.stringToAlarmMethod(stored))
        }
    }
}
