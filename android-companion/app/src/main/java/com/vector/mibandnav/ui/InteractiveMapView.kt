package com.vector.mibandnav.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vector.mibandnav.alerts.TrafficAlertRecord
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.protocol.AlertType
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.util.GeoPoint as OsmGeoPoint

/**
 * Clean Google Maps-like CartoDB Voyager (Light) and Dark Matter (Dark) tile sources.
 * Free, zero API key, crisp street labels in Vietnam, automatically cached by osmdroid.
 */
object MapTileSources {
    val CARTO_VOYAGER_LIGHT: OnlineTileSourceBase = object : XYTileSource(
        "CartoVoyager",
        1,
        19,
        256,
        ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://c.basemaps.cartocdn.com/rastertiles/voyager/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
        }
    }

    val CARTO_DARK_MATTER: OnlineTileSourceBase = object : XYTileSource(
        "CartoDarkMatter",
        1,
        19,
        256,
        ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/dark_all/",
            "https://b.basemaps.cartocdn.com/dark_all/",
            "https://c.basemaps.cartocdn.com/dark_all/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
        }
    }
}

/**
 * Full-screen interactive Google Maps-style street map rendered on Samsung Galaxy S23.
 * Pauses cleanly on lifecycle ON_PAUSE (screen off) so zero heat/battery is wasted in pocket.
 */
@Composable
fun InteractiveNavigationMap(
    currentPosition: GeoPoint,
    headingDegrees: Double,
    isNavigating: Boolean,
    followVehicle: Boolean,
    darkMapMode: Boolean,
    routePoints: List<GeoPoint>,
    destination: GeoPoint?,
    destinationName: String,
    alerts: List<TrafficAlertRecord>,
    recenterTrigger: Int,
    onMapLongPress: (GeoPoint) -> Unit,
    onUserPanMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val vehicleDrawable = remember(context) { createNavigationChevronDrawable(context) }
    val destinationDrawable = remember(context) { createDestinationPinDrawable(context) }
    val cameraAlertDrawable = remember(context) { createAlertBadgeDrawable(context, isCamera = true) }
    val signAlertDrawable = remember(context) { createAlertBadgeDrawable(context, isCamera = false) }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var lastAppliedDarkMode by remember { mutableStateOf<Boolean?>(null) }
    var lastRecenterTrigger by remember { mutableStateOf(0) }
    var hasInitializedCamera by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, mapViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapViewRef?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewRef?.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            MapView(ctx).apply {
                setTileSource(if (darkMapMode) MapTileSources.CARTO_DARK_MATTER else MapTileSources.CARTO_VOYAGER_LIGHT)
                setMultiTouchControls(true)
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                isTilesScaledToDpi = true
                controller.setZoom(16.5)
                controller.setCenter(OsmGeoPoint(currentPosition.latitude, currentPosition.longitude))

                setOnTouchListener { _, event ->
                    if (event.action == android.view.MotionEvent.ACTION_MOVE) {
                        onUserPanMap()
                    }
                    false
                }

                mapViewRef = this
                lastAppliedDarkMode = darkMapMode
            }
        },
        update = { mapView ->
            if (lastAppliedDarkMode != darkMapMode) {
                mapView.setTileSource(
                    if (darkMapMode) MapTileSources.CARTO_DARK_MATTER else MapTileSources.CARTO_VOYAGER_LIGHT
                )
                lastAppliedDarkMode = darkMapMode
            }

            mapView.overlays.clear()

            // 1. Long-press to drop pin and route just like Google Maps
            mapView.overlays.add(
                MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: OsmGeoPoint?): Boolean = false
                        override fun longPressHelper(p: OsmGeoPoint?): Boolean {
                            if (p != null) {
                                onMapLongPress(GeoPoint(p.latitude, p.longitude))
                                return true
                            }
                            return false
                        }
                    }
                )
            )

            // 2. Two-layer Google Maps Blue Route Polyline (casing + bright core)
            if (routePoints.size >= 2) {
                val osmRoute = routePoints.map { OsmGeoPoint(it.latitude, it.longitude) }
                val casing = Polyline(mapView).apply {
                    setPoints(osmRoute)
                    outlinePaint.color = Color.parseColor("#1A56DB")
                    outlinePaint.strokeWidth = 22f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                val core = Polyline(mapView).apply {
                    setPoints(osmRoute)
                    outlinePaint.color = Color.parseColor("#4285F4")
                    outlinePaint.strokeWidth = 14f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                mapView.overlays.add(casing)
                mapView.overlays.add(core)
            }

            // 3. Vietnam traffic camera & road sign markers
            for (alert in alerts.take(25)) {
                val isCam = alert.type == AlertType.SPEED_CAMERA || alert.type == AlertType.RED_LIGHT_CAMERA
                val marker = Marker(mapView).apply {
                    position = OsmGeoPoint(alert.latitude, alert.longitude)
                    title = alert.description.ifBlank { alert.type.wireValue }
                    icon = if (isCam) cameraAlertDrawable else signAlertDrawable
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                }
                mapView.overlays.add(marker)
            }

            // 4. Destination pin marker
            if (destination != null) {
                val destMarker = Marker(mapView).apply {
                    position = OsmGeoPoint(destination.latitude, destination.longitude)
                    title = destinationName.ifBlank { "Điểm đến" }
                    icon = destinationDrawable
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                mapView.overlays.add(destMarker)
            }

            // 5. Live vehicle navigation chevron
            val vehicleMarker = Marker(mapView).apply {
                position = OsmGeoPoint(currentPosition.latitude, currentPosition.longitude)
                icon = vehicleDrawable
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                isFlat = true
                rotation = if (isNavigating && followVehicle) 0f else headingDegrees.toFloat()
            }
            mapView.overlays.add(vehicleMarker)

            // 6. Camera follow & Heading-Up orientation
            val targetOsmPoint = OsmGeoPoint(currentPosition.latitude, currentPosition.longitude)
            val forceRecenter = recenterTrigger != lastRecenterTrigger
            if (forceRecenter) {
                lastRecenterTrigger = recenterTrigger
            }

            if (!hasInitializedCamera || followVehicle || forceRecenter) {
                hasInitializedCamera = true
                if (isNavigating && followVehicle) {
                    mapView.mapOrientation = -headingDegrees.toFloat()
                    if (mapView.zoomLevelDouble < 16.5 || forceRecenter) {
                        mapView.controller.setZoom(17.5)
                    }
                    mapView.controller.animateTo(targetOsmPoint)
                } else {
                    mapView.mapOrientation = 0f
                    if (forceRecenter) {
                        mapView.controller.setZoom(16.5)
                        mapView.controller.animateTo(targetOsmPoint)
                    } else if (followVehicle) {
                        mapView.controller.setCenter(targetOsmPoint)
                    }
                }
            }

            mapView.invalidate()
        }
    )
}

