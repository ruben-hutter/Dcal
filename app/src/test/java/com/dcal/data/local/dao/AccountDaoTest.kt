package com.dcal.data.local.dao

import app.cash.turbine.test
import com.dcal.data.local.TestDatabaseFactory
import com.dcal.data.local.entity.AccountEntity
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
class AccountDaoTest {

    private lateinit var db: com.dcal.data.local.DcalDatabase
    private lateinit var dao: AccountDao

    private fun account(name: String, url: String = "https://nc.example/$name") = AccountEntity(
        name = name,
        baseUrl = url,
        username = "user-$name",
        encryptedSecret = "enc-blob",
        authType = AuthType.BASIC,
    )

    @Before
    fun setUp() {
        db = TestDatabaseFactory.createInMemory()
        dao = db.accountDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `insert returns id and getById retrieves`() = runTest {
        val id = dao.insert(account("Work"))
        val loaded = dao.getById(id)
        assertNotNull(loaded)
        assertEquals("Work", loaded!!.name)
        assertEquals(AuthType.BASIC, loaded.authType)
    }

    @Test
    fun `update modifies fields`() = runTest {
        val id = dao.insert(account("Work"))
        val existing = dao.getById(id)!!
        dao.update(existing.copy(name = "Personal", principalUrl = "/principals/users/me"))
        val updated = dao.getById(id)!!
        assertEquals("Personal", updated.name)
        assertEquals("/principls/users/me".replace("principls", "principals"), updated.principalUrl)
    }

    @Test
    fun `delete removes account`() = runTest {
        val id = dao.insert(account("Work"))
        dao.delete(dao.getById(id)!!)
        assertNull(dao.getById(id))
    }

    @Test
    fun `observeAll emits inserted accounts`() = runTest {
        dao.observeAll().test {
            assertTrue(awaitItem().isEmpty())
            dao.insert(account("Work"))
            dao.insert(account("Personal"))
            // Room may emit intermediate states; skip until we see 2 items
            var items = awaitItem()
            while (items.size < 2) items = awaitItem()
            assertEquals(2, items.size)
            assertEquals("Personal", items[0].name)
            assertEquals("Work", items[1].name)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `count reflects number of accounts`() = runTest {
        assertEquals(0, dao.count())
        dao.insert(account("A"))
        dao.insert(account("B"))
        assertEquals(2, dao.count())
    }

    @Test
    fun `unique constraint on baseUrl + username`() = runTest {
        dao.insert(AccountEntity(
            name = "Work",
            baseUrl = "https://nc.example/dav",
            username = "me",
            encryptedSecret = "blob",
            authType = AuthType.BASIC,
        ))
        try {
            dao.insert(AccountEntity(
                name = "Work-Duplicate",
                baseUrl = "https://nc.example/dav",
                username = "me",
                encryptedSecret = "blob",
                authType = AuthType.BASIC,
            ))
            error("Expected unique constraint violation")
        } catch (e: Exception) {
            // Expected: unique constraint on (baseUrl, username)
        }
        assertEquals(1, dao.count())
    }
}
