package com.vector.mibandnav

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.vector.mibandnav.alerts.AlertDatabase
import com.vector.mibandnav.data.AppPreferencesStore
import com.vector.mibandnav.data.AppUserSettings
import com.vector.mibandnav.data.ParkedSpot
import com.vector.mibandnav.data.TripRecord
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.map.DefaultHttpClient
import com.vector.mibandnav.map.PlaceSearchResult
import com.vector.mibandnav.map.ShareIntentDestinationParser
import com.vector.mibandnav.map.VietnamPlaceSearchClient
import com.vector.mibandnav.notifications.ActiveNavigationStore
import com.vector.mibandnav.service.NavigationForegroundService
import com.vector.mibandnav.service.ServiceTelemetryStore
import com.vector.mibandnav.system.DeviceOemHelper
import com.vector.mibandnav.system.GitHubReleaseUpdater
import com.vector.mibandnav.ui.BackgroundHealthStatus
import com.vector.mibandnav.ui.CompanionDashboardScreen
import com.vector.mibandnav.ui.SetupWizardScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Main entry Activity for MiBandNav on Android (Samsung, Xiaomi, OPPO, vivo, Pixel & generic Android).
 * Hosts the First-Run 4-step Setup Wizard (1-tap permission popups), 4-tab navigation interface,
 * multi-route OSRM selection, persistent user preferences, Parked Car memory,
 * real OEM anti-kill diagnostics, and built-in GitHub Releases APK self-updater.
 */
class MainActivity : ComponentActivity() {

    private lateinit var preferencesStore: AppPreferencesStore
    private val placeSearchClient = VietnamPlaceSearchClient()
    private val detectedOemBrand by lazy { DeviceOemHelper.detectCurrentBrand() }

    private var userSettingsState by mutableStateOf(AppUserSettings())
    private var showSetupWizardState by mutableStateOf(false)
    private var searchResultsState by mutableStateOf<List<PlaceSearchResult>>(emptyList())
    private var isSearchingState by mutableStateOf(false)
    private var updateStatusTextState by mutableStateOf("")
    private var isCheckingUpdateState by mutableStateOf(false)
    private var healthStatusState by mutableStateOf(
        BackgroundHealthStatus(
            hasFineLocation = false,
            hasNotificationAccess = false,
            isBatteryUnrestricted = false,
            isServiceRunning = false
        )
    )

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val denied = grants.filterValues { !it }.keys
        if (denied.isEmpty()) {
            ServiceTelemetryStore.appendLog("Đã cấp đầy đủ quyền GPS / Bluetooth")
        } else {
            ServiceTelemetryStore.appendLog("Còn thiếu quyền: ${denied.joinToString()}")
        }
        refreshBackgroundHealthStatus()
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
        preferencesStore = AppPreferencesStore(this)
        userSettingsState = preferencesStore.load()
        showSetupWizardState = !userSettingsState.onboardingCompleted
        configureOsmDroidCache()
        preloadAlertCount()
        refreshBackgroundHealthStatus()
        handleIncomingNavigationIntent(intent)

