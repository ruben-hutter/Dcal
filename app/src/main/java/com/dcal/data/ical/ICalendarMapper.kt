package com.dcal.data.ical

import com.dcal.data.local.converter.Converters
import com.dcal.data.local.entity.EventEntity
import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import com.dcal.domain.model.EventStatus
import net.fortuna.ical4j.model.Component
import net.fortuna.ical4j.model.Parameter
import net.fortuna.ical4j.model.Property
import net.fortuna.ical4j.model.component.VAlarm
import net.fortuna.ical4j.model.component.VEvent
import net.fortuna.ical4j.model.property.Action
import net.fortuna.ical4j.model.property.Description
import net.fortuna.ical4j.model.property.DtEnd
import net.fortuna.ical4j.model.property.DtStart
import net.fortuna.ical4j.model.property.ExDate
import net.fortuna.ical4j.model.property.Geo
import net.fortuna.ical4j.model.property.LastModified
import net.fortuna.ical4j.model.property.Location
import net.fortuna.ical4j.model.property.Organizer
import net.fortuna.ical4j.model.property.RRule
import net.fortuna.ical4j.model.property.Status
import net.fortuna.ical4j.model.property.Summary
import net.fortuna.ical4j.model.property.Trigger
import net.fortuna.ical4j.model.property.Uid
import net.fortuna.ical4j.model.property.Url
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.Temporal

/**
 * Maps between [VEvent] (ical4j) and [EventEntity] (Room).
 *
 * Epoch-millis are extracted from `Temporal` values. All-day events are
 * detected via the `VALUE=DATE` parameter. VALARM triggers are parsed to
 * minutes-before using ISO-8601 durations.
 */
object ICalendarMapper {

    private val converters = Converters()

    // ─── Parse: VEvent → EventEntity ───────────────────────────────

    fun toEventEntity(
        vevent: VEvent,
        calendarId: Long,
        etag: String? = null,
    ): EventEntity {
        val uid = Ical4jExtensions.getRequiredProperty<Uid>(vevent, Property.UID).value
        val url = Ical4jExtensions.propValue(vevent, Property.URL) ?: "$uid.ics"

        val dtStartProp = Ical4jExtensions.getProperty<DtStart<*>>(vevent, Property.DTSTART)
        val dtEndProp = Ical4jExtensions.getProperty<DtEnd<*>>(vevent, Property.DTEND)

        val allDay = dtStartProp?.let { isAllDay(it) } ?: false
        val tzId = dtStartProp?.let { extractTzId(it, allDay) }

        val exdates = extractExdates(vevent)
        val rdates = extractRdates(vevent)
        val alarms = extractAlarms(vevent)

        val statusStr = Ical4jExtensions.propValue(vevent, Property.STATUS)
        val status = statusStr?.let { parseStatus(it) } ?: EventStatus.CONFIRMED

        return EventEntity(
            calendarId = calendarId,
            uid = uid,
            url = url,
            etag = etag,
            summary = Ical4jExtensions.propValue(vevent, Property.SUMMARY) ?: "",
            description = Ical4jExtensions.propValue(vevent, Property.DESCRIPTION),
            location = Ical4jExtensions.propValue(vevent, Property.LOCATION),
            geoLat = extractGeo(vevent)?.latitude?.toDouble(),
            geoLng = extractGeo(vevent)?.longitude?.toDouble(),
            dtStart = dtStartProp?.let { temporalToMillis(it.date) } ?: 0L,
            dtEnd = dtEndProp?.let { temporalToMillis(it.date) } ?: 0L,
            allDay = allDay,
            tzId = tzId,
            rrule = Ical4jExtensions.propValue(vevent, Property.RRULE),
            exdatesJson = converters.longListToString(exdates),
            rdatesJson = converters.longListToString(rdates),
            status = status,
            organizer = Ical4jExtensions.propValue(vevent, Property.ORGANIZER),
            lastModified = Ical4jExtensions.getProperty<LastModified>(vevent, Property.LAST_MODIFIED)
                ?.let { temporalToMillis(it.date) },
            alarmsJson = converters.alarmListToString(alarms),
            rawIcs = vevent.toString(),
        )
    }

