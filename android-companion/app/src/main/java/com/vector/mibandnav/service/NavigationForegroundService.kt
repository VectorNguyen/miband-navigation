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
import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.location.VehicleMotionState
import com.vector.mibandnav.map.OsmTileCacheDatabase
import com.vector.mibandnav.map.OsrmRouteClient
import com.vector.mibandnav.map.OsrmTurnStep
import com.vector.mibandnav.map.OverpassRoadFetcher
import com.vector.mibandnav.notifications.ActiveNavigationStore
import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.NavigationInstruction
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Persistent Foreground Service driving GPS 1Hz tracking, OSM/OSRM turn-by-turn routing,
 * forward traffic alert scanning, built-in Saigon Demo Ride preview, and Latest-Wins BLE sync (AC-201, AC-903).
 */
class NavigationForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.vector.mibandnav.action.START"
        const val ACTION_STOP = "com.vector.mibandnav.action.STOP"
        const val ACTION_SEND_PING = "com.vector.mibandnav.action.SEND_PING"
        const val ACTION_SET_DESTINATION = "com.vector.mibandnav.action.SET_DESTINATION"
        const val ACTION_START_NAVIGATION = "com.vector.mibandnav.action.START_NAVIGATION"
        const val ACTION_CLEAR_DESTINATION = "com.vector.mibandnav.action.CLEAR_DESTINATION"
        const val ACTION_START_DEMO = "com.vector.mibandnav.action.START_DEMO"
        const val ACTION_STOP_DEMO = "com.vector.mibandnav.action.STOP_DEMO"
        const val ACTION_SELECT_ROUTE_INDEX = "com.vector.mibandnav.action.SELECT_ROUTE_INDEX"

        const val EXTRA_DEST_LAT = "dest_lat"
        const val EXTRA_DEST_LON = "dest_lon"
        const val EXTRA_DEST_NAME = "dest_name"
        const val EXTRA_AUTO_START_NAV = "auto_start_nav"
        const val EXTRA_TRANSPORT_MODE = "transport_mode"
        const val EXTRA_ROUTE_INDEX = "route_index"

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
    private var demoSimulationJob: Job? = null
    private var lastKnownPosition: GeoPoint? = null
    private var activeSteps: List<OsrmTurnStep> = emptyList()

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
                stopDemoSimulation()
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
                val name = intent.getStringExtra(EXTRA_DEST_NAME).orEmpty()
                val autoStartNav = intent.getBooleanExtra(EXTRA_AUTO_START_NAV, false)
                if (!lat.isNaN() && !lon.isNaN()) {
                    requestRouteToDestination(GeoPoint(lat, lon), name, autoStartNav)
                }
            }

            ACTION_SELECT_ROUTE_INDEX -> {
                val idx = intent.getIntExtra(EXTRA_ROUTE_INDEX, 0)
                val snap = ServiceTelemetryStore.snapshot.value
                val chosen = snap.routeAlternatives.getOrNull(idx)
                val dest = snap.activeDestination
                if (chosen != null && dest != null) {
                    activeSteps = chosen.steps
                    orchestrator.setActiveRoute(dest, chosen.points)
                    ServiceTelemetryStore.update {
                        it.copy(
                            selectedRouteIndex = idx,
                            activeRoutePoints = chosen.points,
                            activeRouteSteps = chosen.steps,
                            routeTotalDistanceMeters = chosen.totalDistanceMeters,
                            routeTotalDurationSeconds = chosen.totalDurationSeconds
                        )
                    }
                    ServiceTelemetryStore.appendLog("Đã chuyển sang tuyến ${idx + 1} (${chosen.totalDistanceMeters}m)")
                }
            }

            ACTION_START_NAVIGATION -> {
                ServiceTelemetryStore.update { it.copy(isNavigating = true) }
                ServiceTelemetryStore.appendLog("Bắt đầu chế độ dẫn đường trực tiếp")
            }

            ACTION_CLEAR_DESTINATION -> {
                stopDemoSimulation()
                activeSteps = emptyList()
                orchestrator.clearActiveRoute()
                ServiceTelemetryStore.update {
                    it.copy(
                        isNavigating = false,
                        activeDestination = null,
                        activeDestinationName = "",
                        activeRoutePoints = emptyList(),
                        activeRouteSteps = emptyList(),
                        routeAlternatives = emptyList(),
                        selectedRouteIndex = 0,
                        routeTotalDistanceMeters = 0,
                        routeTotalDurationSeconds = 0
                    )
                }
                ServiceTelemetryStore.appendLog("Đã dừng dẫn đường & xóa tuyến hiện tại")
            }

            ACTION_START_DEMO -> {
                startForegroundWithNotification("Đang chạy Demo dẫn đường Quận 1 -> Mi Band 9")
                if (!ServiceTelemetryStore.snapshot.value.serviceRunning) {
                    startNavigationPipeline(ServiceTelemetryStore.snapshot.value.transportMode)
                }
                startSaigonDemoSimulation()
            }

            ACTION_STOP_DEMO -> {
                stopDemoSimulation()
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
        stopDemoSimulation()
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
        val initialCenter = ServiceTelemetryStore.snapshot.value.currentPosition
        val alerts = alertDatabase.queryAlertsNear(initialCenter, 5_000.0)
        ServiceTelemetryStore.update {
            it.copy(
                serviceRunning = true,
                transportMode = mode,
                alertCountInDb = alertDatabase.count(),
                visibleAlerts = alerts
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
        ServiceTelemetryStore.update { it.copy(serviceRunning = false, isNavigating = false) }
    }

    private fun handleMotionUpdate(motion: VehicleMotionState) {
        if (demoSimulationJob?.isActive == true) {
            // While Demo Preview is active, ignore stationary indoor GPS fixes.
            return
        }
        lastKnownPosition = motion.position
        dispatchMotionThroughOrchestrator(motion, isRealGps = true, overrideInstruction = null)
    }

    private fun dispatchMotionThroughOrchestrator(
        motion: VehicleMotionState,
        isRealGps: Boolean,
        overrideInstruction: NavigationInstruction?
    ) {
        val externalMapsNav = ActiveNavigationStore.currentInstruction.value
        val resolvedInstruction = overrideInstruction
            ?: externalMapsNav
            ?: if (ServiceTelemetryStore.snapshot.value.isNavigating && activeSteps.isNotEmpty()) {
                osrmRouteClient.resolveCurrentInstruction(motion.position, activeSteps)
            } else {
                null
            }

        val nearbyAlerts = alertDatabase.queryAlertsNear(motion.position, 2_500.0)

        orchestrator.onMotionUpdate(
            motion = motion,
            googleMapsInstruction = resolvedInstruction,
            backgroundScope = serviceScope,
            onEmitJson = { json, payload, bytes ->
                latestWinsSender?.submit(json)
                ServiceTelemetryStore.update {
                    it.copy(
                        currentPosition = motion.position,
                        headingDegrees = motion.headingDegrees,
                        hasRealGpsFix = if (isRealGps) true else it.hasRealGpsFix,
                        latestPayload = payload,
                        lastPayloadBytes = bytes,
                        visibleAlerts = nearbyAlerts
                    )
                }
            },
            onLogEvent = { msg -> ServiceTelemetryStore.appendLog(msg) }
        )
    }

    private fun sendHandshakePing() {
        val now = System.currentTimeMillis()
        val pingJson = ProtocolSerializer.encodePing(now)
        latestWinsSender?.submit(pingJson)
        ServiceTelemetryStore.appendLog(
            "Gửi Ping (${ProtocolSerializer.utf8ByteLength(pingJson)} bytes)"
        )
    }

    private fun requestRouteToDestination(
        destination: GeoPoint,
        destinationName: String,
        autoStartNavigation: Boolean
    ) {
        val displayTitle = destinationName.ifBlank {
            "%.4f, %.4f".format(destination.latitude, destination.longitude)
        }
        ServiceTelemetryStore.update {
            it.copy(
                activeDestination = destination,
                activeDestinationName = displayTitle
            )
        }
        val origin = lastKnownPosition ?: ServiceTelemetryStore.snapshot.value.currentPosition

        serviceScope.launch(Dispatchers.IO) {
            ServiceTelemetryStore.appendLog("Đang tính các tuyến OSRM tới $displayTitle...")
            val result = osrmRouteClient.fetchRouteAlternatives(origin, destination)
            result.onSuccess { alternatives ->
                val primary = alternatives.first()
                activeSteps = primary.steps
                orchestrator.setActiveRoute(destination, primary.points)
                ServiceTelemetryStore.update {
                    it.copy(
                        isNavigating = autoStartNavigation || it.isNavigating,
                        activeDestination = destination,
                        activeDestinationName = displayTitle,
                        activeRoutePoints = primary.points,
                        activeRouteSteps = primary.steps,
                        routeAlternatives = alternatives,
                        selectedRouteIndex = 0,
                        routeTotalDistanceMeters = primary.totalDistanceMeters,
                        routeTotalDurationSeconds = primary.totalDurationSeconds
                    )
                }
                ServiceTelemetryStore.appendLog(
                    "OSRM sẵn sàng (${alternatives.size} tuyến): ${primary.totalDistanceMeters}m, ${primary.totalDurationSeconds / 60} phút"
                )
            }.onFailure { err ->
                ServiceTelemetryStore.appendLog("OSRM lỗi: ${err.message}")
            }
        }
    }

    /**
     * Smooth indoor Demo Ride along Vo Van Kiet -> Le Loi -> Nguyen Hue (District 1, HCMC)
     * passing bundled speed camera & no-left-turn signs so user can preview the live Google Maps-style UI immediately.
     */
    private fun startSaigonDemoSimulation() {
        stopDemoSimulation()
        val demoWaypoints = listOf(
            GeoPoint(10.7668, 106.6922), // Vo Van Kiet heading East toward speed_cam at 106.6952
            GeoPoint(10.7668, 106.6934),
            GeoPoint(10.7668, 106.6946),
            GeoPoint(10.7668, 106.6958),
            GeoPoint(10.7676, 106.6970),
            GeoPoint(10.7694, 106.6980),
            GeoPoint(10.7712, 106.6986), // Ben Thanh area
            GeoPoint(10.7725, 106.6996), // Turning onto Le Loi toward no_left at 106.7009, 10.7736
            GeoPoint(10.7736, 106.7010),
            GeoPoint(10.7746, 106.7024), // Nguyen Hue Walking Street
            GeoPoint(10.7758, 106.7034)
        )

        // Subdivide waypoints into smooth ~25m steps for fluid map motion
        val smoothPath = ArrayList<GeoPoint>()
        for (i in 0 until demoWaypoints.size - 1) {
            val a = demoWaypoints[i]
            val b = demoWaypoints[i + 1]
            val subSteps = 6
            for (s in 0 until subSteps) {
                val t = s.toDouble() / subSteps
                smoothPath.add(
                    GeoPoint(
                        a.latitude + (b.latitude - a.latitude) * t,
                        a.longitude + (b.longitude - a.longitude) * t
                    )
                )
            }
        }
        smoothPath.add(demoWaypoints.last())

        val demoDestination = demoWaypoints.last()
        orchestrator.setActiveRoute(demoDestination, smoothPath)
        ServiceTelemetryStore.update {
            it.copy(
                isDemoMode = true,
                isNavigating = true,
                activeDestination = demoDestination,
                activeDestinationName = "Phố đi bộ Nguyễn Huệ (Demo)",
                activeRoutePoints = smoothPath,
                routeTotalDistanceMeters = 1850,
                routeTotalDurationSeconds = 360
            )
        }
        ServiceTelemetryStore.appendLog("Bắt đầu Demo Quận 1: Võ Văn Kiệt → Lê Lợi → Nguyễn Huệ")

        demoSimulationJob = serviceScope.launch {
            var idx = 0
            while (isActive) {
                val current = smoothPath[idx]
                val next = smoothPath[(idx + 1).coerceAtMost(smoothPath.lastIndex)]
                val heading = if (idx < smoothPath.lastIndex) {
                    GeoMath.bearingDegrees(current, next)
                } else {
                    45.0
                }

                // Dynamic realistic speed: faster on Vo Van Kiet (64 km/h near 60 cam), slower in city center (38 km/h)
                val speedKmh = if (idx < 18) 64 else if (idx < 45) 42 else 28
                val remainingRatio = (smoothPath.lastIndex - idx).toDouble() / smoothPath.lastIndex.coerceAtLeast(1)
                val remainingMeters = (1850 * remainingRatio).roundToInt()

                val demoInstruction = when {
                    idx < 20 -> NavigationInstruction(
                        direction = NavigationDirection.LEFT,
                        distanceMeters = ((20 - idx) * 28).coerceAtLeast(20),
                        roadName = "Đường Lê Lợi"
                    )
                    idx < 46 -> NavigationInstruction(
                        direction = NavigationDirection.RIGHT,
                        distanceMeters = ((46 - idx) * 24).coerceAtLeast(20),
                        roadName = "Nguyễn Huệ"
                    )
                    else -> NavigationInstruction(
                        direction = NavigationDirection.ARRIVE,
                        distanceMeters = remainingMeters.coerceAtLeast(10),
                        roadName = "Phố đi bộ Nguyễn Huệ"
                    )
                }

                val motion = VehicleMotionState(
                    timestampMs = System.currentTimeMillis(),
                    position = current,
                    speedKmh = speedKmh,
                    rawSpeedKmh = speedKmh.toDouble(),
                    headingDegrees = heading,
                    accuracyMeters = 3.0f
                )

                ServiceTelemetryStore.update {
                    it.copy(
                        routeTotalDistanceMeters = remainingMeters,
                        routeTotalDurationSeconds = (remainingMeters / 6.5).roundToInt().coerceAtLeast(30)
                    )
                }
                dispatchMotionThroughOrchestrator(
                    motion = motion,
                    isRealGps = false,
                    overrideInstruction = demoInstruction
                )

                idx = (idx + 1) % smoothPath.size
                delay(900L)
            }
        }
    }

    private fun stopDemoSimulation() {
        demoSimulationJob?.cancel()
        demoSimulationJob = null
        if (ServiceTelemetryStore.snapshot.value.isDemoMode) {
            ServiceTelemetryStore.update { it.copy(isDemoMode = false) }
            ServiceTelemetryStore.appendLog("Đã dừng chế độ chạy thử Demo")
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
