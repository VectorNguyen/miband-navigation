package com.vector.mibandnav.location

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Geographic coordinate in WGS84 degrees.
 */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

/**
 * Flat, dependency-free geographic and vector math utilities.
 */
object GeoMath {

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    const val METERS_PER_DEGREE_LAT = 111_320.0

    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
        val c = 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun haversineDistanceMeters(a: GeoPoint, b: GeoPoint): Double {
        return haversineDistanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
    }

    /**
     * Initial forward azimuth (bearing) from point 1 to point 2 in degrees [0, 360).
     */
    fun bearingDegrees(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaLambda = Math.toRadians(lon2 - lon1)

        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        val theta = atan2(y, x)
        return normalizeAngle360(Math.toDegrees(theta))
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        return bearingDegrees(from.latitude, from.longitude, to.latitude, to.longitude)
    }

    fun normalizeAngle360(degrees: Double): Double {
        val mod = degrees % 360.0
        return if (mod < 0.0) mod + 360.0 else mod
    }

    /**
     * Smallest unsigned angular difference between two headings in degrees [0, 180].
     */
    fun smallestAngleDifferenceDegrees(angleA: Double, angleB: Double): Double {
        val diff = abs(normalizeAngle360(angleA) - normalizeAngle360(angleB))
        return if (diff > 180.0) 360.0 - diff else diff
    }

    /**
     * Local flat-earth East/North offset in meters from [origin] to [target].
     * Accurate to sub-meter precision within 5 km (ideal for Mi Band viewport & map-matching).
     */
    fun toLocalMetersEastNorth(origin: GeoPoint, target: GeoPoint): Pair<Double, Double> {
        val metersPerDegreeLon = METERS_PER_DEGREE_LAT * cos(Math.toRadians(origin.latitude))
        val eastMeters = (target.longitude - origin.longitude) * metersPerDegreeLon
        val northMeters = (target.latitude - origin.latitude) * METERS_PER_DEGREE_LAT
        return Pair(eastMeters, northMeters)
    }

    /**
     * Shortest distance in meters from [point] to line segment [segmentStart]..[segmentEnd].
     */
    fun distancePointToSegmentMeters(
        point: GeoPoint,
        segmentStart: GeoPoint,
        segmentEnd: GeoPoint
    ): Double {
        val (ax, ay) = toLocalMetersEastNorth(point, segmentStart)
        val (bx, by) = toLocalMetersEastNorth(point, segmentEnd)

        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared < 1e-6) {
            return sqrt(ax * ax + ay * ay)
        }

        // Project origin (0, 0) onto segment A -> B
        val t = ((-(ax * dx + ay * dy)) / lengthSquared).coerceIn(0.0, 1.0)
        val closestX = ax + t * dx
        val closestY = ay + t * dy
        return sqrt(closestX * closestX + closestY * closestY)
    }

    /**
     * Shortest distance in meters from [point] to a polyline.
     */
    fun distancePointToPolylineMeters(point: GeoPoint, polyline: List<GeoPoint>): Double {
        if (polyline.isEmpty()) return Double.MAX_VALUE
        if (polyline.size == 1) return haversineDistanceMeters(point, polyline[0])

        var minDistance = Double.MAX_VALUE
        for (i in 0 until polyline.size - 1) {
            val dist = distancePointToSegmentMeters(point, polyline[i], polyline[i + 1])
            if (dist < minDistance) {
                minDistance = dist
            }
        }
        return minDistance
    }

    fun boundingBoxDegrees(center: GeoPoint, radiusMeters: Double): DoubleArray {
        val latDelta = radiusMeters / METERS_PER_DEGREE_LAT
        val cosLat = cos(Math.toRadians(center.latitude)).coerceAtLeast(0.01)
        val lonDelta = radiusMeters / (METERS_PER_DEGREE_LAT * cosLat)
        return doubleArrayOf(
            center.latitude - latDelta,
            center.latitude + latDelta,
            center.longitude - lonDelta,
            center.longitude + lonDelta
        )
    }

    fun degreesToRadians(degrees: Double): Double = degrees * PI / 180.0
}
