package com.vector.mibandnav.location

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * Lightweight 1 Hz GPS tracker using Google Play Services FusedLocationProviderClient.
 * Designed for low thermal overhead on Samsung Galaxy S23 (AC-202, AC-903).
 */
class FusedLocationTracker(
    context: Context,
    private val filter: SpeedHeadingFilter = SpeedHeadingFilter()
) {
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    private var activeCallback: LocationCallback? = null

    @SuppressLint("MissingPermission")
    fun start(
        onMotionUpdate: (VehicleMotionState) -> Unit,
        intervalMs: Long = 1_000L
    ) {
        stop()

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(500L)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val bearing = if (location.hasBearing()) location.bearing else null
                val motion = filter.processFix(
                    timestampMs = System.currentTimeMillis(),
                    latitude = location.latitude,
                    longitude = location.longitude,
                    speedMetersPerSecond = if (location.hasSpeed()) location.speed else 0f,
                    gpsBearingDegrees = bearing,
                    accuracyMeters = location.accuracy
                )
                onMotionUpdate(motion)
            }
        }

        activeCallback = callback
        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
    }

    fun stop() {
        val callback = activeCallback ?: return
        fusedClient.removeLocationUpdates(callback)
        activeCallback = null
        filter.reset()
    }
}
