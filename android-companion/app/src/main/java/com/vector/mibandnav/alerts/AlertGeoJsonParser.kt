package com.vector.mibandnav.alerts

import com.vector.mibandnav.protocol.AlertType
import org.json.JSONObject

/**
 * Parses standard GeoJSON FeatureCollection files containing Vietnam traffic signs & cameras (AC-402).
 */
object AlertGeoJsonParser {

    fun parseFeatureCollection(rawGeoJson: String): List<TrafficAlertRecord> {
        val root = JSONObject(rawGeoJson)
        val features = root.optJSONArray("features") ?: return emptyList()
        val parsed = ArrayList<TrafficAlertRecord>(features.length())

        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            if (geometry.optString("type") != "Point") continue

            val coords = geometry.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                continue
            }

            val props = feature.optJSONObject("properties") ?: continue
            val id = props.optString("id", "alert_$i").trim()
            val type = AlertType.fromWireValue(props.optString("type", "")) ?: continue
            val rawBearing = props.optInt("bearing", -1)
            val bearing = if (rawBearing in 0..359) rawBearing else -1
            val valueAmount = props.optInt("val", 0).coerceAtLeast(0)
            val description = props.optString("description", "").trim()

            parsed.add(
                TrafficAlertRecord(
                    id = id,
                    type = type,
                    latitude = lat,
                    longitude = lon,
                    bearingDegrees = bearing,
                    valueAmount = valueAmount,
                    description = description
                )
            )
        }
        return parsed
    }
}
