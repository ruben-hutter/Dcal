package com.dcal.domain.model

/**
 * Geographic coordinates from the GEO property (RFC 5545 §3.8.1.6).
 *
 * Stored as decimal degrees: latitude [-90, 90], longitude [-180, 180].
 */
data class Geo(
    val latitude: Double,
    val longitude: Double,
)
