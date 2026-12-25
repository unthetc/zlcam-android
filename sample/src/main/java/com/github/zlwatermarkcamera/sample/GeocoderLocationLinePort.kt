package com.github.zlwatermarkcamera.sample

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.github.zlwatermarkcamera.api.LocationLinePort
import com.github.zlwatermarkcamera.api.LocationSnapshot
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Sample location port. */
class GeocoderLocationLinePort(
    private val appContext: Context,
) : LocationLinePort {

    /** Resolve address and coordinates. */
    @SuppressLint("MissingPermission")
    override suspend fun resolve(): LocationSnapshot? = withTimeoutOrNull(TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            val lm = appContext.getSystemService(LocationManager::class.java) ?: return@withContext null
            val loc = bestLastKnown(lm) ?: awaitSingleFix(lm) ?: return@withContext null
            val line = reverseGeocodeDetailed(loc.latitude, loc.longitude)
                ?: nominatimReverse(loc.latitude, loc.longitude)
                ?: return@withContext null
            LocationSnapshot(line, loc.latitude, loc.longitude)
        }
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnown(lm: LocationManager): Location? =
        lm.getProviders(true).asSequence()
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }

    @SuppressLint("MissingPermission")
    private suspend fun awaitSingleFix(lm: LocationManager): Location? {
        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> lm.getProviders(true).firstOrNull() ?: return null
        }
        return suspendCancellableCoroutine { cont ->
            val main = Handler(Looper.getMainLooper())
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    lm.removeUpdates(this)
                    if (cont.isActive) cont.resume(location)
                }
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            main.post {
                runCatching {
                    lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
            cont.invokeOnCancellation {
                main.post { runCatching { lm.removeUpdates(listener) } }
            }
        }
    }

    private suspend fun reverseGeocodeDetailed(lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.getDefault())
        val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(lat, lon, 5) { addresses ->
                    cont.resume(addresses)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(lat, lon, 5)
        } ?: return null
        return list.mapNotNull { formatAddress(it) }
            .maxByOrNull { it.length }
            ?.takeIf { it.length >= MIN_USEFUL_LEN }
    }

    /** Prefer street-level address. */
    private fun formatAddress(addr: Address): String? {
        val country = addr.countryName?.trim().orEmpty()
        val composed = listOfNotNull(
            addr.featureName?.takeIf { fn ->
                fn.isNotBlank() &&
                    fn != addr.thoroughfare &&
                    fn != addr.locality &&
                    fn != country &&
                    !fn.matches(COORD_LIKE)
            },
            listOfNotNull(addr.thoroughfare, addr.subThoroughfare)
                .joinToString("")
                .trim()
                .takeIf { it.isNotEmpty() },
            addr.subLocality,
            addr.locality,
            addr.subAdminArea,
            addr.adminArea,
        ).map { it.trim() }
            .filter { it.isNotEmpty() && it != country }
            .distinct()
        if (composed.isNotEmpty()) {
            return composed.joinToString(if (Locale.getDefault().language.startsWith("zh")) "" else ", ")
        }
        val line0 = addr.getAddressLine(0)?.trim().orEmpty()
        if (line0.isEmpty() || line0 == country || line0.length < MIN_USEFUL_LEN) return null
        return line0.removeSuffix(country).trim(',', '，', ' ', '·')
            .takeIf { it.length >= MIN_USEFUL_LEN } ?: line0
    }

    /** Fallback reverse geocode. */
    private fun nominatimReverse(lat: Double, lon: Double): String? = runCatching {
        val lang = Locale.getDefault().toLanguageTag()
        val q = "https://nominatim.openstreetmap.org/reverse?format=jsonv2" +
            "&lat=${URLEncoder.encode(lat.toString(), "UTF-8")}" +
            "&lon=${URLEncoder.encode(lon.toString(), "UTF-8")}" +
            "&accept-language=${URLEncoder.encode(lang, "UTF-8")}"
        val conn = (URL(q).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 4_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "zlwatermarkcamera-sample/0.1")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val root = JSONObject(body)
        val display = root.optString("display_name").trim()
        if (display.length >= MIN_USEFUL_LEN) return@runCatching display
        val addr = root.optJSONObject("address") ?: return@runCatching null
        val parts = listOf(
            "road", "pedestrian", "neighbourhood", "suburb",
            "district", "city_district", "town", "city", "county", "state",
        ).mapNotNull { key -> addr.optString(key).trim().takeIf { it.isNotEmpty() } }
            .distinct()
        parts.joinToString(if (Locale.getDefault().language.startsWith("zh")) "" else ", ")
            .takeIf { it.length >= MIN_USEFUL_LEN }
    }.getOrNull()

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val MIN_USEFUL_LEN = 4
        val COORD_LIKE = Regex("""^-?\d+(\.\d+)?$""")
    }
}
