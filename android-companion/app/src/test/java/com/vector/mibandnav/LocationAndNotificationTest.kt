package com.vector.mibandnav

import com.vector.mibandnav.location.AdaptiveThrottlePolicy
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.location.SpeedHeadingFilter
import com.vector.mibandnav.location.VehicleMotionState
import com.vector.mibandnav.notifications.GoogleMapsNotificationParser
import com.vector.mibandnav.protocol.NavigationDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationAndNotificationTest {

    @Test
    fun speedHeadingFilter_zerosLowSpeedJitterAndLocksHeadingAtRedLight() {
        val filter = SpeedHeadingFilter()

        // Driving North-East at ~36 km/h (10 m/s)
        val moving = filter.processFix(
            timestampMs = 1_000L,
            latitude = 10.7700,
            longitude = 106.7000,
            speedMetersPerSecond = 10.0f,
            gpsBearingDegrees = 45.0f,
            accuracyMeters = 4.0f
        )
        assertEquals(36, moving.speedKmh)
        assertEquals(45.0, moving.headingDegrees, 0.1)

        // Stopped at traffic light: noisy 0.4 m/s (1.44 km/h) and erratic bearing 210 deg
        val stopped = filter.processFix(
            timestampMs = 2_000L,
            latitude = 10.77001,
            longitude = 106.70001,
            speedMetersPerSecond = 0.4f,
            gpsBearingDegrees = 210.0f,
            accuracyMeters = 6.0f
        )
        assertEquals("Jitter < 2 km/h must smooth to 0 (AC-202)", 0, stopped.speedKmh)
        assertEquals("Heading must stay locked at 45 deg when stopped (AC-307)", 45.0, stopped.headingDegrees, 0.1)
    }

    @Test
    fun adaptiveThrottlePolicy_enforcesMinGapDistanceHeadingAndStationaryBackoff() {
        val policy = AdaptiveThrottlePolicy()
        val start = VehicleMotionState(
            timestampMs = 1_000L,
            position = GeoPoint(10.7700, 106.7000),
            speedKmh = 40,
            rawSpeedKmh = 40.0,
            headingDegrees = 90.0,
            accuracyMeters = 4f
        )

        assertTrue("First frame always sends", policy.shouldSend(start, "sigA"))
        policy.recordSent(start, "sigA")

        // Too soon (< 400 ms) even with heading change -> blocked
        val tooSoon = start.copy(timestampMs = 1_250L, headingDegrees = 120.0)
        assertFalse(policy.shouldSend(tooSoon, "sigA"))

        // Heading delta > 10 deg after >= 400 ms -> allowed immediately
        val turned = start.copy(timestampMs = 1_450L, headingDegrees = 105.0)
        assertTrue(policy.shouldSend(turned, "sigA"))
        policy.recordSent(turned, "sigA")

        // Moved > 5m (~11m north) after >= 400 ms -> allowed immediately
        val moved = turned.copy(timestampMs = 1_900L, position = GeoPoint(10.7701, 106.7000))
        assertTrue(policy.shouldSend(moved, "sigA"))
        policy.recordSent(moved, "sigA")

        // Stationary for > 10s -> heartbeat relaxes to 3000 ms
        val stop1 = moved.copy(timestampMs = 3_000L, speedKmh = 0, rawSpeedKmh = 0.0)
        assertTrue(policy.shouldSend(stop1, "sigA"))
        policy.recordSent(stop1, "sigA")

        val stopAfter11s = stop1.copy(timestampMs = 14_500L)
        assertTrue(policy.shouldSend(stopAfter11s, "sigA"))
        policy.recordSent(stopAfter11s, "sigA")

        val stop1sLater = stopAfter11s.copy(timestampMs = 15_600L)
        assertFalse("Stationary heartbeat must wait 3000ms", policy.shouldSend(stop1sLater, "sigA"))

        val stop3sLater = stopAfter11s.copy(timestampMs = 17_600L)
        assertTrue("Stationary heartbeat fires after 3000ms", policy.shouldSend(stop3sLater, "sigA"))
    }

    @Test
    fun googleMapsParser_handles12RealVietnameseAndEnglishNotifications() {
        data class Sample(
            val title: String,
            val text: String,
            val expectedDir: NavigationDirection,
            val expectedDistMeters: Int,
            val expectedRoadContains: String
        )

        val samples = listOf(
            Sample("250 m", "Rẽ phải vào Đường Lê Lợi", NavigationDirection.RIGHT, 250, "Lê Lợi"),
            Sample("1,2 km", "Rẽ trái vào Nguyễn Huệ", NavigationDirection.LEFT, 1200, "Nguyễn Huệ"),
            Sample("400 m", "Chếch sang trái vào Võ Văn Kiệt", NavigationDirection.SLIGHT_LEFT, 400, "Võ Văn Kiệt"),
            Sample("150 m", "Chếch sang phải vào Nam Kỳ Khởi Nghĩa", NavigationDirection.SLIGHT_RIGHT, 150, "Nam Kỳ"),
            Sample("80 m", "Rẽ ngoặt sang trái vào Hẻm 12", NavigationDirection.SHARP_LEFT, 80, "Hẻm 12"),
            Sample("90 m", "Rẽ ngoặt sang phải vào Phạm Văn Đồng", NavigationDirection.SHARP_RIGHT, 90, "Phạm Văn Đồng"),
            Sample("300 m", "Quay đầu tại Điện Biên Phủ", NavigationDirection.UTURN, 300, "Điện Biên Phủ"),
            Sample("500 m", "Vào vòng xuyến, đi theo lối ra thứ 2 vào Cách Mạng Tháng 8", NavigationDirection.ROUNDABOUT, 500, "Cách Mạng"),
            Sample("2,5 km", "Tiếp tục đi thẳng trên Quốc lộ 1A", NavigationDirection.STRAIGHT, 2500, "Quốc lộ 1A"),
            Sample("Đã đến đích", "Chợ Bến Thành", NavigationDirection.ARRIVE, 0, "Chợ Bến Thành"),
            Sample("350 m", "Turn right onto Nguyen Trai", NavigationDirection.RIGHT, 350, "Nguyen Trai"),
            Sample("1.5 km", "Turn left onto Pasteur St", NavigationDirection.LEFT, 1500, "Pasteur St"),
            Sample("200 m", "At the roundabout, take the 2nd exit onto Hai Ba Trung", NavigationDirection.ROUNDABOUT, 200, "Hai Ba Trung"),
            Sample("100 m", "Make a U-turn onto Vo Thi Sau", NavigationDirection.UTURN, 100, "Vo Thi Sau")
        )

        for (sample in samples) {
            val result = GoogleMapsNotificationParser.parse(sample.title, sample.text)
            assertNotNull("Failed to parse: ${sample.title} / ${sample.text}", result)
            assertEquals("Direction mismatch for ${sample.text}", sample.expectedDir, result!!.direction)
            assertEquals("Distance mismatch for ${sample.title}", sample.expectedDistMeters, result.distanceMeters)
            assertTrue(
                "Expected road '${result.roadName}' to contain '${sample.expectedRoadContains}'",
                result.roadName.contains(sample.expectedRoadContains, ignoreCase = true)
            )
        }
    }

    @Test
    fun googleMapsParser_asciiFallbackStripsVietnameseDiacritics() {
        val parsed = GoogleMapsNotificationParser.parse(
            title = "180 m",
            text = "Rẽ phải vào Đường Điện Biên Phủ",
            asciiFallback = true
        )
        assertNotNull(parsed)
        assertEquals("Duong Dien Bien Phu", parsed!!.roadName)
    }
}
