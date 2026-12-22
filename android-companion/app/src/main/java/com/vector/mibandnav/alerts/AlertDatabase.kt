package com.vector.mibandnav.alerts

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.vector.mibandnav.location.GeoMath
import com.vector.mibandnav.location.GeoPoint
import com.vector.mibandnav.protocol.AlertType

/**
 * Local SQLite store for Vietnam traffic cameras & road signs (AC-402).
 * Supports seeding default bundled GeoJSON and importing custom GeoJSON files at runtime.
 */
class AlertDatabase(
    context: Context,
    databaseName: String = "mibandnav_alerts.db"
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, DATABASE_VERSION),
    AlertRepository {

    companion object {
        private const val DATABASE_VERSION = 1
        private const val TABLE_ALERTS = "traffic_alerts"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_ALERTS (
                id TEXT PRIMARY KEY,
                type TEXT NOT NULL,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                bearing INTEGER NOT NULL,
                val_amount INTEGER NOT NULL,
                description TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_alerts_lat_lon ON $TABLE_ALERTS (latitude, longitude)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_ALERTS")
        onCreate(db)
    }

    override fun upsertAll(records: List<TrafficAlertRecord>): Int {
        if (records.isEmpty()) return 0
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (record in records) {
                val values = ContentValues().apply {
                    put("id", record.id)
                    put("type", record.type.wireValue)
                    put("latitude", record.latitude)
                    put("longitude", record.longitude)
                    put("bearing", record.bearingDegrees)
                    put("val_amount", record.valueAmount)
                    put("description", record.description)
                }
                db.insertWithOnConflict(TABLE_ALERTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
            return records.size
        } finally {
            db.endTransaction()
        }
    }

    fun importGeoJson(rawGeoJson: String): Int {
        val records = AlertGeoJsonParser.parseFeatureCollection(rawGeoJson)
        return upsertAll(records)
    }

    override fun count(): Int {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_ALERTS", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    override fun queryAlertsNear(center: GeoPoint, radiusMeters: Double): List<TrafficAlertRecord> {
        val bbox = GeoMath.boundingBoxDegrees(center, radiusMeters)
        val db = readableDatabase
        val results = ArrayList<TrafficAlertRecord>()
        db.rawQuery(
            """
            SELECT id, type, latitude, longitude, bearing, val_amount, description
            FROM $TABLE_ALERTS
            WHERE latitude >= ? AND latitude <= ? AND longitude >= ? AND longitude <= ?
            """.trimIndent(),
            arrayOf(bbox[0].toString(), bbox[1].toString(), bbox[2].toString(), bbox[3].toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val type = AlertType.fromWireValue(cursor.getString(1)) ?: continue
                results.add(
                    TrafficAlertRecord(
                        id = cursor.getString(0),
                        type = type,
                        latitude = cursor.getDouble(2),
                        longitude = cursor.getDouble(3),
                        bearingDegrees = cursor.getInt(4),
                        valueAmount = cursor.getInt(5),
                        description = cursor.getString(6)
                    )
                )
            }
        }
        return results
    }
}
