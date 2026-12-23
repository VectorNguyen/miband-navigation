package com.vector.mibandnav

import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.map.OsmRoadWay
import com.vector.mibandnav.map.OsrmRouteClient
import com.vector.mibandnav.map.OverpassRoadFetcher
import com.vector.mibandnav.map.RouteDeviationTracker
import com.vector.mibandnav.map.ShareIntentDestinationParser
import com.vector.mibandnav.map.VectorMapProjector
import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.NavigationInstruction
import com.vector.mibandnav.protocol.ProtocolSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorMapAndRoutingTest {

    @Test
    fun vectorMapProjector_headingUpPlacesForwardPointAboveVehicleAnchor() {
        val origin = GeoPoint(10.7700, 106.7000)
        // Point ~100m directly East of origin
        val eastPoint = GeoPoint(10.7700, 106.700915)

        // When vehicle heads East (90 deg), the East point must project straight UP (x ~= 96, y < 200)
        val pixelsPerMeter = VectorMapProjector.VEHICLE_ANCHOR_Y / 150.0
        val projected = VectorMapProjector.projectGeoPoint(
            point = eastPoint,
            origin = origin,
            headingDegrees = 90.0,
            pixelsPerMeter = pixelsPerMeter
        )

        assertEquals(VectorMapProjector.VEHICLE_ANCHOR_X, projected.x, 2.0)
        assertTrue("Forward point must have y < vehicle anchor (200), got ${projected.y}", projected.y < 100.0)
    }

    @Test
    fun vectorMapProjector_autoZoomUses3SpeedTiers() {
        assertEquals(150.0, VectorMapProjector.forwardLookaheadMetersForSpeed(20), 0.1)
        assertEquals(250.0, VectorMapProjector.forwardLookaheadMetersForSpeed(45), 0.1)
        assertEquals(400.0, VectorMapProjector.forwardLookaheadMetersForSpeed(80), 0.1)
    }

    @Test
    fun vectorMapProjector_enforcesStrictBlePayloadBudgetInDenseUrbanGrid() {
        val origin = GeoPoint(10.7769, 106.7009)

        // Simulate dense District 1 HCMC road grid: 80 overlapping multi-vertex roads
        val denseWays = (1..80).map { idx ->
            val latOffset = (idx - 40) * 0.00004
            val points = (0..12).map { step ->
                GeoPoint(
                    origin.latitude + latOffset + (step % 2) * 0.00002,
                    origin.longitude - 0.001 + step * 0.00018
                )
            }
            OsmRoadWay(
                wayId = idx.toLong(),
                highwayType = if (idx % 10 == 0) "primary" else "residential",
                name = "Road $idx",
                maxSpeedKmh = 50,
                oneWay = false,
                points = points
            )
        }

        val activeRoute = (0..20).map { step ->
            GeoPoint(origin.latitude + step * 0.0001, origin.longitude)
        }

        val (payload, encodedJson) = VectorMapProjector.buildBudgetedNavigationPayload(
            timestampMs = 1766380001000L,
            vehiclePosition = origin,
            headingDegrees = 0.0,
            speedKmh = 35,
            speedLimitKmh = 50,
            navigation = NavigationInstruction(NavigationDirection.LEFT, 120, "Nguyen Hue"),
            alert = null,
            activeRoute = activeRoute,
            surroundingWays = denseWays
        )

        val byteSize = ProtocolSerializer.utf8ByteLength(encodedJson)
        assertTrue(
            "Dense urban map payload MUST be strictly < 1536 bytes, got $byteSize",
            byteSize < ProtocolSerializer.MAX_PAYLOAD_BYTES
        )
        assertNotNull(payload.map)
        assertTrue("Active route must be preserved", payload.map!!.routePoints.size >= 2)
    }

    @Test
    fun shareIntentParser_extractsCoordinatesFromCommonGoogleMapsFormats() {
        val geo = ShareIntentDestinationParser.parseDestination("geo:10.7769,106.7009?q=Ben+Thanh")
        assertNotNull(geo)
        assertEquals(10.7769, geo!!.latitude, 1e-4)
        assertEquals(106.7009, geo.longitude, 1e-4)

        val queryUrl = ShareIntentDestinationParser.parseDestination(
            "Chợ Bến Thành https://www.google.com/maps/search/?api=1&query=10.7725,106.6980"
        )
        assertNotNull(queryUrl)
        assertEquals(10.7725, queryUrl!!.latitude, 1e-4)
        assertEquals(106.6980, queryUrl.longitude, 1e-4)

        val atUrl = ShareIntentDestinationParser.parseDestination(
            "https://www.google.com/maps/place/Test/@21.0285,105.8542,17z"
        )
        assertNotNull(atUrl)
        assertEquals(21.0285, atUrl!!.latitude, 1e-4)
        assertEquals(105.8542, atUrl.longitude, 1e-4)
    }

    @Test
    fun osrmRouteClient_decodesPolyline6AndTracksOffRouteDeviation() {
        val client = OsrmRouteClient()
        // Known polyline6 encoding for two HCMC points
        val decoded = client.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 1e5)
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].latitude, 0.01)
        assertEquals(-120.2, decoded[0].longitude, 0.01)

        val tracker = RouteDeviationTracker(
            offRouteThresholdMeters = 40.0,
            sustainedDurationMs = 5_000L,
            rerouteCooldownMs = 15_000L
        )
        val route = listOf(GeoPoint(10.7700, 106.7000), GeoPoint(10.7750, 106.7000))

        // On route -> no reroute
        assertFalse(tracker.shouldTriggerReroute(GeoPoint(10.7710, 106.70005), route, 20_000L))

        // Off route by ~100m at t=21s -> starts timer, does not trigger immediately
        val offPoint = GeoPoint(10.7710, 106.7010)
        assertFalse(tracker.shouldTriggerReroute(offPoint, route, 21_000L))
        // Still off route after 4s -> not yet
        assertFalse(tracker.shouldTriggerReroute(offPoint, route, 25_000L))
        // Off route for >= 5s -> triggers reroute!
        assertTrue(tracker.shouldTriggerReroute(offPoint, route, 26_100L))
        // Immediate next check within 15s cooldown -> suppressed
        assertFalse(tracker.shouldTriggerReroute(offPoint, route, 30_000L))
    }

    @Test
    fun overpassParser_parsesWaysAndMaxspeedCorrectly() {
        val fetcher = OverpassRoadFetcher()
        val sampleResponse = """
            {
              "elements": [
                {
                  "type": "way",
                  "id": 1001,
                  "tags": { "highway": "primary", "name": "Võ Văn Kiệt", "maxspeed": "60 km/h", "oneway": "yes" },
                  "geometry": [
                    { "lat": 10.7660, "lon": 106.6900 },
                    { "lat": 10.7660, "lon": 106.7000 }
                  ]
                },
                {
                  "type": "way",
                  "id": 1002,
                  "tags": { "highway": "residential", "name": "Hẻm nhỏ" },
                  "geometry": [
                    { "lat": 10.7670, "lon": 106.6910 },
                    { "lat": 10.7680, "lon": 106.6910 }
                  ]
                }
              ]
            }
        """.trimIndent()

        val ways = fetcher.parseOverpassResponse(sampleResponse)
        assertEquals(2, ways.size)
        assertEquals(60, ways[0].maxSpeedKmh)
        assertTrue(ways[0].oneWay)
        assertEquals(0, ways[1].maxSpeedKmh)
        assertFalse(ways[1].oneWay)
    }

    @Test
    fun vietnamPlaceSearchClient_parsesNominatimJsonResponse() {
        val client = com.vector.mibandnav.map.VietnamPlaceSearchClient()
        val raw = """
            [
              {
                "lat": "10.7725",
                "lon": "106.6980",
                "name": "Chợ Bến Thành",
                "display_name": "Chợ Bến Thành, Phường Bến Thành, Quận 1, Thành phố Hồ Chí Minh, Việt Nam"
              }
            ]
        """.trimIndent()

        val results = client.parseNominatimResponse(raw)
        assertEquals(1, results.size)
        assertEquals("Chợ Bến Thành", results[0].title)
        assertTrue(results[0].subtitle.contains("Quận 1"))
        assertEquals(10.7725, results[0].location.latitude, 1e-4)
    }

    @Test
    fun osrmRouteClient_parsesTurnStepsAndResolvesUpcomingManeuver() {
        val client = OsrmRouteClient()
        val sampleOsrm = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 1450.2,
                  "duration": 240.5,
                  "geometry": "_p~iF~ps|U_ulLnnqC",
                  "legs": [
                    {
                      "steps": [
                        {
                          "name": "Võ Văn Kiệt",
                          "distance": 500.0,
                          "maneuver": { "type": "depart", "modifier": "straight", "location": [106.6920, 10.7668] }
                        },
                        {
                          "name": "Lê Lợi",
                          "distance": 400.0,
                          "maneuver": { "type": "turn", "modifier": "left", "location": [106.6960, 10.7668] }
                        },
                        {
                          "name": "Nguyễn Huệ",
                          "distance": 0.0,
                          "maneuver": { "type": "arrive", "location": [106.7010, 10.7736] }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val details = client.parseOsrmRouteDetails(sampleOsrm)
        assertNotNull(details)
        assertEquals(1450, details!!.totalDistanceMeters)
        assertEquals(241, details.totalDurationSeconds)
        assertEquals(3, details.steps.size)
        assertEquals(NavigationDirection.LEFT, details.steps[1].direction)

        val upcoming = client.resolveCurrentInstruction(GeoPoint(10.7668, 106.6945), details.steps)
        assertNotNull(upcoming)
        assertEquals(NavigationDirection.LEFT, upcoming!!.direction)
        assertEquals("Lê Lợi", upcoming.roadName)
        assertTrue(upcoming.distanceMeters in 100..220)
    }
}
