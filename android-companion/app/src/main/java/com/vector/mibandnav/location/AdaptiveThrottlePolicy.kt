package com.vector.mibandnav.location

/**
 * Decides whether a new navigation JSON frame should be transmitted over BLE (AC-204).
 *
 * Rules from docs/SPEC.md Section 3.2:
 * - Never send faster than [minSendIntervalMs] (400 ms) to avoid BLE saturation.
 * - Send immediately (once >= minSendIntervalMs) if:
 *   - First frame, OR
 *   - Semantic navigation/alert state changed, OR
 *   - Vehicle moved > 5.0 meters, OR
 *   - Vehicle heading changed > 10.0 degrees.
 * - Otherwise send on regular 1 Hz heartbeat (1000 ms).
 * - If stationary (speed == 0) continuously for > 10 seconds with no semantic changes,
 *   relax heartbeat to 3000 ms to save phone and watch battery.
 */
class AdaptiveThrottlePolicy(
    private val regularIntervalMs: Long = 1_000L,
    private val minSendIntervalMs: Long = 400L,
    private val stationaryIntervalMs: Long = 3_000L,
    private val stationaryGracePeriodMs: Long = 10_000L,
    private val minDistanceDeltaMeters: Double = 5.0,
    private val minHeadingDeltaDegrees: Double = 10.0
) {
    private var lastSentTimestampMs: Long? = null
    private var lastSentPosition: GeoPoint? = null
    private var lastSentHeadingDegrees: Double? = null
    private var lastSemanticSignature: String? = null
    private var stationarySinceMs: Long? = null

    fun shouldSend(
        motion: VehicleMotionState,
        semanticSignature: String
    ): Boolean {
        val nowMs = motion.timestampMs
        if (motion.speedKmh == 0) {
            if (stationarySinceMs == null) {
                stationarySinceMs = nowMs
            }
        } else {
            stationarySinceMs = null
        }

        val previousSentMs = lastSentTimestampMs ?: return true
        val elapsedMs = nowMs - previousSentMs
        if (elapsedMs < minSendIntervalMs) {
            return false
        }

        if (semanticSignature != lastSemanticSignature) {
            return true
        }

        val previousPosition = lastSentPosition
        if (previousPosition != null) {
            val movedMeters = GeoMath.haversineDistanceMeters(previousPosition, motion.position)
            if (movedMeters > minDistanceDeltaMeters) {
                return true
            }
        }

        val previousHeading = lastSentHeadingDegrees
        if (previousHeading != null) {
            val angleDelta = GeoMath.smallestAngleDifferenceDegrees(
                previousHeading,
                motion.headingDegrees
            )
            if (angleDelta > minHeadingDeltaDegrees) {
                return true
            }
        }

        val stationaryStart = stationarySinceMs
        val isDeeplyStationary = stationaryStart != null &&
            (nowMs - stationaryStart) >= stationaryGracePeriodMs
        val targetHeartbeatMs = if (isDeeplyStationary) stationaryIntervalMs else regularIntervalMs

        return elapsedMs >= targetHeartbeatMs
    }

    fun recordSent(
        motion: VehicleMotionState,
        semanticSignature: String
    ) {
        lastSentTimestampMs = motion.timestampMs
        lastSentPosition = motion.position
        lastSentHeadingDegrees = motion.headingDegrees
        lastSemanticSignature = semanticSignature
    }

    fun reset() {
        lastSentTimestampMs = null
        lastSentPosition = null
        lastSentHeadingDegrees = null
        lastSemanticSignature = null
        stationarySinceMs = null
    }
}
