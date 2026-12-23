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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LightMode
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
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vector.mibandnav.BuildConfig
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.map.PlaceSearchResult
import com.vector.mibandnav.protocol.AlertType
import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.RoadAlert
import com.vector.mibandnav.service.CompanionTelemetrySnapshot
import com.vector.mibandnav.service.TransportMode
import com.vector.mibandnav.transport.WearConnectionState

private val GoogleBlue = Color(0xFF1A73E8)
private val GoogleNavGreen = Color(0xFF0F766E)
private val GoogleNavGreenDark = Color(0xFF0B5D56)
private val AlertRed = Color(0xFFDC2626)
private val AlertAmber = Color(0xFFD97706)
private val StatusGreen = Color(0xFF22C55E)
private val SurfaceDark = Color(0xFF131926)
private val SurfaceDarkElevated = Color(0xFF1E2638)
private val SurfaceLight = Color(0xFFFFFFFF)
private val TextLightPrimary = Color(0xFFF8FAFC)
private val TextLightSecondary = Color(0xFF94A3B8)
private val TextDarkPrimary = Color(0xFF0F172A)
private val TextDarkSecondary = Color(0xFF475569)

private val QUICK_VIETNAM_PLACES = listOf(
    PlaceSearchResult("Chợ Bến Thành", "Quận 1, TP. Hồ Chí Minh", GeoPoint(10.7725, 106.6980)),
    PlaceSearchResult("Phố đi bộ Nguyễn Huệ", "Quận 1, TP. Hồ Chí Minh", GeoPoint(10.7745, 106.7034)),
    PlaceSearchResult("Landmark 81", "Bình Thạnh, TP. Hồ Chí Minh", GeoPoint(10.7950, 106.7218)),
    PlaceSearchResult("Sân bay Tân Sơn Nhất", "Tân Bình, TP. Hồ Chí Minh", GeoPoint(10.8185, 106.6588)),
    PlaceSearchResult("Hồ Hoàn Kiếm", "Hoàn Kiếm, Hà Nội", GeoPoint(21.0285, 105.8542))
)

