package com.dcal.domain.model

/**
 * A calendar event (maps to an iCalendar VEVENT — RFC 5545 §3.6.1).
 *
 * **Time handling** (see docs/architecture.md §Local data model):
 * - [dtStart] / [dtEnd] are epoch-millis in the event's original timezone
 *   ([tzId]). All-day events use the [allDay] flag; their millisecond values
 *   represent midnight in the event's TZ.
 * - Range queries are performed against these raw millis values, expanding to
 *   the user's display TZ at render time.
 *
 * @property uid the iCalendar UID — stable identity across sync.
 * @property url the CalDAV resource href (relative to the calendar collection URL).
 * @property etag the server-assigned ETag for optimistic concurrency on PUT/DELETE.
 * @property rrule raw recurrence rule, or null for non-recurring events.
 * @property exdates datetimes to exclude from the recurrence expansion.
 * @property rdates extra datetimes to include in the recurrence expansion.
 * @property alarms ordered list of reminders.
 * @property rawIcs the full VEVENT text for round-trip fidelity on edit (Phase 2).
 * @property dirty true when local changes need pushing to the server.
 * @property deleted tombstone flag — soft-deleted locally, to be DELETEd on next sync.
 */
data class Event(
    val id: Long = 0,
    val calendarId: Long,
    val uid: String,
    val url: String,
    val etag: String? = null,
    val summary: String,
    val description: String? = null,
    val location: String? = null,
    val geo: Geo? = null,
    val dtStart: Long,
    val dtEnd: Long,
    val allDay: Boolean = false,
    val tzId: String? = null,
    val rrule: RecurrenceRule? = null,
    val exdates: List<Long> = emptyList(),
    val rdates: List<Long> = emptyList(),
    val status: EventStatus = EventStatus.CONFIRMED,
    val organizer: String? = null,
    val color: Long? = null,
    val lastModified: Long? = null,
    val alarms: List<Alarm> = emptyList(),
    val rawIcs: String? = null,
    val dirty: Boolean = false,
    val deleted: Boolean = false,
)
