package com.vector.mibandnav.ui

import com.vector.mibandnav.protocol.ProtocolSerializer
import com.vector.mibandnav.transport.MockLoopbackTransport
import com.vector.mibandnav.transport.WearConnectionState
import com.vector.mibandnav.transport.WearTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ConnectionTestUiState(
    val transportName: String = "",
    val connectionState: WearConnectionState = WearConnectionState.Disconnected,
    val lastRoundTripMs: Long? = null,
    val lastPayloadBytes: Int = 0,
    val eventLogs: List<String> = emptyList()
)

/**
 * Pure, framework-free state controller for Phase 1 Connection & Ping/Ack testing (AC-104..106).
 * Easily unit-tested on JVM without Android instrumentation.
 */
class ConnectionTestController(
    private var transport: WearTransport = MockLoopbackTransport(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val mutableUiState = MutableStateFlow(
        ConnectionTestUiState(transportName = transport.transportName)
    )
    val uiState: StateFlow<ConnectionTestUiState> = mutableUiState.asStateFlow()

    private var observerJob: Job? = null

    init {
        attachTransportObservers(transport)
    }

    fun switchTransport(newTransport: WearTransport) {
        scope.launch {
            transport.disconnect()
            transport = newTransport
            mutableUiState.value = mutableUiState.value.copy(
                transportName = newTransport.transportName,
                connectionState = newTransport.connectionState.value
            )
            attachTransportObservers(newTransport)
            appendLog("Đã chuyển kênh sang ${newTransport.transportName}")
        }
    }

    fun connect() {
        scope.launch {
            appendLog("Đang kết nối tới ${transport.transportName}...")
            val result = transport.connect()
            result.onFailure { err ->
                appendLog("Kết nối thất bại: ${err.message}")
            }
        }
    }

    fun sendPing() {
        scope.launch {
            val timestamp = clockMs()
            val pingJson = ProtocolSerializer.encodePing(timestamp)
            val bytes = ProtocolSerializer.utf8ByteLength(pingJson)
            mutableUiState.value = mutableUiState.value.copy(lastPayloadBytes = bytes)
            appendLog("Gửi Ping ($bytes bytes)")

            val result = transport.sendJson(pingJson)
            result.onFailure { err ->
                appendLog("Gửi Ping thất bại: ${err.message}")
            }
        }
    }

    fun disconnect() {
        scope.launch {
            transport.disconnect()
            appendLog("Đã ngắt kết nối thủ công")
        }
    }

    fun close() {
        observerJob?.cancel()
        observerJob = null
    }

    private fun attachTransportObservers(target: WearTransport) {
        observerJob?.cancel()
        observerJob = scope.launch {
            launch {
                target.connectionState.collect { state ->
                    mutableUiState.value = mutableUiState.value.copy(connectionState = state)
                }
            }
            launch {
                target.incomingMessages.collect { incoming ->
                    val ack = ProtocolSerializer.tryDecodeAck(incoming)
                    if (ack != null) {
                        val rtt = (clockMs() - ack.timestampMs).coerceAtLeast(0L)
                        mutableUiState.value = mutableUiState.value.copy(lastRoundTripMs = rtt)
                        appendLog("Nhận ACK từ Mi Band (RTT: ${rtt}ms)")
                    }
                }
            }
        }
    }

    private fun appendLog(entry: String) {
        val updated = (listOf(entry) + mutableUiState.value.eventLogs).take(20)
        mutableUiState.value = mutableUiState.value.copy(eventLogs = updated)
    }
}
