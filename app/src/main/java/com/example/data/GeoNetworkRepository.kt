package com.example.data

import com.example.domain.GpxAndFeedParsers.isValidLatLon
import com.example.domain.GpxMathAndRouting
import com.example.model.LatLon
import com.example.model.Waypoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class GeocodeResult(
    val center: LatLon,
    val displayPlace: String
)

class GeoNetworkRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(14, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val userAgent = "GPXRouteOptimizerV14/1.0 (Android)"

    suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, application/gpx+xml, application/xml, text/plain, */*")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            resp.body?.string().orEmpty()
        }
    }

    suspend fun geocodePlace(query: String): GeocodeResult = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=$encoded"
        val text = fetchText(url)
        val arr = JSONArray(text)
        if (arr.length() == 0) {
            throw IllegalStateException("Could not find \"$query\". Try adding country (e.g. \"Galway, Ireland\").")
        }
        val first = arr.getJSONObject(0)
        val lat = first.getString("lat").toDouble()
        val lon = first.getString("lon").toDouble()
        val displayName = first.optString("display_name", query)
            .split(',')
            .take(2)
            .joinToString(",")
            .trim()
            .ifEmpty { query }
        GeocodeResult(LatLon(lat, lon), displayName)
    }

    suspend fun queryOverpassPois(lat: Double, lon: Double, radiusKm: Double): List<Waypoint> =
        withContext(Dispatchers.IO) {
            val rM = (radiusKm * 1000.0).toInt()
            val ql = "[out:json][timeout:18];(" +
                "nwr(around:$rM,$lat,$lon)[historic~\"monument|memorial|castle|ruins\"];" +
                "nwr(around:$rM,$lat,$lon)[tourism~\"artwork|information|viewpoint|attraction|museum\"];" +
                "nwr(around:$rM,$lat,$lon)[amenity~\"fountain|place_of_worship|library|community_centre|arts_centre|theatre\"];" +
                "nwr(around:$rM,$lat,$lon)[leisure~\"playground|park|garden|sports_centre\"];" +
                ");out center 300;"
            val encodedQl = URLEncoder.encode(ql, "UTF-8")
            val servers = listOf(
                "https://overpass-api.de/api/interpreter?data=$encodedQl",
                "https://overpass.kumi.systems/api/interpreter?data=$encodedQl"
            )
            var lastError = "Overpass busy"
            for (serverUrl in servers) {
                try {
                    val text = fetchText(serverUrl)
                    val json = JSONObject(text)
                    val elements = json.optJSONArray("elements") ?: continue
                    val rawPts = ArrayList<Waypoint>(elements.length())
                    for (i in 0 until elements.length()) {
                        val el = elements.optJSONObject(i) ?: continue
                        val centerObj = el.optJSONObject("center")
                        val elLat = if (el.has("lat")) el.optDouble("lat", Double.NaN)
                        else centerObj?.optDouble("lat", Double.NaN) ?: Double.NaN
                        val elLon = if (el.has("lon")) el.optDouble("lon", Double.NaN)
                        else centerObj?.optDouble("lon", Double.NaN) ?: Double.NaN
                        if (!isValidLatLon(elLat, elLon)) continue
                        val tags = el.optJSONObject("tags")
                        val label = listOf("name", "tourism", "historic", "amenity", "leisure")
                            .firstNotNullOfOrNull { k ->
                                tags?.optString(k)?.takeIf { it.isNotBlank() }
                            } ?: "Landmark"
                        val id = rawPts.size
                        rawPts.add(
                            Waypoint(
                                id = id,
                                lat = elLat,
                                lon = elLon,
                                name = label,
                                origName = label,
                                rawText = label
                            )
                        )
                    }
                    return@withContext GpxMathAndRouting.deduplicate(rawPts, 20.0)
                } catch (e: Exception) {
                    lastError = e.message ?: lastError
                }
            }
            throw IllegalStateException(lastError)
        }
}