    private fun extractGeo(vevent: VEvent): Geo? =
        Ical4jExtensions.getProperty(vevent, Property.GEO)

    // ─── Serialize: EventEntity → VEvent ───────────────────────────

    fun toVEvent(entity: EventEntity): VEvent {
        val vevent = VEvent()

        Ical4jExtensions.addProperty(vevent, Uid(entity.uid))
        if (entity.summary.isNotEmpty()) {
            Ical4jExtensions.addProperty(vevent, Summary(entity.summary))
        }

        if (entity.allDay) {
            val start = millisToLocalDate(entity.dtStart)
            val end = millisToLocalDate(entity.dtEnd)
            Ical4jExtensions.addProperty(vevent, DtStart<LocalDate>(start))
            Ical4jExtensions.addProperty(vevent, DtEnd<LocalDate>(end))
        } else {
            val start = Instant.ofEpochMilli(entity.dtStart)
            val end = Instant.ofEpochMilli(entity.dtEnd)
            Ical4jExtensions.addProperty(vevent, DtStart<Instant>(start))
            Ical4jExtensions.addProperty(vevent, DtEnd<Instant>(end))
        }

        entity.description?.let { Ical4jExtensions.addProperty(vevent, Description(it)) }
        entity.location?.let { Ical4jExtensions.addProperty(vevent, Location(it)) }

        if (entity.geoLat != null && entity.geoLng != null) {
            Ical4jExtensions.addProperty(vevent, Geo("${entity.geoLat};${entity.geoLng}"))
        }

        entity.rrule?.takeIf { it.isNotBlank() }?.let {
            Ical4jExtensions.addProperty(vevent, RRule<LocalDate>(it))
        }

        Ical4jExtensions.addProperty(vevent, Status(statusToString(entity.status)))

        entity.organizer?.let { Ical4jExtensions.addProperty(vevent, Organizer(it)) }

        val alarmList = converters.stringToAlarmList(entity.alarmsJson)
        for (alarm in alarmList) {
            addAlarm(vevent, alarm)
        }

        return vevent
    }

    // ─── Full ICS text ↔ entities ──────────────────────────────────

    fun parseEvents(ics: String, calendarId: Long): List<EventEntity> {
        val calendar = parseCalendar(ics)
        return calendar.componentList.getAll()
            .filterIsInstance<VEvent>()
            .map { toEventEntity(it, calendarId) }
    }

    fun parseCalendar(ics: String): net.fortuna.ical4j.model.Calendar =
        net.fortuna.ical4j.data.CalendarBuilder().build(ics.byteInputStream())

