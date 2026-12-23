package com.vector.mibandnav

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.vector.mibandnav.alerts.AlertDatabase
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.map.DefaultHttpClient
import com.vector.mibandnav.map.PlaceSearchResult
import com.vector.mibandnav.map.ShareIntentDestinationParser
import com.vector.mibandnav.map.VietnamPlaceSearchClient
import com.vector.mibandnav.notifications.ActiveNavigationStore
import com.vector.mibandnav.service.NavigationForegroundService
import com.vector.mibandnav.service.ServiceTelemetryStore
import com.vector.mibandnav.ui.CompanionDashboardScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import java.io.File

/**
 * Main entry Activity for MiBandNav on Samsung Galaxy S23.
 * Hosts the full-screen Google Maps-style navigation interface, Vietnam address search,
 * Google Maps Share Intent reception (AC-302), GeoJSON alert import (AC-402), and Foreground Service.
 */
class MainActivity : ComponentActivity() {

    private val placeSearchClient = VietnamPlaceSearchClient()
    private var searchResultsState by mutableStateOf<List<PlaceSearchResult>>(emptyList())
    private var isSearchingState by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val denied = grants.filterValues { !it }.keys
        if (denied.isEmpty()) {
            ServiceTelemetryStore.appendLog("Đã cấp đầy đủ quyền GPS / Bluetooth")
        } else {
            ServiceTelemetryStore.appendLog("Còn thiếu quyền: ${denied.joinToString()}")
        }
    }

    private val geoJsonPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            importGeoJsonFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureOsmDroidCache()
        preloadAlertCount()
        requestRequiredPermissions()
        handleIncomingNavigationIntent(intent)

        setContent {
            val telemetry by ServiceTelemetryStore.snapshot.collectAsState()
            CompanionDashboardScreen(
                telemetry = telemetry,
                searchResults = searchResultsState,
                isSearching = isSearchingState,
                onSearchQuerySubmitted = { query -> performVietnamPlaceSearch(query) },
                onClearSearchResults = { searchResultsState = emptyList() },
                onSelectDestination = { destination, name ->
                    selectDestinationOnService(destination, name, autoStartNavigation = false)
                },
                onStartNavigation = {
                    ensureServiceStarted()
                    val navIntent = Intent(this, NavigationForegroundService::class.java).apply {
                        action = NavigationForegroundService.ACTION_START_NAVIGATION
                    }
                    startService(navIntent)
                },
                onStartDemoRide = {
                    val demoIntent = Intent(this, NavigationForegroundService::class.java).apply {
                        action = NavigationForegroundService.ACTION_START_DEMO
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(demoIntent)
                    } else {
                        startService(demoIntent)
                    }
                },
                onStopDemoRide = {
                    val stopDemoIntent = Intent(this, NavigationForegroundService::class.java).apply {
                        action = NavigationForegroundService.ACTION_STOP_DEMO
                    }
                    startService(stopDemoIntent)
                },
                onSelectTransportMode = { mode ->
                    ServiceTelemetryStore.update { it.copy(transportMode = mode) }
                    ServiceTelemetryStore.appendLog("Chọn chế độ truyền: ${mode.label}")
                },
                onStartService = {
                    requestRequiredPermissions()
                    NavigationForegroundService.startService(
                        this,
                        ServiceTelemetryStore.snapshot.value.transportMode
                    )
                },
                onStopService = {
                    NavigationForegroundService.stopService(this)
                },
                onSendPing = {
                    val pingIntent = Intent(this, NavigationForegroundService::class.java).apply {
                        action = NavigationForegroundService.ACTION_SEND_PING
                    }
                    startService(pingIntent)
                },
                onClearRoute = {
                    val clearIntent = Intent(this, NavigationForegroundService::class.java).apply {
                        action = NavigationForegroundService.ACTION_CLEAR_DESTINATION
                    }
                    startService(clearIntent)
                },
                onImportGeoJsonClicked = {
                    geoJsonPickerLauncher.launch(arrayOf("application/json", "application/geo+json", "*/*"))
                },
                onOpenNotificationAccessSettings = {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                onToggleAsciiFallback = { enabled ->
                    ActiveNavigationStore.asciiRoadNameFallback = enabled
                    ServiceTelemetryStore.update { it.copy(asciiFallbackEnabled = enabled) }
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingNavigationIntent(intent)
    }

    private fun configureOsmDroidCache() {
        val config = Configuration.getInstance()
        config.userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
        val basePath = File(cacheDir, "osmdroid")
        val tileCache = File(basePath, "tiles")
        tileCache.mkdirs()
        config.osmdroidBasePath = basePath
        config.osmdroidTileCache = tileCache
    }

    private fun preloadAlertCount() {
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val db = AlertDatabase(this@MainActivity)
                try {
                    if (db.count() == 0) {
                        val sample = assets.open("vn_alerts_sample.geojson")
                            .bufferedReader(Charsets.UTF_8)
                            .use { it.readText() }
                        db.importGeoJson(sample)
                    }
                    val total = db.count()
                    val visible = db.queryAlertsNear(
                        ServiceTelemetryStore.snapshot.value.currentPosition,
                        5_000.0
                    )
                    ServiceTelemetryStore.update {
                        it.copy(alertCountInDb = total, visibleAlerts = visible)
                    }
                } finally {
                    db.close()
                }
            }
        }
    }

    private fun performVietnamPlaceSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            searchResultsState = emptyList()
            return
        }
        isSearchingState = true
        lifecycleScope.launch(Dispatchers.IO) {
            val result = placeSearchClient.search(trimmed)
            withContext(Dispatchers.Main) {
                isSearchingState = false
                result.onSuccess { places ->
                    searchResultsState = places
                    if (places.isEmpty()) {
                        ServiceTelemetryStore.appendLog("Không tìm thấy địa điểm: $trimmed")
                    }
                }.onFailure { err ->
                    ServiceTelemetryStore.appendLog("Lỗi tìm địa điểm: ${err.message}")
                }
            }
        }
    }

    private fun selectDestinationOnService(
        destination: GeoPoint,
        destinationName: String,
        autoStartNavigation: Boolean
    ) {
        ensureServiceStarted()
        val destIntent = Intent(this, NavigationForegroundService::class.java).apply {
            action = NavigationForegroundService.ACTION_SET_DESTINATION
            putExtra(NavigationForegroundService.EXTRA_DEST_LAT, destination.latitude)
            putExtra(NavigationForegroundService.EXTRA_DEST_LON, destination.longitude)
            putExtra(NavigationForegroundService.EXTRA_DEST_NAME, destinationName)
            putExtra(NavigationForegroundService.EXTRA_AUTO_START_NAV, autoStartNavigation)
        }
        startService(destIntent)
    }

    private fun ensureServiceStarted() {
        if (!ServiceTelemetryStore.snapshot.value.serviceRunning) {
            NavigationForegroundService.startService(
                this,
                ServiceTelemetryStore.snapshot.value.transportMode
            )
        }
    }

    private fun handleIncomingNavigationIntent(incomingIntent: Intent?) {
        if (incomingIntent == null) return
        val rawSharedText = when (incomingIntent.action) {
            Intent.ACTION_SEND -> incomingIntent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> incomingIntent.dataString
            else -> null
        } ?: return

        ServiceTelemetryStore.appendLog("Nhận chia sẻ từ Google Maps: ${rawSharedText.take(60)}")
        lifecycleScope.launch(Dispatchers.IO) {
            val destination = ShareIntentDestinationParser.parseDestination(
                sharedText = rawSharedText,
                httpClient = DefaultHttpClient()
            )
            if (destination == null) {
                ServiceTelemetryStore.appendLog("Không trích xuất được tọa độ đích từ liên kết chia sẻ")
                return@launch
            }
            withContext(Dispatchers.Main) {
                selectDestinationOnService(
                    destination = destination,
                    destinationName = "Điểm chia sẻ từ Google Maps",
                    autoStartNavigation = true
                )
            }
        }
    }

    private fun importGeoJsonFromUri(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: error("Không thể đọc tệp GeoJSON")
                val db = AlertDatabase(this@MainActivity)
                try {
                    val count = db.importGeoJson(raw)
                    val total = db.count()
                    val visible = db.queryAlertsNear(
                        ServiceTelemetryStore.snapshot.value.currentPosition,
                        5_000.0
                    )
                    ServiceTelemetryStore.update {
                        it.copy(alertCountInDb = total, visibleAlerts = visible)
                    }
                    ServiceTelemetryStore.appendLog("Import thành công $count biển báo (Tổng: $total)")
                } finally {
                    db.close()
                }
            }.onFailure { err ->
                ServiceTelemetryStore.appendLog("Lỗi import GeoJSON: ${err.message}")
            }
        }
    }

    private fun requestRequiredPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }
}
