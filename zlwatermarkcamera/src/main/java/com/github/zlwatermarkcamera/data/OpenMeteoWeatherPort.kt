package com.github.zlwatermarkcamera.data

import com.github.zlwatermarkcamera.api.WeatherLinePort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Free Open-Meteo current weather. */
class OpenMeteoWeatherPort : WeatherLinePort {

    private data class CacheEntry(val line: String, val atMs: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    override suspend fun resolveLine(latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            val key = "%.2f,%.2f|%s".format(
                Locale.US, latitude, longitude, Locale.getDefault().language,
            )
            val now = System.currentTimeMillis()
            cache[key]?.takeIf { now - it.atMs < CACHE_TTL_MS }?.line?.let { return@withContext it }
            runCatching {
                val url =
                    "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
                        "&current=temperature_2m,weather_code&timezone=auto"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3_000
                    readTimeout = 3_000
                    requestMethod = "GET"
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val current = JSONObject(body).getJSONObject("current")
                val temp = current.getDouble("temperature_2m")
                val code = current.getInt("weather_code")
                val line = "${wmoLabel(code)} ${temp.toInt()}°"
                cache[key] = CacheEntry(line, now)
                line
            }.getOrNull()
        }

    /** Map weather code to label. */
    private fun wmoLabel(code: Int): String {
        val zh = Locale.getDefault().language.startsWith("zh")
        return when (code) {
            0 -> if (zh) "晴" else "Clear"
            1, 2 -> if (zh) "多云" else "Partly cloudy"
            3 -> if (zh) "阴" else "Overcast"
            45, 48 -> if (zh) "雾" else "Fog"
            51, 53, 55, 56, 57 -> if (zh) "毛毛雨" else "Drizzle"
            61, 63, 65, 66, 67 -> if (zh) "雨" else "Rain"
            71, 73, 75, 77 -> if (zh) "雪" else "Snow"
            80, 81, 82 -> if (zh) "阵雨" else "Showers"
            85, 86 -> if (zh) "阵雪" else "Snow showers"
            95, 96, 99 -> if (zh) "雷雨" else "Thunder"
            else -> if (zh) "云" else "Clouds"
        }
    }

    private companion object {
        const val CACHE_TTL_MS = 20 * 60 * 1000L
    }
}
