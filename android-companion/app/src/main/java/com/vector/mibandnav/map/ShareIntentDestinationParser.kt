package com.vector.mibandnav.map

import com.vector.mibandnav.location.GeoPoint

/**
 * Extracts destination coordinates from Google Maps Android Share Intent text or geo: URIs (AC-302).
 */
object ShareIntentDestinationParser {

    private val GEO_URI_REGEX = Regex("""geo:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
    private val AT_COORDS_REGEX = Regex("""@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
    private val QUERY_COORDS_REGEX = Regex("""[?&](?:q|query|ll|destination)=(-?\d+(?:\.\d+)?)[,+%2C]+(-?\d+(?:\.\d+)?)""")
    private val DATA_COORDS_REGEX = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")
    private val RAW_COORDS_REGEX = Regex("""(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})""")
    private val SHORT_URL_REGEX = Regex("""https?://(?:maps\.app\.goo\.gl|goo\.gl/maps)/\S+""")

    fun parseDestination(
        sharedText: String?,
        httpClient: SimpleHttpClient? = null
    ): GeoPoint? {
        if (sharedText.isNullOrBlank()) return null

        extractDirectCoordinates(sharedText)?.let { return it }

        // Resolve shortened Google Maps share link (e.g., https://maps.app.goo.gl/xxxx)
        val shortUrl = SHORT_URL_REGEX.find(sharedText)?.value
        if (shortUrl != null && httpClient != null) {
            return try {
                val expanded = httpClient.resolveRedirectLocation(shortUrl)
                extractDirectCoordinates(expanded)
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    internal fun extractDirectCoordinates(text: String): GeoPoint? {
        val patterns = listOf(
            GEO_URI_REGEX,
            DATA_COORDS_REGEX,
            QUERY_COORDS_REGEX,
            AT_COORDS_REGEX,
            RAW_COORDS_REGEX
        )
        for (regex in patterns) {
            val match = regex.find(text) ?: continue
            val lat = match.groupValues[1].toDoubleOrNull() ?: continue
            val lon = match.groupValues[2].toDoubleOrNull() ?: continue
            if (isValidCoordinate(lat, lon)) {
                return GeoPoint(lat, lon)
            }
        }
        return null
    }

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        return lat in -90.0..90.0 && lon in -180.0..180.0
    }
}
