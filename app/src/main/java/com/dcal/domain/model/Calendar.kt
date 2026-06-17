package com.dcal.domain.model

/**
 * A CalDAV calendar collection (RFC 4791 §5.3).
 *
 * Each calendar belongs to exactly one [Account] and holds VEVENT resources.
 */
data class Calendar(
    val id: Long = 0,
    val accountId: Long,
    val url: String,
    val displayName: String,
    val color: Long? = null,
    val description: String? = null,
    val syncToken: String? = null,
    val ctag: String? = null,
    val supportsVEvents: Boolean = true,
    val isVisible: Boolean = true,
    val lastSyncAt: Long? = null,
    val lastSyncError: String? = null,
)
