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
import androidx.lifecycle.lifecycleScope
import com.vector.mibandnav.alerts.AlertDatabase
import com.vector.mibandnav.map.DefaultHttpClient
import com.vector.mibandnav.map.ShareIntentDestinationParser
import com.vector.mibandnav.notifications.ActiveNavigationStore
import com.vector.mibandnav.service.NavigationForegroundService
import com.vector.mibandnav.service.ServiceTelemetryStore
import com.vector.mibandnav.service.TransportMode
import com.vector.mibandnav.ui.CompanionDashboardScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Main entry Activity for MiBandNav Companion on Samsung Galaxy S23.
 * Handles runtime permissions, Google Maps Share Intent reception (AC-302),
 * GeoJSON alert database import (AC-402), and Foreground Service lifecycle.
 */
class MainActivity : ComponentActivity() {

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
        requestRequiredPermissions()
        handleIncomingNavigationIntent(intent)

        setContent {
            val telemetry by ServiceTelemetryStore.snapshot.collectAsState()
            CompanionDashboardScreen(
                telemetry = telemetry,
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

            if (!ServiceTelemetryStore.snapshot.value.serviceRunning) {
                NavigationForegroundService.startService(
                    this@MainActivity,
                    ServiceTelemetryStore.snapshot.value.transportMode
                )
            }
            val destIntent = Intent(this@MainActivity, NavigationForegroundService::class.java).apply {
                action = NavigationForegroundService.ACTION_SET_DESTINATION
                putExtra(NavigationForegroundService.EXTRA_DEST_LAT, destination.latitude)
                putExtra(NavigationForegroundService.EXTRA_DEST_LON, destination.longitude)
            }
            startService(destIntent)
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
                    ServiceTelemetryStore.update { it.copy(alertCountInDb = total) }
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
