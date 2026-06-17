package com.dcal.data.local.converter

import androidx.room.TypeConverter
import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import com.dcal.domain.model.AuthType
import com.dcal.domain.model.EventStatus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Room [TypeConverter]s for compound columns.
 *
 * - Enum types ([AuthType], [EventStatus], [AlarmMethod]) are stored by their
 *   ordinal name so they survive reordering and are human-readable in the DB.
 * - [Alarm] lists and [Long] lists (EXDATE/RDATE) are JSON-serialised.
 *
 * The JSON encoder is lenient (ignores unknown keys) so future schema
 * additions don't crash reads of older rows.
 */
class Converters {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // --- AuthType ---

    @TypeConverter
    fun authTypeToString(value: AuthType?): String? = value?.name

    @TypeConverter
    fun stringToAuthType(value: String?): AuthType? =
        value?.let { runCatching { AuthType.valueOf(it) }.getOrNull() }

    // --- EventStatus ---

    @TypeConverter
    fun eventStatusToString(value: EventStatus?): String? = value?.name

    @TypeConverter
    fun stringToEventStatus(value: String?): EventStatus? =
        value?.let { runCatching { EventStatus.valueOf(it) }.getOrNull() }

    // --- AlarmMethod ---

    @TypeConverter
    fun alarmMethodToString(value: AlarmMethod?): String? = value?.name

    @TypeConverter
    fun stringToAlarmMethod(value: String?): AlarmMethod? =
        value?.let { runCatching { AlarmMethod.valueOf(it) }.getOrNull() }

    // --- List<Alarm> ---

    private val alarmListSerializer = ListSerializer(AlarmSerializer)

    @TypeConverter
    fun alarmListToString(value: List<Alarm>?): String {
        if (value.isNullOrEmpty()) return "[]"
        return json.encodeToString(alarmListSerializer, value)
    }

    @TypeConverter
    fun stringToAlarmList(value: String?): List<Alarm> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(alarmListSerializer, value) }
            .getOrDefault(emptyList())
    }

    // --- List<Long> (EXDATE / RDATE) ---

    private val longListSerializer = ListSerializer(Long.serializer())

    @TypeConverter
    fun longListToString(value: List<Long>?): String {
        if (value.isNullOrEmpty()) return "[]"
        return json.encodeToString(longListSerializer, value)
    }

    @TypeConverter
    fun stringToLongList(value: String?): List<Long> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(longListSerializer, value) }
            .getOrDefault(emptyList())
    }
}
