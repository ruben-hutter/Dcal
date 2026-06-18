package com.dcal.data.remote

import com.dcal.data.remote.model.CalDavCalendar
import com.dcal.data.remote.model.CalDavCredentials
import com.dcal.data.remote.model.FetchResult
import com.dcal.data.remote.model.SyncCollectionResult
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A self-contained CalDAV client built on OkHttp.
 *
 * Implements the CalDAV subset needed for Dcal:
 * - Discovery: `/.well-known/caldav` → PROPFIND principal → PROPFIND calendar-home
 * - Listing: PROPFIND on calendar home → discovered calendars
 * - Sync: RFC 6578 sync-collection REPORT (with PROPFIND etag fallback)
 * - CRUD: GET / PUT (If-Match) / DELETE (If-Match)
 *
 * All requests use HTTP Basic auth with Nextcloud app passwords (MVP).
 */
@Singleton
class CalDavClient @Inject constructor(
    private val httpClient: OkHttpClient,
) {

    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val icsMediaType = "text/calendar; charset=utf-8".toMediaType()

    // ─── Discovery ─────────────────────────────────────────────────

    /**
     * Discover the CalDAV principal URL from a server base URL.
     *
     * Follows `/.well-known/caldav` (which typically redirects to the
     * actual CalDAV endpoint), then PROPFINDs for `current-user-principal`.
     *
     * @return the principal URL, or null if discovery fails.
     */
    suspend fun discoverPrincipal(baseUrl: String, creds: CalDavCredentials): String? {
        val wellKnown = baseUrl.trimEnd('/') + "/.well-known/caldav"

        // Try .well-known/caldav first (RFC 6764), following redirects manually
        val response = execute(wellKnown, "PROPFIND", creds, CalDavXml.propfindPrincipal(), depth = "0")
        val effectiveUrl = response.request.url.toString()
        val body = response.body?.string()

        if (body != null) {
            val principal = CalDavXml.parsePrincipalHref(body)
            if (principal != null) {
                return CalDavXml.resolveUrl(baseUrl, principal)
            }
        }

        // Fallback: try the standard Nextcloud DAV path directly
        val ncDavRoot = baseUrl.trimEnd('/') + "/remote.php/dav/"
        val fallbackResp = execute(ncDavRoot, "PROPFIND", creds, CalDavXml.propfindPrincipal(), depth = "0")
        val fallbackBody = fallbackResp.body?.string()
        if (fallbackBody != null) {
            val principal = CalDavXml.parsePrincipalHref(fallbackBody)
            if (principal != null) {
                return CalDavXml.resolveUrl(baseUrl, principal)
            }
        }

        return null
    }

    /**
     * Discover the calendar-home-set URL from a principal URL.
     */
    suspend fun discoverCalendarHome(principalUrl: String, creds: CalDavCredentials): String? {
        val response = execute(principalUrl, "PROPFIND", creds, CalDavXml.propfindCalendarHomeSet(), depth = "0")
        val body = response.body?.string() ?: return null
        val homeSet = CalDavXml.parseCalendarHomeSet(body) ?: return null
        return CalDavXml.resolveUrl(principalUrl, homeSet)
    }

    /**
     * List all calendar collections in a calendar home.
     */
    suspend fun discoverCalendars(calendarHomeUrl: String, creds: CalDavCredentials): List<CalDavCalendar> {
        val response = execute(calendarHomeUrl, "PROPFIND", creds, CalDavXml.propfindCalendars(), depth = "1")
        val body = response.body?.string() ?: return emptyList()
        return CalDavXml.parseCalendars(body, calendarHomeUrl)
    }

    /**
     * Convenience: discover principal + calendar home + calendars in one call.
     */
    suspend fun discoverAllCalendars(baseUrl: String, creds: CalDavCredentials): List<CalDavCalendar> {
        val principal = discoverPrincipal(baseUrl, creds) ?: return emptyList()
        val home = discoverCalendarHome(principal, creds) ?: return emptyList()
        return discoverCalendars(home, creds)
    }

    // ─── Sync ─────────────────────────────────────────────────────

    /**
     * Perform a sync-collection REPORT (RFC 6578).
     *
     * If [syncToken] is null, fetches ALL resources (initial sync).
     * Returns changed/deleted hrefs and the new sync token.
     */
    suspend fun syncCollection(
        calendarUrl: String,
        syncToken: String?,
        creds: CalDavCredentials,
    ): SyncCollectionResult {
        val body = CalDavXml.syncCollection(syncToken)
        val response = execute(calendarUrl, "REPORT", creds, body)
        val responseBody = response.body?.string() ?: return SyncCollectionResult(null, emptyList(), emptyList())
        return CalDavXml.parseSyncCollection(responseBody)
    }

    /**
     * Fallback: PROPFIND to get all hrefs + etags (when sync-collection is not supported).
     */
    suspend fun getAllEtags(calendarUrl: String, creds: CalDavCredentials): List<com.dcal.data.remote.model.CalDavResource> {
        val response = execute(calendarUrl, "PROPFIND", creds, CalDavXml.propfindEtags(), depth = "1")
        val body = response.body?.string() ?: return emptyList()
        return CalDavXml.parseResources(body)
    }

    // ─── CRUD ─────────────────────────────────────────────────────

    /**
     * GET a single event resource.
     */
    suspend fun get(href: String, creds: CalDavCredentials): FetchResult? = withContext(Dispatchers.IO) {
        val request = buildRequest(href, "GET", creds).build()
        val response = httpClient.newCall(request).execute()
        if (!response.isSuccessful) return@withContext null
        val body = response.body?.string() ?: return@withContext null
        return@withContext FetchResult(href, response.header("ETag"), body)
    }

    /**
     * PUT a VEVENT resource.
     *
     * For new events: [ifMatch] should be null.
     * For updates: [ifMatch] should be the current ETag (optimistic concurrency).
     *
     * @return the new ETag from the server response, or null.
     */
    suspend fun put(href: String, icsContent: String, ifMatch: String?, creds: CalDavCredentials): String? = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(href)
            .header("Authorization", Credentials.basic(creds.username, creds.password))
            .put(icsContent.toRequestBody(icsMediaType))

        if (ifMatch != null) {
            builder.header("If-Match", ifMatch)
        }

        val response = httpClient.newCall(builder.build()).execute()
        if (response.code !in 200..299) {
            throw CalDavException("PUT failed: HTTP ${response.code} ${response.message}")
        }
        return@withContext response.header("ETag")
    }

    /**
     * DELETE a VEVENT resource.
     *
     * Uses [ifMatch] for optimistic concurrency. A 412 Precondition Failed
     * means the server has a newer version — caller should re-pull.
     */
    suspend fun delete(href: String, ifMatch: String?, creds: CalDavCredentials): Boolean = withContext(Dispatchers.IO) {
        val builder = buildRequest(href, "DELETE", creds)
        if (ifMatch != null) {
            builder.header("If-Match", ifMatch)
        }
        val response = httpClient.newCall(builder.build()).execute()
        return@withContext response.code in 200..299 || response.code == 204
    }

    // ─── HTTP plumbing ────────────────────────────────────────────

    /**
     * Execute a WebDAV method (PROPFIND, REPORT) with manual redirect handling.
     *
     * OkHttp changes PROPFIND to GET on 301/302 redirects (per HTTP spec).
     * We handle redirects ourselves to preserve the method and auth header.
     */
    private suspend fun execute(
        url: String,
        method: String,
        creds: CalDavCredentials,
        body: String,
        depth: String = "1",
        maxRedirects: Int = 5,
    ): Response = withContext(Dispatchers.IO) {
        val requestBody = body.toRequestBody(xmlMediaType)
        var currentUrl = url

        repeat(maxRedirects) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("Authorization", Credentials.basic(creds.username, creds.password))
                .header("Depth", depth)
                .method(method, requestBody)
                .build()

            val response = httpClient.newCall(request).execute()

            if (response.code in 300..399) {
                val location = response.header("Location")
                response.close()
                if (location != null) {
                    currentUrl = CalDavXml.resolveUrl(currentUrl, location)
                    // Reverse proxies (e.g. Caddy/nginx) may generate http:// redirect
                    // URLs even when the original request was HTTPS. Upgrade to match.
                    if (url.startsWith("https") && currentUrl.startsWith("http://")) {
                        currentUrl = "https://" + currentUrl.removePrefix("http://")
                    }
                    return@repeat
                }
            }

            return@withContext response
        }

        throw CalDavException("Too many redirects (>$maxRedirects) for $url")
    }

    private fun buildRequest(url: String, method: String, creds: CalDavCredentials): Request.Builder {
        val authHeader = Credentials.basic(creds.username, creds.password)
        return Request.Builder()
            .url(url)
            .header("Authorization", authHeader)
            .method(method, null)
    }

    companion object {
        /**
         * Create a pre-configured OkHttpClient for CalDAV.
         * Used by the Hilt module.
         */
        fun createOkHttpClient(
            connectTimeoutSec: Long = 30,
            readTimeoutSec: Long = 30,
        ): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)  // We handle redirects manually to preserve PROPFIND method + auth
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Thrown when a CalDAV operation fails (non-2xx HTTP response, parse error, etc.)
 */
class CalDavException(message: String, cause: Throwable? = null) : Exception(message, cause)
