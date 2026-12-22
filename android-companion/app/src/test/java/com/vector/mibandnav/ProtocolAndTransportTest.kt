package com.vector.mibandnav

import com.vector.mibandnav.protocol.AlertType
import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.NavigationInstruction
import com.vector.mibandnav.protocol.NavigationPayload
import com.vector.mibandnav.protocol.PixelPoint
import com.vector.mibandnav.protocol.ProtocolSerializer
import com.vector.mibandnav.protocol.RoadAlert
import com.vector.mibandnav.protocol.VectorMapFrame
import com.vector.mibandnav.transport.LatestWinsSender
import com.vector.mibandnav.transport.MockLoopbackTransport
import com.vector.mibandnav.transport.WearConnectionState
import com.vector.mibandnav.transport.WearTransport
import com.vector.mibandnav.ui.ConnectionTestController
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolAndTransportTest {

    @Test
    fun encodeNavigationPayload_matchesFixedSchemaAndUnderBleBudget() {
        val payload = NavigationPayload(
            timestampMs = 1766380000123L,
            speedKmh = 46,
            speedLimitKmh = 50,
            navigation = NavigationInstruction(
                direction = NavigationDirection.RIGHT,
                distanceMeters = 180,
                roadName = "Lê Lợi"
            ),
            alert = RoadAlert(
                type = AlertType.SPEED_CAMERA,
                distanceMeters = 240,
                valueAmount = 50
            ),
            map = VectorMapFrame(
                routePoints = listOf(PixelPoint(96, 200), PixelPoint(96, 120), PixelPoint(140, 80)),
                surroundingRoads = listOf(
                    listOf(PixelPoint(20, 120), PixelPoint(172, 120)),
                    listOf(PixelPoint(96, 280), PixelPoint(96, 10))
                )
            )
        )

        val json = ProtocolSerializer.encodeNavigationPayload(payload)
        assertTrue("Payload must be < 1536 bytes", ProtocolSerializer.isWithinBleBudget(json))

        val parsed = JSONObject(json)
        assertEquals(1766380000123L, parsed.getLong("ts"))
        assertEquals(46, parsed.getInt("spd"))
        assertEquals(50, parsed.getInt("lim"))

        val nav = parsed.getJSONObject("nav")
        assertEquals("right", nav.getString("dir"))
        assertEquals(180, nav.getInt("dist"))
        assertEquals("Lê Lợi", nav.getString("road"))

        val alert = parsed.getJSONObject("alert")
        assertEquals("speed_cam", alert.getString("type"))
        assertEquals(240, alert.getInt("dist"))
        assertEquals(50, alert.getInt("val"))

        val map = parsed.getJSONObject("map")
        assertEquals(3, map.getJSONArray("route").length())
        assertEquals(2, map.getJSONArray("roads").length())
    }

    @Test
    fun tryDecodeAck_handlesValidAndInvalidPayloads() {
        val ack = ProtocolSerializer.tryDecodeAck("""{"ts":123456,"ack":true}""")
        assertNotNull(ack)
        assertEquals(123456L, ack!!.timestampMs)

        assertNull(ProtocolSerializer.tryDecodeAck("""{"ts":123456,"ack":false}"""))
        assertNull(ProtocolSerializer.tryDecodeAck("not-json"))
    }

    @Test
    fun mockLoopbackTransport_connectPingAckAndDisconnect() = runBlocking {
        withTimeout(5_000L) {
            val transport = MockLoopbackTransport(simulatedLatencyMs = 5L)
            assertEquals(WearConnectionState.Disconnected, transport.connectionState.value)

            val connectResult = transport.connect()
            assertTrue(connectResult.isSuccess)
            assertTrue(transport.connectionState.value is WearConnectionState.Connected)

            val pingTs = 1766380000999L
            val pingJson = ProtocolSerializer.encodePing(pingTs)

            val ackDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                transport.incomingMessages.first()
            }

            val sendResult = transport.sendJson(pingJson)
            assertTrue(sendResult.isSuccess)

            val incoming = ackDeferred.await()
            val ack = ProtocolSerializer.tryDecodeAck(incoming)
            assertNotNull(ack)
            assertEquals(pingTs, ack!!.timestampMs)

            transport.disconnect()
            assertEquals(WearConnectionState.Disconnected, transport.connectionState.value)
        }
    }

    @Test
    fun latestWinsSender_dropsStaleFramesUnderBackpressure() = runBlocking {
        withTimeout(5_000L) {
            val received = mutableListOf<String>()
            val slowTransport = object : WearTransport {
                override val transportName = "SlowTestTransport"
                override val connectionState: StateFlow<WearConnectionState> =
                    MutableStateFlow(WearConnectionState.Connected(transportName))
                override val incomingMessages: SharedFlow<String> = MutableSharedFlow()
                override suspend fun connect() = Result.success(Unit)
                override suspend fun disconnect() {}
                override suspend fun sendJson(jsonPayload: String): Result<Unit> {
                    delay(40L)
                    received.add(jsonPayload)
                    return Result.success(Unit)
                }
            }

            val sender = LatestWinsSender(slowTransport, this)
            sender.start()

            // Burst 5 frames rapidly while BLE is busy sending frame 1.
            for (i in 1..5) {
                sender.submit("""{"ts":$i}""")
                if (i == 1) delay(10L)
            }

            delay(150L)
            sender.stop()

            assertTrue("Expected conflated drop (< 5 sent), got ${received.size}", received.size <= 3)
            assertEquals("""{"ts":5}""", received.last())
        }
    }

    @Test
    fun connectionTestController_tracksRttAndDisconnectState() = runBlocking {
        withTimeout(5_000L) {
            val fakeClock = 10_000L
            val transport = MockLoopbackTransport(simulatedLatencyMs = 0L)
            val controller = ConnectionTestController(
                transport = transport,
                clockMs = { fakeClock },
                scope = this
            )

            controller.connect()
            delay(20L)
            assertTrue(controller.uiState.value.connectionState is WearConnectionState.Connected)

            controller.sendPing()
            delay(20L)
            assertNotNull(controller.uiState.value.lastRoundTripMs)
            assertTrue(controller.uiState.value.lastPayloadBytes > 0)

            controller.disconnect()
            delay(20L)
            assertEquals(WearConnectionState.Disconnected, controller.uiState.value.connectionState)
            controller.close()
        }
    }
}