/**
 * Full-screen Google Maps-style navigation interface on Samsung Galaxy S23,
 * with live street map, Vietnam place search, on-phone turn-by-turn HUD,
 * speedometer + speed limit badge, camera radar overlay, Demo Ride preview,
 * and collapsible Mi Band 9 companion settings sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanionDashboardScreen(
    telemetry: CompanionTelemetrySnapshot,
    searchResults: List<PlaceSearchResult>,
    isSearching: Boolean,
    onSearchQuerySubmitted: (String) -> Unit,
    onClearSearchResults: () -> Unit,
    onSelectDestination: (GeoPoint, String) -> Unit,
    onStartNavigation: () -> Unit,
    onStartDemoRide: () -> Unit,
    onStopDemoRide: () -> Unit,
    onSelectTransportMode: (TransportMode) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onSendPing: () -> Unit,
    onClearRoute: () -> Unit,
    onImportGeoJsonClicked: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleAsciiFallback: (Boolean) -> Unit
) {
    var darkMapMode by remember { mutableStateOf(true) }
    var followVehicle by remember { mutableStateOf(true) }
    var recenterCounter by remember { mutableIntStateOf(0) }
    var searchText by remember { mutableStateOf("") }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val cardBg = if (darkMapMode) SurfaceDark else SurfaceLight
    val primaryText = if (darkMapMode) TextLightPrimary else TextDarkPrimary
    val secondaryText = if (darkMapMode) TextLightSecondary else TextDarkSecondary

    val isBandConnected = telemetry.connectionState is WearConnectionState.Connected
    val currentSpeed = telemetry.latestPayload?.speedKmh ?: 0
    val currentLimit = telemetry.latestPayload?.speedLimitKmh ?: 0
    val isOverspeed = currentLimit > 0 && currentSpeed > currentLimit + 3
    val activeNav = telemetry.latestPayload?.navigation
    val activeAlert = telemetry.latestPayload?.alert

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-screen Interactive Map (Google Maps Voyager Light / Dark Matter)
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
                followVehicle = false
                onSelectDestination(tappedPoint, "Điểm đã ghim trên bản đồ")
            },
            onUserPanMap = {
                followVehicle = false
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Overlay: Either Google Maps Green Turn Banner OR Floating Search Bar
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
                    onBandBadgeClick = { showSettingsSheet = true }
                )
            } else {
                // Floating Google Maps Search Bar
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
                            onValueChange = { searchText = it },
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
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = GoogleBlue
                                )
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
                                            searchText = ""
                                            onClearSearchResults()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear",
                                            tint = secondaryText
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { onSearchQuerySubmitted(searchText) }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = primaryText,
                                unfocusedTextColor = primaryText,
                                cursorColor = GoogleBlue
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        // Quick Mi Band 9 status pill on right of search bar
                        IconButton(onClick = { showSettingsSheet = true }) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.Watch,
                                    contentDescription = "Mi Band 9 Settings",
                                    tint = if (isBandConnected) StatusGreen else secondaryText
                                )
                            }
                        }
                    }
                }

                // Quick Vietnam landmark chips for instant 1-tap route preview
                if (searchResults.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (place in QUICK_VIETNAM_PLACES) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cardBg.copy(alpha = 0.94f),
                                shadowElevation = 4.dp,
                                modifier = Modifier.clickable {
                                    followVehicle = false
                                    onSelectDestination(place.location, place.title)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Place,
                                        contentDescription = null,
                                        tint = GoogleBlue,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = place.title,
                                        color = primaryText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Search Results Dropdown Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        shape = RoundedCornerShape(18.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            for (place in searchResults.take(5)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            searchText = place.title
                                            onClearSearchResults()
                                            followVehicle = false
                                            onSelectDestination(place.location, place.title)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Place,
                                        contentDescription = null,
                                        tint = GoogleBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.title,
                                            color = primaryText,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (place.subtitle.isNotEmpty()) {
                                            Text(
                                                text = place.subtitle,
                                                color = secondaryText,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = secondaryText.copy(alpha = 0.14f))
                            }
                        }
                    }
                }
            }

            // Active Traffic Camera / Sign / Overspeed Alert Banner (floating below top bar)
            if (activeAlert != null) {
                TrafficAlertFloatingBanner(alert = activeAlert)
            }
        }

        // 3. Bottom Layer: Speedometer + Speed Limit (Left), Map FABs (Right), Navigation Bottom Sheet
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Floating Speedometer + Vietnam Circular Speed Limit Sign (bottom-left like Google Maps/Vietmap)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isOverspeed) AlertRed else cardBg,
                        shadowElevation = 8.dp,
                        border = BorderStroke(
                            1.dp,
                            if (isOverspeed) Color.White.copy(alpha = 0.4f) else secondaryText.copy(alpha = 0.2f)
                        )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = currentSpeed.toString(),
                                color = if (isOverspeed) Color.White else primaryText,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 28.sp
                            )
                            Text(
                                text = "km/h",
                                color = if (isOverspeed) Color.White.copy(alpha = 0.9f) else secondaryText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (currentLimit > 0) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(54.dp)
                                .shadow(6.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(5.dp, AlertRed, CircleShape)
                        ) {
                            Text(
                                text = currentLimit.toString(),
                                color = Color.Black,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // Floating Right-Side Map Controls (Day/Dark, Recenter GPS, Band Settings)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    FilledTonalIconButton(
                        onClick = { darkMapMode = !darkMapMode },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = cardBg,
                            contentColor = primaryText
                        ),
                        modifier = Modifier
                            .size(46.dp)
                            .shadow(6.dp, CircleShape)
                    ) {
                        Icon(
                            imageVector = if (darkMapMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle Map Theme"
                        )
                    }

                    FilledTonalIconButton(
                        onClick = { showSettingsSheet = true },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = cardBg,
                            contentColor = if (isBandConnected) StatusGreen else primaryText
                        ),
                        modifier = Modifier
                            .size(46.dp)
                            .shadow(6.dp, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Mi Band 9 & Settings"
                        )
                    }

                    FilledTonalIconButton(
                        onClick = {
                            followVehicle = true
                            recenterCounter += 1
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (followVehicle) GoogleBlue else cardBg,
                            contentColor = if (followVehicle) Color.White else primaryText
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .shadow(8.dp, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = "Recenter on vehicle"
                        )
                    }
                }
            }

            // Google Maps-Style Bottom Navigation Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cardBg,
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                when {
                    // State 1: Actively Navigating
                    telemetry.isNavigating -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatDurationVietnamese(telemetry.routeTotalDurationSeconds),
                                        color = StatusGreen,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (telemetry.isDemoMode) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = GoogleBlue.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "DEMO",
                                                color = GoogleBlue,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${formatDistanceVietnamese(telemetry.routeTotalDistanceMeters)}  •  ${telemetry.activeDestinationName.ifBlank { "Đang dẫn đường" }}",
                                    color = secondaryText,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = {
                                    if (telemetry.isDemoMode) onStopDemoRide()
                                    onClearRoute()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Thoát", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // State 2: Route Preview (Destination picked, waiting to press "Bắt đầu")
                    telemetry.activeDestination != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = telemetry.activeDestinationName.ifBlank { "Điểm đến đã chọn" },
                                        color = primaryText,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val summary = if (telemetry.routeTotalDistanceMeters > 0) {
                                        "${formatDurationVietnamese(telemetry.routeTotalDurationSeconds)} (${formatDistanceVietnamese(telemetry.routeTotalDistanceMeters)})"
                                    } else {
                                        "Đang tính toán lộ trình OSRM..."
                                    }
                                    Text(
                                        text = summary,
                                        color = StatusGreen,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(onClick = onClearRoute) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Cancel route",
                                        tint = secondaryText
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        followVehicle = true
                                        recenterCounter += 1
                                        onStartNavigation()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue),
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Navigation,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Bắt đầu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                                OutlinedButton(
                                    onClick = { showSettingsSheet = true },
                                    shape = RoundedCornerShape(22.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Watch,
                                        contentDescription = null,
                                        tint = if (isBandConnected) StatusGreen else primaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Band 9", color = primaryText, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // State 3: Idle Explore Card (Quick Demo Ride + Connect Mi Band 9)
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "MiBandNav • Bản đồ trực tiếp",
                                        color = primaryText,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Nhấn giữ trên bản đồ để chọn đích • Band 9: ${if (isBandConnected) "Đã kết nối" else "Chưa kết nối"}",
                                        color = secondaryText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        followVehicle = true
                                        recenterCounter += 1
                                        onStartDemoRide()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Chạy thử Demo", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }

                                OutlinedButton(
                                    onClick = if (telemetry.serviceRunning) onStopService else onStartService,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Directions,
                                        contentDescription = null,
                                        tint = if (telemetry.serviceRunning) AlertRed else StatusGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (telemetry.serviceRunning) "Tắt GPS" else "Bật GPS",
                                        color = primaryText,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 4. Collapsible Mi Band 9 Companion & Power-User Settings Sheet
    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceDark,
            contentColor = TextLightPrimary
        ) {
            BandSettingsSheetContent(
                telemetry = telemetry,
                onSelectTransportMode = onSelectTransportMode,
                onStartService = onStartService,
                onStopService = onStopService,
                onSendPing = onSendPing,
                onImportGeoJsonClicked = onImportGeoJsonClicked,
                onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                onToggleAsciiFallback = onToggleAsciiFallback
            )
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
        shape = RoundedCornerShape(20.dp),
        color = GoogleNavGreen,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Icon(
                imageVector = directionIconFor(direction),
                contentDescription = direction.wireValue,
                tint = Color.White,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatDistanceVietnamese(distanceMeters),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = roadName,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = GoogleNavGreenDark,
                modifier = Modifier.clickable(onClick = onBandBadgeClick)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Watch,
                        contentDescription = "Mi Band 9",
                        tint = if (bandConnected) StatusGreen else Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (payloadBytes > 0) "${payloadBytes}B" else "Band",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun TrafficAlertFloatingBanner(alert: RoadAlert) {
    val isCritical = alert.type == AlertType.SPEED_CAMERA ||
        alert.type == AlertType.RED_LIGHT_CAMERA ||
        alert.type == AlertType.OVERSPEED
    val bgColor = if (isCritical) AlertRed else AlertAmber
    val label = when (alert.type) {
        AlertType.SPEED_CAMERA -> "Camera phạt nguội ${if (alert.valueAmount > 0) "${alert.valueAmount} km/h" else ""}"
        AlertType.RED_LIGHT_CAMERA -> "Camera vượt đèn đỏ phía trước"
        AlertType.OVERSPEED -> "Quá tốc độ! Giới hạn ${alert.valueAmount} km/h"
        AlertType.NO_LEFT -> "Biển cấm rẽ trái phía trước"
        AlertType.NO_RIGHT -> "Biển cấm rẽ phải phía trước"
        AlertType.NO_UTURN -> "Biển cấm quay đầu phía trước"
        AlertType.ONE_WAY -> "Đường một chiều phía trước"
        AlertType.SPEED_LIMIT -> "Giới hạn tốc độ ${alert.valueAmount} km/h"
        AlertType.RAIL_CROSSING -> "Giao cắt đường sắt phía trước"
        AlertType.SCHOOL_ZONE -> "Khu vực trường học phía trước"
    }.trim()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (alert.distanceMeters > 0) {
                Text(
                    text = "${alert.distanceMeters} m",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun BandSettingsSheetContent(
    telemetry: CompanionTelemetrySnapshot,
    onSelectTransportMode: (TransportMode) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onSendPing: () -> Unit,
    onImportGeoJsonClicked: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleAsciiFallback: (Boolean) -> Unit
) {
    val (statusLabel, statusColor) = when (val state = telemetry.connectionState) {
        is WearConnectionState.Connected -> "Connected (${state.transportName})" to StatusGreen
        is WearConnectionState.Connecting -> "Connecting..." to AlertAmber
        is WearConnectionState.Disconnected -> "Disconnected" to TextLightSecondary
        is WearConnectionState.Error -> "Error: ${state.message}" to AlertRed
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Kết nối Mi Band 9 & Cài đặt",
                color = TextLightPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Package: ${BuildConfig.APPLICATION_ID} • Màn hình Band 9: 192×490 (Nghỉ sau 30s)",
                color = TextLightSecondary,
                fontSize = 12.sp
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDarkElevated),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(statusLabel, color = statusColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                                contentColor = if (isMock) GoogleBlue else TextLightSecondary
                            )
                        ) {
                            Text("Mock Loopback", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onSelectTransportMode(TransportMode.XIAOMI_INTERCONNECT) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (!isMock) GoogleBlue else TextLightSecondary
                            )
                        ) {
                            Text("Xiaomi Real", fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = if (telemetry.serviceRunning) onStopService else onStartService,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (telemetry.serviceRunning) AlertRed else GoogleBlue
                            )
                        ) {
                            Text(if (telemetry.serviceRunning) "Stop Service" else "Start & Connect")
                        }
                        Button(
                            onClick = onSendPing,
                            enabled = telemetry.serviceRunning,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155))
                        ) {
                            Text("Test Ping")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "RTT: ${telemetry.lastRoundTripMs?.let { "${it} ms" } ?: "--"}  •  Payload: ${telemetry.lastPayloadBytes} / 1536 B  •  Biển báo: ${telemetry.alertCountInDb}",
                        color = TextLightSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenNotificationAccessSettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Quyền GG Maps", color = TextLightPrimary, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onImportGeoJsonClicked,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Nạp GeoJSON", color = TextLightPrimary, fontSize = 12.sp)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tên đường không dấu ASCII (fallback font Band)",
                    color = TextLightSecondary,
                    fontSize = 12.sp
                )
                Switch(
                    checked = telemetry.asciiFallbackEnabled,
                    onCheckedChange = onToggleAsciiFallback
                )
            }
        }

        item {
            Text(
                text = "Nhật ký gần đây",
                color = TextLightPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
            HorizontalDivider(color = TextLightSecondary.copy(alpha = 0.2f), modifier = Modifier.padding(top = 4.dp))
        }

        items(telemetry.eventLogs.take(10)) { line ->
            Text(
                text = line,
                color = TextLightSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

private fun directionIconFor(direction: NavigationDirection): ImageVector {
    return when (direction) {
        NavigationDirection.STRAIGHT -> Icons.Rounded.Straight
        NavigationDirection.LEFT -> Icons.Rounded.TurnLeft
        NavigationDirection.RIGHT -> Icons.Rounded.TurnRight
        NavigationDirection.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
        NavigationDirection.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
        NavigationDirection.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
        NavigationDirection.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
        NavigationDirection.UTURN -> Icons.Rounded.UTurnLeft
        NavigationDirection.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
        NavigationDirection.ARRIVE -> Icons.Rounded.Flag
        NavigationDirection.NONE -> Icons.AutoMirrored.Rounded.ArrowForward
    }
}

private fun formatDistanceVietnamese(meters: Int): String {
    if (meters <= 0) return "0 m"
    return if (meters >= 1000) {
        "%.1f km".format(meters / 1000.0)
    } else {
        "$meters m"
    }
}

private fun formatDurationVietnamese(seconds: Int): String {
    if (seconds <= 0) return "1 phút"
    val minutes = (seconds / 60).coerceAtLeast(1)
    return if (minutes >= 60) {
        "${minutes / 60} giờ ${minutes % 60} phút"
    } else {
        "$minutes phút"
    }
}
