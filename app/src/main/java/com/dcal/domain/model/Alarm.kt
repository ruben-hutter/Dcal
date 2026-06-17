package com.dcal.domain.model

/**
 * VALARM action methods defined in RFC 5545 §3.6.6.
 *
 * Dcal only actively fires [DISPLAY] notifications for MVP; the others are
 * modelled for round-trip fidelity during iCalendar import/export.
 */
enum class AlarmMethod { AUDIO, DISPLAY, EMAIL, PROCEDURE }

/**
 * A reminder attached to an event (maps to a VALARM component).
 *
 * @property minutesBefore negative offset from DTSTART (e.g. 15 = "15 minutes
 *           before the event starts"). A value of 0 means "at the time of start".
 * @property method how the alarm should be delivered.
 */
data class Alarm(
    val minutesBefore: Int,
    val method: AlarmMethod = AlarmMethod.DISPLAY,
)
