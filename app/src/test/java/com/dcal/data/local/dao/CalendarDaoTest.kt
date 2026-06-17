package com.dcal.data.local.dao

import app.cash.turbine.test
import com.dcal.data.local.TestDatabaseFactory
import com.dcal.data.local.entity.AccountEntity
import com.dcal.data.local.entity.CalendarEntity
import com.dcal.domain.model.AuthType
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
class CalendarDaoTest {

    private lateinit var db: com.dcal.data.local.DcalDatabase
    private lateinit var dao: CalendarDao
    private var accountId: Long = 0

    private fun calendar(
        name: String = "Personal",
        visible: Boolean = true,
        color: Long = 0xFF2196F3,
    ) = CalendarEntity(
        accountId = accountId,
        url = "https://nc.example/cal/$name/",
        displayName = name,
        color = color,
        isVisible = visible,
    )

    @Before
    fun setUp() = kotlinx.coroutines.runBlocking {
        db = TestDatabaseFactory.createInMemory()
        dao = db.calendarDao()
        accountId = db.accountDao().insert(
            AccountEntity(
                name = "Test",
                baseUrl = "https://nc.example",
                username = "me",
                encryptedSecret = "blob",
                authType = AuthType.BASIC,
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `insert and getById`() = runTest {
        val id = dao.insert(calendar("Work"))
        val loaded = dao.getById(id)
        assertNotNull(loaded)
        assertEquals("Work", loaded!!.displayName)
        assertEquals(0xFF2196F3, loaded.color)
    }

    @Test
    fun `observeByAccount emits calendars for that account`() = runTest {
        dao.observeByAccount(accountId).test {
            assertTrue(awaitItem().isEmpty())
            dao.insert(calendar("Work"))
            dao.insert(calendar("Personal"))
            // Room may emit intermediate states; skip until we see 2 items
            var items = awaitItem()
            while (items.size < 2) items = awaitItem()
            assertEquals(2, items.size)
            assertEquals("Personal", items[0].displayName) // ASC by displayName
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeVisible filters hidden calendars`() = runTest {
        dao.observeVisible().test {
            assertTrue(awaitItem().isEmpty())
            dao.insert(calendar("Visible", visible = true))
            dao.insert(calendar("Hidden", visible = false))
            val items = awaitItem()
            assertEquals(1, items.size)
            assertEquals("Visible", items[0].displayName)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `updateSyncState sets sync token and timestamp`() = runTest {
        val id = dao.insert(calendar())
        val now = System.currentTimeMillis()
        dao.updateSyncState(id, syncToken = "token-abc", ctag = "ctag-1", lastSyncAt = now)
        val loaded = dao.getById(id)!!
        assertEquals("token-abc", loaded.syncToken)
        assertEquals("ctag-1", loaded.ctag)
        assertEquals(now, loaded.lastSyncAt)
        assertNull(loaded.lastSyncError)
    }

    @Test
    fun `updateSyncState can store error`() = runTest {
        val id = dao.insert(calendar())
        dao.updateSyncState(id, syncToken = null, ctag = null, lastSyncAt = 0L, error = "503 Service Unavailable")
        val loaded = dao.getById(id)!!
        assertEquals("503 Service Unavailable", loaded.lastSyncError)
    }

    @Test
    fun `setVisible toggles visibility`() = runTest {
        val id = dao.insert(calendar(visible = true))
        dao.setVisible(id, false)
        assertEquals(false, dao.getById(id)!!.isVisible)
        dao.setVisible(id, true)
        assertEquals(true, dao.getById(id)!!.isVisible)
    }

    @Test
    fun `deleting account cascades to calendars`() = runTest {
        dao.insert(calendar("A"))
        dao.insert(calendar("B"))
        assertEquals(2, dao.getByAccount(accountId).size)
        db.accountDao().delete(
            db.accountDao().getById(accountId)!!,
        )
        assertEquals(0, dao.getByAccount(accountId).size)
        assertNull(db.accountDao().getById(accountId))
    }
}
