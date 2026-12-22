package com.vector.mibandnav.map

import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import org.json.JSONObject

/**
 * Fetches active blue route polylines from OSRM (AC-302) and monitors route deviation for auto re-routing.
 */
class OsrmRouteClient(
    private val httpClient: SimpleHttpClient = DefaultHttpClient(),
    private val baseUrl: String = "https://router.project-osrm.org"
) {
    fun fetchRoute(origin: GeoPoint, destination: GeoPoint): Result<List<GeoPoint>> {
        val url = "$baseUrl/route/v1/driving/" +
            "${origin.longitude},${origin.latitude};" +
            "${destination.longitude},${destination.latitude}" +
            "?overview=full&geometries=polyline6&steps=false"

        return try {
            val raw = httpClient.get(url)
            val points = parseOsrmRouteResponse(raw)
            if (points.size >= 2) {
                Result.success(points)
            } else {
                Result.failure(IllegalStateException("OSRM returned empty route geometry"))
            }
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    internal fun parseOsrmRouteResponse(rawJson: String): List<GeoPoint> {
        val root = JSONObject(rawJson)
        if (root.optString("code") != "Ok") return emptyList()
        val routes = root.optJSONArray("routes") ?: return emptyList()
        if (routes.length() == 0) return emptyList()
        val encoded = routes.getJSONObject(0).optString("geometry", "")
        if (encoded.isEmpty()) return emptyList()
        return decodePolyline(encoded, precision = 1e6)
    }

    /**
     * Decodes Google / OSRM encoded polyline strings (precision 1e6 for polyline6).
     */
    fun decodePolyline(encoded: String, precision: Double = 1e6): List<GeoPoint> {
        val result = ArrayList<GeoPoint>()
        var index = 0
        var lat = 0
        var lon = 0
        val length = encoded.length

        while (index < length) {
            var shift = 0
            var value = 0
            var byteValue: Int
            do {
                byteValue = encoded[index++].code - 63
                value = value or ((byteValue and 0x1F) shl shift)
                shift += 5
            } while (byteValue >= 0x20 && index < length)
            val deltaLat = if ((value and 1) != 0) (value shr 1).inv() else (value shr 1)
            lat += deltaLat

            if (index >= length) break

            shift = 0
            value = 0
            do {
                byteValue = encoded[index++].code - 63
                value = value or ((byteValue and 0x1F) shl shift)
                shift += 5
            } while (byteValue >= 0x20 && index < length)
            val deltaLon = if ((value and 1) != 0) (value shr 1).inv() else (value shr 1)
            lon += deltaLon

            result.add(GeoPoint(lat / precision, lon / precision))
        }
        return result
    }
}

/**
 * Detects sustained off-route deviation (> 40 m for >= 5 seconds) with 15-second cooldown (AC-302).
 */
class RouteDeviationTracker(
    private val offRouteThresholdMeters: Double = 40.0,
    private val sustainedDurationMs: Long = 5_000L,
    private val rerouteCooldownMs: Long = 15_000L
) {
    private var offRouteSinceMs: Long? = null
    private var lastRerouteMs: Long = 0L

    fun shouldTriggerReroute(
        currentPosition: GeoPoint,
        activeRoute: List<GeoPoint>,
        nowMs: Long
    ): Boolean {
        if (activeRoute.size < 2) {
            offRouteSinceMs = null
            return false
        }

        val distanceMeters = GeoMath.distancePointToPolylineMeters(currentPosition, activeRoute)
        if (distanceMeters <= offRouteThresholdMeters) {
            offRouteSinceMs = null
            return false
        }

        val startMs = offRouteSinceMs
        if (startMs == null) {
            offRouteSinceMs = nowMs
            return false
        }

        val offDuration = nowMs - startMs
        val sinceLastReroute = nowMs - lastRerouteMs
        if (offDuration >= sustainedDurationMs && sinceLastReroute >= rerouteCooldownMs) {
            lastRerouteMs = nowMs
            offRouteSinceMs = null
            return true
        }
        return false
    }

    fun reset() {
        offRouteSinceMs = null
        lastRerouteMs = 0L
    }
}