        setContent {
            val telemetry by ServiceTelemetryStore.snapshot.collectAsState()
            val liveHealth = healthStatusState.copy(isServiceRunning = telemetry.serviceRunning)

            if (showSetupWizardState) {
                SetupWizardScreen(
                    health = liveHealth,
                    oemBrand = detectedOemBrand,
                    onRequestCorePermissions = { requestRequiredPermissions() },
                    onRequestBatteryExemptionPopup = {
                        DeviceOemHelper.launchDirectBatteryExemptionDialog(this)
                    },
                    onOpenOemAutostart = {
                        DeviceOemHelper.openOemAutostartSettings(this, detectedOemBrand)
                    },
                    onRequestBackgroundLocation = { requestBackgroundLocationPermission() },
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onOpenAppDetailsForRestrictedSettings = {
                        DeviceOemHelper.openAppDetailsSettings(this)
                    },
                    onStartServiceAndPing = {
                        ensureServiceStarted()
                        val pingIntent = Intent(this, NavigationForegroundService::class.java).apply {
                            action = NavigationForegroundService.ACTION_SEND_PING
                        }
                        startService(pingIntent)
                    },
                    onFinishWizard = {
                        val updated = userSettingsState.copy(onboardingCompleted = true)
                        userSettingsState = updated
                        preferencesStore.save(updated)
                        showSetupWizardState = false
                    }
                )
            } else {
                CompanionDashboardScreen(
                    telemetry = telemetry,
                    userSettings = userSettingsState,
                    healthStatus = liveHealth,
                    oemBrand = detectedOemBrand,
                    updateStatusText = updateStatusTextState,
                    isCheckingUpdate = isCheckingUpdateState,
                    searchResults = searchResultsState,
                    isSearching = isSearchingState,
                    onUpdateSettings = { updated ->
                        userSettingsState = updated
                        preferencesStore.save(updated)
                    },
                    onSearchQuerySubmitted = { query -> performVietnamPlaceSearch(query) },
                    onClearSearchResults = { searchResultsState = emptyList() },
                    onSelectDestination = { destination, name ->
                        selectDestinationOnService(destination, name, autoStartNavigation = false)
                    },
                    onSelectRouteAlternative = { routeIndex ->
                        val intent = Intent(this, NavigationForegroundService::class.java).apply {
                            action = NavigationForegroundService.ACTION_SELECT_ROUTE_INDEX
                            putExtra(NavigationForegroundService.EXTRA_ROUTE_INDEX, routeIndex)
                        }
                        startService(intent)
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
                    onSaveParkedSpotNow = { label -> saveParkedSpot(label) },
                    onClearParkedSpot = {
                        val updated = userSettingsState.copy(parkedSpot = null)
                        userSettingsState = updated
                        preferencesStore.save(updated)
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
                    onClearRoute = { recordTripAndPark ->
                        if (recordTripAndPark) {
                            recordCompletedTripAndPark()
                        }
                        val clearIntent = Intent(this, NavigationForegroundService::class.java).apply {
                            action = NavigationForegroundService.ACTION_CLEAR_DESTINATION
                        }
                        startService(clearIntent)
                    },
                    onImportGeoJsonClicked = {
                        geoJsonPickerLauncher.launch(arrayOf("application/json", "application/geo+json", "*/*"))
                    },
                    onRequestLocationPermission = {
                        requestRequiredPermissions()
                    },
                    onOpenNotificationAccessSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onOpenBatteryOptimizationSettings = {
                        DeviceOemHelper.launchDirectBatteryExemptionDialog(this)
                    },
                    onOpenOemAutostartSettings = {
                        DeviceOemHelper.openOemAutostartSettings(this, detectedOemBrand)
                    },
                    onReopenSetupWizard = {
                        showSetupWizardState = true
                    },
                    onCheckAppUpdate = {
                        checkAndInstallGitHubUpdate()
                    },
                    onToggleAsciiFallback = { enabled ->
                        ActiveNavigationStore.asciiRoadNameFallback = enabled
                        ServiceTelemetryStore.update { it.copy(asciiFallbackEnabled = enabled) }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshBackgroundHealthStatus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingNavigationIntent(intent)
    }

    private fun checkAndInstallGitHubUpdate() {
        isCheckingUpdateState = true
        updateStatusTextState = "Đang kiểm tra phiên bản mới từ GitHub Releases..."
        lifecycleScope.launch(Dispatchers.IO) {
            val check = GitHubReleaseUpdater.checkLatestRelease(BuildConfig.VERSION_NAME)
            check.onFailure { err ->
                withContext(Dispatchers.Main) {
                    isCheckingUpdateState = false
                    updateStatusTextState = "Không kiểm tra được cập nhật: ${err.message}"
                }
            }.onSuccess { release ->
                if (release == null || !GitHubReleaseUpdater.isNewerVersion(BuildConfig.VERSION_NAME, release.tagName)) {
                    withContext(Dispatchers.Main) {
                        isCheckingUpdateState = false
                        updateStatusTextState = "Bạn đang dùng bản mới nhất (v${BuildConfig.VERSION_NAME}) ✓"
                    }
                    return@onSuccess
                }

                withContext(Dispatchers.Main) {
                    updateStatusTextState = "Tìm thấy ${release.tagName} — đang tải APK..."
                }
                val downloadResult = GitHubReleaseUpdater.downloadApkToCache(this@MainActivity, release.apkDownloadUrl)
                withContext(Dispatchers.Main) {
                    isCheckingUpdateState = false
                    downloadResult.onSuccess { apkFile ->
                        val launched = GitHubReleaseUpdater.launchApkInstaller(this@MainActivity, apkFile)
                        updateStatusTextState = if (launched) {
                            "Đã tải ${release.tagName} — chọn 'Cập nhật' để hoàn tất!"
                        } else {
                            "Vui lòng cấp quyền 'Cài đặt ứng dụng không xác định' rồi bấm lại nút Cập nhật."
                        }
                    }.onFailure { err ->
                        updateStatusTextState = "Lỗi tải APK: ${err.message}"
                    }
                }
            }
        }
    }

    private fun refreshBackgroundHealthStatus() {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasNotif = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val powerManager = getSystemService(PowerManager::class.java)
        val batteryOk = powerManager?.isIgnoringBatteryOptimizations(packageName) == true
        healthStatusState = BackgroundHealthStatus(
            hasFineLocation = hasFine,
            hasNotificationAccess = hasNotif,
            isBatteryUnrestricted = batteryOk,
            isServiceRunning = ServiceTelemetryStore.snapshot.value.serviceRunning
        )
    }

    private fun requestBackgroundLocationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
        } else {
            requestRequiredPermissions()
        }
    }

    private fun saveParkedSpot(label: String) {
        val snap = ServiceTelemetryStore.snapshot.value
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val updated = userSettingsState.copy(
            parkedSpot = ParkedSpot(
                label = label.ifBlank { "Vị trí hiện tại" },
                location = snap.currentPosition,
                savedAtText = timeText
            )
        )
        userSettingsState = updated
        preferencesStore.save(updated)
        ServiceTelemetryStore.appendLog("Đã nhớ chỗ đỗ xe: $label ($timeText)")
    }

    private fun recordCompletedTripAndPark() {
        val snap = ServiceTelemetryStore.snapshot.value
        val dest = snap.activeDestination ?: return
        val destName = snap.activeDestinationName.ifBlank { "Điểm đến" }
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val newTrip = TripRecord(
            id = "trip_${System.currentTimeMillis()}",
            destinationName = destName,
            destination = dest,
            distanceMeters = snap.routeTotalDistanceMeters.coerceAtLeast(100),
            durationSeconds = snap.routeTotalDurationSeconds.coerceAtLeast(60),
            vehicleMode = userSettingsState.vehicleMode,
            dateLabel = "Hôm nay • $timeText"
        )
        val updated = userSettingsState.copy(
            parkedSpot = ParkedSpot(destName, snap.currentPosition, timeText),
            trips = (listOf(newTrip) + userSettingsState.trips).take(20)
        )
        userSettingsState = updated
        preferencesStore.save(updated)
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
