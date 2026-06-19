package com.dcal.data.remote

import com.dcal.data.remote.model.CalDavCredentials
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking

/**
 * Integration test against a REAL Nextcloud instance.
 *
 * This test is SKIPPED unless the following environment variables are set:
 *
 * ```
 * DCAL_TEST_NC_URL=https://your-nextcloud.example.com
 * DCAL_TEST_NC_USER=your-username
 * DCAL_TEST_NC_PASS=your-app-password
 * ```
 *
 * To run it (secrets come from `pass` via `.envrc`; see repo root README):
 *
 * ```bash
 * # one-time host setup (pass + gnupg installed on host, GPG key exists):
 * #   pass init <gpg-id>
 * #   pass insert dcal/nextcloud/url
 * #   pass insert dcal/nextcloud/user
 * #   pass insert dcal/nextcloud/pass
 * ./gradlew :app:testDebugUnitTest --tests "com.dcal.data.remote.NextcloudIntegrationTest"
 * ```
 *
 * **IMPORTANT:** This test performs READ-ONLY operations (discovery + listing).
 * It does NOT create, modify, or delete any events on your server.
 */
class NextcloudIntegrationTest {

    private val ncUrl = System.getenv("DCAL_TEST_NC_URL")
    private val ncUser = System.getenv("DCAL_TEST_NC_USER")
    private val ncPass = System.getenv("DCAL_TEST_NC_PASS")

    private lateinit var client: CalDavClient
    private lateinit var creds: CalDavCredentials

    @Before
    fun setUp() {
        // Skip all tests if credentials are not configured
        assumeNotNull("Set DCAL_TEST_NC_URL env var", ncUrl)
        assumeNotNull("Set DCAL_TEST_NC_USER env var", ncUser)
        assumeNotNull("Set DCAL_TEST_NC_PASS env var", ncPass)

        val httpClient = CalDavClient.createOkHttpClient(
            connectTimeoutSec = 15,
            readTimeoutSec = 15,
        )
        client = CalDavClient(httpClient)
        creds = CalDavCredentials(ncUser!!, ncPass!!)
    }

    @Test
    fun `discover principal URL`() = runBlocking {
        val principal = client.discoverPrincipal(ncUrl!!, creds)
        assertNotNull("Principal URL should be discovered", principal)
        println("Discovered principal: $principal")
    }

    @Test
    fun `discover calendar home`() = runBlocking {
        val principal = client.discoverPrincipal(ncUrl!!, creds)
        assumeNotNull("Principal must be discovered first", principal)

        val home = client.discoverCalendarHome(principal!!, creds)
        assertNotNull("Calendar home URL should be discovered", home)
        println("Discovered calendar home: $home")
    }

    @Test
    fun `list all calendars`() = runBlocking {
        val calendars = client.discoverAllCalendars(ncUrl!!, creds)
        assertFalse("Should find at least one calendar", calendars.isEmpty())

        println("\nDiscovered ${calendars.size} calendar(s):")
        for (cal in calendars) {
            println("  - ${cal.displayName ?: "(unnamed)"}")
            println("    URL: ${cal.url}")
            println("    Color: ${cal.color}")
            println("    CTag: ${cal.ctag}")
            println("    SyncToken: ${cal.syncToken}")
            println("    Supports VEVENT: ${cal.supportsVEvents}")
        }
    }

    @Test
    fun `initial sync-collection returns all events`() = runBlocking {
        val calendars = client.discoverAllCalendars(ncUrl!!, creds)
        assumeTrue("Need at least one calendar", calendars.isNotEmpty())

        val cal = calendars.first()
        println("\nTesting sync-collection on: ${cal.displayName}")

        val result = client.syncCollection(cal.url, null, creds)
        assertNotNull("Should get a sync token", result.syncToken)
        println("Initial sync token: ${result.syncToken}")
        println("Changed resources: ${result.changed.size}")
        println("Deleted resources: ${result.deleted.size}")

        // If there are events, try fetching the first one
        if (result.changed.isNotEmpty()) {
            val firstRes = result.changed.first()
            val fullUrl = CalDavXml.resolveUrl(cal.url, firstRes.href)
            val fetched = client.get(fullUrl, creds)
            assertNotNull("Should be able to GET an event", fetched)
            println("\nFetched event (${firstRes.href}):")
            println(fetched!!.icsContent.take(200) + "...")
        }
    }

    @Test
    fun `etag-based listing works as fallback`() = runBlocking {
        val calendars = client.discoverAllCalendars(ncUrl!!, creds)
        assumeTrue("Need at least one calendar", calendars.isNotEmpty())

        val cal = calendars.first()
        val resources = client.getAllEtags(cal.url, creds)
        println("\nPROPFIND etags found ${resources.size} resources")
        for (res in resources.take(5)) {
            println("  ${res.href} → ${res.etag}")
        }
    }
}
