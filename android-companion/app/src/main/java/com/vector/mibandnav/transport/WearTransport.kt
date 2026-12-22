package com.vector.mibandnav.transport

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Swappable transport contract between Android Companion and Xiaomi Smart Band 9.
 * Allows local verification via [MockLoopbackTransport] and real hardware integration
 * via [XiaomiInterconnectTransport] (or any alternate bridge if Global Mi Fitness restricts Interconnect).
 */
interface WearTransport {
    val transportName: String
    val connectionState: StateFlow<WearConnectionState>
    val incomingMessages: SharedFlow<String>

    suspend fun connect(): Result<Unit>
    suspend fun disconnect()
    suspend fun sendJson(jsonPayload: String): Result<Unit>
}
