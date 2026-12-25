package com.github.zlwatermarkcamera.model

import java.util.Locale
import kotlin.math.abs

/** Pixel-bake metadata. */
data class WatermarkMeta(
    val timeLine: String,
    val locationLine: String?,
    val weatherLine: String?,
    val customLine: String?,
    val skinId: WatermarkSkinId = WatermarkSkinId.CLASSIC,
    val logoEnabled: Boolean = false,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    /** Non-empty text rows. */
    fun textLines(): List<String> = buildList {
        add(timeLine)
        locationLine?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        weatherLine?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        customLine?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
    }

    /** Coordinate line. */
    fun coordLine(): String? {
        val lat = latitude ?: return null
        val lon = longitude ?: return null
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return String.format(
            Locale.US,
            "%.5f°%s  %.5f°%s",
            abs(lat),
            ns,
            abs(lon),
            ew,
        )
    }

    /** HH:mm portion of [timeLine]. */
    fun clockPart(): String = timeLine.substringAfterLast(' ').ifEmpty { timeLine }

    /** Date from time line. */
    fun datePart(): String? =
        timeLine.substringBeforeLast(' ').takeIf { it.isNotEmpty() && it != timeLine }
}
