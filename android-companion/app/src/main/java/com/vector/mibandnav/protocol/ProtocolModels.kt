package com.vector.mibandnav.protocol

/**
 * Standardized navigation turn directions matching Protocol v1 (docs/SPEC.md Section 4.2).
 */
enum class NavigationDirection(val wireValue: String) {
    STRAIGHT("straight"),
    LEFT("left"),
    RIGHT("right"),
    SLIGHT_LEFT("slight_left"),
    SLIGHT_RIGHT("slight_right"),
    SHARP_LEFT("sharp_left"),
    SHARP_RIGHT("sharp_right"),
    UTURN("uturn"),
    ROUNDABOUT("roundabout"),
    ARRIVE("arrive"),
    NONE("none")
}

/**
 * Standardized road alert types matching Protocol v1 (docs/SPEC.md Section 4.2).
 * Lower [priorityRank] means higher urgency when multiple alerts overlap (AC-405).
 */
enum class AlertType(val wireValue: String, val priorityRank: Int) {
    SPEED_CAMERA("speed_cam", 1),
    RED_LIGHT_CAMERA("red_light_cam", 1),
    OVERSPEED("overspeed", 2),
    NO_LEFT("no_left", 3),
    NO_RIGHT("no_right", 3),
    NO_UTURN("no_uturn", 3),
    ONE_WAY("one_way", 3),
    SPEED_LIMIT("speed_limit", 4),
    RAIL_CROSSING("rail_crossing", 5),
    SCHOOL_ZONE("school_zone", 5);

    companion object {
        fun fromWireValue(value: String): AlertType? {
            return entries.firstOrNull { it.wireValue == value.trim().lowercase() }
        }
    }
}

/**
 * Turn-by-turn navigation instruction extracted from Google Maps or OSRM.
 */
data class NavigationInstruction(
    val direction: NavigationDirection,
    val distanceMeters: Int,
    val roadName: String
)

/**
 * Active forward traffic alert or overspeed warning.
 */
data class RoadAlert(
    val type: AlertType,
    val distanceMeters: Int,
    val valueAmount: Int = 0
)

/**
 * Integer pixel coordinate inside the Mi Band 9 canvas viewport (192x284).
 */
data class PixelPoint(
    val x: Int,
    val y: Int
)

/**
 * Projected Heading-Up vector map geometry for a single frame.
 */
data class VectorMapFrame(
    val routePoints: List<PixelPoint>,
    val surroundingRoads: List<List<PixelPoint>>
)

/**
 * Primary fixed-schema navigation payload (Protocol v1).
 * Wire keys: ts, spd, lim, nav {dir, dist, road}, alert {type, dist, val}, map {route, roads}.
 */
data class NavigationPayload(
    val timestampMs: Long,
    val speedKmh: Int,
    val speedLimitKmh: Int,
    val navigation: NavigationInstruction?,
    val alert: RoadAlert?,
    val map: VectorMapFrame?
)

/**
 * Phase 1 handshake ping message.
 */
data class PingMessage(
    val timestampMs: Long
)

/**
 * Phase 1 handshake acknowledgement received from Mi Band 9.
 */
data class AckMessage(
    val timestampMs: Long
)
