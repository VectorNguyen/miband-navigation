package com.vector.mibandnav.map

import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.NavigationInstruction
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * A single maneuver step along an OSRM route for direct on-phone and Mi Band turn-by-turn guidance.
 */
data class OsrmTurnStep(
    val direction: NavigationDirection,
    val roadName: String,
    val distanceMeters: Int,
    val maneuverLocation: GeoPoint
)

/**
 * Complete OSRM route response including geometry, total distance, ETA, and turn-by-turn steps.
 */
data class OsrmRouteDetails(
    val points: List<GeoPoint>,
    val totalDistanceMeters: Int,
    val totalDurationSeconds: Int,
    val steps: List<OsrmTurnStep>
)

/**
 * Fetches active blue route polylines and turn-by-turn steps from OSRM (AC-302)
 * and monitors route deviation for auto re-routing.
 */
class OsrmRouteClient(
    private val httpClient: SimpleHttpClient = DefaultHttpClient(),
    private val baseUrl: String = "https://router.project-osrm.org"
) {
    fun fetchRoute(origin: GeoPoint, destination: GeoPoint): Result<List<GeoPoint>> {
        return fetchRouteDetails(origin, destination).map { it.points }
    }

    fun fetchRouteDetails(origin: GeoPoint, destination: GeoPoint): Result<OsrmRouteDetails> {
        return fetchRouteAlternatives(origin, destination).map { it.first() }
    }

    fun fetchRouteAlternatives(
        origin: GeoPoint,
        destination: GeoPoint
    ): Result<List<OsrmRouteDetails>> {
        val url = "$baseUrl/route/v1/driving/" +
            "${origin.longitude},${origin.latitude};" +
            "${destination.longitude},${destination.latitude}" +
            "?overview=full&geometries=polyline6&steps=true&alternatives=true"

        return try {
            val raw = httpClient.get(url)
            val alternatives = parseOsrmRouteAlternatives(raw)
            if (alternatives.isNotEmpty()) {
                Result.success(alternatives)
            } else {
                Result.failure(IllegalStateException("OSRM returned empty route geometry"))
            }
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    internal fun parseOsrmRouteResponse(rawJson: String): List<GeoPoint> {
        return parseOsrmRouteDetails(rawJson)?.points ?: emptyList()
    }

    internal fun parseOsrmRouteDetails(rawJson: String): OsrmRouteDetails? {
        return parseOsrmRouteAlternatives(rawJson).firstOrNull()
    }

    internal fun parseOsrmRouteAlternatives(rawJson: String): List<OsrmRouteDetails> {
        val root = JSONObject(rawJson)
        if (root.optString("code") != "Ok") return emptyList()
        val routes = root.optJSONArray("routes") ?: return emptyList()
        val parsed = ArrayList<OsrmRouteDetails>()

        for (rIdx in 0 until minOf(routes.length(), 3)) {
            val routeObj = routes.optJSONObject(rIdx) ?: continue
            val encoded = routeObj.optString("geometry", "")
            if (encoded.isEmpty()) continue
            val points = decodePolyline(encoded, precision = 1e6)
            if (points.size < 2) continue
            val totalDistance = routeObj.optDouble("distance", 0.0).roundToInt().coerceAtLeast(0)
            val totalDuration = routeObj.optDouble("duration", 0.0).roundToInt().coerceAtLeast(0)

            val steps = ArrayList<OsrmTurnStep>()
            val legs = routeObj.optJSONArray("legs")
            if (legs != null) {
                for (l in 0 until legs.length()) {
                    val stepArr = legs.optJSONObject(l)?.optJSONArray("steps") ?: continue
                    for (s in 0 until stepArr.length()) {
                        val stepObj = stepArr.optJSONObject(s) ?: continue
                        val maneuver = stepObj.optJSONObject("maneuver") ?: continue
                        val locArr = maneuver.optJSONArray("location") ?: continue
                        if (locArr.length() < 2) continue

                        val lon = locArr.optDouble(0, Double.NaN)
                        val lat = locArr.optDouble(1, Double.NaN)
                        if (lat.isNaN() || lon.isNaN()) continue

                        val type = maneuver.optString("type", "")
                        val modifier = maneuver.optString("modifier", "")
                        val roadName = stepObj.optString("name", "").trim()
                        val stepDistance = stepObj.optDouble("distance", 0.0).roundToInt().coerceAtLeast(0)

                        steps.add(
                            OsrmTurnStep(
                                direction = mapOsrmManeuver(type, modifier),
                                roadName = roadName,
                                distanceMeters = stepDistance,
                                maneuverLocation = GeoPoint(lat, lon)
                            )
                        )
                    }
                }
            }

            parsed.add(
                OsrmRouteDetails(
                    points = points,
                    totalDistanceMeters = totalDistance,
                    totalDurationSeconds = totalDuration,
                    steps = steps
                )
            )
        }
        return parsed
    }

    /**
     * Resolves the next upcoming OSRM turn instruction from current vehicle position.
     */
    fun resolveCurrentInstruction(
        currentPosition: GeoPoint,
        steps: List<OsrmTurnStep>
    ): NavigationInstruction? {
        if (steps.isEmpty()) return null

        // Pick the closest upcoming maneuver point (skipping the initial depart step when further steps exist).
        val actionable = if (steps.size > 1) steps.drop(1) else steps
        var bestStep: OsrmTurnStep? = null
        var bestDist = Double.MAX_VALUE

        for (step in actionable) {
            val d = GeoMath.haversineDistanceMeters(currentPosition, step.maneuverLocation)
            if (d < bestDist && d > 15.0) {
                bestDist = d
                bestStep = step
            }
        }

        val chosen = bestStep ?: actionable.last()
        val distMeters = GeoMath.haversineDistanceMeters(currentPosition, chosen.maneuverLocation)
            .roundToInt()
            .coerceAtLeast(0)
        return NavigationInstruction(
            direction = chosen.direction,
            distanceMeters = distMeters,
            roadName = chosen.roadName.ifEmpty { "Đường phía trước" }
        )
    }

    internal fun mapOsrmManeuver(type: String, modifier: String): NavigationDirection {
        val t = type.lowercase()
        val m = modifier.lowercase()
        return when {
            t == "arrive" -> NavigationDirection.ARRIVE
            t == "roundabout" || t == "rotary" || t == "roundabout turn" -> NavigationDirection.ROUNDABOUT
            m == "uturn" -> NavigationDirection.UTURN
            m == "sharp left" -> NavigationDirection.SHARP_LEFT
            m == "sharp right" -> NavigationDirection.SHARP_RIGHT
            m == "slight left" -> NavigationDirection.SLIGHT_LEFT
            m == "slight right" -> NavigationDirection.SLIGHT_RIGHT
            m == "left" -> NavigationDirection.LEFT
            m == "right" -> NavigationDirection.RIGHT
            else -> NavigationDirection.STRAIGHT
        }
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
