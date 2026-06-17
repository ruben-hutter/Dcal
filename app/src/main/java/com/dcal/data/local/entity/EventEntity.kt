package com.dcal.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dcal.domain.model.Alarm
import com.dcal.domain.model.Event
import com.dcal.domain.model.EventStatus
import com.dcal.domain.model.Geo
import com.dcal.domain.model.RecurrenceRule

/**
 * Persisted VEVENT.
 *
 * Compound fields ([alarmsJson], [exdatesJson], [rdatesJson], [geoLat]/[geoLng])
 * are (de)serialised by [com.dcal.data.local.converter.Converters]. The
 * [rawIcs] column holds the full VEVENT for lossless round-trip on edit.
 */
@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = CalendarEntity::class,
            parentColumns = ["id"],
            childColumns = ["calendarId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("calendarId", "dtStart"),
        Index("uid"),
        Index("calendarId", "dirty"),
    ],
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val calendarId: Long,
    val uid: String,
    val url: String,
    val etag: String? = null,
    val summary: String,
    val description: String? = null,
    val location: String? = null,
    val geoLat: Double? = null,
    val geoLng: Double? = null,
    val dtStart: Long,
    val dtEnd: Long,
    val allDay: Boolean = false,
    val tzId: String? = null,
    val rrule: String? = null,
    val exdatesJson: String = "[]",
    val rdatesJson: String = "[]",
    val status: EventStatus = EventStatus.CONFIRMED,
    val organizer: String? = null,
    val color: Long? = null,
    val lastModified: Long? = null,
    val alarmsJson: String = "[]",
    val rawIcs: String? = null,
    val dirty: Boolean = false,
    val deleted: Boolean = false,
)

fun EventEntity.toDomain(alarms: List<Alarm>, exdates: List<Long>, rdates: List<Long>): Event =
    Event(
        id = id,
        calendarId = calendarId,
        uid = uid,
        url = url,
        etag = etag,
        summary = summary,
        description = description,
        location = location,
        geo = if (geoLat != null && geoLng != null) Geo(geoLat, geoLng) else null,
        dtStart = dtStart,
        dtEnd = dtEnd,
        allDay = allDay,
        tzId = tzId,
        rrule = rrule?.let(::RecurrenceRule),
        exdates = exdates,
        rdates = rdates,
        status = status,
        organizer = organizer,
        color = color,
        lastModified = lastModified,
        alarms = alarms,
        rawIcs = rawIcs,
        dirty = dirty,
        deleted = deleted,
    )
