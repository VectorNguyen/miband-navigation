package com.vector.mibandnav.location

import kotlin.math.roundToInt

/**
 * Filtered GPS snapshot ready for navigation projection and alert scanning.
 */
data class VehicleMotionState(
    val timestampMs: Long,
    val position: GeoPoint,
    val speedKmh: Int,
    val rawSpeedKmh: Double,
    val headingDegrees: Double,
    val accuracyMeters: Float
)

/**
 * Filters GPS jitter when stationary (AC-202) and locks heading at low speeds (AC-307)
 * so the Heading-Up vector map does not spin erratically at traffic lights.
 */
class SpeedHeadingFilter(
    private val stationarySpeedThresholdKmh: Double = 2.0,
    private val headingLockSpeedThresholdKmh: Double = 3.0,
    private val minFallbackBearingDistanceMeters: Double = 4.0
) {
    private var lastValidHeadingDegrees: Double = 0.0
    private var lastAnchorPosition: GeoPoint? = null

    fun processFix(
        timestampMs: Long,
        latitude: Double,
        longitude: Double,
        speedMetersPerSecond: Float,
        gpsBearingDegrees: Float?,
        accuracyMeters: Float
    ): VehicleMotionState {
        val currentPosition = GeoPoint(latitude, longitude)
        val rawSpeedKmh = (speedMetersPerSecond.coerceAtLeast(0f) * 3.6)
        val displaySpeedKmh = if (rawSpeedKmh < stationarySpeedThresholdKmh) {
            0
        } else {
            rawSpeedKmh.roundToInt()
        }

        if (rawSpeedKmh >= headingLockSpeedThresholdKmh) {
            if (gpsBearingDegrees != null && !gpsBearingDegrees.isNaN()) {
                lastValidHeadingDegrees = GeoMath.normalizeAngle360(gpsBearingDegrees.toDouble())
                lastAnchorPosition = currentPosition
            } else {
                val anchor = lastAnchorPosition
                if (anchor == null) {
                    lastAnchorPosition = currentPosition
                } else {
                    val moved = GeoMath.haversineDistanceMeters(anchor, currentPosition)
                    if (moved >= minFallbackBearingDistanceMeters) {
                        lastValidHeadingDegrees = GeoMath.bearingDegrees(anchor, currentPosition)
                        lastAnchorPosition = currentPosition
                    }
                }
            }
        } else if (lastAnchorPosition == null) {
            lastAnchorPosition = currentPosition
        }

        return VehicleMotionState(
            timestampMs = timestampMs,
            position = currentPosition,
            speedKmh = displaySpeedKmh,
            rawSpeedKmh = rawSpeedKmh,
            headingDegrees = lastValidHeadingDegrees,
            accuracyMeters = accuracyMeters
        )
    }

    fun reset() {
        lastValidHeadingDegrees = 0.0
        lastAnchorPosition = null
    }
}
