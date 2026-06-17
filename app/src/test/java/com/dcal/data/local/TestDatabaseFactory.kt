package com.dcal.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import com.dcal.domain.model.AuthType
import com.dcal.domain.model.Event
import com.dcal.domain.model.EventStatus
import com.dcal.domain.model.Geo
import com.dcal.domain.model.RecurrenceRule
import org.robolectric.RobolectricTestRunner

/**
 * Shared test utilities for the data layer.
 *
 * Tests run under [RobolectricTestRunner] so an in-memory Room database can
 * be created on the JVM without an emulator.
 */
object TestDatabaseFactory {

    fun createInMemory(): DcalDatabase {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        return Room.inMemoryDatabaseBuilder(
            ctx,
            DcalDatabase::class.java,
        ).allowMainThreadQueries().build()
    }
}

/**
 * Fluent builders for domain fixtures. Keeps tests concise while remaining
 * explicit about the fields that matter for each assertion.
 */
object TestFixtures {

    fun event(
        id: Long = 0,
        calendarId: Long = 1,
        uid: String = "test-uid-${System.nanoTime()}",
        summary: String = "Test Event",
        dtStart: Long = 1_700_000_000_000L,
        dtEnd: Long = 1_700_003_600_000L,
        allDay: Boolean = false,
        tzId: String? = "Europe/Amsterdam",
        rrule: RecurrenceRule? = null,
        exdates: List<Long> = emptyList(),
        rdates: List<Long> = emptyList(),
        status: EventStatus = EventStatus.CONFIRMED,
        location: String? = null,
        geo: Geo? = null,
        description: String? = null,
        organizer: String? = null,
        color: Long? = null,
        alarms: List<Alarm> = emptyList(),
        rawIcs: String? = null,
        dirty: Boolean = false,
        deleted: Boolean = false,
        url: String = "$uid.ics",
        etag: String? = null,
        lastModified: Long? = null,
    ) = Event(
        id, calendarId, uid, url, etag, summary, description, location, geo,
        dtStart, dtEnd, allDay, tzId, rrule, exdates, rdates, status,
        organizer, color, lastModified, alarms, rawIcs, dirty, deleted,
    )

    fun alarm(minutesBefore: Int = 15, method: AlarmMethod = AlarmMethod.DISPLAY) =
        Alarm(minutesBefore, method)

    /** Epoch millis helpers anchored at a known date for predictable tests. */
    object Time {
        // 2024-01-15T10:00:00Z → 2024-01-15T11:00:00Z
        const val JAN_15_2024_10_00 = 1_705_312_800_000L
        const val JAN_15_2024_11_00 = 1_705_316_400_000L
        // 2024-01-15T12:00:00Z
        const val JAN_15_2024_12_00 = 1_705_320_000_000L
        // 2024-01-16T10:00:00Z
        const val JAN_16_2024_10_00 = 1_705_399_200_000L
        // 2024-01-14T10:00:00Z
        const val JAN_14_2024_10_00 = 1_705_226_400_000L
    }
}