    fun serializeEvent(entity: EventEntity): String {
        val vevent = toVEvent(entity)
        val template = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Dcal//EN
            END:VCALENDAR
        """.trimIndent()
        val calendar = parseCalendar(template)
        calendar.setComponentList(calendar.componentList.add(vevent))
        val outputter = net.fortuna.ical4j.data.CalendarOutputter()
        val sw = java.io.StringWriter()
        outputter.output(calendar, sw)
        return sw.toString()
    }

    // ─── Time helpers ──────────────────────────────────────────────

    fun temporalToMillis(temporal: Temporal): Long = when (temporal) {
        is Instant -> temporal.toEpochMilli()
        is ZonedDateTime -> temporal.toInstant().toEpochMilli()
        is LocalDateTime -> temporal.toInstant(ZoneOffset.UTC).toEpochMilli()
        is LocalDate -> temporal.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        else -> temporalFromChronoFields(temporal)
    }

    private fun temporalFromChronoFields(temporal: Temporal): Long {
        if (temporal.isSupported(java.time.temporal.ChronoField.INSTANT_SECONDS)) {
            val secs = temporal.getLong(java.time.temporal.ChronoField.INSTANT_SECONDS)
            val nanos = if (temporal.isSupported(java.time.temporal.ChronoField.NANO_OF_SECOND)) {
                temporal.getLong(java.time.temporal.ChronoField.NANO_OF_SECOND)
            } else 0L
            return secs * 1000 + nanos / 1_000_000
        }
        throw IllegalArgumentException("Unsupported Temporal type: ${temporal::class.java.name}")
    }

    private fun millisToLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

    // ─── All-day / TZ detection ────────────────────────────────────

    fun isAllDay(dtStart: DtStart<*>): Boolean {
        val valueParam = Ical4jExtensions.paramValue(dtStart, Parameter.VALUE)
        return valueParam?.equals("DATE", ignoreCase = true) == true
    }

    fun extractTzId(dtStart: DtStart<*>, allDay: Boolean): String? {
        if (allDay) return null
        val tzid = Ical4jExtensions.paramValue(dtStart, Parameter.TZID)
        return tzid ?: if (dtStart.isUtc) "UTC" else null
    }

    // ─── Date lists (EXDATE / RDATE) ───────────────────────────────
    //
    // For Phase 2 we store EXDATE/RDATE as raw property values. Phase 8
    // (recurrence expansion with lib-recur) will parse them into individual
    // millis for occurrence computation.

    private fun extractExdates(vevent: VEvent): List<Long> {
        return extractDateMillis(vevent, Property.EXDATE)
    }

    private fun extractRdates(vevent: VEvent): List<Long> {
        return extractDateMillis(vevent, Property.RDATE)
    }

    private fun extractDateMillis(component: Component, propertyName: String): List<Long> {
        val results = mutableListOf<Long>()
        for (prop in component.propertyList.getAll()) {
            if (prop.name.equals(propertyName, ignoreCase = true) &&
                prop is net.fortuna.ical4j.model.property.DateListProperty<*>
            ) {
                @Suppress("UNCHECKED_CAST")
                val dlp = prop as net.fortuna.ical4j.model.property.DateListProperty<Temporal>
                val dates: List<Temporal> = dlp.getDates()
                for (date in dates) {
                    results.add(temporalToMillis(date))
                }
            }
        }
        return results
    }

    // ─── Alarms ────────────────────────────────────────────────────

    private fun extractAlarms(vevent: VEvent): List<Alarm> {
        val alarms = mutableListOf<Alarm>()
        for (valarm in vevent.alarms) {
            val action = valarm.getAction().orElse(null)?.value ?: "DISPLAY"
            val trigger = valarm.getTrigger().orElse(null)
            val minutesBefore = trigger?.let { parseTriggerToMinutes(it) } ?: 0
            alarms.add(Alarm(minutesBefore, parseAlarmMethod(action)))
        }
        return alarms
    }

    private fun addAlarm(vevent: VEvent, alarm: Alarm) {
        val valarm = VAlarm()
        Ical4jExtensions.addProperty(valarm, Action(alarm.method.name))
        Ical4jExtensions.addProperty(valarm, Trigger(Duration.ofMinutes(-alarm.minutesBefore.toLong())))
        val component: net.fortuna.ical4j.model.Component = valarm
        val updated = vevent.getComponentList().add(component)
        vevent.setComponentList(updated)
    }

    private fun parseTriggerToMinutes(trigger: Trigger): Int {
        return try {
            val duration = trigger.duration
            (duration as? Duration)?.toMinutes()?.toInt()?.let { if (it < 0) -it else it } ?: 0
        } catch (e: Exception) {
            0
        }
    }

    // ─── Enums ─────────────────────────────────────────────────────

    fun parseStatus(value: String): EventStatus = when (value.uppercase()) {
        "TENTATIVE" -> EventStatus.TENTATIVE
        "CANCELLED", "CANCELED" -> EventStatus.CANCELLED
        else -> EventStatus.CONFIRMED
    }

    fun statusToString(status: EventStatus): String = when (status) {
        EventStatus.TENTATIVE -> "TENTATIVE"
        EventStatus.CONFIRMED -> "CONFIRMED"
        EventStatus.CANCELLED -> "CANCELLED"
    }

    fun parseAlarmMethod(value: String): AlarmMethod = when (value.uppercase()) {
        "AUDIO" -> AlarmMethod.AUDIO
        "EMAIL" -> AlarmMethod.EMAIL
        "PROCEDURE" -> AlarmMethod.PROCEDURE
        else -> AlarmMethod.DISPLAY
    }
}
