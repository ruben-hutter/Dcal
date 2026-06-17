package com.dcal.data.local.dao

import app.cash.turbine.test
import com.dcal.data.local.TestDatabaseFactory
import com.dcal.data.local.TestFixtures
import com.dcal.data.local.entity.AccountEntity
import com.dcal.data.local.entity.CalendarEntity
import com.dcal.data.local.entity.EventEntity
import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import com.dcal.domain.model.AuthType
import com.dcal.domain.model.EventStatus
import com.dcal.domain.model.Geo
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EventDaoTest {

    private lateinit var db: com.dcal.data.local.DcalDatabase
    private lateinit var dao: EventDao
    private var calendarId: Long = 0
    private var hiddenCalendarId: Long = 0

    private fun eventEntity(
        uid: String = "uid-${System.nanoTime()}",
        summary: String = "Event",
        dtStart: Long = TestFixtures.Time.JAN_15_2024_10_00,
        dtEnd: Long = TestFixtures.Time.JAN_15_2024_11_00,
        calendarId: Long = this.calendarId,
        allDay: Boolean = false,
        tzId: String? = "UTC",
        rrule: String? = null,
        alarmsJson: String = "[]",
        exdatesJson: String = "[]",
        rdatesJson: String = "[]",
        status: EventStatus = EventStatus.CONFIRMED,
        location: String? = null,
        geoLat: Double? = null,
        geoLng: Double? = null,
        description: String? = null,
        dirty: Boolean = false,
        deleted: Boolean = false,
    ) = EventEntity(
        calendarId = calendarId,
        uid = uid,
        url = "$uid.ics",
        summary = summary,
        dtStart = dtStart,
        dtEnd = dtEnd,
        allDay = allDay,
        tzId = tzId,
        rrule = rrule,
        alarmsJson = alarmsJson,
        exdatesJson = exdatesJson,
        rdatesJson = rdatesJson,
        status = status,
        location = location,
        geoLat = geoLat,
        geoLng = geoLng,
        description = description,
        dirty = dirty,
        deleted = deleted,
    )

    @Before
    fun setUp() = kotlinx.coroutines.runBlocking {
        db = TestDatabaseFactory.createInMemory()
        dao = db.eventDao()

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
        hiddenCalendarId = db.calendarDao().insert(
            CalendarEntity(
                accountId = accountId,
                url = "https://nc.example/cal/hidden/",
                displayName = "Hidden",
                isVisible = false,
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    // --- Range queries ---

    @Test
    fun `events overlapping the query window are returned`() = runTest {
        dao.insert(eventEntity(dtStart = TestFixtures.Time.JAN_15_2024_10_00, dtEnd = TestFixtures.Time.JAN_15_2024_11_00))

        val results = dao.getInRange(
            TestFixtures.Time.JAN_15_2024_10_00,
            TestFixtures.Time.JAN_15_2024_12_00,
        )
        assertEquals(1, results.size)
    }

    @Test
    fun `event ending exactly at window start is excluded`() = runTest {
        dao.insert(eventEntity(
            dtStart = TestFixtures.Time.JAN_14_2024_10_00,
            dtEnd = TestFixtures.Time.JAN_15_2024_10_00,
        ))

        val results = dao.getInRange(
            TestFixtures.Time.JAN_15_2024_10_00,
            TestFixtures.Time.JAN_15_2024_12_00,
        )
        assertTrue(results.isEmpty())
    }

    @Test
    fun `event starting exactly at window end is excluded`() = runTest {
        dao.insert(eventEntity(
            dtStart = TestFixtures.Time.JAN_15_2024_12_00,
            dtEnd = TestFixtures.Time.JAN_16_2024_10_00,
        ))

        val results = dao.getInRange(
            TestFixtures.Time.JAN_15_2024_10_00,
            TestFixtures.Time.JAN_15_2024_12_00,
        )
        assertTrue(results.isEmpty())
    }

    @Test
    fun `results are ordered by dtStart ascending`() = runTest {
        dao.insert(eventEntity(summary = "Late", dtStart = TestFixtures.Time.JAN_15_2024_11_00, dtEnd = TestFixtures.Time.JAN_15_2024_12_00))
        dao.insert(eventEntity(summary = "Early", dtStart = TestFixtures.Time.JAN_15_2024_10_00, dtEnd = TestFixtures.Time.JAN_15_2024_11_00))

        val results = dao.getInRange(
            TestFixtures.Time.JAN_14_2024_10_00,
            TestFixtures.Time.JAN_16_2024_10_00,
        )
        assertEquals("Early", results[0].summary)
        assertEquals("Late", results[1].summary)
    }

    @Test
    fun `tombstoned events excluded from range query`() = runTest {
        val id = dao.insert(eventEntity(deleted = false))
        dao.setDeleted(id, true)

        val results = dao.getInRange(
            TestFixtures.Time.JAN_14_2024_10_00,
            TestFixtures.Time.JAN_16_2024_10_00,
        )
        assertTrue(results.isEmpty())
    }

    @Test
    fun `events in hidden calendars excluded from visible range query`() = runTest {
        dao.insert(eventEntity(calendarId = calendarId, summary = "Visible cal"))
        dao.insert(eventEntity(calendarId = hiddenCalendarId, summary = "Hidden cal"))

        val visible = dao.getInRange(
            TestFixtures.Time.JAN_14_2024_10_00,
            TestFixtures.Time.JAN_16_2024_10_00,
        )
        assertEquals(1, visible.size)
        assertEquals("Visible cal", visible[0].summary)

        val allForCalendar = dao.getInRangeForCalendar(
            hiddenCalendarId,
            TestFixtures.Time.JAN_14_2024_10_00,
            TestFixtures.Time.JAN_16_2024_10_00,
        )
        assertEquals(1, allForCalendar.size)
        assertEquals("Hidden cal", allForCalendar[0].summary)
    }

    // --- Identity lookups ---

    @Test
    fun `lookup by uid returns matching event`() = runTest {
        dao.insert(eventEntity(uid = "unique-123", summary = "Found me"))
        val found = dao.getByUid(calendarId, "unique-123")
        assertNotNull(found)
        assertEquals("Found me", found!!.summary)
    }

    @Test
    fun `lookup by url returns matching event`() = runTest {
        dao.insert(eventEntity(uid = "url-test"))
        val found = dao.getByUrl(calendarId, "url-test.ics")
        assertNotNull(found)
    }

    @Test
    fun `nonexistent uid returns null`() = runTest {
        assertNull(dao.getByUid(calendarId, "nope"))
    }

    // --- Dirty flag / sync helpers ---

    @Test
    fun `getDirty returns only dirty events`() = runTest {
        dao.insert(eventEntity(uid = "clean", dirty = false))
        dao.insert(eventEntity(uid = "dirty1", dirty = true))
        dao.insert(eventEntity(uid = "dirty2", dirty = true))

        val dirty = dao.getDirty(calendarId)
        assertEquals(2, dirty.size)
    }

    @Test
    fun `setDirty toggles flag`() = runTest {
        val id = dao.insert(eventEntity(dirty = false))
        dao.setDirty(id, true)
        assertTrue(dao.getById(id)!!.dirty)
        dao.setDirty(id, false)
        assertEquals(false, dao.getById(id)!!.dirty)
    }

    @Test
    fun `setDeleted marks tombstone and dirty`() = runTest {
        val id = dao.insert(eventEntity(dirty = false, deleted = false))
        dao.setDeleted(id, true)
        val loaded = dao.getById(id)!!
        assertTrue(loaded.deleted)
        assertTrue(loaded.dirty)
    }

    @Test
    fun `getTombstoned returns soft-deleted events`() = runTest {
        dao.insert(eventEntity(uid = "alive", deleted = false))
        val tombId = dao.insert(eventEntity(uid = "dead", deleted = false))
        dao.setDeleted(tombId, true)

        val tombs = dao.getTombstoned(calendarId)
        assertEquals(1, tombs.size)
        assertEquals("dead", tombs[0].uid)
    }

    @Test
    fun `purgeTombstones removes only deleted events`() = runTest {
        dao.insert(eventEntity(uid = "alive"))
        val tombId = dao.insert(eventEntity(uid = "dead"))
        dao.setDeleted(tombId, true)

        dao.purgeTombstones(calendarId)

        assertNotNull(dao.getByUid(calendarId, "alive"))
        assertNull(dao.getByUid(calendarId, "dead"))
    }

    @Test
    fun `hardDelete removes event`() = runTest {
        val id = dao.insert(eventEntity())
        dao.hardDelete(id)
        assertNull(dao.getById(id))
    }

    // --- Search ---

    @Test
    fun `search matches summary`() = runTest {
        dao.insert(eventEntity(summary = "Dentist appointment"))
        dao.insert(eventEntity(summary = "Team sync"))
        val results = dao.search("dentist")
        assertEquals(1, results.size)
        assertEquals("Dentist appointment", results[0].summary)
    }

    @Test
    fun `search matches description`() = runTest {
        dao.insert(eventEntity(summary = "Meeting", description = "Discuss the quarterly report"))
        val results = dao.search("quarterly")
        assertEquals(1, results.size)
    }

    @Test
    fun `search matches location`() = runTest {
        dao.insert(eventEntity(summary = "Trip", location = "Amsterdam Centraal"))
        val results = dao.search("amsterdam")
        assertEquals(1, results.size)
    }

    @Test
    fun `search excludes tombstoned and hidden-calendar events`() = runTest {
        dao.insert(eventEntity(summary = "Visible match"))
        val tombId = dao.insert(eventEntity(summary = "Deleted match"))
        dao.setDeleted(tombId, true)
        dao.insert(eventEntity(summary = "Hidden match", calendarId = hiddenCalendarId))

        val results = dao.search("match")
        assertEquals(1, results.size)
        assertEquals("Visible match", results[0].summary)
    }

    @Test
    fun `search is case insensitive`() = runTest {
        dao.insert(eventEntity(summary = "UPPERCASE Event"))
        val results = dao.search("uppercase")
        assertEquals(1, results.size)
    }

    // --- Flow observation ---

    @Test
    fun `observeInRange emits on insert`() = runTest {
        dao.observeInRange(
            TestFixtures.Time.JAN_14_2024_10_00,
            TestFixtures.Time.JAN_16_2024_10_00,
        ).test {
            assertTrue(awaitItem().isEmpty())
            dao.insert(eventEntity(summary = "New"))
            val items = awaitItem()
            assertEquals(1, items.size)
            assertEquals("New", items[0].summary)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- Count ---

    @Test
    fun `countForCalendar returns correct count`() = runTest {
        assertEquals(0, dao.countForCalendar(calendarId))
        dao.insert(eventEntity())
        dao.insert(eventEntity())
        assertEquals(2, dao.countForCalendar(calendarId))
    }

    // --- TypeConverter round-trip via DAO ---

    @Test
    fun `alarms persist and round-trip through JSON column`() = runTest {
        val alarmsJson = """[{"minutesBefore":15,"method":"DISPLAY"},{"minutesBefore":60,"method":"AUDIO"}]"""
        dao.insert(eventEntity(uid = "alarms-test", alarmsJson = alarmsJson))
        val loaded = dao.getByUid(calendarId, "alarms-test")!!
        assertEquals(alarmsJson, loaded.alarmsJson)
    }

    @Test
    fun `exdates persist as JSON`() = runTest {
        val exdatesJson = "[1705226400000,1705312800000]"
        dao.insert(eventEntity(uid = "ex-test", exdatesJson = exdatesJson))
        val loaded = dao.getByUid(calendarId, "ex-test")!!
        assertEquals(exdatesJson, loaded.exdatesJson)
    }

    @Test
    fun `geo coordinates persist`() = runTest {
        dao.insert(eventEntity(uid = "geo-test", geoLat = 52.3676, geoLng = 4.9041))
        val loaded = dao.getByUid(calendarId, "geo-test")!!
        assertEquals(52.3676, loaded.geoLat!!, 0.0001)
        assertEquals(4.9041, loaded.geoLng!!, 0.0001)
    }

    @Test
    fun `EventStatus enum persists correctly`() = runTest {
        dao.insert(eventEntity(uid = "tentative", status = EventStatus.TENTATIVE))
        dao.insert(eventEntity(uid = "cancelled", status = EventStatus.CANCELLED))
        assertEquals(EventStatus.TENTATIVE, dao.getByUid(calendarId, "tentative")!!.status)
        assertEquals(EventStatus.CANCELLED, dao.getByUid(calendarId, "cancelled")!!.status)
    }

    // --- Cascade delete ---

    @Test
    fun `deleting calendar cascades to events`() = runTest {
        dao.insert(eventEntity(uid = "e1"))
        dao.insert(eventEntity(uid = "e2"))
        assertEquals(2, dao.countForCalendar(calendarId))
        db.calendarDao().delete(db.calendarDao().getById(calendarId)!!)
        assertEquals(0, dao.countForCalendar(calendarId))
    }
}
