package com.dcal.data.sync

/**
 * Aggregated result of syncing a single calendar.
 */
data class SyncResult(
    val calendarId: Long,
    val calendarName: String,
    val pulled: Int = 0,
    val pushed: Int = 0,
    val deleted: Int = 0,
    val conflicts: Int = 0,
    val errors: List<String> = emptyList(),
) {
    val ok: Boolean get() = errors.isEmpty()
    val summary: String
        get() = "$calendarName: +$pulled ↑$pushed ×$deleted${if (conflicts > 0) " !$conflicts conflicts" else ""}"
}

/**
 * Aggregated result of syncing all calendars for all accounts.
 */
data class FullSyncResult(
    val results: List<SyncResult>,
) {
    val totalPulled: Int get() = results.sumOf { it.pulled }
    val totalPushed: Int get() = results.sumOf { it.pushed }
    val totalDeleted: Int get() = results.sumOf { it.deleted }
    val totalErrors: Int get() = results.sumOf { it.errors.size }
    val hasErrors: Boolean get() = results.any { !it.ok }
}
