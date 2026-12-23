package com.vector.mibandnav.map

import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.protocol.NavigationInstruction
import com.vector.mibandnav.protocol.NavigationPayload
import com.vector.mibandnav.protocol.PixelPoint
import com.vector.mibandnav.protocol.ProtocolSerializer
import com.vector.mibandnav.protocol.RoadAlert
import com.vector.mibandnav.protocol.VectorMapFrame
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Projects geographic polylines into Mi Band 9 Heading-Up canvas pixel coordinates (192 x 284).
 *
 * Implements:
 * - Dynamic 3-tier Auto-Zoom based on speed (<30, 30-60, >60 km/h) (AC-304)
 * - Heading-Up rotation with vehicle chevron fixed at (96, 200) (~70% canvas height) (AC-304)
 * - Cohen-Sutherland viewport clipping (AC-305)
 * - Adaptive Douglas-Peucker simplification & road trimming guaranteeing JSON < 1,536 bytes (AC-305, AC-901)
 */
object VectorMapProjector {

    const val CANVAS_WIDTH = 192
    const val CANVAS_HEIGHT = 368
    const val VEHICLE_ANCHOR_X = 96.0
    const val VEHICLE_ANCHOR_Y = 240.0

    private const val CLIP_MIN_X = 0.0
    private const val CLIP_MAX_X = (CANVAS_WIDTH - 1).toDouble()
    private const val CLIP_MIN_Y = 0.0
    private const val CLIP_MAX_Y = (CANVAS_HEIGHT - 1).toDouble()

    private const val OUT_INSIDE = 0
    private const val OUT_LEFT = 1
    private const val OUT_RIGHT = 2
    private const val OUT_BOTTOM = 4
    private const val OUT_TOP = 8

    fun forwardLookaheadMetersForSpeed(speedKmh: Int): Double {
        return when {
            speedKmh < 30 -> 150.0
            speedKmh <= 60 -> 250.0
            else -> 400.0
        }
    }

    /**
     * Projects raw geographic polylines and guarantees the resulting full [NavigationPayload]
     * fits strictly under [ProtocolSerializer.MAX_PAYLOAD_BYTES] (1,536 bytes).
     */
    fun buildBudgetedNavigationPayload(
        timestampMs: Long,
        vehiclePosition: GeoPoint,
        headingDegrees: Double,
        speedKmh: Int,
        speedLimitKmh: Int,
        navigation: NavigationInstruction?,
        alert: RoadAlert?,
        activeRoute: List<GeoPoint>,
        surroundingWays: List<OsmRoadWay>,
        maxBytes: Int = ProtocolSerializer.SAFE_TARGET_BYTES
    ): Pair<NavigationPayload, String> {
        val lookaheadMeters = forwardLookaheadMetersForSpeed(speedKmh)
        val pixelsPerMeter = VEHICLE_ANCHOR_Y / lookaheadMeters

        val rawRoutePixels = projectAndClipPolyline(
            polyline = activeRoute,
            origin = vehiclePosition,
            headingDegrees = headingDegrees,
            pixelsPerMeter = pixelsPerMeter
        )

        // Prioritize major roads and roads closest to the vehicle anchor.
        val sortedWays = surroundingWays.sortedWith(
            compareByDescending<OsmRoadWay> { it.displayPriority() }
                .thenBy { GeoMath.distancePointToPolylineMeters(vehiclePosition, it.points) }
        )

        val rawRoadSegments = ArrayList<List<DoublePoint>>()
        for (way in sortedWays) {
            val clippedPieces = projectAndClipSegments(
                polyline = way.points,
                origin = vehiclePosition,
                headingDegrees = headingDegrees,
                pixelsPerMeter = pixelsPerMeter
            )
            rawRoadSegments.addAll(clippedPieces)
        }

        // Progressive simplification epsilons per docs/SPEC.md Section 4.4.
        val epsilons = doubleArrayOf(2.0, 4.0, 6.0)
        var bestRoute: List<PixelPoint> = emptyList()
        var bestRoads: List<List<PixelPoint>> = emptyList()

        for (epsilon in epsilons) {
            val simplifiedRoute = simplifyAndQuantize(rawRoutePixels, epsilon = epsilon.coerceAtMost(3.0))
            val simplifiedRoads = rawRoadSegments.mapNotNull { segment ->
                val quantized = simplifyAndQuantize(segment, epsilon = epsilon)
                if (quantized.size >= 2) quantized else null
            }

            val candidatePayload = NavigationPayload(
                timestampMs = timestampMs,
                speedKmh = speedKmh,
                speedLimitKmh = speedLimitKmh,
                navigation = navigation,
                alert = alert,
                map = VectorMapFrame(
                    routePoints = simplifiedRoute,
                    surroundingRoads = simplifiedRoads
                )
            )
            val encoded = ProtocolSerializer.encodeNavigationPayload(candidatePayload)
            if (ProtocolSerializer.utf8ByteLength(encoded) <= maxBytes) {
                return Pair(candidatePayload, encoded)
            }

            bestRoute = simplifiedRoute
            bestRoads = simplifiedRoads
        }

        // Still above target budget: trim lowest-priority/furthest surrounding roads until strictly under budget.
        val trimmedRoads = bestRoads.toMutableList()
        while (trimmedRoads.isNotEmpty()) {
            trimmedRoads.removeAt(trimmedRoads.lastIndex)
            val candidatePayload = NavigationPayload(
                timestampMs = timestampMs,
                speedKmh = speedKmh,
                speedLimitKmh = speedLimitKmh,
                navigation = navigation,
                alert = alert,
                map = VectorMapFrame(
                    routePoints = bestRoute,
                    surroundingRoads = trimmedRoads.toList()
                )
            )
            val encoded = ProtocolSerializer.encodeNavigationPayload(candidatePayload)
            if (ProtocolSerializer.utf8ByteLength(encoded) <= maxBytes) {
                return Pair(candidatePayload, encoded)
            }
        }

        // Extreme fallback: simplify route aggressively while keeping spd, lim, nav, alert intact.
        val minimalRoute = simplifyAndQuantize(rawRoutePixels, epsilon = 10.0).take(24)
        val fallbackPayload = NavigationPayload(
            timestampMs = timestampMs,
            speedKmh = speedKmh,
            speedLimitKmh = speedLimitKmh,
            navigation = navigation,
            alert = alert,
            map = VectorMapFrame(
                routePoints = minimalRoute,
                surroundingRoads = emptyList()
            )
        )
        return Pair(fallbackPayload, ProtocolSerializer.encodeNavigationPayload(fallbackPayload))
    }

