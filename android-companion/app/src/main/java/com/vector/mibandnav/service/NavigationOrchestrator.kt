package com.vector.mibandnav.service

import com.vector.mibandnav.alerts.AlertRepository
import com.vector.mibandnav.alerts.ForwardAlertScanner
import com.vector.mibandnav.alerts.RoadSpeedLimitMatcher
import com.vector.mibandnav.location.AdaptiveThrottlePolicy
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.location.VehicleMotionState
import com.vector.mibandnav.map.OsrmRouteClient
import com.vector.mibandnav.map.OverpassRoadFetcher
import com.vector.mibandnav.map.RoadRepository
import com.vector.mibandnav.map.RouteDeviationTracker
import com.vector.mibandnav.map.TileKey
import com.vector.mibandnav.map.VectorMapProjector
import com.vector.mibandnav.protocol.NavigationInstruction
import com.vector.mibandnav.protocol.NavigationPayload
import com.vector.mibandnav.protocol.ProtocolSerializer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Result of evaluating one GPS fix through Phases 2, 3, and 4.
 */
data class OrchestratedFrame(
    val payload: NavigationPayload,
    val encodedJson: String,
    val payloadBytes: Int,
    val emittedToBle: Boolean
)

/**
 * Pure, testable navigation pipeline combining:
 * - Phase 2: GPS motion + Google Maps instruction + AdaptiveThrottlePolicy
 * - Phase 3: OSM tile cache + background Overpass fetch + OSRM route + Heading-Up VectorMapProjector
 * - Phase 4: OSM maxspeed map-matching + 300m ForwardAlertScanner
 */
class NavigationOrchestrator(
    private val roadRepository: RoadRepository,
    private val alertRepository: AlertRepository,
    private val overpassRoadFetcher: OverpassRoadFetcher,
    private val osrmRouteClient: OsrmRouteClient,
    private val throttlePolicy: AdaptiveThrottlePolicy = AdaptiveThrottlePolicy(),
    private val alertScanner: ForwardAlertScanner = ForwardAlertScanner(),
    private val deviationTracker: RouteDeviationTracker = RouteDeviationTracker(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    @Volatile
    private var activeDestination: GeoPoint? = null

    @Volatile
    private var activeRoutePoints: List<GeoPoint> = emptyList()

    fun setActiveRoute(destination: GeoPoint?, routePoints: List<GeoPoint>) {
        activeDestination = destination
        activeRoutePoints = routePoints
        deviationTracker.reset()
    }

    fun clearActiveRoute() {
        activeDestination = null
        activeRoutePoints = emptyList()
        deviationTracker.reset()
    }

    fun currentRoutePoints(): List<GeoPoint> = activeRoutePoints

    fun onMotionUpdate(
        motion: VehicleMotionState,
        googleMapsInstruction: NavigationInstruction?,
        backgroundScope: CoroutineScope,
        onEmitJson: (String, NavigationPayload, Int) -> Unit,
        onLogEvent: (String) -> Unit = {}
    ): OrchestratedFrame {
        // 1. Trigger non-blocking OSM tile cache refresh if entering an uncached tile (AC-301).
        val currentTile = TileKey.fromGeoPoint(motion.position)
        backgroundScope.launch(ioDispatcher) {
            val result = overpassRoadFetcher.fetchAndCacheIfNeeded(
                tileKey = currentTile,
                repository = roadRepository,
                nowMs = motion.timestampMs
            )
            result.onSuccess { fetchedWays ->
                if (fetchedWays > 0) {
                    onLogEvent("OSM cache: lưu $fetchedWays đoạn đường (tile ${currentTile.id})")
                }
            }
        }

        // 2. Check off-route deviation and trigger async OSRM re-route if needed (AC-302).
        val destination = activeDestination
        val routeSnapshot = activeRoutePoints
        if (destination != null &&
            deviationTracker.shouldTriggerReroute(motion.position, routeSnapshot, motion.timestampMs)
        ) {
            onLogEvent("Lệch tuyến > 40m: đang tính lại tuyến OSRM...")
            backgroundScope.launch(ioDispatcher) {
                val rerouted = osrmRouteClient.fetchRoute(motion.position, destination)
                rerouted.onSuccess { newPoints ->
                    activeRoutePoints = newPoints
                    onLogEvent("OSRM re-route thành công (${newPoints.size} điểm)")
                }.onFailure { err ->
                    onLogEvent("OSRM re-route lỗi: ${err.message}")
                }
            }
        }

        // 3. Fast local SQLite queries (< 10 ms).
        val lookaheadMeters = VectorMapProjector.forwardLookaheadMetersForSpeed(motion.speedKmh)
        val surroundingWays = roadRepository.queryRoadsNear(
            center = motion.position,
            radiusMeters = lookaheadMeters + 120.0
        )
        val nearbyAlerts = alertRepository.queryAlertsNear(
            center = motion.position,
            radiusMeters = 350.0
        )

        // 4. Match road speed limit (AC-401) and scan forward alerts / overspeed (AC-403..405).
        val matchedLimitKmh = RoadSpeedLimitMatcher.matchSpeedLimitKmh(
            vehiclePosition = motion.position,
            headingDegrees = motion.headingDegrees,
            candidateWays = surroundingWays
        )
        val activeAlert = alertScanner.evaluateActiveAlert(
            vehiclePosition = motion.position,
            vehicleHeadingDegrees = motion.headingDegrees,
            speedKmh = motion.speedKmh,
            speedLimitKmh = matchedLimitKmh,
            nearbyRecords = nearbyAlerts
        )

        // 5. Semantic signature lets throttle policy emit immediately on turn/alert/limit changes.
        val semanticSignature = buildString {
            append(googleMapsInstruction?.direction?.wireValue ?: "none")
            append('|')
            append(googleMapsInstruction?.roadName ?: "")
            append('|')
            append(matchedLimitKmh)
            append('|')
            append(activeAlert?.type?.wireValue ?: "none")
            append('|')
            append(activeAlert?.valueAmount ?: 0)
        }

        val shouldSend = throttlePolicy.shouldSend(motion, semanticSignature)

        // 6. Project Heading-Up vector map within strict < 1.5 KB BLE budget (AC-304, AC-305, AC-901).
        val (payload, encodedJson) = VectorMapProjector.buildBudgetedNavigationPayload(
            timestampMs = motion.timestampMs,
            vehiclePosition = motion.position,
            headingDegrees = motion.headingDegrees,
            speedKmh = motion.speedKmh,
            speedLimitKmh = matchedLimitKmh,
            navigation = googleMapsInstruction,
            alert = activeAlert,
            activeRoute = routeSnapshot,
            surroundingWays = surroundingWays
        )
        val payloadBytes = ProtocolSerializer.utf8ByteLength(encodedJson)

        if (shouldSend) {
            throttlePolicy.recordSent(motion, semanticSignature)
            onEmitJson(encodedJson, payload, payloadBytes)
        }

        return OrchestratedFrame(
            payload = payload,
            encodedJson = encodedJson,
            payloadBytes = payloadBytes,
            emittedToBle = shouldSend
        )
    }

    fun reset() {
        throttlePolicy.reset()
        deviationTracker.reset()
    }
}
