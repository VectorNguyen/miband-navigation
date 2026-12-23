package com.vector.mibandnav.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vector.mibandnav.data.AppUserSettings
import com.vector.mibandnav.data.MapThemeMode
import com.vector.mibandnav.data.SavedPlace
import com.vector.mibandnav.data.VehicleMode
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.map.PlaceSearchResult
import com.vector.mibandnav.protocol.AlertType
import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.RoadAlert
import com.vector.mibandnav.service.CompanionTelemetrySnapshot
import com.vector.mibandnav.service.TransportMode
import com.vector.mibandnav.transport.WearConnectionState
import java.util.Calendar
import kotlin.math.roundToInt

private val GoogleBlue = Color(0xFF1A73E8)
private val GoogleNavGreen = Color(0xFF0F766E)
private val AlertRed = Color(0xFFDC2626)
private val AlertAmber = Color(0xFFD97706)
private val StatusGreen = Color(0xFF22C55E)
private val SurfaceDark = Color(0xFF131926)
private val SurfaceLight = Color(0xFFFFFFFF)
private val TextLightPrimary = Color(0xFFF8FAFC)
private val TextLightSecondary = Color(0xFF94A3B8)
private val TextDarkPrimary = Color(0xFF0F172A)
private val TextDarkSecondary = Color(0xFF475569)

private enum class AppBottomTab(val label: String, val icon: ImageVector) {
    MAP("Bản đồ", Icons.Rounded.Map),
    SAVED("Đã lưu", Icons.Rounded.Bookmark),
    TRIPS("Hành trình", Icons.Rounded.History),
    SETTINGS("Cài đặt", Icons.Rounded.Settings)
}

private val QUICK_VIETNAM_PLACES = listOf(
    PlaceSearchResult("Chợ Bến Thành", "Quận 1, TP. Hồ Chí Minh", GeoPoint(10.7725, 106.6980)),
    PlaceSearchResult("Landmark 81", "Bình Thạnh, TP. Hồ Chí Minh", GeoPoint(10.7950, 106.7218)),
    PlaceSearchResult("Sân bay Tân Sơn Nhất", "Tân Bình, TP. Hồ Chí Minh", GeoPoint(10.8185, 106.6588))
)

/**
 * Full 4-tab Android Companion navigation app:
 * Map (multi-route + motorcycle/car + parked pin) · Saved · Trips · Settings & Diagnostics.
 */
