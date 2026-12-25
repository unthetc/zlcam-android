package com.github.zlwatermarkcamera.api

/** Location snapshot. */
data class LocationSnapshot(
    val line: String,
    val latitude: Double,
    val longitude: Double,
)

/** Host location for the watermark. */
fun interface LocationLinePort {
    /** Resolve address + WGS84. */
    suspend fun resolve(): LocationSnapshot?
}
