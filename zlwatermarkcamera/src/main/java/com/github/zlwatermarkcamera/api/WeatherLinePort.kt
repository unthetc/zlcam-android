package com.github.zlwatermarkcamera.api

/** Optional weather line. */
fun interface WeatherLinePort {
    /** Resolve weather text. */
    suspend fun resolveLine(latitude: Double, longitude: Double): String?
}
