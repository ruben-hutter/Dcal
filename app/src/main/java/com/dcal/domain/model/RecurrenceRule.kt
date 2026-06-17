package com.dcal.domain.model

/**
 * Lightweight wrapper around the raw RRULE string (RFC 5545 §3.3.10).
 *
 * Phase 1 stores the rule verbatim; Phase 8 integrates lib-recur to expand
 * occurrences for the visible window. Keeping a typed wrapper now avoids
 * String-typing everywhere and gives us a stable extension point.
 *
 * Example: `FREQ=WEEKLY;BYDAY=MO,WE,FR;UNTIL=20251231T235959Z`
 */
@JvmInline
value class RecurrenceRule(val raw: String) {

    /** Convenience: true when the underlying string is blank. */
    fun isEmpty(): Boolean = raw.isBlank()

    companion object {
        val NONE = RecurrenceRule("")
    }
}
