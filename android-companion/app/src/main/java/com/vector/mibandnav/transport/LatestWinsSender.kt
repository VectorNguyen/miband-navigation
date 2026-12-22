package com.vector.mibandnav.transport

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Latest-Wins (Conflated) BLE sender.
 * Keeps at most ONE pending JSON frame. If a newer navigation frame arrives while
 * the previous BLE transfer is still in flight, the stale frame is dropped immediately
 * to prevent cumulative display latency (AC-204, AC-902).
 */
class LatestWinsSender(
    private val transport: WearTransport,
    private val scope: CoroutineScope,
    private val onSendCompleted: (payloadBytes: Int, result: Result<Unit>) -> Unit = { _, _ -> }
) {
    private val pendingChannel = Channel<String>(capacity = Channel.CONFLATED)
    private var workerJob: Job? = null

    fun start() {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch {
            for (latestPayload in pendingChannel) {
                val result = transport.sendJson(latestPayload)
                onSendCompleted(latestPayload.toByteArray(Charsets.UTF_8).size, result)
            }
        }
    }

    fun submit(jsonPayload: String) {
        pendingChannel.trySend(jsonPayload)
    }

    fun stop() {
        workerJob?.cancel()
        workerJob = null
    }
}
