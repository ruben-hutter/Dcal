package com.dcal.data.remote

import com.dcal.data.remote.model.CalDavCalendar
import com.dcal.data.remote.model.CalDavResource
import com.dcal.data.remote.model.SyncCollectionResult

/**
 * Builds and parses the XML used by CalDAV / WebDAV (RFC 4791, RFC 4918).
 *
 * All methods produce/parse raw XML strings — no external XML library needed.
 * The DAV namespace is `DAV:` and the CalDAV namespace is
 * `urn:ietf:params:xml:ns:caldav`.
 */
object CalDavXml {

    private const val DAV = "DAV:"
    private const val CALDAV = "urn:ietf:params:xml:ns:caldav"
    private const val APPLE_CALDAV = "http://apple.com/ns/ical/"
    private const val CALENDARSERVER = "http://calendarserver.org/ns/"

    // ─── Request body builders ────────────────────────────────────

    /**
     * PROPFIND body to discover the current-user-principal from a base URL.
     * Used after following `/.well-known/caldav`.
     */
    fun propfindPrincipal(): String = """<?xml version="1.0" encoding="UTF-8"?>
        |<d:propfind xmlns:d="$DAV">
        |  <d:prop>
        |    <d:current-user-principal/>
        |  </d:prop>
        |</d:propfind>
    """.trimMargin()

    /**
     * PROPFIND body to get the calendar-home-set URL from a principal URL.
     */
    fun propfindCalendarHomeSet(): String = """<?xml version="1.0" encoding="UTF-8"?>
        |<d:propfind xmlns:d="$DAV" xmlns:c="$CALDAV">
        |  <d:prop>
        |    <c:calendar-home-set/>
        |  </d:prop>
        |</d:propfind>
    """.trimMargin()

    /**
     * PROPFIND body to list calendar collections in a calendar home.
     * Requests display name, color, CTag, sync token, and calendar support.
     */
    fun propfindCalendars(): String = """<?xml version="1.0" encoding="UTF-8"?>
        |<d:propfind xmlns:d="$DAV" xmlns:c="$CALDAV" xmlns:a="$APPLE_CALDAV" xmlns:cs="$CALENDARSERVER">
        |  <d:prop>
        |    <d:displayname/>
        |    <d:resourcetype/>
        |    <a:calendar-color/>
        |    <cs:getctag/>
        |    <c:supported-calendar-component-set/>
        |    <d:current-user-privilege-set/>
        |    <c:supported-report-set/>
        |  </d:prop>
        |</d:propfind>
    """.trimMargin()

    /**
     * PROPFIND body to get ETags for all event resources in a calendar.
     * Used as a fallback when sync-collection is not supported.
     */
    fun propfindEtags(): String = """<?xml version="1.0" encoding="UTF-8"?>
        |<d:propfind xmlns:d="$DAV">
        |  <d:prop>
        |    <d:getetag/>
        |  </d:prop>
        |</d:propfind>
    """.trimMargin()

    /**
     * sync-collection REPORT body (RFC 6578).
     *
     * If [syncToken] is null, the server returns ALL resources (initial sync).
     * Otherwise, only changed/removed resources since the token are returned.
     */
    fun syncCollection(syncToken: String? = null): String {
        val tokenElement = syncToken?.let { "<d:sync-token>$it</d:sync-token>" }
            ?: "<d:sync-token/>"
        return """<?xml version="1.0" encoding="UTF-8"?>
            |<d:sync-collection xmlns:d="$DAV">
            |  $tokenElement
            |  <d:prop>
            |    <d:getetag/>
            |  </d:prop>
            |</d:sync-collection>
        """.trimMargin()
    }

    // ─── Response parsers ─────────────────────────────────────────

