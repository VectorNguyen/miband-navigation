package com.vector.mibandnav.transport

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONException
import org.json.JSONObject

/**
 * Offline loopback transport for verifying Protocol v1, Ping/Ack latency,
 * disconnect recovery, and full navigation pipeline before placing the Xiaomi .aar SDK.
 */
class MockLoopbackTransport(
    private val simulatedLatencyMs: Long = 25L
) : WearTransport {

    override val transportName: String = "Mock Loopback"

    private val mutableConnectionState =
        MutableStateFlow<WearConnectionState>(WearConnectionState.Disconnected)
    override val connectionState: StateFlow<WearConnectionState> =
        mutableConnectionState.asStateFlow()

    private val mutableIncomingMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val incomingMessages: SharedFlow<String> = mutableIncomingMessages.asSharedFlow()

    private val mutableSentHistory = mutableListOf<String>()
    val sentHistory: List<String>
        get() = synchronized(mutableSentHistory) { mutableSentHistory.toList() }

    override suspend fun connect(): Result<Unit> {
        mutableConnectionState.value = WearConnectionState.Connecting
        if (simulatedLatencyMs > 0L) {
            delay(simulatedLatencyMs)
        }
        mutableConnectionState.value = WearConnectionState.Connected(transportName)
        return Result.success(Unit)
    }

    override suspend fun disconnect() {
        mutableConnectionState.value = WearConnectionState.Disconnected
    }

    fun simulateUnexpectedDisconnect() {
        mutableConnectionState.value = WearConnectionState.Disconnected
    }

    override suspend fun sendJson(jsonPayload: String): Result<Unit> {
        if (mutableConnectionState.value !is WearConnectionState.Connected) {
            return Result.failure(IllegalStateException("Mock transport is not connected"))
        }

        synchronized(mutableSentHistory) {
            mutableSentHistory.add(jsonPayload)
            if (mutableSentHistory.size > 100) {
                mutableSentHistory.removeAt(0)
            }
        }

        if (simulatedLatencyMs > 0L) {
            delay(simulatedLatencyMs)
        }

        val pingTimestamp = extractPingTimestamp(jsonPayload)
        if (pingTimestamp != null) {
            val ackJson = JSONObject()
                .put("ts", pingTimestamp)
                .put("ack", true)
                .toString()
            mutableIncomingMessages.tryEmit(ackJson)
        }

        return Result.success(Unit)
    }

    private fun extractPingTimestamp(rawJson: String): Long? {
        return try {
            val obj = JSONObject(rawJson)
            if (obj.optBoolean("ping", false)) {
                obj.optLong("ts", -1L).takeIf { it >= 0L }
            } else {
                null
            }
        } catch (_: JSONException) {
            null
        }
    }
}
