package com.dcal.data.remote.model

/**
 * A discovered CalDAV calendar collection.
 *
 * Maps to a [com.dcal.domain.model.Calendar] after sync setup.
 */
data class CalDavCalendar(
    val url: String,
    val displayName: String?,
    val color: Long?,
    val ctag: String?,
    val syncToken: String?,
    val supportsVEvents: Boolean,
    val description: String?,
)

/**
 * A single resource (VEVENT) returned by a PROPFIND or sync-collection.
 */
data class CalDavResource(
    val href: String,
    val etag: String?,
)

/**
 * Result of an RFC 6578 sync-collection REPORT.
 *
 * @property syncToken the new sync token to persist for the next sync.
 * @property changed resources that are new or modified (need GET).
 * @property deleted hrefs that were removed from the server.
 */
data class SyncCollectionResult(
    val syncToken: String?,
    val changed: List<CalDavResource>,
    val deleted: List<String>,
)

/**
 * Outcome of a single GET request for an event resource.
 */
data class FetchResult(
    val href: String,
    val etag: String?,
    val icsContent: String,
)

/**
 * HTTP credentials for CalDAV requests.
 */
data class CalDavCredentials(
    val username: String,
    val password: String,
)
