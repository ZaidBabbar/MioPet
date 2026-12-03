package com.miopet.app.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.miopet.app.core.Area
import com.miopet.app.core.Place
import com.miopet.app.core.Places
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/**
 * Free place search with OpenStreetMap (no API key, no billing):
 * Overpass API for vets / pet shops, Nominatim for typing an area name.
 */
object PlacesApi {
    private const val UA = "MioPet/1.0 (student final-year project; Android)"
    private val overpassServers = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    private data class Key(val lat: Double, val lon: Double, val radius: Int, val vets: Boolean, val supermarkets: Boolean)
    private val cache = mutableMapOf<Key, Pair<Long, List<Place>>>()

    /** Nearby vets (vets = true) or pet shops. Throws with a friendly message on failure. */
    suspend fun search(lat: Double, lon: Double, radiusKm: Int, vets: Boolean, includeSupermarkets: Boolean): List<Place> =
        withContext(Dispatchers.IO) {
            val key = Key("%.4f".format(java.util.Locale.US, lat).toDouble(), "%.4f".format(java.util.Locale.US, lon).toDouble(), radiusKm, vets, includeSupermarkets)
            cache[key]?.let { (t, list) -> if (System.currentTimeMillis() - t < 10 * 60_000L) return@withContext list }

            val query = Places.overpassQuery(lat, lon, radiusKm * 1000, vets, includeSupermarkets)
            var lastError: Exception? = null
            for (server in overpassServers) {
                try {
                    val text = post(server, "data=" + URLEncoder.encode(query, "UTF-8"))
                    val list = parseOverpass(text, lat, lon)
                    cache[key] = System.currentTimeMillis() to list
                    return@withContext list
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw IllegalStateException("Could not load places. Check your internet and try again." + (lastError?.message?.let { " ($it)" } ?: ""))
        }

    /** Area names for the search box, limited to Malaysia. */
    suspend fun geocode(text: String): List<Area> = withContext(Dispatchers.IO) {
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&countrycodes=my&limit=5&q=" + URLEncoder.encode(text.trim(), "UTF-8")
        val arr = JSONArray(get(url))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Area(o.optString("display_name").split(",").take(3).joinToString(",").trim(), o.getString("lat").toDouble(), o.getString("lon").toDouble())
        }
    }

    private fun parseOverpass(text: String, fromLat: Double, fromLon: Double): List<Place> {
        val els = JSONObject(text).optJSONArray("elements") ?: return emptyList()
        val out = mutableListOf<Place>()
        for (i in 0 until els.length()) {
            val e = els.getJSONObject(i)
            val tagsObj = e.optJSONObject("tags") ?: continue
            val tags = tagsObj.keys().asSequence().associateWith { tagsObj.optString(it) }
            val center = e.optJSONObject("center")
            val lat = if (e.has("lat")) e.getDouble("lat") else center?.optDouble("lat") ?: continue
            val lon = if (e.has("lon")) e.getDouble("lon") else center?.optDouble("lon") ?: continue
            Places.fromTags(e.optString("type") + "/" + e.optLong("id"), lat, lon, tags, fromLat, fromLon)?.let { out += it }
        }
        return Places.tidy(out)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }

    private fun post(url: String, body: String): String {
        val c = open(url)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (c.responseCode !in 200..299) throw IllegalStateException("server ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun get(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("server ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    // ------------------------------------------------------------------ location (no Google Play services needed)

    /** Current location, or null if off / not allowed / not found within 15 s. Call only after permission is granted. */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(ctx: Context): Location? {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null

        val recent = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 10 * 60_000L }
            .minByOrNull { it.accuracy }
        if (recent != null) return recent

        val live = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        lm.removeUpdates(this)
                        if (cont.isActive) cont.resume(location)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                val active = providers.filter { it != LocationManager.PASSIVE_PROVIDER }.ifEmpty { providers }
                active.forEach { p -> runCatching { lm.requestLocationUpdates(p, 0L, 0f, listener, Looper.getMainLooper()) } }
                cont.invokeOnCancellation { lm.removeUpdates(listener) }
            }
        }
        return live ?: providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }
}
