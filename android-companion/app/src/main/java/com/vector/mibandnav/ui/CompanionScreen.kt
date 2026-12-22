package com.vector.mibandnav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vector.mibandnav.BuildConfig
import com.vector.mibandnav.service.CompanionTelemetrySnapshot
import com.vector.mibandnav.service.TransportMode
import com.vector.mibandnav.transport.WearConnectionState

private val BackgroundDark = Color(0xFF0B0F19)
private val CardDark = Color(0xFF151C2C)
private val AccentBlue = Color(0xFF4285F4)
private val StatusGreen = Color(0xFF22C55E)
private val StatusYellow = Color(0xFFFACC15)
private val StatusRed = Color(0xFFEF4444)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)

/**
 * Minimal Dark-Mode Jetpack Compose control panel for Samsung Galaxy S23.
 * Only renders while phone screen is awake; navigation runs inside NavigationForegroundService.
 */
@Composable
fun CompanionDashboardScreen(
    telemetry: CompanionTelemetrySnapshot,
    onSelectTransportMode: (TransportMode) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onSendPing: () -> Unit,
    onClearRoute: () -> Unit,
    onImportGeoJsonClicked: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleAsciiFallback: (Boolean) -> Unit
) {
    val (statusLabel, statusColor) = when (val state = telemetry.connectionState) {
        is WearConnectionState.Connected -> "Connected (${state.transportName})" to StatusGreen
        is WearConnectionState.Connecting -> "Connecting..." to StatusYellow
        is WearConnectionState.Disconnected -> "Disconnected" to TextSecondary
        is WearConnectionState.Error -> "Error: ${state.message}" to StatusRed
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "MiBandNav Companion",
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Package: ${BuildConfig.APPLICATION_ID} • Target: Mi Band 9 (192×490)",
                color = TextSecondary,
                fontSize = 12.sp
            )
        }

        // Phase 1: Interconnect Connection & Ping Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "1. Kết nối Mi Band 9 (Interconnect)",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isMock = telemetry.transportMode == TransportMode.MOCK_LOOPBACK
                        OutlinedButton(
                            onClick = { onSelectTransportMode(TransportMode.MOCK_LOOPBACK) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (isMock) AccentBlue else TextSecondary
                            )
                        ) {
                            Text("Mock Loopback", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onSelectTransportMode(TransportMode.XIAOMI_INTERCONNECT) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (!isMock) AccentBlue else TextSecondary
                            )
                        ) {
                            Text("Xiaomi Real", fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = if (telemetry.serviceRunning) onStopService else onStartService,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (telemetry.serviceRunning) StatusRed else AccentBlue
                            )
                        ) {
                            Text(if (telemetry.serviceRunning) "Stop Service" else "Start & Connect")
                        }
                        Button(
                            onClick = onSendPing,
                            enabled = telemetry.serviceRunning,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                        ) {
                            Text("Test Ping")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "RTT: ${telemetry.lastRoundTripMs?.let { "${it} ms" } ?: "--"}  •  Payload: ${telemetry.lastPayloadBytes} / 1536 B",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Phase 2-4: Live HUD, Map & Alerts Status Card
        item {
            val payload = telemetry.latestPayload
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "2. Dẫn đường, Bản đồ Vector & Cảnh báo",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tốc độ: ${payload?.speedKmh ?: 0} km/h  |  Giới hạn OSM: ${payload?.speedLimitKmh ?: 0} km/h",
                        color = TextPrimary,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Google Maps: ${payload?.navigation?.let { "${it.direction.wireValue} (${it.distanceMeters}m) ${it.roadName}" } ?: "Chưa có chỉ dẫn"}",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Cảnh báo 300m: ${payload?.alert?.let { "${it.type.wireValue} (${it.distanceMeters}m, val=${it.valueAmount})" } ?: "An toàn"}",
                        color = if (payload?.alert != null) StatusYellow else TextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Tuyến xanh OSRM: ${telemetry.activeRoutePointCount} điểm  •  CSDL biển báo: ${telemetry.alertCountInDb} điểm",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenNotificationAccessSettings,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Quyền GG Maps", fontSize = 12.sp, color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = onImportGeoJsonClicked,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Nạp GeoJSON", fontSize = 12.sp, color = TextPrimary)
                        }
                    }

                    if (telemetry.activeDestination != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onClearRoute,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Xóa tuyến xanh OSRM", color = StatusYellow, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tên đường không dấu ASCII (fallback font)",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Switch(
                            checked = telemetry.asciiFallbackEnabled,
                            onCheckedChange = onToggleAsciiFallback
                        )
                    }
                }
            }
        }

        // Event Log Card
        item {
            Text(
                text = "Nhật ký sự kiện",
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))
        }

        items(telemetry.eventLogs) { line ->
            Text(
                text = line,
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
