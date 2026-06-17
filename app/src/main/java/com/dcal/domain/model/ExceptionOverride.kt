package com.dcal.domain.model

/**
 * An override for a single occurrence of a recurring event (RFC 5545
 * RECURRENCE-ID, §3.8.4.4).
 *
 * The [recurrenceIdMillis] identifies *which* occurrence is overridden (the
 * original DTSTART of that occurrence). The [overrideEvent] holds the modified
 * fields for that specific instance.
 *
 * Phase 1 models the structure; population happens in Phase 2 (iCalendar
 * mapping) and expansion in Phase 8 (lib-recur).
 */
data class ExceptionOverride(
    val id: Long = 0,
    val parentEventId: Long,
    val recurrenceIdMillis: Long,
    val overrideEventId: Long,
)
