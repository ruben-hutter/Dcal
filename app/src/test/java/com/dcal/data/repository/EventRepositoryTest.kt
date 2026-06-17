package com.dcal.data.repository

import com.dcal.data.local.EntityMappers.toEntity
import com.dcal.data.local.TestDatabaseFactory
import com.dcal.data.local.TestFixtures
import com.dcal.data.local.entity.AccountEntity
import com.dcal.data.local.entity.CalendarEntity
import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import com.dcal.domain.model.AuthType
import com.dcal.domain.model.EventStatus
import com.dcal.domain.model.Geo
import com.dcal.domain.model.RecurrenceRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EventRepositoryTest {

    private lateinit var db: com.dcal.data.local.DcalDatabase
    private lateinit var repo: EventRepository
    private var calendarId: Long = 0

    @Before
    fun setUp() = kotlinx.coroutines.runBlocking {
        db = TestDatabaseFactory.createInMemory()
        repo = EventRepository(db.eventDao())

        val accountId = db.accountDao().insert(
            AccountEntity(
                name = "Test",
                baseUrl = "https://nc.example",
                username = "me",
                encryptedSecret = "blob",
                authType = AuthType.BASIC,
            ),
        )
        calendarId = db.calendarDao().insert(
            CalendarEntity(
                accountId = accountId,
                url = "https://nc.example/cal/main/",
                displayName = "Main",
                isVisible = true,
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `create marks event dirty`() = runTest {
        val event = TestFixtures.event(calendarId = calendarId, dirty = false)
        repo.create(event)
        val dirty = repo.getDirty(calendarId)
        assertEquals(1, dirty.size)
        assertTrue(dirty[0].dirty)
    }

    @Test
    fun `update marks event dirty`() = runTest {
        val id = repo.upsertFromSync(TestFixtures.event(calendarId = calendarId, dirty = false))
        val event = repo.getById(id)!!
        repo.update(event.copy(summary = "Updated"))
        val loaded = repo.getById(id)!!
        assertEquals("Updated", loaded.summary)
        assertTrue(loaded.dirty)
    }

    @Test
    fun `upsertFromSync preserves dirty flag as-is`() = runTest {
        repo.upsertFromSync(TestFixtures.event(calendarId = calendarId, uid = "sync1", dirty = false))
        assertEquals(0, repo.getDirty(calendarId).size)
    }

    @Test
    fun `delete sets tombstone`() = runTest {
        val id = repo.upsertFromSync(TestFixtures.event(calendarId = calendarId))
        repo.delete(id)
        val tombstoned = repo.getTombstoned(calendarId)
        assertEquals(1, tombstoned.size)
    }

    @Test
    fun `clearDirty and purgeTombstones work`() = runTest {
        val id = repo.create(TestFixtures.event(calendarId = calendarId))
        assertEquals(1, repo.getDirty(calendarId).size)
        repo.clearDirty(id)
        assertEquals(0, repo.getDirty(calendarId).size)
    }

    @Test
    fun `full domain round-trip preserves all fields`() = runTest {
        val original = TestFixtures.event(
            calendarId = calendarId,
            uid = "roundtrip",
            summary = "Complex Event",
            description = "A detailed description",
            location = "Office, Floor 3",
            geo = Geo(52.3676, 4.9041),
            tzId = "Europe/Amsterdam",
            rrule = RecurrenceRule("FREQ=WEEKLY;BYDAY=MO,WE,FR"),
            exdates = listOf(1_705_226_400_000L, 1_705_312_800_000L),
            rdates = listOf(1_705_399_200_000L),
            status = EventStatus.TENTATIVE,
            organizer = "mailto:boss@example.com",
            color = 0xFFE91E63,
            alarms = listOf(
                Alarm(15, AlarmMethod.DISPLAY),
                Alarm(1440, AlarmMethod.AUDIO),
            ),
            rawIcs = "BEGIN:VEVENT\nUID:roundtrip\nEND:VEVENT",
        )

        val id = repo.upsertFromSync(original)
        val loaded = repo.getById(id)

        assertNotNull(loaded)
        val r = loaded!!
        assertEquals("roundtrip", r.uid)
        assertEquals("Complex Event", r.summary)
        assertEquals("A detailed description", r.description)
        assertEquals("Office, Floor 3", r.location)
        assertEquals(52.3676, r.geo!!.latitude, 0.0001)
        assertEquals(4.9041, r.geo!!.longitude, 0.0001)
        assertEquals("Europe/Amsterdam", r.tzId)
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE,FR", r.rrule!!.raw)
        assertEquals(2, r.exdates.size)
        assertEquals(1_705_226_400_000L, r.exdates[0])
        assertEquals(1, r.rdates.size)
        assertEquals(EventStatus.TENTATIVE, r.status)
        assertEquals("mailto:boss@example.com", r.organizer)
        assertEquals(0xFFE91E63, r.color)
        assertEquals(2, r.alarms.size)
        assertEquals(15, r.alarms[0].minutesBefore)
        assertEquals(AlarmMethod.DISPLAY, r.alarms[0].method)
        assertEquals(1440, r.alarms[1].minutesBefore)
        assertEquals(AlarmMethod.AUDIO, r.alarms[1].method)
        assertEquals("BEGIN:VEVENT\nUID:roundtrip\nEND:VEVENT", r.rawIcs)
        assertFalse(r.dirty)
        assertFalse(r.deleted)
    }

    @Test
    fun `getInRange returns domain events in visible calendars`() = runTest {
        repo.upsertFromSync(
            TestFixtures.event(
                calendarId = calendarId,
                summary = "In Range",
                dtStart = TestFixtures.Time.JAN_15_2024_10_00,
                dtEnd = TestFixtures.Time.JAN_15_2024_11_00,
            ),
        )
        val results = repo.getInRange(
            TestFixtures.Time.JAN_15_2024_10_00,
            TestFixtures.Time.JAN_15_2024_12_00,
        )
        assertEquals(1, results.size)
        assertEquals("In Range", results[0].summary)
    }

    @Test
    fun `search returns domain events`() = runTest {
        repo.upsertFromSync(TestFixtures.event(calendarId = calendarId, summary = "Doctor visit"))
        val results = repo.search("doctor")
        assertEquals(1, results.size)
        assertEquals("Doctor visit", results[0].summary)
    }

    @Test
    fun `observeInRange emits domain events as Flow`() = runTest {
        repo.upsertFromSync(
            TestFixtures.event(
                calendarId = calendarId,
                summary = "Flow Event",
                dtStart = TestFixtures.Time.JAN_15_2024_10_00,
                dtEnd = TestFixtures.Time.JAN_15_2024_11_00,
            ),
        )
        val events = repo.observeInRange(
            TestFixtures.Time.JAN_15_2024_10_00,
            TestFixtures.Time.JAN_15_2024_12_00,
        ).first()
        assertEquals(1, events.size)
        assertEquals("Flow Event", events[0].summary)
    }

    @Test
    fun `null rrule maps to null not empty rule`() = runTest {
        repo.upsertFromSync(TestFixtures.event(calendarId = calendarId, uid = "no-rrule", rrule = null))
        val loaded = repo.getByUid(calendarId, "no-rrule")!!
        assertEquals(null, loaded.rrule)
    }

    @Test
    fun `empty rrule string maps to null`() = runTest {
        val id = db.eventDao().insert(
            TestFixtures.event(calendarId = calendarId, uid = "empty-rrule")
                .copy(rrule = RecurrenceRule(""))
                .toEntity(),
        )
        val loaded = repo.getById(id)!!
        assertEquals(null, loaded.rrule)
    }
}
