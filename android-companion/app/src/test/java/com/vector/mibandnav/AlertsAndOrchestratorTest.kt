package com.vector.mibandnav

import com.vector.mibandnav.alerts.AlertGeoJsonParser
import com.vector.mibandnav.alerts.AlertRepository
import com.vector.mibandnav.alerts.ForwardAlertScanner
import com.vector.mibandnav.alerts.RoadSpeedLimitMatcher
import com.vector.mibandnav.alerts.TrafficAlertRecord
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.location.VehicleMotionState
import com.vector.mibandnav.map.OsmRoadWay
import com.vector.mibandnav.map.OsrmRouteClient
import com.vector.mibandnav.map.OverpassRoadFetcher
import com.vector.mibandnav.map.RoadRepository
import com.vector.mibandnav.map.SimpleHttpClient
import com.vector.mibandnav.map.TileKey
import com.vector.mibandnav.protocol.AlertType
import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.NavigationInstruction
import com.vector.mibandnav.protocol.ProtocolSerializer
import com.vector.mibandnav.service.NavigationOrchestrator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AlertsAndOrchestratorTest {

    @Test
    fun alertGeoJsonParser_parsesBundledVietnamSampleDataset() {
        val sampleFile = File("src/main/assets/vn_alerts_sample.geojson")
        assertTrue("Bundled sample GeoJSON must exist", sampleFile.exists())

        val records = AlertGeoJsonParser.parseFeatureCollection(sampleFile.readText())
        assertTrue("Expected >= 5 Vietnam sample alerts", records.size >= 5)
        assertTrue(records.any { it.type == AlertType.SPEED_CAMERA })
        assertTrue(records.any { it.type == AlertType.RED_LIGHT_CAMERA })
    }

    @Test
    fun roadSpeedLimitMatcher_matchesAlignedRoadWithin25mAndRejectsPerpendicularOrMissing() {
        val eastboundOneWay = OsmRoadWay(
            wayId = 1L,
            highwayType = "primary",
            name = "Võ Văn Kiệt",
            maxSpeedKmh = 60,
            oneWay = true,
            points = listOf(GeoPoint(10.7668, 106.6900), GeoPoint(10.7668, 106.7000))
        )
        val crossStreet = OsmRoadWay(
            wayId = 2L,
            highwayType = "secondary",
            name = "Cross",
            maxSpeedKmh = 40,
            oneWay = false,
            points = listOf(GeoPoint(10.7650, 106.6950), GeoPoint(10.7690, 106.6950))
        )

        val vehiclePos = GeoPoint(10.76682, 106.6950)

        // Heading East (90 deg) matches eastbound one-way -> 60 km/h
        assertEquals(
            60,
            RoadSpeedLimitMatcher.matchSpeedLimitKmh(vehiclePos, 90.0, listOf(eastboundOneWay, crossStreet))
        )

        // Heading West (270 deg) does NOT match eastbound one-way (angle diff 180 deg) -> 0
        assertEquals(
            0,
            RoadSpeedLimitMatcher.matchSpeedLimitKmh(vehiclePos, 270.0, listOf(eastboundOneWay))
        )

        // Heading North (0 deg) matches crossStreet -> 40 km/h
        assertEquals(
            40,
            RoadSpeedLimitMatcher.matchSpeedLimitKmh(vehiclePos, 0.0, listOf(eastboundOneWay, crossStreet))
        )
    }

    @Test
    fun forwardAlertScanner_filters300mForwardConeAndLaneDirectionAndPrioritizesCorrectly() {
        val scanner = ForwardAlertScanner()
        val vehicle = GeoPoint(10.7668, 106.6930) // Heading East (90 deg)

        // ~240 m East (ahead, same direction East 90 deg) -> MUST TRIGGER
        val camAheadSameLane = TrafficAlertRecord(
            id = "cam_ahead",
            type = AlertType.SPEED_CAMERA,
            latitude = 10.7668,
            longitude = 106.6952,
            bearingDegrees = 90,
            valueAmount = 60,
            description = "Camera ahead"
        )
        // ~150 m East but facing West (270 deg, opposite lane!) -> MUST BE IGNORED
        val camOppositeLane = TrafficAlertRecord(
            id = "cam_opposite",
            type = AlertType.SPEED_CAMERA,
            latitude = 10.7668,
            longitude = 106.6944,
            bearingDegrees = 270,
            valueAmount = 60,
            description = "Opposite lane camera"
        )
        // ~100 m West (behind vehicle!) -> MUST BE IGNORED
        val camBehind = TrafficAlertRecord(
            id = "cam_behind",
            type = AlertType.SPEED_CAMERA,
            latitude = 10.7668,
            longitude = 106.6920,
            bearingDegrees = 90,
            valueAmount = 60,
            description = "Camera behind"
        )
        // ~120 m East prohibition sign (lower priority than speed_cam)
        val noLeftAhead = TrafficAlertRecord(
            id = "no_left",
            type = AlertType.NO_LEFT,
            latitude = 10.7668,
            longitude = 106.6941,
            bearingDegrees = 90,
            valueAmount = 0,
            description = "No left"
        )

        // Opposite lane & behind vehicle must return null when no overspeed
        assertNull(
            scanner.evaluateActiveAlert(
                vehiclePosition = vehicle,
                vehicleHeadingDegrees = 90.0,
                speedKmh = 55,
                speedLimitKmh = 60,
                nearbyRecords = listOf(camOppositeLane, camBehind)
            )
        )

        // When both speed_cam (240m) and overspeed (68 vs 60) and no_left (120m) apply -> speed_cam wins (AC-405)
        val winning = scanner.evaluateActiveAlert(
            vehiclePosition = vehicle,
            vehicleHeadingDegrees = 90.0,
            speedKmh = 68,
            speedLimitKmh = 60,
            nearbyRecords = listOf(noLeftAhead, camOppositeLane, camBehind, camAheadSameLane)
        )
        assertNotNull(winning)
        assertEquals(AlertType.SPEED_CAMERA, winning!!.type)
        assertTrue("Distance should be ~240m, got ${winning.distanceMeters}", winning.distanceMeters in 200..280)

        // Overspeed alone (lim=50, spd=54 > 50+3) triggers overspeed alert (AC-404)
        val overspeed = scanner.evaluateActiveAlert(
            vehiclePosition = vehicle,
            vehicleHeadingDegrees = 90.0,
            speedKmh = 54,
            speedLimitKmh = 50,
            nearbyRecords = listOf(noLeftAhead)
        )
        assertNotNull(overspeed)
        assertEquals(AlertType.OVERSPEED, overspeed!!.type)
        assertEquals(50, overspeed.valueAmount)
    }

    @Test
    fun navigationOrchestrator_runsEndToEndPipelineWithinBleBudget() = runBlocking {
        val roadRepo = object : RoadRepository {
            private val cachedWays = listOf(
                OsmRoadWay(
                    wayId = 10L,
                    highwayType = "primary",
                    name = "Võ Văn Kiệt",
                    maxSpeedKmh = 60,
                    oneWay = false,
                    points = listOf(GeoPoint(10.7668, 106.6900), GeoPoint(10.7668, 106.7000))
                )
            )
            override fun queryRoadsNear(center: GeoPoint, radiusMeters: Double) = cachedWays
            override fun isTileFresh(tileKey: TileKey, nowMs: Long, ttlMs: Long) = true
            override fun saveTileWays(tileKey: TileKey, ways: List<OsmRoadWay>, fetchedAtMs: Long) {}
        }

        val alertRepo = object : AlertRepository {
            private val records = listOf(
                TrafficAlertRecord(
                    id = "cam1",
                    type = AlertType.SPEED_CAMERA,
                    latitude = 10.7668,
                    longitude = 106.6950,
                    bearingDegrees = 90,
                    valueAmount = 60,
                    description = "Camera"
                )
            )
            override fun queryAlertsNear(center: GeoPoint, radiusMeters: Double) = records
            override fun upsertAll(records: List<TrafficAlertRecord>) = records.size
            override fun count() = records.size
        }

        val dummyHttp = object : SimpleHttpClient {
            override fun get(url: String, timeoutMs: Int) = "{}"
            override fun postForm(url: String, formBody: String, timeoutMs: Int) = "{}"
            override fun resolveRedirectLocation(url: String, timeoutMs: Int) = url
        }

        val orchestrator = NavigationOrchestrator(
            roadRepository = roadRepo,
            alertRepository = alertRepo,
            overpassRoadFetcher = OverpassRoadFetcher(dummyHttp),
            osrmRouteClient = OsrmRouteClient(dummyHttp),
            ioDispatcher = Dispatchers.Unconfined
        )
        orchestrator.setActiveRoute(
            destination = GeoPoint(10.7668, 106.7000),
            routePoints = listOf(GeoPoint(10.7668, 106.6930), GeoPoint(10.7668, 106.6980))
        )

        var emittedJson: String? = null
        val frame = orchestrator.onMotionUpdate(
            motion = VehicleMotionState(
                timestampMs = 5_000L,
                position = GeoPoint(10.7668, 106.6930),
                speedKmh = 58,
                rawSpeedKmh = 58.0,
                headingDegrees = 90.0,
                accuracyMeters = 4.0f
            ),
            googleMapsInstruction = NavigationInstruction(
                direction = NavigationDirection.STRAIGHT,
                distanceMeters = 500,
                roadName = "Võ Văn Kiệt"
            ),
            backgroundScope = this,
            onEmitJson = { json, _, _ -> emittedJson = json }
        )

        assertTrue(frame.emittedToBle)
        assertNotNull(emittedJson)
        assertTrue(frame.payloadBytes < ProtocolSerializer.MAX_PAYLOAD_BYTES)
        assertEquals(60, frame.payload.speedLimitKmh)
        assertEquals(AlertType.SPEED_CAMERA, frame.payload.alert?.type)
        assertTrue(frame.payload.map!!.routePoints.size >= 2)
    }
}