@Composable
fun CompanionDashboardScreen(
    telemetry: CompanionTelemetrySnapshot,
    userSettings: AppUserSettings,
    healthStatus: BackgroundHealthStatus,
    oemBrand: com.vector.mibandnav.system.PhoneOemBrand,
    updateStatusText: String,
    isCheckingUpdate: Boolean,
    searchResults: List<PlaceSearchResult>,
    isSearching: Boolean,
    onUpdateSettings: (AppUserSettings) -> Unit,
    onSearchQuerySubmitted: (String) -> Unit,
    onClearSearchResults: () -> Unit,
    onSelectDestination: (GeoPoint, String) -> Unit,
    onSelectRouteAlternative: (Int) -> Unit,
    onStartNavigation: () -> Unit,
    onStartDemoRide: () -> Unit,
    onStopDemoRide: () -> Unit,
    onSaveParkedSpotNow: (String) -> Unit,
    onClearParkedSpot: () -> Unit,
    onSelectTransportMode: (TransportMode) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onSendPing: () -> Unit,
    onClearRoute: (Boolean) -> Unit,
    onImportGeoJsonClicked: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenOemAutostartSettings: () -> Unit,
    onReopenSetupWizard: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onToggleAsciiFallback: (Boolean) -> Unit
) {
    var activeTab by remember { mutableStateOf(AppBottomTab.MAP) }
    var followVehicle by remember { mutableStateOf(true) }
    var recenterCounter by remember { mutableIntStateOf(0) }
    var searchText by remember { mutableStateOf("") }

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val darkMapMode = when (userSettings.themeMode) {
        MapThemeMode.DAY -> false
        MapThemeMode.NIGHT -> true
        MapThemeMode.AUTO -> hour >= 18 || hour < 6
    }

    val cardBg = if (darkMapMode) SurfaceDark else SurfaceLight
    val primaryText = if (darkMapMode) TextLightPrimary else TextDarkPrimary
    val secondaryText = if (darkMapMode) TextLightSecondary else TextDarkSecondary

    val isBandConnected = telemetry.connectionState is WearConnectionState.Connected
    val currentSpeed = telemetry.latestPayload?.speedKmh ?: 0
    val currentLimit = telemetry.latestPayload?.speedLimitKmh ?: 0
    val isOverspeed = currentLimit > 0 && currentSpeed > currentLimit + 3
    val activeNav = telemetry.latestPayload?.navigation
    val activeAlert = telemetry.latestPayload?.alert

    Scaffold(
        containerColor = if (darkMapMode) Color(0xFF0B1120) else Color(0xFFF8FAFC),
        bottomBar = {
            if (!telemetry.isNavigating) {
                NavigationBar(containerColor = cardBg) {
                    AppBottomTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            when (activeTab) {
                AppBottomTab.MAP -> {
                    MapNavigationTab(
                        telemetry = telemetry,
                        userSettings = userSettings,
                        searchResults = searchResults,
                        isSearching = isSearching,
                        searchText = searchText,
                        onSearchTextChange = { searchText = it },
                        darkMapMode = darkMapMode,
                        followVehicle = followVehicle,
                        recenterCounter = recenterCounter,
                        cardBg = cardBg,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        isBandConnected = isBandConnected,
                        currentSpeed = currentSpeed,
                        currentLimit = currentLimit,
                        isOverspeed = isOverspeed,
                        activeNav = activeNav,
                        activeAlert = activeAlert,
                        onToggleFollow = {
                            followVehicle = true
                            recenterCounter += 1
                        },
                        onUserPanMap = { followVehicle = false },
                        onToggleDarkMode = {
                            val next = if (darkMapMode) MapThemeMode.DAY else MapThemeMode.NIGHT
                            onUpdateSettings(userSettings.copy(themeMode = next))
                        },
                        onUpdateSettings = onUpdateSettings,
                        onSearchQuerySubmitted = onSearchQuerySubmitted,
                        onClearSearchResults = onClearSearchResults,
                        onSelectDestination = onSelectDestination,
                        onSelectRouteAlternative = onSelectRouteAlternative,
                        onStartNavigation = onStartNavigation,
                        onStartDemoRide = onStartDemoRide,
                        onSaveParkedSpotNow = onSaveParkedSpotNow,
                        onClearParkedSpot = onClearParkedSpot,
                        onSendPing = onSendPing,
                        onClearRoute = onClearRoute,
                        onOpenSettingsTab = { activeTab = AppBottomTab.SETTINGS }
                    )
                }

                AppBottomTab.SAVED -> {
                    SavedPlacesTab(
                        settings = userSettings,
                        darkMode = darkMapMode,
                        onNavigateToPlace = { point, name ->
                            activeTab = AppBottomTab.MAP
                            onSelectDestination(point, name)
                        },
                        onSearchNearbyPoi = { query ->
                            activeTab = AppBottomTab.MAP
                            searchText = query
                            onSearchQuerySubmitted(query)
                        },
                        onRemoveFavorite = { target ->
                            onUpdateSettings(
                                userSettings.copy(
                                    favorites = userSettings.favorites.filterNot { it.name == target.name }
                                )
                            )
                        }
                    )
                }

                AppBottomTab.TRIPS -> {
                    TripsHistoryTab(
                        settings = userSettings,
                        darkMode = darkMapMode,
                        onNavigateToPlace = { point, name ->
                            activeTab = AppBottomTab.MAP
                            onSelectDestination(point, name)
                        },
                        onSaveParkedSpotNow = { onSaveParkedSpotNow("Vị trí hiện tại") },
                        onClearParkedSpot = onClearParkedSpot
                    )
                }

                AppBottomTab.SETTINGS -> {
                    SettingsDiagnosticsTab(
                        telemetry = telemetry,
                        settings = userSettings,
                        health = healthStatus,
                        oemBrand = oemBrand,
                        updateStatusText = updateStatusText,
                        isCheckingUpdate = isCheckingUpdate,
                        darkMode = darkMapMode,
                        onUpdateSettings = onUpdateSettings,
                        onSelectTransportMode = onSelectTransportMode,
                        onStartService = onStartService,
                        onStopService = onStopService,
                        onSendPing = onSendPing,
                        onImportGeoJsonClicked = onImportGeoJsonClicked,
                        onToggleAsciiFallback = onToggleAsciiFallback,
                        onRequestLocationPermission = onRequestLocationPermission,
                        onOpenNotificationSettings = onOpenNotificationAccessSettings,
                        onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                        onOpenOemAutostartSettings = onOpenOemAutostartSettings,
                        onReopenSetupWizard = onReopenSetupWizard,
                        onCheckAppUpdate = onCheckAppUpdate
                    )
                }
            }
        }
    }
}

@Composable
private fun MapNavigationTab(
    telemetry: CompanionTelemetrySnapshot,
    userSettings: AppUserSettings,
    searchResults: List<PlaceSearchResult>,
    isSearching: Boolean,
    searchText: String,
    onSearchTextChange: (String) -> Unit,
    darkMapMode: Boolean,
    followVehicle: Boolean,
    recenterCounter: Int,
    cardBg: Color,
    primaryText: Color,
    secondaryText: Color,
    isBandConnected: Boolean,
    currentSpeed: Int,
    currentLimit: Int,
    isOverspeed: Boolean,
    activeNav: com.vector.mibandnav.protocol.NavigationInstruction?,
    activeAlert: RoadAlert?,
    onToggleFollow: () -> Unit,
    onUserPanMap: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onUpdateSettings: (AppUserSettings) -> Unit,
    onSearchQuerySubmitted: (String) -> Unit,
    onClearSearchResults: () -> Unit,
    onSelectDestination: (GeoPoint, String) -> Unit,
    onSelectRouteAlternative: (Int) -> Unit,
    onStartNavigation: () -> Unit,
    onStartDemoRide: () -> Unit,
    onSaveParkedSpotNow: (String) -> Unit,
    onClearParkedSpot: () -> Unit,
    onSendPing: () -> Unit,
    onClearRoute: (Boolean) -> Unit,
    onOpenSettingsTab: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-screen Interactive Map
        InteractiveNavigationMap(
            currentPosition = telemetry.currentPosition,
            headingDegrees = telemetry.headingDegrees,
            isNavigating = telemetry.isNavigating,
            followVehicle = followVehicle,
            darkMapMode = darkMapMode,
            routePoints = telemetry.activeRoutePoints,
            destination = telemetry.activeDestination,
            destinationName = telemetry.activeDestinationName,
            alerts = telemetry.visibleAlerts,
            recenterTrigger = recenterCounter,
            onMapLongPress = { tappedPoint ->
                onUserPanMap()
                onSelectDestination(tappedPoint, "Điểm đã ghim trên bản đồ")
            },
            onUserPanMap = onUserPanMap,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Overlay: Turn Banner OR Search Bar + Quick 1-Tap Chips + Parked Banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (telemetry.isNavigating) {
                GoogleMapsTurnBanner(
                    direction = activeNav?.direction ?: NavigationDirection.STRAIGHT,
                    distanceMeters = activeNav?.distanceMeters ?: telemetry.routeTotalDistanceMeters,
                    roadName = activeNav?.roadName?.ifBlank { telemetry.activeDestinationName }
                        ?: telemetry.activeDestinationName.ifBlank { "Đang dẫn đường..." },
                    bandConnected = isBandConnected,
                    payloadBytes = telemetry.lastPayloadBytes,
                    onBandBadgeClick = onOpenSettingsTab
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = cardBg,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        OutlinedTextField(
                            value = searchText,
                            onValueChange = onSearchTextChange,
                            placeholder = {
                                Text(
                                    text = "Tìm địa điểm tại Việt Nam...",
                                    color = secondaryText,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = GoogleBlue)
                            },
                            trailingIcon = {
                                if (isSearching) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = GoogleBlue
                                    )
                                } else if (searchText.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            onSearchTextChange("")
                                            onClearSearchResults()
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = secondaryText)
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearchQuerySubmitted(searchText) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = primaryText,
                                unfocusedTextColor = primaryText
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = { onSearchQuerySubmitted(searchText) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = GoogleBlue.copy(alpha = 0.14f),
                                contentColor = GoogleBlue
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Go")
                        }
                    }
                }

                // Quick 1-Tap Chips: Home, Work, Gas, Vietnam Landmarks
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPlaceChip("🏠 Về nhà", cardBg, primaryText) {
                        onSelectDestination(userSettings.homePlace.location, userSettings.homePlace.name)
                    }
                    QuickPlaceChip("💼 Công ty", cardBg, primaryText) {
                        onSelectDestination(userSettings.workPlace.location, userSettings.workPlace.name)
                    }
                    QuickPlaceChip("⛽ Trạm xăng", cardBg, primaryText) {
                        onSearchTextChange("Trạm xăng Petrolimex")
                        onSearchQuerySubmitted("Trạm xăng Petrolimex")
                    }
                    QUICK_VIETNAM_PLACES.forEach { place ->
                        QuickPlaceChip("📍 ${place.title}", cardBg, primaryText) {
                            onSelectDestination(place.location, place.title)
                        }
                    }
                }

                // Search Dropdown Results
                if (searchResults.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            searchResults.take(5).forEachIndexed { idx, place ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSearchTextChange(place.title)
                                            onClearSearchResults()
                                            onSelectDestination(place.location, place.title)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Rounded.Place, contentDescription = null, tint = GoogleBlue, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(place.title, color = primaryText, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(place.subtitle, color = secondaryText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (idx < searchResults.take(5).lastIndex) {
                                    HorizontalDivider(color = secondaryText.copy(alpha = 0.16f))
                                }
                            }
                        }
                    }
                }

                // Parked Car Banner when idle and parked location exists
                val parked = userSettings.parkedSpot
                if (parked != null && telemetry.activeDestination == null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, GoogleBlue.copy(alpha = 0.35f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.LocalParking, contentDescription = null, tint = GoogleBlue, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Đã nhớ chỗ đỗ xe", color = GoogleBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("${parked.label} • ${parked.savedAtText}", color = secondaryText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { onSelectDestination(parked.location, "Chỗ đỗ xe (${parked.label})") },
                                colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Về xe", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = onClearParkedSpot, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Xóa", tint = secondaryText, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Floating Forward Alert Banner (Camera / Overspeed <= 300m)
            if (activeAlert != null) {
                AlertBannerCard(alert = activeAlert)
            }
        }

        // 3. Bottom Overlay: Speed HUD + FABs + Multi-Route Preview / Navigation Bottom Sheet
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Speedometer + VN Speed Limit Circle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isOverspeed) AlertRed else cardBg,
                        shadowElevation = 6.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "$currentSpeed",
                                color = if (isOverspeed) Color.White else primaryText,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "km/h",
                                color = if (isOverspeed) Color(0xFFFEE2E2) else secondaryText,
                                fontSize = 10.sp
                            )
                        }
                    }
                    if (currentLimit > 0) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .shadow(6.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(5.dp, AlertRed, CircleShape)
                        ) {
                            Text("$currentLimit", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        }
                    }
                }

                // FAB Stack: Theme, Park Pin, Ping Watch, Recenter GPS
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MapFabButton(
                        icon = if (darkMapMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = "Theme",
                        bgColor = cardBg,
                        iconTint = primaryText,
                        onClick = onToggleDarkMode
                    )
                    MapFabButton(
                        icon = Icons.Rounded.LocalParking,
                        contentDescription = "Lưu chỗ đỗ xe",
                        bgColor = cardBg,
                        iconTint = GoogleBlue,
                        onClick = { onSaveParkedSpotNow("Vị trí hiện tại") }
                    )
                    MapFabButton(
                        icon = Icons.Rounded.Watch,
                        contentDescription = "Ping đồng hồ",
                        bgColor = cardBg,
                        iconTint = if (isBandConnected) StatusGreen else secondaryText,
                        onClick = onSendPing
                    )
                    MapFabButton(
                        icon = Icons.Rounded.MyLocation,
                        contentDescription = "Về vị trí",
                        bgColor = if (followVehicle) GoogleBlue else cardBg,
                        iconTint = if (followVehicle) Color.White else primaryText,
                        onClick = onToggleFollow
                    )
                }
            }

            // Dynamic Bottom Sheet
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cardBg,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        telemetry.isNavigating -> {
                            val adjustedDur = adjustDurationForVehicle(telemetry.routeTotalDurationSeconds, userSettings.vehicleMode)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = formatDurationLabel(adjustedDur),
                                            color = StatusGreen,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = GoogleBlue.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = userSettings.vehicleMode.label.uppercase(),
                                                color = GoogleBlue,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${formatDistanceLabel(telemetry.routeTotalDistanceMeters)} • ${telemetry.activeDestinationName}",
                                        color = secondaryText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { onClearRoute(true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Thoát", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        telemetry.activeDestination != null -> {
                            val dest = telemetry.activeDestination
                            val isFav = userSettings.favorites.any { it.name == telemetry.activeDestinationName }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = telemetry.activeDestinationName.ifBlank { "Điểm đến đã chọn" },
                                        color = primaryText,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val dur = adjustDurationForVehicle(telemetry.routeTotalDurationSeconds, userSettings.vehicleMode)
                                    val sub = if (telemetry.routeTotalDistanceMeters > 0) {
                                        "${formatDurationLabel(dur)} (${formatDistanceLabel(telemetry.routeTotalDistanceMeters)}) • ${userSettings.vehicleMode.label}"
                                    } else {
                                        "Đang tính tuyến OSRM..."
                                    }
                                    Text(sub, color = StatusGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                IconButton(
                                    onClick = {
                                        val updated = if (isFav) {
                                            userSettings.favorites.filterNot { it.name == telemetry.activeDestinationName }
                                        } else {
                                            listOf(SavedPlace(telemetry.activeDestinationName, "Đã lưu từ bản đồ", dest)) + userSettings.favorites
                                        }
                                        onUpdateSettings(userSettings.copy(favorites = updated))
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Lưu yêu thích",
                                        tint = if (isFav) AlertAmber else secondaryText
                                    )
                                }
                                IconButton(onClick = { onClearRoute(false) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Đóng", tint = secondaryText)
                                }
                            }

                            // Vehicle Mode Switcher (Motorcycle vs Car)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                VehicleMode.entries.forEach { mode ->
                                    val selected = userSettings.vehicleMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) GoogleBlue else secondaryText.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onUpdateSettings(userSettings.copy(vehicleMode = mode)) }
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(vertical = 7.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (mode == VehicleMode.MOTORCYCLE) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                                                contentDescription = null,
                                                tint = if (selected) Color.White else primaryText,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = mode.label,
                                                color = if (selected) Color.White else primaryText,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            // Multi-Route Alternatives Comparison Cards
                            if (telemetry.routeAlternatives.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    telemetry.routeAlternatives.forEachIndexed { idx, alt ->
                                        val selected = idx == telemetry.selectedRouteIndex
                                        val altDur = adjustDurationForVehicle(alt.totalDurationSeconds, userSettings.vehicleMode)
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) GoogleBlue.copy(alpha = 0.14f) else Color.Transparent,
                                            border = BorderStroke(1.5.dp, if (selected) GoogleBlue else secondaryText.copy(alpha = 0.25f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onSelectRouteAlternative(idx) }
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(
                                                    text = if (idx == 0) "NHANH NHẤT" else "TUYẾN ${idx + 1}",
                                                    color = GoogleBlue,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    text = formatDurationLabel(altDur),
                                                    color = primaryText,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    text = formatDistanceLabel(alt.totalDistanceMeters),
                                                    color = secondaryText,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = onStartNavigation,
                                colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bắt đầu dẫn đường", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        else -> {
                            Text("Sẵn sàng dẫn đường", color = primaryText, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text(
                                "Chọn Về nhà / Công ty ở trên, tìm địa điểm hoặc chạm giữ trên bản đồ.",
                                color = secondaryText,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onStartDemoRide,
                                    colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Demo Quận 1", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                                OutlinedButton(
                                    onClick = onSendPing,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Watch, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test Ping", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPlaceChip(label: String, bgColor: Color, textColor: Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        shadowElevation = 4.dp,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun MapFabButton(
    icon: ImageVector,
    contentDescription: String,
    bgColor: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = bgColor,
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(42.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun GoogleMapsTurnBanner(
    direction: NavigationDirection,
    distanceMeters: Int,
    roadName: String,
    bandConnected: Boolean,
    payloadBytes: Int,
    onBandBadgeClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = GoogleNavGreen,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Icon(
                    imageVector = directionIcon(direction),
                    contentDescription = direction.name,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(formatDistanceLabel(distanceMeters), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text(roadName, color = Color(0xFFE2E8F0), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.28f),
                modifier = Modifier.clickable(onClick = onBandBadgeClick)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (bandConnected) StatusGreen else AlertAmber)
                    )
                    Text("${payloadBytes}B", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AlertBannerCard(alert: RoadAlert) {
    val isCritical = alert.type == AlertType.SPEED_CAMERA ||
        alert.type == AlertType.RED_LIGHT_CAMERA ||
        alert.type == AlertType.OVERSPEED
    val title = when (alert.type) {
        AlertType.SPEED_CAMERA -> "Camera phạt nguội ${alert.valueAmount} km/h"
        AlertType.RED_LIGHT_CAMERA -> "Camera vượt đèn đỏ"
        AlertType.OVERSPEED -> "Vượt quá tốc độ ${alert.valueAmount} km/h"
        AlertType.NO_LEFT -> "Cấm rẽ trái phía trước"
        AlertType.NO_RIGHT -> "Cấm rẽ phải phía trước"
        AlertType.NO_UTURN -> "Cấm quay đầu"
        AlertType.ONE_WAY -> "Đường một chiều"
        AlertType.SPEED_LIMIT -> "Biển giới hạn ${alert.valueAmount} km/h"
        AlertType.RAIL_CROSSING -> "Giao cắt đường sắt"
        AlertType.SCHOOL_ZONE -> "Khu vực trường học"
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isCritical) AlertRed else AlertAmber,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
            Text(
                text = if (alert.distanceMeters > 0) "${alert.distanceMeters} m" else "NGAY",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.5.sp
            )
        }
    }
}

private fun directionIcon(direction: NavigationDirection): ImageVector {
    return when (direction) {
        NavigationDirection.LEFT -> Icons.Rounded.TurnLeft
        NavigationDirection.RIGHT -> Icons.Rounded.TurnRight
        NavigationDirection.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
        NavigationDirection.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
        NavigationDirection.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
        NavigationDirection.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
        NavigationDirection.UTURN -> Icons.Rounded.UTurnLeft
        NavigationDirection.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
        NavigationDirection.ARRIVE -> Icons.Rounded.Flag
        NavigationDirection.STRAIGHT, NavigationDirection.NONE -> Icons.Rounded.Straight
    }
}

private fun adjustDurationForVehicle(baseSeconds: Int, mode: VehicleMode): Int {
    if (baseSeconds <= 0) return 0
    return if (mode == VehicleMode.MOTORCYCLE) (baseSeconds * 0.82).roundToInt().coerceAtLeast(60) else baseSeconds
}

private fun formatDistanceLabel(meters: Int): String {
    return if (meters >= 1000) "%.1f km".format(meters / 1000.0) else "$meters m"
}

private fun formatDurationLabel(seconds: Int): String {
    val mins = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    return if (mins >= 60) "${mins / 60}g ${mins % 60}p" else "$mins phút"
}
