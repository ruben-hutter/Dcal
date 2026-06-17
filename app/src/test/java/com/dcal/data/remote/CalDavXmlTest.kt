package com.dcal.data.remote

import com.dcal.data.remote.model.CalDavCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalDavXmlTest {

    // ─── URL resolution ───────────────────────────────────────────

    @Test
    fun `resolveUrl handles absolute URLs`() {
        val result = CalDavXml.resolveUrl(
            "https://cloud.example.com/remote.php/dav",
            "https://cloud.example.com/remote.php/dav/calendars/user/personal/",
        )
        assertEquals("https://cloud.example.com/remote.php/dav/calendars/user/personal/", result)
    }

    @Test
    fun `resolveUrl handles absolute paths`() {
        val result = CalDavXml.resolveUrl(
            "https://cloud.example.com",
            "/remote.php/dav/calendars/user/personal/",
        )
        assertEquals("https://cloud.example.com/remote.php/dav/calendars/user/personal/", result)
    }

    @Test
    fun `resolveUrl handles relative paths`() {
        val result = CalDavXml.resolveUrl(
            "https://cloud.example.com/remote.php/dav/principals/users/john/",
            "calendars/",
        )
        assertEquals("https://cloud.example.com/remote.php/dav/principals/users/john/calendars/", result)
    }

    @Test
    fun `resolveUrl strips trailing slash from base`() {
        val result = CalDavXml.resolveUrl("https://cloud.example.com/", "/path")
        assertEquals("https://cloud.example.com/path", result)
    }

    // ─── Request body builders ────────────────────────────────────

    @Test
    fun `propfindPrincipal contains current-user-principal`() {
        val xml = CalDavXml.propfindPrincipal()
        assertTrue(xml.contains("propfind"))
        assertTrue(xml.contains("current-user-principal"))
    }

    @Test
    fun `propfindCalendarHomeSet contains calendar-home-set`() {
        val xml = CalDavXml.propfindCalendarHomeSet()
        assertTrue(xml.contains("calendar-home-set"))
    }

    @Test
    fun `propfindCalendars requests displayname, color, ctag, sync-token`() {
        val xml = CalDavXml.propfindCalendars()
        assertTrue(xml.contains("displayname"))
        assertTrue(xml.contains("calendar-color"))
        assertTrue(xml.contains("getctag"))
    }

    @Test
    fun `syncCollection with null token requests initial sync`() {
        val xml = CalDavXml.syncCollection(null)
        assertTrue(xml.contains("sync-collection"))
        assertTrue(xml.contains("<d:sync-token/>"))
    }

    @Test
    fun `syncCollection with token includes the token value`() {
        val xml = CalDavXml.syncCollection("abc-123-token")
        assertTrue(xml.contains("sync-collection"))
        assertTrue(xml.contains("abc-123-token"))
    }

    // ─── Response parsing ────────────────────────────────────────

    @Test
    fun `parsePrincipalHref extracts href from PROPFIND response`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/.well-known/caldav</d:href>
                <d:propstat>
                  <d:prop>
                    <d:current-user-principal>
                      <d:href>/remote.php/dav/principals/users/john/</d:href>
                    </d:current-user-principal>
                  </d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val principal = CalDavXml.parsePrincipalHref(xml)
        assertEquals("/remote.php/dav/principals/users/john/", principal)
    }

    @Test
    fun `parsePrincipalHref returns null when absent`() {
        val xml = """<d:multistatus xmlns:d="DAV:"><d:response><d:href>/</d:href></d:response></d:multistatus>"""
        assertNull(CalDavXml.parsePrincipalHref(xml))
    }

    @Test
    fun `parseCalendarHomeSet extracts href`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:response>
                <d:href>/remote.php/dav/principals/users/john/</d:href>
                <d:propstat>
                  <d:prop>
                    <c:calendar-home-set>
                      <d:href>/remote.php/dav/calendars/john/</d:href>
                    </c:calendar-home-set>
                  </d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val home = CalDavXml.parseCalendarHomeSet(xml)
        assertEquals("/remote.php/dav/calendars/john/", home)
    }

    @Test
    fun `parseCalendars extracts calendar collections`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/" xmlns:a="http://apple.com/ns/ical/">
              <d:response>
                <d:href>/remote.php/dav/calendars/john/</d:href>
                <d:propstat>
                  <d:prop>
                    <d:resourcetype>
                      <d:collection/>
                    </d:resourcetype>
                  </d:prop>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/remote.php/dav/calendars/john/personal/</d:href>
                <d:propstat>
                  <d:prop>
                    <d:displayname>Personal</d:displayname>
                    <d:resourcetype>
                      <d:collection/>
                      <c:calendar/>
                    </d:resourcetype>
                    <a:calendar-color>#FF2196F3</a:calendar-color>
                    <cs:getctag>ctag-abc123</cs:getctag>
                  </d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val calendars = CalDavXml.parseCalendars(xml, "https://cloud.example.com")
        assertEquals(1, calendars.size) // Only the calendar, not the collection root

        val cal = calendars[0]
        assertEquals("https://cloud.example.com/remote.php/dav/calendars/john/personal/", cal.url)
        assertEquals("Personal", cal.displayName)
        assertNotNull(cal.color)
        assertEquals("ctag-abc123", cal.ctag)
    }

    @Test
    fun `parseResources extracts hrefs and etags`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/remote.php/dav/calendars/john/event-1.ics</d:href>
                <d:propstat>
                  <d:prop>
                    <d:getetag>"etag-1"</d:getetag>
                  </d:prop>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/remote.php/dav/calendars/john/event-2.ics</d:href>
                <d:propstat>
                  <d:prop>
                    <d:getetag>"etag-2"</d:getetag>
                  </d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val resources = CalDavXml.parseResources(xml)
        assertEquals(2, resources.size)
        assertEquals("/remote.php/dav/calendars/john/event-1.ics", resources[0].href)
        assertEquals("etag-1", resources[0].etag)
    }

    @Test
    fun `parseSyncCollection extracts token, changes, and deletions`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:">
              <d:sync-token>http://example.com/sync/token-002</d:sync-token>
              <d:response>
                <d:href>/calendars/john/new-event.ics</d:href>
                <d:propstat>
                  <d:prop>
                    <d:getetag>"new-etag"</d:getetag>
                  </d:prop>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/calendars/john/old-event.ics</d:href>
                <d:propstat>
                  <d:prop/>
                  <d:status>HTTP/1.1 404 Not Found</d:status>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val result = CalDavXml.parseSyncCollection(xml)
        assertEquals("http://example.com/sync/token-002", result.syncToken)
        assertEquals(1, result.changed.size)
        assertEquals("/calendars/john/new-event.ics", result.changed[0].href)
        assertEquals("new-etag", result.changed[0].etag)
        assertEquals(1, result.deleted.size)
        assertEquals("/calendars/john/old-event.ics", result.deleted[0])
    }

    @Test
    fun `parseSyncCollection handles empty sync token for initial sync`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:">
              <d:sync-token>initial-token-001</d:sync-token>
              <d:response>
                <d:href>/calendars/john/event.ics</d:href>
                <d:propstat>
                  <d:prop><d:getetag>"abc"</d:getetag></d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val result = CalDavXml.parseSyncCollection(xml)
        assertEquals("initial-token-001", result.syncToken)
        assertEquals(1, result.changed.size)
        assertEquals(0, result.deleted.size)
    }

    @Test
    fun `parseCalendars handles calendar without color or ctag`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:response>
                <d:href>/remote.php/dav/calendars/john/work/</d:href>
                <d:propstat>
                  <d:prop>
                    <d:resourcetype>
                      <d:collection/>
                      <c:calendar/>
                    </d:resourcetype>
                  </d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val calendars = CalDavXml.parseCalendars(xml, "https://cloud.example.com")
        assertEquals(1, calendars.size)
        assertNull(calendars[0].color)
        assertNull(calendars[0].ctag)
        assertNull(calendars[0].displayName)
    }
}
