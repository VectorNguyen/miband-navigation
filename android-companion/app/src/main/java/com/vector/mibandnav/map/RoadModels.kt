package com.vector.mibandnav.map

import com.vector.mibandnav.location.GeoPoint
import kotlin.math.floor

/**
 * Spatial tile grid key (~1.6 km x 1.6 km per tile at Vietnam latitudes).
 */
data class TileKey(
    val latIndex: Int,
    val lonIndex: Int
) {
    val id: String
        get() = "${latIndex}_${lonIndex}"

    fun boundingBox(): DoubleArray {
        val minLat = latIndex * TILE_SIZE_DEGREES
        val minLon = lonIndex * TILE_SIZE_DEGREES
        return doubleArrayOf(
            minLat,
            minLat + TILE_SIZE_DEGREES,
            minLon,
            minLon + TILE_SIZE_DEGREES
        )
    }

    companion object {
        const val TILE_SIZE_DEGREES = 0.015

        fun fromGeoPoint(point: GeoPoint): TileKey {
            val latIdx = floor(point.latitude / TILE_SIZE_DEGREES).toInt()
            val lonIdx = floor(point.longitude / TILE_SIZE_DEGREES).toInt()
            return TileKey(latIdx, lonIdx)
        }
    }
}

/**
 * Cached OpenStreetMap road segment with speed limit metadata.
 */
data class OsmRoadWay(
    val wayId: Long,
    val highwayType: String,
    val name: String,
    val maxSpeedKmh: Int,
    val oneWay: Boolean,
    val points: List<GeoPoint>
) {
    /**
     * Higher number = more important road to preserve when trimming BLE payload under 1.5 KB.
     */
    fun displayPriority(): Int {
        return when (highwayType.lowercase()) {
            "motorway", "motorway_link" -> 6
            "trunk", "trunk_link" -> 5
            "primary", "primary_link" -> 4
            "secondary", "secondary_link" -> 3
            "tertiary", "tertiary_link" -> 2
            "residential", "unclassified", "living_street" -> 1
            else -> 0
        }
    }
}

/**
 * Repository contract for local OSM road lookup and tile caching.
 */
interface RoadRepository {
    fun queryRoadsNear(center: GeoPoint, radiusMeters: Double): List<OsmRoadWay>
    fun isTileFresh(tileKey: TileKey, nowMs: Long, ttlMs: Long): Boolean
    fun saveTileWays(tileKey: TileKey, ways: List<OsmRoadWay>, fetchedAtMs: Long)
}
