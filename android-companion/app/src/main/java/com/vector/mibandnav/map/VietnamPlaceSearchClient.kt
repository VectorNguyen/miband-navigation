package com.vector.mibandnav.map

import com.vector.mibandnav.location.GeoPoint
import org.json.JSONArray
import java.net.URLEncoder

/**
 * A searchable Vietnam place result returned by OpenStreetMap Nominatim.
 */
data class PlaceSearchResult(
    val title: String,
    val subtitle: String,
    val location: GeoPoint
)

/**
 * Free, API-key-free Vietnam address search powered by OpenStreetMap Nominatim.
 */
class VietnamPlaceSearchClient(
    private val httpClient: SimpleHttpClient = DefaultHttpClient(),
    private val baseUrl: String = "https://nominatim.openstreetmap.org"
) {
    fun search(query: String, limit: Int = 6): Result<List<PlaceSearchResult>> {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            return Result.success(emptyList())
        }

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "$baseUrl/search?format=jsonv2&countrycodes=vn&limit=$limit&accept-language=vi&q=$encoded"
        return try {
            val raw = httpClient.get(url, timeoutMs = 8_000)
            Result.success(parseNominatimResponse(raw))
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    internal fun parseNominatimResponse(rawJson: String): List<PlaceSearchResult> {
        val array = JSONArray(rawJson)
        val results = ArrayList<PlaceSearchResult>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val lat = item.optString("lat").toDoubleOrNull() ?: continue
            val lon = item.optString("lon").toDoubleOrNull() ?: continue
            val displayName = item.optString("display_name", "").trim()
            val shortName = item.optString("name", "").trim()

            val parts = displayName.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val title = shortName.ifEmpty { parts.firstOrNull().orEmpty() }
            val subtitle = if (parts.size > 1) {
                parts.drop(1).take(3).joinToString(", ")
            } else {
                displayName
            }
            if (title.isNotEmpty()) {
                results.add(
                    PlaceSearchResult(
                        title = title,
                        subtitle = subtitle,
                        location = GeoPoint(lat, lon)
                    )
                )
            }
        }
        return results
    }
}
