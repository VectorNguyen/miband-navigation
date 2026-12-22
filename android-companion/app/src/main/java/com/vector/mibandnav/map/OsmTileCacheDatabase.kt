package com.vector.mibandnav.map

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import org.json.JSONArray

/**
 * Lightweight local SQLite cache for OpenStreetMap road ways indexed by bounding box (AC-301).
 * Uses raw Android SQLiteOpenHelper to keep APK size tiny and query latency < 10 ms.
 */
class OsmTileCacheDatabase(
    context: Context,
    databaseName: String = "mibandnav_osm_cache.db"
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, DATABASE_VERSION),
    RoadRepository {

    companion object {
        private const val DATABASE_VERSION = 1
        const val DEFAULT_TILE_TTL_MS = 30L * 24L * 60L * 60L * 1000L // 30 days

        private const val TABLE_TILES = "osm_tiles"
        private const val TABLE_WAYS = "osm_ways"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TILES (
                tile_key TEXT PRIMARY KEY,
                fetched_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_WAYS (
                way_id INTEGER NOT NULL,
                tile_key TEXT NOT NULL,
                highway_type TEXT NOT NULL,
                name TEXT NOT NULL,
                max_speed_kmh INTEGER NOT NULL,
                one_way INTEGER NOT NULL,
                min_lat REAL NOT NULL,
                max_lat REAL NOT NULL,
                min_lon REAL NOT NULL,
                max_lon REAL NOT NULL,
                points_json TEXT NOT NULL,
                PRIMARY KEY (way_id, tile_key)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_osm_ways_bbox ON $TABLE_WAYS (min_lat, max_lat, min_lon, max_lon)"
        )
        db.execSQL(
            "CREATE INDEX idx_osm_ways_tile ON $TABLE_WAYS (tile_key)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_WAYS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TILES")
        onCreate(db)
    }

    override fun isTileFresh(tileKey: TileKey, nowMs: Long, ttlMs: Long): Boolean {
        val db = readableDatabase
        db.rawQuery(
            "SELECT fetched_at_ms FROM $TABLE_TILES WHERE tile_key = ?",
            arrayOf(tileKey.id)
        ).use { cursor ->
            if (!cursor.moveToFirst()) return false
            val fetchedAt = cursor.getLong(0)
            return (nowMs - fetchedAt) < ttlMs
        }
    }

    override fun saveTileWays(tileKey: TileKey, ways: List<OsmRoadWay>, fetchedAtMs: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_WAYS, "tile_key = ?", arrayOf(tileKey.id))

            val tileValues = ContentValues().apply {
                put("tile_key", tileKey.id)
                put("fetched_at_ms", fetchedAtMs)
            }
            db.insertWithOnConflict(TABLE_TILES, null, tileValues, SQLiteDatabase.CONFLICT_REPLACE)

            for (way in ways) {
                if (way.points.size < 2) continue
                var minLat = Double.MAX_VALUE
                var maxLat = -Double.MAX_VALUE
                var minLon = Double.MAX_VALUE
                var maxLon = -Double.MAX_VALUE
                val pointsArray = JSONArray()
                for (point in way.points) {
                    if (point.latitude < minLat) minLat = point.latitude
                    if (point.latitude > maxLat) maxLat = point.latitude
                    if (point.longitude < minLon) minLon = point.longitude
                    if (point.longitude > maxLon) maxLon = point.longitude
                    val pair = JSONArray()
                    pair.put(point.latitude)
                    pair.put(point.longitude)
                    pointsArray.put(pair)
                }

                val values = ContentValues().apply {
                    put("way_id", way.wayId)
                    put("tile_key", tileKey.id)
                    put("highway_type", way.highwayType)
                    put("name", way.name)
                    put("max_speed_kmh", way.maxSpeedKmh)
                    put("one_way", if (way.oneWay) 1 else 0)
                    put("min_lat", minLat)
                    put("max_lat", maxLat)
                    put("min_lon", minLon)
                    put("max_lon", maxLon)
                    put("points_json", pointsArray.toString())
                }
                db.insertWithOnConflict(TABLE_WAYS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun queryRoadsNear(center: GeoPoint, radiusMeters: Double): List<OsmRoadWay> {
        val bbox = GeoMath.boundingBoxDegrees(center, radiusMeters)
        val qMinLat = bbox[0]
        val qMaxLat = bbox[1]
        val qMinLon = bbox[2]
        val qMaxLon = bbox[3]

        val db = readableDatabase
        val deduplicated = LinkedHashMap<Long, OsmRoadWay>()
        db.rawQuery(
            """
            SELECT way_id, highway_type, name, max_speed_kmh, one_way, points_json
            FROM $TABLE_WAYS
            WHERE max_lat >= ? AND min_lat <= ? AND max_lon >= ? AND min_lon <= ?
            """.trimIndent(),
            arrayOf(qMinLat.toString(), qMaxLat.toString(), qMinLon.toString(), qMaxLon.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val wayId = cursor.getLong(0)
                if (deduplicated.containsKey(wayId)) continue
                val highwayType = cursor.getString(1)
                val name = cursor.getString(2)
                val maxSpeed = cursor.getInt(3)
                val oneWay = cursor.getInt(4) == 1
                val points = decodePointsJson(cursor.getString(5))
                if (points.size >= 2) {
                    deduplicated[wayId] = OsmRoadWay(
                        wayId = wayId,
                        highwayType = highwayType,
                        name = name,
                        maxSpeedKmh = maxSpeed,
                        oneWay = oneWay,
                        points = points
                    )
                }
            }
        }
        return deduplicated.values.toList()
    }

    private fun decodePointsJson(raw: String): List<GeoPoint> {
        val array = JSONArray(raw)
        val list = ArrayList<GeoPoint>(array.length())
        for (i in 0 until array.length()) {
            val pair = array.getJSONArray(i)
            list.add(GeoPoint(pair.getDouble(0), pair.getDouble(1)))
        }
        return list
    }
}