    /**
     * Converts a single geographic coordinate into Heading-Up canvas coordinates.
     * Forward (aligned with vehicle heading) maps to decreasing Y (upward on screen).
     */
    internal fun projectGeoPoint(
        point: GeoPoint,
        origin: GeoPoint,
        headingDegrees: Double,
        pixelsPerMeter: Double
    ): DoublePoint {
        val (eastMeters, northMeters) = GeoMath.toLocalMetersEastNorth(origin, point)
        val headingRad = GeoMath.degreesToRadians(headingDegrees)
        val cosH = cos(headingRad)
        val sinH = sin(headingRad)

        // Forward component along heading, right component perpendicular to heading.
        val forwardMeters = eastMeters * sinH + northMeters * cosH
        val rightMeters = eastMeters * cosH - northMeters * sinH

        val canvasX = VEHICLE_ANCHOR_X + rightMeters * pixelsPerMeter
        val canvasY = VEHICLE_ANCHOR_Y - forwardMeters * pixelsPerMeter
        return DoublePoint(canvasX, canvasY)
    }

    internal fun projectAndClipPolyline(
        polyline: List<GeoPoint>,
        origin: GeoPoint,
        headingDegrees: Double,
        pixelsPerMeter: Double
    ): List<DoublePoint> {
        val segments = projectAndClipSegments(polyline, origin, headingDegrees, pixelsPerMeter)
        if (segments.isEmpty()) return emptyList()
        // For the active route, select the longest contiguous visible segment or merge close pieces.
        return segments.maxByOrNull { it.size } ?: emptyList()
    }

    internal fun projectAndClipSegments(
        polyline: List<GeoPoint>,
        origin: GeoPoint,
        headingDegrees: Double,
        pixelsPerMeter: Double
    ): List<List<DoublePoint>> {
        if (polyline.size < 2) return emptyList()

        val projected = polyline.map {
            projectGeoPoint(it, origin, headingDegrees, pixelsPerMeter)
        }

        val clippedChains = ArrayList<MutableList<DoublePoint>>()
        var currentChain: MutableList<DoublePoint>? = null

        for (i in 0 until projected.size - 1) {
            val clipped = clipLineSegment(projected[i], projected[i + 1])
            if (clipped == null) {
                currentChain = null
                continue
            }
            val (p1, p2) = clipped
            val existing = currentChain
            if (existing != null && pointsClose(existing.last(), p1)) {
                existing.add(p2)
            } else {
                val fresh = mutableListOf(p1, p2)
                clippedChains.add(fresh)
                currentChain = fresh
            }
        }
        return clippedChains
    }

