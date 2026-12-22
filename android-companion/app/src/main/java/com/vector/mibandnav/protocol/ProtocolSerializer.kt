package com.vector.mibandnav.protocol

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Flat, zero-reflection JSON serializer for Protocol v1.
 * Enforces BLE payload size constraints (< 1,536 UTF-8 bytes per AC-901).
 */
object ProtocolSerializer {

    const val MAX_PAYLOAD_BYTES = 1536
    const val SAFE_TARGET_BYTES = 1480
    const val MAX_ROAD_NAME_LENGTH = 24

    fun encodePing(timestampMs: Long): String {
        val root = JSONObject()
        root.put("ts", timestampMs)
        root.put("ping", true)
        root.put("spd", 0)
        root.put("lim", 0)
        root.put("nav", JSONObject.NULL)
        root.put("alert", JSONObject.NULL)
        root.put("map", JSONObject.NULL)
        return root.toString()
    }

    fun encodeNavigationPayload(payload: NavigationPayload): String {
        val root = JSONObject()
        root.put("ts", payload.timestampMs)
        root.put("spd", payload.speedKmh.coerceAtLeast(0))
        root.put("lim", payload.speedLimitKmh.coerceAtLeast(0))

        if (payload.navigation == null) {
            root.put("nav", JSONObject.NULL)
        } else {
            val navObject = JSONObject()
            navObject.put("dir", payload.navigation.direction.wireValue)
            navObject.put("dist", payload.navigation.distanceMeters.coerceAtLeast(0))
            navObject.put("road", payload.navigation.roadName.take(MAX_ROAD_NAME_LENGTH))
            root.put("nav", navObject)
        }

        if (payload.alert == null) {
            root.put("alert", JSONObject.NULL)
        } else {
            val alertObject = JSONObject()
            alertObject.put("type", payload.alert.type.wireValue)
            alertObject.put("dist", payload.alert.distanceMeters.coerceAtLeast(0))
            alertObject.put("val", payload.alert.valueAmount.coerceAtLeast(0))
            root.put("alert", alertObject)
        }

        if (payload.map == null) {
            root.put("map", JSONObject.NULL)
        } else {
            val mapObject = JSONObject()
            mapObject.put("route", encodePolyline(payload.map.routePoints))
            val roadsArray = JSONArray()
            for (roadPolyline in payload.map.surroundingRoads) {
                if (roadPolyline.size >= 2) {
                    roadsArray.put(encodePolyline(roadPolyline))
                }
            }
            mapObject.put("roads", roadsArray)
            root.put("map", mapObject)
        }

        return root.toString()
    }

    fun tryDecodeAck(rawJson: String): AckMessage? {
        return try {
            val root = JSONObject(rawJson)
            val isAck = root.optBoolean("ack", false)
            if (!isAck) {
                null
            } else {
                val timestampMs = root.optLong("ts", -1L)
                if (timestampMs >= 0L) AckMessage(timestampMs) else null
            }
        } catch (_: JSONException) {
            null
        }
    }

    fun utf8ByteLength(json: String): Int {
        return json.toByteArray(Charsets.UTF_8).size
    }

    fun isWithinBleBudget(json: String): Boolean {
        return utf8ByteLength(json) < MAX_PAYLOAD_BYTES
    }

    private fun encodePolyline(points: List<PixelPoint>): JSONArray {
        val polylineArray = JSONArray()
        for (point in points) {
            val pair = JSONArray()
            pair.put(point.x)
            pair.put(point.y)
            polylineArray.put(pair)
        }
        return polylineArray
    }
}