private fun createNavigationChevronDrawable(context: Context): BitmapDrawable {
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    // Soft Google-Blue accuracy halo
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(56, 66, 133, 244)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 42f, haloPaint)

    // White circular disc
    val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(6f, 0f, 2f, Color.argb(90, 0, 0, 0))
    }
    canvas.drawCircle(cx, cy, 24f, discPaint)

    // Crisp Google Blue navigation arrow pointing UP
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A73E8")
        style = Paint.Style.FILL
    }
    val arrowPath = Path().apply {
        moveTo(cx, cy - 15f)
        lineTo(cx + 12f, cy + 12f)
        lineTo(cx, cy + 5f)
        lineTo(cx - 12f, cy + 12f)
        close()
    }
    canvas.drawPath(arrowPath, arrowPaint)
    return BitmapDrawable(context.resources, bitmap)
}

private fun createDestinationPinDrawable(context: Context): BitmapDrawable {
    val width = 76
    val height = 96
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f

    val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EA4335") // Classic Google Maps red pin
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, 32f, 26f, pinPaint)

    val tipPath = Path().apply {
        moveTo(cx - 20f, 46f)
        lineTo(cx + 20f, 46f)
        lineTo(cx, 88f)
        close()
    }
    canvas.drawPath(tipPath, pinPaint)

    val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, 32f, 10f, innerPaint)
    return BitmapDrawable(context.resources, bitmap)
}

private fun createAlertBadgeDrawable(context: Context, isCamera: Boolean): BitmapDrawable {
    val size = 54
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 24f, borderPaint)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isCamera) Color.parseColor("#DC2626") else Color.parseColor("#F59E0B")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 20f, bgPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    canvas.drawText(if (isCamera) "C" else "!", cx, cy + 6f, textPaint)
    return BitmapDrawable(context.resources, bitmap)
}