    /**
     * Extract the current-user-principal href from a PROPFIND response.
     */
    fun parsePrincipalHref(xml: String): String? {
        val regex = Regex("""<[^:]*:current-user-principal[^>]*>\s*<[^:]*:href[^>]*>([^<]+)</[^:]*:href>""")
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    /**
     * Extract the calendar-home-set href from a PROPFIND response.
     */
    fun parseCalendarHomeSet(xml: String): String? {
        val regex = Regex("""<[^:]*:calendar-home-set[^>]*>\s*<[^:]*:href[^>]*>([^<]+)</[^:]*:href>""")
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    /**
     * Parse a multistatus PROPFIND response into a list of discovered calendars.
     *
     * Only responses whose `resourcetype` contains `calendar` are included.
     */
    fun parseCalendars(xml: String, baseUrl: String): List<CalDavCalendar> {
        val responses = splitResponses(xml)
        return responses.mapNotNull { resp -> parseCalendarResponse(resp, baseUrl) }
    }

    /**
     * Parse a multistatus PROPFIND/REPORT response into resource hrefs + etags.
     */
    fun parseResources(xml: String): List<CalDavResource> {
        val responses = splitResponses(xml)
        return responses.mapNotNull { resp ->
            val href = parseHref(resp) ?: return@mapNotNull null
            CalDavResource(href, parseEtag(resp))
        }
    }

    /**
     * Parse a sync-collection REPORT response.
     *
     * Resources with a `status` of `404` (or missing etag) are treated as
     * deleted; the rest are changes to fetch.
     */
    fun parseSyncCollection(xml: String): SyncCollectionResult {
        val syncToken = Regex("""<[^:]*:sync-token[^>]*>([^<]+)</[^:]*:sync-token>""")
            .find(xml)?.groupValues?.getOrNull(1)?.trim()

        val responses = splitResponses(xml)
        val changed = mutableListOf<CalDavResource>()
        val deleted = mutableListOf<String>()

        for (resp in responses) {
            val href = parseHref(resp) ?: continue
            if (isDeletedResponse(resp)) {
                deleted.add(href)
            } else {
                val etag = parseEtag(resp)
                changed.add(CalDavResource(href, etag))
            }
        }

        return SyncCollectionResult(syncToken, changed, deleted)
    }

    // ─── Internal helpers ─────────────────────────────────────────

    private fun splitResponses(xml: String): List<String> {
        val regex = Regex("""<[^:]*:response[^>]*>(.*?)</[^:]*:response>""", RegexOption.DOT_MATCHES_ALL)
        return regex.findAll(xml).map { it.groupValues[1] }.toList()
    }

    private fun parseHref(resp: String): String? {
        val regex = Regex("""<[^:]*:href[^>]*>([^<]+)</[^:]*:href>""")
        return regex.find(resp)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun parseEtag(resp: String): String? {
        val regex = Regex("""<[^:]*:getetag[^>]*>"?([^<"]+)"?</[^:]*:getetag>""")
        return regex.find(resp)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun isDeletedResponse(resp: String): Boolean {
        // A 404 status on the propstat indicates deletion in sync-collection
        return Regex("""404\s*Not\s*Found""", RegexOption.IGNORE_CASE).containsMatchIn(resp)
    }

    private fun isCalendarResource(resp: String): Boolean =
        Regex("""<[^:]*:calendar[^/>]*/?>""").containsMatchIn(resp)

    private fun parseCalendarResponse(resp: String, baseUrl: String): CalDavCalendar? {
        if (!isCalendarResource(resp)) return null

        val href = parseHref(resp) ?: return null
        val fullUrl = resolveUrl(baseUrl, href)

        val displayName = Regex("""<[^:]*:displayname[^>]*>([^<]*)</[^:]*:displayname>""")
            .find(resp)?.groupValues?.getOrNull(1)?.trim()

        val colorStr = Regex("""<[^:]*:calendar-color[^>]*>([^<]*)</[^:]*:calendar-color>""")
            .find(resp)?.groupValues?.getOrNull(1)?.trim()
        val color = colorStr?.let { parseColor(it) }

        val ctag = Regex("""<[^:]*:getctag[^>]*>([^<]*)</[^:]*:getctag>""")
            .find(resp)?.groupValues?.getOrNull(1)?.trim()

        val syncToken = Regex("""<[^:]*:sync-token[^>]*>([^<]*)</[^:]*:sync-token>""")
            .find(resp)?.groupValues?.getOrNull(1)?.trim()

        val supportsVEvents = Regex("""<[^:]*:VEVENT[^/>]*/?>""").containsMatchIn(resp) ||
            !Regex("""<[^:]*:comp[^>]*>""").containsMatchIn(resp) // If no comp-set specified, assume VEVENT supported

        return CalDavCalendar(
            url = fullUrl,
            displayName = displayName,
            color = color,
            ctag = ctag,
            syncToken = syncToken,
            supportsVEvents = supportsVEvents,
            description = null,
        )
    }

    private fun parseColor(value: String): Long? {
        return try {
            // Colors can be "#FF0000" or "#FFFF0000" (ARGB)
            val hex = value.removePrefix("#")
            hex.toLong(16)
        } catch (e: NumberFormatException) {
            null
        }
    }

    /**
     * Resolve a possibly-relative href against a base URL.
     * Handles absolute paths (/remote.php/dav/...), full URLs, and relative paths.
     */
    fun resolveUrl(baseUrl: String, href: String): String {
        return when {
            href.startsWith("http://") || href.startsWith("https://") -> href
            href.startsWith("/") -> {
                val base = baseUrl.substringBefore("://")
                val rest = baseUrl.substringAfter("://")
                val host = rest.substringBefore("/")
                "$base://$host$href"
            }
            else -> {
                val trimmed = baseUrl.trimEnd('/')
                "$trimmed/$href"
            }
        }
    }
}
