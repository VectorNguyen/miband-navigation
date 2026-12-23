package com.vector.mibandnav.service

import com.vector.mibandnav.alerts.TrafficAlertRecord
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.map.OsrmRouteDetails
import com.vector.mibandnav.map.OsrmTurnStep
import com.vector.mibandnav.protocol.NavigationPayload
import com.vector.mibandnav.transport.WearConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TransportMode(val label: String) {
    MOCK_LOOPBACK("Mock Loopback (Test không cần .aar)"),
    XIAOMI_INTERCONNECT("Xiaomi Interconnect (Mi Band 9 thật)")
}

data class CompanionTelemetrySnapshot(
    val transportMode: TransportMode = TransportMode.MOCK_LOOPBACK,
    val connectionState: WearConnectionState = WearConnectionState.Disconnected,
    val serviceRunning: Boolean = false,
    val isNavigating: Boolean = false,
    val isDemoMode: Boolean = false,
    val currentPosition: GeoPoint = GeoPoint(10.7725, 106.6980), // Default: Ben Thanh Market, HCMC
    val headingDegrees: Double = 0.0,
    val hasRealGpsFix: Boolean = false,
    val lastRoundTripMs: Long? = null,
    val lastPayloadBytes: Int = 0,
    val latestPayload: NavigationPayload? = null,
    val activeDestination: GeoPoint? = null,
    val activeDestinationName: String = "",
    val activeRoutePoints: List<GeoPoint> = emptyList(),
    val activeRouteSteps: List<OsrmTurnStep> = emptyList(),
    val routeAlternatives: List<OsrmRouteDetails> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val routeTotalDistanceMeters: Int = 0,
    val routeTotalDurationSeconds: Int = 0,
    val visibleAlerts: List<TrafficAlertRecord> = emptyList(),
    val alertCountInDb: Int = 0,
    val asciiFallbackEnabled: Boolean = false,
    val eventLogs: List<String> = emptyList()
) {
    val activeRoutePointCount: Int
        get() = activeRoutePoints.size
}

/**
 * In-process telemetry store observed by Compose UI when screen is on.
 * Keeping telemetry detached from UI ensures zero UI rendering when Samsung S23 screen is off (AC-903).
 */
object ServiceTelemetryStore {
    private val mutableSnapshot = MutableStateFlow(CompanionTelemetrySnapshot())
    val snapshot: StateFlow<CompanionTelemetrySnapshot> = mutableSnapshot.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun update(transform: (CompanionTelemetrySnapshot) -> CompanionTelemetrySnapshot) {
        mutableSnapshot.value = transform(mutableSnapshot.value)
    }

    fun appendLog(message: String) {
        val stamp = synchronized(timeFormat) { timeFormat.format(Date()) }
        val entry = "[$stamp] $message"
        update { current ->
            val updatedLogs = (listOf(entry) + current.eventLogs).take(25)
            current.copy(eventLogs = updatedLogs)
        }
    }
}
