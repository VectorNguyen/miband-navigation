package com.vector.mibandnav.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vector.mibandnav.BuildConfig
import com.vector.mibandnav.data.AppUserSettings
import com.vector.mibandnav.data.MapThemeMode
import com.vector.mibandnav.data.SavedPlace
import com.vector.mibandnav.data.VehicleMode
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.service.CompanionTelemetrySnapshot
import com.vector.mibandnav.service.TransportMode
import com.vector.mibandnav.transport.WearConnectionState
import kotlin.math.roundToInt

data class BackgroundHealthStatus(
    val hasFineLocation: Boolean,
    val hasNotificationAccess: Boolean,
    val isBatteryUnrestricted: Boolean,
    val isServiceRunning: Boolean
)

private val TabBlue = Color(0xFF1A73E8)
private val TabGreen = Color(0xFF16A34A)
private val TabAmber = Color(0xFFD97706)
private val TabRed = Color(0xFFDC2626)

@Composable
fun SavedPlacesTab(
    settings: AppUserSettings,
    darkMode: Boolean,
    onNavigateToPlace: (GeoPoint, String) -> Unit,
    onSearchNearbyPoi: (String) -> Unit,
    onRemoveFavorite: (SavedPlace) -> Unit
) {
    val bg = if (darkMode) Color(0xFF0B1120) else Color(0xFFF1F5F9)
    val cardBg = if (darkMode) Color(0xFF131926) else Color.White
    val primary = if (darkMode) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val secondary = if (darkMode) Color(0xFF94A3B8) else Color(0xFF64748B)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
    ) {
        TabTopHeader(
            title = "Địa điểm đã lưu",
            subtitle = "1 chạm về nhà, công ty hoặc tìm tiện ích quanh đây",
            cardBg = cardBg,
            primary = primary,
            secondary = secondary
        )

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                SectionHeading("Lối tắt cá nhân", secondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShortcutTile(
                        icon = Icons.Rounded.Home,
                        title = settings.homePlace.name,
                        subtitle = settings.homePlace.address,
                        cardBg = cardBg,
                        primary = primary,
                        secondary = secondary,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToPlace(settings.homePlace.location, settings.homePlace.name) }
                    )
                    ShortcutTile(
                        icon = Icons.Rounded.Work,
                        title = settings.workPlace.name,
                        subtitle = settings.workPlace.address,
                        cardBg = cardBg,
                        primary = primary,
                        secondary = secondary,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToPlace(settings.workPlace.location, settings.workPlace.name) }
                    )
                }
            }

            item {
                SectionHeading("Tìm nhanh quanh đây", secondary)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PoiQuickButton(
                            icon = Icons.Rounded.LocalGasStation,
                            label = "Trạm xăng",
                            cardBg = cardBg,
                            primary = primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onSearchNearbyPoi("Trạm xăng Petrolimex") }
                        )
                        PoiQuickButton(
                            icon = Icons.Rounded.LocalParking,
                            label = "Bãi giữ xe",
                            cardBg = cardBg,
                            primary = primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onSearchNearbyPoi("Bãi giữ xe") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PoiQuickButton(
                            icon = Icons.Rounded.Place,
                            label = "Cà phê",
                            cardBg = cardBg,
                            primary = primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onSearchNearbyPoi("Quán cà phê") }
                        )
                        PoiQuickButton(
                            icon = Icons.Rounded.LocalHospital,
                            label = "Bệnh viện",
                            cardBg = cardBg,
                            primary = primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onSearchNearbyPoi("Bệnh viện") }
                        )
                    }
                }
            }

            item {
                SectionHeading("Địa điểm yêu thích (${settings.favorites.size})", secondary)
            }

            if (settings.favorites.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Chưa có địa điểm yêu thích. Khi chọn điểm đến trên bản đồ, bấm nút Lưu để thêm vào đây.",
                            color = secondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(settings.favorites) { place ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToPlace(place.location, place.name) }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = TabBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = place.name,
                                    color = primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = place.address,
                                    color = secondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onRemoveFavorite(place) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Xóa",
                                    tint = secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TripsHistoryTab(
    settings: AppUserSettings,
    darkMode: Boolean,
    onNavigateToPlace: (GeoPoint, String) -> Unit,
    onSaveParkedSpotNow: () -> Unit,
    onClearParkedSpot: () -> Unit
) {
    val bg = if (darkMode) Color(0xFF0B1120) else Color(0xFFF1F5F9)
    val cardBg = if (darkMode) Color(0xFF131926) else Color.White
    val primary = if (darkMode) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val secondary = if (darkMode) Color(0xFF94A3B8) else Color(0xFF64748B)

    val totalKm = settings.trips.sumOf { it.distanceMeters } / 1000.0
    val totalMin = (settings.trips.sumOf { it.durationSeconds } / 60.0).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
    ) {
        TabTopHeader(
            title = "Hành trình & Đỗ xe",
            subtitle = "Tự ghi nhớ chỗ đỗ xe khi kết thúc và lưu lịch sử chuyến đi",
            cardBg = cardBg,
            primary = primary,
            secondary = secondary
        )

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiTile("%.1f km".format(totalKm), "Quãng đường", cardBg, secondary, Modifier.weight(1f))
                    KpiTile("${settings.trips.size}", "Chuyến đi", cardBg, secondary, Modifier.weight(1f))
                    KpiTile("$totalMin phút", "Thời gian", cardBg, secondary, Modifier.weight(1f))
                }
            }

            item {
                SectionHeading("Vị trí đỗ xe gần nhất", secondary)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val parked = settings.parkedSpot
                    if (parked != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TabBlue.copy(alpha = 0.14f))
                            ) {
                                Icon(Icons.Rounded.LocalParking, contentDescription = null, tint = TabBlue)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(parked.label, color = primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Lưu lúc ${parked.savedAtText}", color = secondary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { onNavigateToPlace(parked.location, "Chỗ đỗ xe (${parked.label})") },
                                colors = ButtonDefaults.buttonColors(containerColor = TabBlue),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Về xe", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = onClearParkedSpot) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Xóa", tint = secondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "Chưa có chỗ đỗ xe được ghim.",
                                color = secondary,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = onSaveParkedSpotNow, shape = RoundedCornerShape(10.dp)) {
                                Text("Ghim ngay", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            item {
                SectionHeading("Lịch sử chuyến đi", secondary)
            }

            items(settings.trips) { trip ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToPlace(trip.destination, trip.destinationName) }
                            .padding(14.dp)
                    ) {
                        Icon(
                            imageVector = if (trip.vehicleMode == VehicleMode.MOTORCYCLE) {
                                Icons.Rounded.TwoWheeler
                            } else {
                                Icons.Rounded.DirectionsCar
                            },
                            contentDescription = null,
                            tint = TabBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = trip.destinationName,
                                color = primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val kmText = "%.1f km".format(trip.distanceMeters / 1000.0)
                            val minText = "${(trip.durationSeconds / 60).coerceAtLeast(1)} phút"
                            Text(
                                text = "$kmText • $minText • ${trip.dateLabel}",
                                color = secondary,
                                fontSize = 12.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = "Đi lại",
                            tint = TabGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDiagnosticsTab(
    telemetry: CompanionTelemetrySnapshot,
    settings: AppUserSettings,
    health: BackgroundHealthStatus,
    oemBrand: com.vector.mibandnav.system.PhoneOemBrand,
    updateStatusText: String,
    isCheckingUpdate: Boolean,
    darkMode: Boolean,
    onUpdateSettings: (AppUserSettings) -> Unit,
    onSelectTransportMode: (TransportMode) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onSendPing: () -> Unit,
    onImportGeoJsonClicked: () -> Unit,
    onToggleAsciiFallback: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenOemAutostartSettings: () -> Unit,
    onReopenSetupWizard: () -> Unit,
    onCheckAppUpdate: () -> Unit
) {
    val bg = if (darkMode) Color(0xFF0B1120) else Color(0xFFF1F5F9)
    val cardBg = if (darkMode) Color(0xFF131926) else Color.White
    val primary = if (darkMode) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val secondary = if (darkMode) Color(0xFF94A3B8) else Color(0xFF64748B)
    val isConnected = telemetry.connectionState is WearConnectionState.Connected

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
    ) {
        TabTopHeader(
            title = "Cài đặt & Chẩn đoán",
            subtitle = "Hãng máy: ${oemBrand.displayName} (${oemBrand.skinName})",
            cardBg = cardBg,
            primary = primary,
            secondary = secondary
        )

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Live Watch Connection Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background((if (isConnected) TabGreen else TabAmber).copy(alpha = 0.16f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Watch,
                                        contentDescription = null,
                                        tint = if (isConnected) TabGreen else TabAmber
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (isConnected) "Đồng hồ đã kết nối" else "Chờ kết nối đồng hồ",
                                        color = primary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "Ping: ${telemetry.lastRoundTripMs?.let { "${it}ms" } ?: "--"} • Gói BLE: ${telemetry.lastPayloadBytes} B",
                                        color = secondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            Button(
                                onClick = onSendPing,
                                enabled = telemetry.serviceRunning,
                                colors = ButtonDefaults.buttonColors(containerColor = TabBlue),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Ping", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = if (telemetry.serviceRunning) onStopService else onStartService,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (telemetry.serviceRunning) TabRed else TabGreen
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (telemetry.serviceRunning) "Dừng dịch vụ nền" else "Bật dịch vụ nền",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }
            }

            // 2. Watch Wake Duration & Directional Vibration
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeading("Hiển thị & Rung đồng hồ", secondary)

                        Text("Thời gian giữ sáng màn hình", color = primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(30 to "30s", 60 to "1 phút", 120 to "2 phút", 0 to "Luôn sáng").forEach { (sec, label) ->
                                val selected = settings.wakeDurationSeconds == sec
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) TabBlue else secondary.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onUpdateSettings(settings.copy(wakeDurationSeconds = sec)) }
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else primary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = secondary.copy(alpha = 0.18f))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Rung phân biệt hướng rẽ", color = primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    "Trái: 1 nhịp dài • Phải: 2 nhịp ngắn • Quay đầu: 3 nhịp",
                                    color = secondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Switch(
                                checked = settings.directionalVibration,
                                onCheckedChange = { onUpdateSettings(settings.copy(directionalVibration = it)) }
                            )
                        }

                        HorizontalDivider(color = secondary.copy(alpha = 0.18f))

                        Text("Giao diện Bản đồ (Ngày / Đêm)", color = primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            MapThemeMode.entries.forEach { mode ->
                                val selected = settings.themeMode == mode
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) TabBlue else secondary.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onUpdateSettings(settings.copy(themeMode = mode)) }
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (selected) Color.White else primary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Background Permissions & Multi-Brand Anti-Kill Diagnostics Checklist
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeading("Kiểm tra quyền & Chống bóp nền (${oemBrand.displayName})", secondary)
                        HealthDiagnosticRow(
                            title = "Vị trí GPS chính xác",
                            subtitle = "Định vị liên tục khi tắt màn hình bỏ túi",
                            isOk = health.hasFineLocation,
                            primary = primary,
                            secondary = secondary,
                            onFixClick = onRequestLocationPermission
                        )
                        HealthDiagnosticRow(
                            title = "Quyền đọc thông báo",
                            subtitle = "Tùy chọn đồng bộ hướng rẽ từ Google Maps",
                            isOk = health.hasNotificationAccess,
                            primary = primary,
                            secondary = secondary,
                            onFixClick = onOpenNotificationSettings
                        )
                        HealthDiagnosticRow(
                            title = "Tắt tối ưu pin chạy nền (1 chạm)",
                            subtitle = "Ngăn ${oemBrand.skinName} tự ngắt app khi bỏ túi",
                            isOk = health.isBatteryUnrestricted,
                            primary = primary,
                            secondary = secondary,
                            onFixClick = onOpenBatteryOptimizationSettings
                        )
                        HealthDiagnosticRow(
                            title = "Dịch vụ chạy nền (Foreground)",
                            subtitle = "Giữ kết nối Bluetooth ổn định với đồng hồ",
                            isOk = health.isServiceRunning,
                            primary = primary,
                            secondary = secondary,
                            onFixClick = onStartService
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onReopenSetupWizard,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Mở Setup Wizard", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            if (oemBrand.hasExtraAutostartMenu) {
                                OutlinedButton(
                                    onClick = onOpenOemAutostartSettings,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Tự khởi chạy", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 4. In-App Updater, Transport & Alert DB
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeading("Cập nhật & Dữ liệu", secondary)

                        Button(
                            onClick = onCheckAppUpdate,
                            enabled = !isCheckingUpdate,
                            colors = ButtonDefaults.buttonColors(containerColor = TabBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isCheckingUpdate) "Đang kiểm tra bản mới..." else "Kiểm tra cập nhật APK (GitHub Releases)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                        if (updateStatusText.isNotBlank()) {
                            Text(updateStatusText, color = TabBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        HorizontalDivider(color = secondary.copy(alpha = 0.18f))

                        TransportMode.entries.forEach { mode ->
                            val selected = telemetry.transportMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) TabBlue.copy(alpha = 0.14f) else Color.Transparent,
                                border = BorderStroke(1.dp, if (selected) TabBlue else secondary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTransportMode(mode) }
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) TabBlue else primary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Tên đường ASCII không dấu", color = primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("Bật nếu font đồng hồ bị lỗi dấu tiếng Việt", color = secondary, fontSize = 11.5.sp)
                            }
                            Switch(
                                checked = telemetry.asciiFallbackEnabled,
                                onCheckedChange = onToggleAsciiFallback
                            )
                        }

                        OutlinedButton(
                            onClick = onImportGeoJsonClicked,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Nạp DB Camera / Biển báo GeoJSON (${telemetry.alertCountInDb} điểm)", fontSize = 12.sp)
                        }

                        Text(
                            text = "Package: ${BuildConfig.APPLICATION_ID} • v${BuildConfig.VERSION_NAME}",
                            color = secondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabTopHeader(
    title: String,
    subtitle: String,
    cardBg: Color,
    primary: Color,
    secondary: Color
) {
    Surface(color = cardBg, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, color = primary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, color = secondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SectionHeading(text: String, color: Color) {
    Text(
        text = text.uppercase(),
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun ShortcutTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    cardBg: Color,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = TabBlue, modifier = Modifier.size(22.dp))
            Text(title, color = primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = secondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PoiQuickButton(
    icon: ImageVector,
    label: String,
    cardBg: Color,
    primary: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = TabBlue, modifier = Modifier.size(18.dp))
            Text(label, color = primary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun KpiTile(
    value: String,
    label: String,
    cardBg: Color,
    secondary: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp)
        ) {
            Text(value, color = TabBlue, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(label, color = secondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun HealthDiagnosticRow(
    title: String,
    subtitle: String,
    isOk: Boolean,
    primary: Color,
    secondary: Color,
    onFixClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onFixClick)
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (isOk) TabGreen else TabAmber,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(title, color = primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(subtitle, color = secondary, fontSize = 11.sp)
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = (if (isOk) TabGreen else TabAmber).copy(alpha = 0.15f)
        ) {
            Text(
                text = if (isOk) "Đạt" else "Mở cài đặt",
                color = if (isOk) TabGreen else TabAmber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}
