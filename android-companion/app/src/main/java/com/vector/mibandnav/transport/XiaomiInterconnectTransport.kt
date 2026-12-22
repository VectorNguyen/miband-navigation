package com.vector.mibandnav.transport

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Adapter for Xiaomi Wearable / Interconnect Android SDK (.aar placed in app/libs/).
 *
 * [UNVERIFIED] IMPORTANT:
 * Xiaomi does not publish the Interconnect Android SDK on Maven Central, and exact class/method
 * signatures differ slightly between official Xiaomi SDK versions (e.g., Xiaomi Wearable Open API 1.4
 * `com.xiaomi.xms.wearable.*` vs `com.xiaomi.wearable.interconnect.*` vs Notify custom bridge).
 *
 * This adapter keeps the project compiling cleanly out of the box without the proprietary `.aar`
 * while isolating all SDK-specific reflection/binding calls inside this single file.
 * See docs/SIDELOAD_GUIDE.md for wiring the exact `.aar` once downloaded.
 */
class XiaomiInterconnectTransport(
    private val context: Context,
    private val companionPackageName: String = "com.vector.mibandnav"
) : WearTransport {

    companion object {
        // [UNVERIFIED] Known candidate entry-point class names across Xiaomi Wearable SDK releases.
        private val CANDIDATE_SDK_CLASSES = listOf(
            "com.xiaomi.xms.wearable.Wearable",
            "com.xiaomi.wearable.interconnect.InterconnectClient"
        )
    }

    override val transportName: String = "Xiaomi Interconnect (Real Device)"

    private val mutableConnectionState =
        MutableStateFlow<WearConnectionState>(WearConnectionState.Disconnected)
    override val connectionState: StateFlow<WearConnectionState> =
        mutableConnectionState.asStateFlow()

    private val mutableIncomingMessages = MutableSharedFlow<String>(extraBufferCapacity = 32)
    override val incomingMessages: SharedFlow<String> = mutableIncomingMessages.asSharedFlow()

    private var detectedSdkClassName: String? = null

    fun isSdkAvailable(): Boolean {
        return detectSdkClass() != null
    }

    override suspend fun connect(): Result<Unit> {
        mutableConnectionState.value = WearConnectionState.Connecting

        val sdkClass = detectSdkClass()
        if (sdkClass == null) {
            val missingMessage =
                "Chưa tìm thấy Xiaomi Interconnect SDK (.aar) trong android-companion/app/libs/. " +
                    "Xem docs/SIDELOAD_GUIDE.md để nạp SDK hoặc chuyển sang Mock Loopback."
            mutableConnectionState.value = WearConnectionState.Error(missingMessage)
            return Result.failure(IllegalStateException(missingMessage))
        }

        // [UNVERIFIED] Replace this stub with direct SDK API calls matching your exact .aar version:
        // Example flow in Xiaomi Wearable Open API 1.4:
        //   1. NodeApi.getConnectedNodes() -> select connected Mi Band 9 nodeId
        //   2. MessageApi.addListener(nodeId, listener) -> forward bytes UTF-8 into mutableIncomingMessages
        //   3. Watch app package must equal companionPackageName ("com.vector.mibandnav") and share SHA-256 cert.
        val unverifiedNotice =
            "[UNVERIFIED] Đã phát hiện SDK ($sdkClass) cho $companionPackageName (context=${context.packageName}). " +
                "Hãy hoàn thiện 3 hàm bind (getConnectedNodes / addListener / sendMessage) khớp đúng phiên bản .aar của bạn."
        mutableConnectionState.value = WearConnectionState.Error(unverifiedNotice)
        return Result.failure(UnsupportedOperationException(unverifiedNotice))
    }

    override suspend fun disconnect() {
        // [UNVERIFIED] Unregister MessageApi listener / release Interconnect handle when wired.
        mutableConnectionState.value = WearConnectionState.Disconnected
    }

    override suspend fun sendJson(jsonPayload: String): Result<Unit> {
        if (mutableConnectionState.value !is WearConnectionState.Connected) {
            return Result.failure(
                IllegalStateException("Xiaomi Interconnect chưa kết nối (${mutableConnectionState.value})")
            )
        }
        // [UNVERIFIED] Call MessageApi.sendMessage(connectedNodeId, jsonPayload.toByteArray(Charsets.UTF_8))
        return Result.failure(
            UnsupportedOperationException("[UNVERIFIED] Wire MessageApi.sendMessage() for your .aar SDK.")
        )
    }

    /**
     * Hook called by the SDK message listener once wired to deliver UTF-8 JSON from Mi Band 9.
     */
    fun onIncomingBandMessage(rawUtf8Json: String) {
        mutableIncomingMessages.tryEmit(rawUtf8Json)
    }

    private fun detectSdkClass(): String? {
        if (detectedSdkClassName != null) return detectedSdkClassName
        for (className in CANDIDATE_SDK_CLASSES) {
            val found = try {
                Class.forName(className)
                true
            } catch (_: ClassNotFoundException) {
                false
            }
            if (found) {
                detectedSdkClassName = className
                return className
            }
        }
        return null
    }
}
