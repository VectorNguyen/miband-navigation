package com.vector.mibandnav.alerts

import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.map.OsmRoadWay

/**
 * Matches the vehicle's current position and heading against cached OSM road segments
 * to determine the road's posted `maxspeed` limit (AC-401).
 *
 * Criteria:
 * - Segment must be within [maxSnapDistanceMeters] (25 m).
 * - Segment direction must align within [maxHeadingDeltaDegrees] (+/- 45 deg) of vehicle heading
 *   (bidirectional ways match either forward or reverse direction; one-way ways match forward only).
 * - Returns 0 when no matching segment has a valid `maxspeed` tag (never guesses).
 */
object RoadSpeedLimitMatcher {

    const val DEFAULT_MAX_SNAP_DISTANCE_METERS = 25.0
    const val DEFAULT_MAX_HEADING_DELTA_DEGREES = 45.0

    fun matchSpeedLimitKmh(
        vehiclePosition: GeoPoint,
        headingDegrees: Double,
        candidateWays: List<OsmRoadWay>,
        maxSnapDistanceMeters: Double = DEFAULT_MAX_SNAP_DISTANCE_METERS,
        maxHeadingDeltaDegrees: Double = DEFAULT_MAX_HEADING_DELTA_DEGREES
    ): Int {
        var bestScore = Double.MAX_VALUE
        var matchedLimit = 0

        for (way in candidateWays) {
            if (way.maxSpeedKmh <= 0 || way.points.size < 2) continue

            for (i in 0 until way.points.size - 1) {
                val start = way.points[i]
                val end = way.points[i + 1]
                val distance = GeoMath.distancePointToSegmentMeters(vehiclePosition, start, end)
                if (distance > maxSnapDistanceMeters) continue

                val segmentBearing = GeoMath.bearingDegrees(start, end)
                val forwardDelta = GeoMath.smallestAngleDifferenceDegrees(
                    headingDegrees,
                    segmentBearing
                )
                val effectiveAngleDelta = if (way.oneWay) {
                    forwardDelta
                } else {
                    val reverseBearing = GeoMath.normalizeAngle360(segmentBearing + 180.0)
                    val reverseDelta = GeoMath.smallestAngleDifferenceDegrees(
                        headingDegrees,
                        reverseBearing
                    )
                    minOf(forwardDelta, reverseDelta)
                }

                if (effectiveAngleDelta > maxHeadingDeltaDegrees) continue

                // Weighted score preferring closer distance and tighter heading alignment.
                val score = distance + (effectiveAngleDelta * 0.25)
                if (score < bestScore) {
                    bestScore = score
                    matchedLimit = way.maxSpeedKmh
                }
            }
        }

        return matchedLimit
    }
}
