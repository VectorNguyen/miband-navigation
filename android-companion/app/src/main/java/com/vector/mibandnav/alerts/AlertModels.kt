package com.vector.mibandnav.alerts

import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.protocol.AlertType

/**
 * Local Vietnam road sign / traffic camera record stored in SQLite or imported from GeoJSON (AC-402).
 * [bearingDegrees] is in 0..359 for directional signs/cameras, or -1 if applicable in all directions.
 */
data class TrafficAlertRecord(
    val id: String,
    val type: AlertType,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Int,
    val valueAmount: Int,
    val description: String
) {
    val position: GeoPoint
        get() = GeoPoint(latitude, longitude)
}

interface AlertRepository {
    fun queryAlertsNear(center: GeoPoint, radiusMeters: Double): List<TrafficAlertRecord>
    fun upsertAll(records: List<TrafficAlertRecord>): Int
    fun count(): Int
}
