package com.vector.mibandnav.alerts

import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.protocol.AlertType
import com.vector.mibandnav.protocol.RoadAlert
import kotlin.math.roundToInt

/**
 * Scans forward traffic cameras & road signs within 300 m, filters by forward cone-of-view
 * (<= +/-35 deg) and travel direction (<= +/-45 deg), evaluates overspeed (spd > lim + 3),
 * and selects the single highest-priority active alert (AC-403, AC-404, AC-405).
 */
class ForwardAlertScanner(
    private val scanRadiusMeters: Double = 300.0,
    private val maxForwardConeDegrees: Double = 35.0,
    private val maxSignBearingDeltaDegrees: Double = 45.0,
    private val overspeedToleranceKmh: Int = 3
) {
    fun evaluateActiveAlert(
        vehiclePosition: GeoPoint,
        vehicleHeadingDegrees: Double,
        speedKmh: Int,
        speedLimitKmh: Int,
        nearbyRecords: List<TrafficAlertRecord>
    ): RoadAlert? {
        val activeCandidates = ArrayList<RoadAlert>()

        for (record in nearbyRecords) {
            val distanceMeters = GeoMath.haversineDistanceMeters(vehiclePosition, record.position)
            if (distanceMeters > scanRadiusMeters) continue

            // Filter 1: Sign/camera must be in front of the vehicle (within +/- 35 degrees cone).
            if (distanceMeters >= 3.0) {
                val azimuthToAlert = GeoMath.bearingDegrees(vehiclePosition, record.position)
                val coneAngleDelta = GeoMath.smallestAngleDifferenceDegrees(
                    vehicleHeadingDegrees,
                    azimuthToAlert
                )
                if (coneAngleDelta > maxForwardConeDegrees) continue
            }

            // Filter 2: If sign has directional bearing, ensure vehicle travels in the matching lane direction.
            if (record.bearingDegrees >= 0) {
                val laneBearingDelta = GeoMath.smallestAngleDifferenceDegrees(
                    vehicleHeadingDegrees,
                    record.bearingDegrees.toDouble()
                )
                if (laneBearingDelta > maxSignBearingDeltaDegrees) continue
            }

            activeCandidates.add(
                RoadAlert(
                    type = record.type,
                    distanceMeters = distanceMeters.roundToInt().coerceAtLeast(0),
                    valueAmount = record.valueAmount
                )
            )
        }

        // Evaluate overspeed condition (AC-404): lim > 0 and spd > lim + 3 km/h.
        if (speedLimitKmh > 0 && speedKmh > speedLimitKmh + overspeedToleranceKmh) {
            activeCandidates.add(
                RoadAlert(
                    type = AlertType.OVERSPEED,
                    distanceMeters = 0,
                    valueAmount = speedLimitKmh
                )
            )
        }

        // Priority ordering (AC-405): lowest priorityRank wins; ties broken by closest distance.
        return activeCandidates.minWithOrNull(
            compareBy<RoadAlert> { it.type.priorityRank }
                .thenBy { it.distanceMeters }
        )
    }
}
