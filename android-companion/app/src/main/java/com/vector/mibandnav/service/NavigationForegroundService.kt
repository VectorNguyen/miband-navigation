package com.vector.mibandnav.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.vector.mibandnav.MainActivity
import com.vector.mibandnav.alerts.AlertDatabase
import com.vector.mibandnav.location.FusedLocationTracker
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.location.VehicleMotionState
import com.vector.mibandnav.map.OsmTileCacheDatabase
import com.vector.mibandnav.map.OsrmRouteClient
import com.vector.mibandnav.map.OverpassRoadFetcher
import com.vector.mibandnav.notifications.ActiveNavigationStore
import com.vector.mibandnav.protocol.ProtocolSerializer
import com.vector.mibandnav.transport.LatestWinsSender
import com.vector.mibandnav.transport.MockLoopbackTransport
import com.vector.mibandnav.transport.WearTransport
import com.vector.mibandnav.transport.XiaomiInterconnectTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Persistent Foreground Service driving GPS 1Hz tracking, OSM/OSRM projection,
 * forward traffic alert scanning, and Latest-Wins BLE transmission when S23 screen is off (AC-201, AC-903).
 */
class NavigationForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.vector.mibandnav.action.START"
        const val ACTION_STOP = "com.vector.mibandnav.action.STOP"
        const val ACTION_SEND_PING = "com.vector.mibandnav.action.SEND_PING"
        const val ACTION_SET_DESTINATION = "com.vector.mibandnav.action.SET_DESTINATION"
        const val ACTION_CLEAR_DESTINATION = "com.vector.mibandnav.action.CLEAR_DESTINATION"

        const val EXTRA_DEST_LAT = "dest_lat"
        const val EXTRA_DEST_LON = "dest_lon"
        const val EXTRA_TRANSPORT_MODE = "transport_mode"

        private const val NOTIFICATION_CHANNEL_ID = "mibandnav_navigation_channel"
        private const val NOTIFICATION_ID = 1001

        fun startService(context: Context, mode: TransportMode) {
            val intent = Intent(context, NavigationForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TRANSPORT_MODE, mode.name)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, NavigationForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var roadDatabase: OsmTileCacheDatabase
    private lateinit var alertDatabase: AlertDatabase
    private lateinit var locationTracker: FusedLocationTracker
    private lateinit var osrmRouteClient: OsrmRouteClient
    private lateinit var orchestrator: NavigationOrchestrator

    private var activeTransport: WearTransport? = null
    private var latestWinsSender: LatestWinsSender? = null
    private var transportObserverJob: Job? = null
    private var lastKnownPosition: GeoPoint? = null
    private var lastPingTimestampMs: Long? = null

    override fun onCreate() {
        super.onCreate()
        roadDatabase = OsmTileCacheDatabase(this)
        alertDatabase = AlertDatabase(this)
        seedDefaultAlertsIfEmpty()

        locationTracker = FusedLocationTracker(this)
        osrmRouteClient = OsrmRouteClient()
        orchestrator = NavigationOrchestrator(
            roadRepository = roadDatabase,
            alertRepository = alertDatabase,
            overpassRoadFetcher = OverpassRoadFetcher(),
            osrmRouteClient = osrmRouteClient
        )
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopNavigationPipeline()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SEND_PING -> {
                sendHandshakePing()
            }

            ACTION_SET_DESTINATION -> {
                val lat = intent.getDoubleExtra(EXTRA_DEST_LAT, Double.NaN)
                val lon = intent.getDoubleExtra(EXTRA_DEST_LON, Double.NaN)
                if (!lat.isNaN() && !lon.isNaN()) {
                    requestRouteToDestination(GeoPoint(lat, lon))
                }
            }

            ACTION_CLEAR_DESTINATION -> {
                orchestrator.clearActiveRoute()
                ServiceTelemetryStore.update {
                    it.copy(activeDestination = null, activeRoutePointCount = 0)
                }
                ServiceTelemetryStore.appendLog("Đã xóa tuyến OSRM hiện tại")
            }

            ACTION_START, null -> {
                val modeName = intent?.getStringExtra(EXTRA_TRANSPORT_MODE)
                val mode = modeName?.let { runCatching { TransportMode.valueOf(it) }.getOrNull() }
                    ?: ServiceTelemetryStore.snapshot.value.transportMode
                startForegroundWithNotification("Đang chạy nền dẫn đường sang Mi Band 9")
                startNavigationPipeline(mode)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopNavigationPipeline()
        roadDatabase.close()
        alertDatabase.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startNavigationPipeline(mode: TransportMode) {
        stopNavigationPipeline()

        val transport: WearTransport = when (mode) {
            TransportMode.MOCK_LOOPBACK -> MockLoopbackTransport()
            TransportMode.XIAOMI_INTERCONNECT -> XiaomiInterconnectTransport(this)
        }
        activeTransport = transport

        val sender = LatestWinsSender(
            transport = transport,
            scope = serviceScope,
            onSendCompleted = { bytes, result ->
                ServiceTelemetryStore.update { it.copy(lastPayloadBytes = bytes) }
                result.onFailure { err ->
                    ServiceTelemetryStore.appendLog("Lỗi gửi BLE ($bytes B): ${err.message}")
                }
            }
        )
        sender.start()
        latestWinsSender = sender

        transportObserverJob = serviceScope.launch {
            launch {
                transport.connectionState.collect { state ->
                    ServiceTelemetryStore.update {
                        it.copy(connectionState = state, transportMode = mode)
                    }
                    ServiceTelemetryStore.appendLog("Trạng thái kết nối: $state")
                }
            }
            launch {
                transport.incomingMessages.collect { incoming ->
                    val ack = ProtocolSerializer.tryDecodeAck(incoming)
                    if (ack != null) {
                        val rtt = (System.currentTimeMillis() - ack.timestampMs).coerceAtLeast(0L)
                        ServiceTelemetryStore.update { it.copy(lastRoundTripMs = rtt) }
                        ServiceTelemetryStore.appendLog("Nhận ACK từ Mi Band (RTT = ${rtt}ms)")
                    }
                }
            }
            transport.connect()
        }

        locationTracker.start(onMotionUpdate = ::handleMotionUpdate)
        ServiceTelemetryStore.update {
            it.copy(
                serviceRunning = true,
                transportMode = mode,
                alertCountInDb = alertDatabase.count()
            )
        }
        ServiceTelemetryStore.appendLog("Foreground Service đã khởi động (${mode.name})")
    }

    private fun stopNavigationPipeline() {
        locationTracker.stop()
        latestWinsSender?.stop()
        latestWinsSender = null
        transportObserverJob?.cancel()
        transportObserverJob = null

        val transport = activeTransport
        activeTransport = null
        if (transport != null) {
            serviceScope.launch { transport.disconnect() }
        }

        orchestrator.reset()
        ServiceTelemetryStore.update { it.copy(serviceRunning = false) }
    }

    private fun handleMotionUpdate(motion: VehicleMotionState) {
        lastKnownPosition = motion.position
        val googleMapsNav = ActiveNavigationStore.currentInstruction.value

        orchestrator.onMotionUpdate(
            motion = motion,
            googleMapsInstruction = googleMapsNav,
            backgroundScope = serviceScope,
            onEmitJson = { json, payload, bytes ->
                latestWinsSender?.submit(json)
                ServiceTelemetryStore.update {
                    it.copy(latestPayload = payload, lastPayloadBytes = bytes)
                }
            },
            onLogEvent = { msg -> ServiceTelemetryStore.appendLog(msg) }
        )
    }

    private fun sendHandshakePing() {
        val now = System.currentTimeMillis()
        lastPingTimestampMs = now
        val pingJson = ProtocolSerializer.encodePing(now)
        latestWinsSender?.submit(pingJson)
        ServiceTelemetryStore.appendLog(
            "Gửi Ping (${ProtocolSerializer.utf8ByteLength(pingJson)} bytes)"
        )
    }

    private fun requestRouteToDestination(destination: GeoPoint) {
        ServiceTelemetryStore.update { it.copy(activeDestination = destination) }
        val origin = lastKnownPosition
        if (origin == null) {
            ServiceTelemetryStore.appendLog(
                "Đã lưu điểm đến (${destination.latitude}, ${destination.longitude}); chờ tín hiệu GPS để gọi OSRM."
            )
            return
        }

        serviceScope.launch(Dispatchers.IO) {
            ServiceTelemetryStore.appendLog("Đang gọi OSRM tính tuyến xanh...")
            val result = osrmRouteClient.fetchRoute(origin, destination)
            result.onSuccess { points ->
                orchestrator.setActiveRoute(destination, points)
                ServiceTelemetryStore.update {
                    it.copy(activeDestination = destination, activeRoutePointCount = points.size)
                }
                ServiceTelemetryStore.appendLog("OSRM sẵn sàng: ${points.size} tọa độ tuyến xanh")
            }.onFailure { err ->
                ServiceTelemetryStore.appendLog("OSRM lỗi: ${err.message}")
            }
        }
    }

    private fun seedDefaultAlertsIfEmpty() {
        if (alertDatabase.count() > 0) return
        runCatching {
            val sampleJson = assets.open("vn_alerts_sample.geojson")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val imported = alertDatabase.importGeoJson(sampleJson)
            ServiceTelemetryStore.update { it.copy(alertCountInDb = alertDatabase.count()) }
            ServiceTelemetryStore.appendLog("Đã nạp sẵn $imported điểm cảnh báo mẫu Việt Nam")
        }
    }

    private fun startForegroundWithNotification(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("MiBandNav đang dẫn đường")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "MiBandNav Navigation Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Giữ kết nối GPS và truyền bản đồ vector sang Xiaomi Smart Band 9"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}
