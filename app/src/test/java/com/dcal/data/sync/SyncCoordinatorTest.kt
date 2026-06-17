package com.dcal.data.sync

import com.dcal.data.local.TestDatabaseFactory
import com.dcal.data.local.TestFixtures
import com.dcal.data.remote.CalDavClient
import com.dcal.data.remote.CredentialStorage
import com.dcal.data.remote.model.CalDavCalendar
import com.dcal.data.remote.model.CalDavCredentials
import com.dcal.data.remote.model.CalDavResource
import com.dcal.data.remote.model.FetchResult
import com.dcal.data.remote.model.SyncCollectionResult
import com.dcal.data.repository.AccountRepository
import com.dcal.data.repository.CalendarRepository
import com.dcal.data.repository.EventRepository
import com.dcal.domain.model.Account
import com.dcal.domain.model.AuthType
import com.dcal.domain.model.Calendar
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncCoordinatorTest {

    private lateinit var db: com.dcal.data.local.DcalDatabase
    private lateinit var eventRepo: EventRepository
    private lateinit var calendarRepo: CalendarRepository
    private lateinit var accountRepo: AccountRepository

    private val calDavClient: CalDavClient = mockk(relaxed = true)
    private val credentialStorage: CredentialStorage = mockk(relaxed = true)

    private lateinit var coordinator: SyncCoordinator

    private var accountId: Long = 0
    private var calendarId: Long = 0
    private lateinit var testCalendar: Calendar
    private val creds = CalDavCredentials("testuser", "testpass")

    private val baseUrl = "https://cloud.example.com"
    private val calendarUrl = "$baseUrl/remote.php/dav/calendars/testuser/personal/"

    @Before
    fun setUp() {
        kotlinx.coroutines.runBlocking {
            db = TestDatabaseFactory.createInMemory()
            eventRepo = EventRepository(db.eventDao())
            calendarRepo = CalendarRepository(db.calendarDao())
            accountRepo = AccountRepository(db.accountDao())
            coordinator = SyncCoordinator(calDavClient, eventRepo, calendarRepo, accountRepo, credentialStorage)

            accountId = accountRepo.create(
                Account(name = "Test", baseUrl = baseUrl, username = "testuser"),
                encryptedSecret = "encrypted",
            )
            calendarId = calendarRepo.insert(
                Calendar(
                    accountId = accountId,
                    url = calendarUrl,
                    displayName = "Personal",
                    syncToken = null,
                ),
            )
            testCalendar = calendarRepo.getById(calendarId)!!

            coEvery { credentialStorage.retrieve(accountId) } returns "encrypted"
            coEvery { credentialStorage.decrypt("encrypted") } returns "testpass"
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ── Pull: initial sync ────────────────────────────────────────

    @Test
    fun `initial sync pulls all events from server`() = runTest {
        val ics = icsEvent("evt-1", "Lunch", "20240115T120000Z", "20240115T130000Z")

        coEvery { calDavClient.syncCollection(calendarUrl, null, creds) } returns
            SyncCollectionResult(
                syncToken = "token-001",
                changed = listOf(CalDavResource("/remote.php/dav/calendars/testuser/personal/evt-1.ics", "etag-1")),
                deleted = emptyList(),
            )
        coEvery {
            calDavClient.get("$calendarUrl evt-1.ics".replace(" ", ""), creds)
        } returns FetchResult("/remote.php/dav/calendars/testuser/personal/evt-1.ics", "etag-1", ics)

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(1, result.pulled)
        assertEquals(0, result.errors.size)
        assertTrue(result.ok)

        val events = eventRepo.getInRange(0, Long.MAX_VALUE)
        assertEquals(1, events.size)
        assertEquals("Lunch", events[0].summary)
    }

    @Test
    fun `initial sync with multiple events`() = runTest {
        val ics1 = icsEvent("evt-1", "Meeting", "20240115T090000Z", "20240115T100000Z")
        val ics2 = icsEvent("evt-2", "Call", "20240115T110000Z", "20240115T113000Z")

        coEvery { calDavClient.syncCollection(calendarUrl, null, creds) } returns
            SyncCollectionResult(
                syncToken = "token-002",
                changed = listOf(
                    CalDavResource("/remote.php/dav/calendars/testuser/personal/evt-1.ics", "etag-1"),
                    CalDavResource("/remote.php/dav/calendars/testuser/personal/evt-2.ics", "etag-2"),
                ),
                deleted = emptyList(),
            )
        coEvery { calDavClient.get(any(), creds) } returnsMany listOf(
            FetchResult("evt-1", "etag-1", ics1),
            FetchResult("evt-2", "etag-2", ics2),
        )

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(2, result.pulled)
        assertTrue(result.ok)
    }

    // ── Pull: incremental sync with deletions ─────────────────────

    @Test
    fun `incremental sync deletes removed events`() = runTest {
        // Seed a local event
        val existing = TestFixtures.event(
            calendarId = calendarId,
            uid = "evt-old",
            url = "/remote.php/dav/calendars/testuser/personal/evt-old.ics",
        )
        eventRepo.upsertFromSync(existing)

        coEvery { calDavClient.syncCollection(calendarUrl, null, creds) } returns
            SyncCollectionResult(
                syncToken = "token-003",
                changed = emptyList(),
                deleted = listOf("/remote.php/dav/calendars/testuser/personal/evt-old.ics"),
            )

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(1, result.deleted)
        assertEquals(0, eventRepo.countForCalendar(calendarId))
    }

    // ── Pull: update existing event on etag change ────────────────

    @Test
    fun `pull updates event when etag changes`() = runTest {
        // Seed local event with old etag
        eventRepo.upsertFromSync(
            TestFixtures.event(
                calendarId = calendarId,
                uid = "evt-1",
                url = "/remote.php/dav/calendars/testuser/personal/evt-1.ics",
                summary = "Old Title",
                etag = "old-etag",
            ),
        )

        val updatedIcs = icsEvent("evt-1", "New Title", "20240115T120000Z", "20240115T130000Z")

        coEvery { calDavClient.syncCollection(calendarUrl, null, creds) } returns
            SyncCollectionResult(
                syncToken = "token-004",
                changed = listOf(
                    CalDavResource("/remote.php/dav/calendars/testuser/personal/evt-1.ics", "new-etag"),
                ),
                deleted = emptyList(),
            )
        coEvery { calDavClient.get(any(), creds) } returns
            FetchResult("evt-1", "new-etag", updatedIcs)

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(1, result.pulled)
        val events = eventRepo.getInRange(0, Long.MAX_VALUE)
        assertEquals(1, events.size)
        assertEquals("New Title", events[0].summary)
        assertEquals("new-etag", events[0].etag)
    }

    // ── Push: dirty events ────────────────────────────────────────

    @Test
    fun `push sends dirty events via PUT`() = runTest {
        // Create a dirty event (local-only, no etag)
        eventRepo.create(
            TestFixtures.event(
                calendarId = calendarId,
                uid = "new-evt",
                url = "/remote.php/dav/calendars/testuser/personal/new-evt.ics",
                summary = "New Event",
            ),
        )

        val icsCapture = mutableListOf<String>()
        coEvery {
            calDavClient.put(any(), capture(icsCapture), isNull(), creds)
        } returns "server-etag-1"

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(1, result.pushed)
        assertTrue(result.ok)

        // Event should no longer be dirty
        val dirty = eventRepo.getDirty(calendarId)
        assertEquals(0, dirty.size)

        // ETag should be updated
        val events = eventRepo.getInRange(0, Long.MAX_VALUE)
        assertEquals("server-etag-1", events[0].etag)
    }

    // ── Push: delete tombstoned events ────────────────────────────

    @Test
    fun `push deletes tombstoned events via DELETE`() = runTest {
        // Seed an event, then soft-delete it
        val id = eventRepo.upsertFromSync(
            TestFixtures.event(
                calendarId = calendarId,
                uid = "to-delete",
                url = "/remote.php/dav/calendars/testuser/personal/to-delete.ics",
                etag = "etag-del",
            ),
        )
        eventRepo.delete(id)

        coEvery { calDavClient.delete(any(), "etag-del", creds) } returns true
        coEvery { calDavClient.syncCollection(any(), any(), creds) } returns
            SyncCollectionResult("token", emptyList(), emptyList())

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(1, result.deleted)
        assertEquals(0, eventRepo.countForCalendar(calendarId))
    }

    // ── Push: conflict (412 Precondition Failed) ──────────────────

    @Test
    fun `push conflict re-pulls server version`() = runTest {
        eventRepo.create(
            TestFixtures.event(
                calendarId = calendarId,
                uid = "conflict-evt",
                url = "/remote.php/dav/calendars/testuser/personal/conflict-evt.ics",
                summary = "My Local Edit",
                etag = "old-etag",
            ),
        )

        coEvery {
            calDavClient.put(any(), any(), "old-etag", creds)
        } throws com.dcal.data.remote.CalDavException("PUT failed: HTTP 412 Precondition Failed")

        val serverIcs = icsEvent("conflict-evt", "Server Version Wins", "20240115T120000Z", "20240115T130000Z")
        coEvery { calDavClient.get(any(), creds) } returns
            FetchResult("conflict-evt", "server-etag", serverIcs)

        coEvery { calDavClient.syncCollection(any(), any(), creds) } returns
            SyncCollectionResult("token", emptyList(), emptyList())

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(1, result.conflicts)
        val events = eventRepo.getInRange(0, Long.MAX_VALUE)
        assertEquals("Server Version Wins", events[0].summary)
    }

    // ── Error handling ────────────────────────────────────────────

    @Test
    fun `sync continues when one resource fails`() = runTest {
        val goodIcs = icsEvent("good", "Good Event", "20240115T100000Z", "20240115T110000Z")

        coEvery { calDavClient.syncCollection(calendarUrl, null, creds) } returns
            SyncCollectionResult(
                syncToken = "token",
                changed = listOf(
                    CalDavResource("/remote.php/dav/calendars/testuser/personal/good.ics", "e1"),
                    CalDavResource("/remote.php/dav/calendars/testuser/personal/bad.ics", "e2"),
                ),
                deleted = emptyList(),
            )
        coEvery { calDavClient.get(any(), creds) } returnsMany listOf(
            FetchResult("good", "e1", goodIcs),
            null, // bad resource: GET returns null
        )

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(1, result.pulled) // only the good one
        assertTrue(result.ok) // null GET is not an error, just skipped
    }

    // ── syncAll ───────────────────────────────────────────────────

    @Test
    fun `syncAll syncs all calendars`() = runTest {
        calendarRepo.insert(
            Calendar(accountId = accountId, url = "$baseUrl/cal2/", displayName = "Work"),
        )

        coEvery { calDavClient.syncCollection(any(), any(), creds) } returns
            SyncCollectionResult("token", emptyList(), emptyList())

        val result = coordinator.syncAll()

        assertEquals(2, result.results.size)
    }

    @Test
    fun `syncAll handles missing credentials gracefully`() = runTest {
        coEvery { credentialStorage.retrieve(accountId) } returns null

        val result = coordinator.syncCalendar(testCalendar)

        assertEquals(0, result.pulled)
        assertEquals(0, result.pushed)
        assertTrue(result.errors.any { it.contains("credentials") })
    }

    // ── Helpers ───────────────────────────────────────────────────

    private fun icsEvent(uid: String, summary: String, start: String, end: String): String {
        return listOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Dcal//Test//EN",
            "BEGIN:VEVENT",
            "UID:$uid",
            "SUMMARY:$summary",
            "DTSTART:$start",
            "DTEND:$end",
            "END:VEVENT",
            "END:VCALENDAR",
        ).joinToString("\r\n")
    }
}