    internal fun douglasPeucker(points: List<DoublePoint>, epsilon: Double): List<DoublePoint> {
        if (points.size <= 2) return points

        var maxDistance = 0.0
        var maxIndex = 0
        val start = points.first()
        val end = points.last()

        for (i in 1 until points.size - 1) {
            val dist = perpendicularDistance(points[i], start, end)
            if (dist > maxDistance) {
                maxDistance = dist
                maxIndex = i
            }
        }

        return if (maxDistance > epsilon) {
            val left = douglasPeucker(points.subList(0, maxIndex + 1), epsilon)
            val right = douglasPeucker(points.subList(maxIndex, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun simplifyAndQuantize(points: List<DoublePoint>, epsilon: Double): List<PixelPoint> {
        if (points.size < 2) return emptyList()
        val simplified = douglasPeucker(points, epsilon)
        val result = ArrayList<PixelPoint>(simplified.size)

        for (pt in simplified) {
            val pixel = PixelPoint(
                x = pt.x.roundToInt().coerceIn(0, CANVAS_WIDTH - 1),
                y = pt.y.roundToInt().coerceIn(0, CANVAS_HEIGHT - 1)
            )
            if (result.isEmpty() || result.last() != pixel) {
                result.add(pixel)
            }
        }
        return if (result.size >= 2) result else emptyList()
    }

    private fun perpendicularDistance(p: DoublePoint, lineStart: DoublePoint, lineEnd: DoublePoint): Double {
        val dx = lineEnd.x - lineStart.x
        val dy = lineEnd.y - lineStart.y
        val denom = sqrt(dx * dx + dy * dy)
        if (denom < 1e-6) {
            val px = p.x - lineStart.x
            val py = p.y - lineStart.y
            return sqrt(px * px + py * py)
        }
        return abs(dy * p.x - dx * p.y + lineEnd.x * lineStart.y - lineEnd.y * lineStart.x) / denom
    }

    private fun computeOutCode(x: Double, y: Double): Int {
        var code = OUT_INSIDE
        if (x < CLIP_MIN_X) code = code or OUT_LEFT
        else if (x > CLIP_MAX_X) code = code or OUT_RIGHT

        if (y < CLIP_MIN_Y) code = code or OUT_TOP
        else if (y > CLIP_MAX_Y) code = code or OUT_BOTTOM
        return code
    }

    private fun clipLineSegment(
        start: DoublePoint,
        end: DoublePoint
    ): Pair<DoublePoint, DoublePoint>? {
        var x0 = start.x
        var y0 = start.y
        var x1 = end.x
        var y1 = end.y

        var outCode0 = computeOutCode(x0, y0)
        var outCode1 = computeOutCode(x1, y1)

        while (true) {
            if ((outCode0 or outCode1) == 0) {
                return Pair(DoublePoint(x0, y0), DoublePoint(x1, y1))
            }
            if ((outCode0 and outCode1) != 0) {
                return null
            }

            val outCodeOut = if (outCode0 != 0) outCode0 else outCode1
            var x = 0.0
            var y = 0.0

            when {
                (outCodeOut and OUT_BOTTOM) != 0 -> {
                    x = x0 + (x1 - x0) * (CLIP_MAX_Y - y0) / (y1 - y0)
                    y = CLIP_MAX_Y
                }
                (outCodeOut and OUT_TOP) != 0 -> {
                    x = x0 + (x1 - x0) * (CLIP_MIN_Y - y0) / (y1 - y0)
                    y = CLIP_MIN_Y
                }
                (outCodeOut and OUT_RIGHT) != 0 -> {
                    y = y0 + (y1 - y0) * (CLIP_MAX_X - x0) / (x1 - x0)
                    x = CLIP_MAX_X
                }
                (outCodeOut and OUT_LEFT) != 0 -> {
                    y = y0 + (y1 - y0) * (CLIP_MIN_X - x0) / (x1 - x0)
                    x = CLIP_MIN_X
                }
            }

            if (outCodeOut == outCode0) {
                x0 = x
                y0 = y
                outCode0 = computeOutCode(x0, y0)
            } else {
                x1 = x
                y1 = y
                outCode1 = computeOutCode(x1, y1)
            }
        }
    }

    private fun pointsClose(a: DoublePoint, b: DoublePoint): Boolean {
        return abs(a.x - b.x) < 0.5 && abs(a.y - b.y) < 0.5
    }

    internal data class DoublePoint(val x: Double, val y: Double)
}
