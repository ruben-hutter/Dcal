package com.dcal.data.local

import com.dcal.data.local.converter.Converters
import com.dcal.data.local.entity.AccountEntity
import com.dcal.data.local.entity.CalendarEntity
import com.dcal.data.local.entity.EventEntity
import com.dcal.data.local.entity.ExceptionEntity
import com.dcal.data.local.entity.toDomain
import com.dcal.domain.model.Account
import com.dcal.domain.model.Calendar
import com.dcal.domain.model.Event
import com.dcal.domain.model.ExceptionOverride

/**
 * Bidirectional mappers between domain models and Room entities.
 *
 * The entity → domain direction lives as `toDomain()` extension functions on
 * each entity class. Domain → entity is provided here so repositories can stay
 * thin. JSON columns are (de)serialised via the shared [Converters] instance
 * to guarantee round-trip consistency with what Room itself stores.
 */
object EntityMappers {

    private val converters = Converters()

    // --- Account ---

    fun Account.toEntity(encryptedSecret: String): AccountEntity = AccountEntity(
        id = id,
        name = name,
        baseUrl = baseUrl,
        username = username,
        encryptedSecret = encryptedSecret,
        principalUrl = principalUrl,
        authType = authType,
    )

    fun AccountEntity.toDomainAccount(): Account = toDomain()

    // --- Calendar ---

    fun Calendar.toEntity(): CalendarEntity = CalendarEntity(
        id = id,
        accountId = accountId,
        url = url,
        displayName = displayName,
        color = color,
        description = description,
        syncToken = syncToken,
        ctag = ctag,
        supportsVEvents = supportsVEvents,
        isVisible = isVisible,
        lastSyncAt = lastSyncAt,
        lastSyncError = lastSyncError,
    )

    fun CalendarEntity.toDomainCalendar(): Calendar = toDomain()

    // --- Event ---

    fun Event.toEntity(): EventEntity = EventEntity(
        id = id,
        calendarId = calendarId,
        uid = uid,
        url = url,
        etag = etag,
        summary = summary,
        description = description,
        location = location,
        geoLat = geo?.latitude,
        geoLng = geo?.longitude,
        dtStart = dtStart,
        dtEnd = dtEnd,
        allDay = allDay,
        tzId = tzId,
        rrule = rrule?.takeIf { !it.isEmpty() }?.raw,
        exdatesJson = converters.longListToString(exdates),
        rdatesJson = converters.longListToString(rdates),
        status = status,
        organizer = organizer,
        color = color,
        lastModified = lastModified,
        alarmsJson = converters.alarmListToString(alarms),
        rawIcs = rawIcs,
        dirty = dirty,
        deleted = deleted,
    )

    fun EventEntity.toDomainEvent(): Event = toDomain(
        alarms = converters.stringToAlarmList(alarmsJson),
        exdates = converters.stringToLongList(exdatesJson),
        rdates = converters.stringToLongList(rdatesJson),
    )

    // --- ExceptionOverride ---

    fun ExceptionOverride.toEntity(): ExceptionEntity = ExceptionEntity(
        id = id,
        parentEventId = parentEventId,
        recurrenceIdMillis = recurrenceIdMillis,
        overrideEventId = overrideEventId,
    )

    fun ExceptionEntity.toDomainException(): ExceptionOverride = toDomain()
}
