package com.vector.mibandnav.map

import com.vector.mibandnav.location.GeoPoint
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Minimal pluggable HTTP client for Overpass and OSRM (zero external library bloat).
 */
interface SimpleHttpClient {
    fun get(url: String, timeoutMs: Int = 8_000): String
    fun postForm(url: String, formBody: String, timeoutMs: Int = 10_000): String
    fun resolveRedirectLocation(url: String, timeoutMs: Int = 6_000): String
}

class DefaultHttpClient : SimpleHttpClient {
    override fun get(url: String, timeoutMs: Int): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "MiBandNav-Personal/1.0")
        }
        return readResponse(connection)
    }

    override fun postForm(url: String, formBody: String, timeoutMs: Int): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "MiBandNav-Personal/1.0")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        connection.outputStream.use { out ->
            out.write(formBody.toByteArray(Charsets.UTF_8))
        }
        return readResponse(connection)
    }

    override fun resolveRedirectLocation(url: String, timeoutMs: Int): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "MiBandNav-Personal/1.0")
        }
        return try {
            val code = connection.responseCode
            if (code in 300..399) {
                connection.getHeaderField("Location") ?: url
            } else {
                connection.url.toString()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun readResponse(connection: HttpURLConnection): String {
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: ${body.take(200)}")
            }
            body
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * Fetches OpenStreetMap road ways (highway + maxspeed + geometry) for a spatial tile
 * via Overpass API and stores them in [RoadRepository] (AC-301).
 */
class OverpassRoadFetcher(
    private val httpClient: SimpleHttpClient = DefaultHttpClient(),
    private val endpointUrl: String = "https://overpass-api.de/api/interpreter"
) {
    private val inFlightTiles = mutableSetOf<String>()

    fun fetchAndCacheIfNeeded(
        tileKey: TileKey,
        repository: RoadRepository,
        nowMs: Long = System.currentTimeMillis(),
        ttlMs: Long = OsmTileCacheDatabase.DEFAULT_TILE_TTL_MS
    ): Result<Int> {
        if (repository.isTileFresh(tileKey, nowMs, ttlMs)) {
            return Result.success(0)
        }
        synchronized(inFlightTiles) {
            if (!inFlightTiles.add(tileKey.id)) {
                return Result.success(0)
            }
        }

        return try {
            val bbox = tileKey.boundingBox()
            val query = buildOverpassQuery(bbox[0], bbox[2], bbox[1], bbox[3])
            val formBody = "data=" + URLEncoder.encode(query, "UTF-8")
            val responseJson = httpClient.postForm(endpointUrl, formBody)
            val ways = parseOverpassResponse(responseJson)
            repository.saveTileWays(tileKey, ways, nowMs)
            Result.success(ways.size)
        } catch (ex: Exception) {
            Result.failure(ex)
        } finally {
            synchronized(inFlightTiles) {
                inFlightTiles.remove(tileKey.id)
            }
        }
    }

    internal fun buildOverpassQuery(
        southLat: Double,
        westLon: Double,
        northLat: Double,
        eastLon: Double
    ): String {
        return """
            [out:json][timeout:10];
            way["highway"~"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$"]($southLat,$westLon,$northLat,$eastLon);
            out body geom;
        """.trimIndent()
    }

    internal fun parseOverpassResponse(rawJson: String): List<OsmRoadWay> {
        val root = JSONObject(rawJson)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val ways = ArrayList<OsmRoadWay>(elements.length())

        for (i in 0 until elements.length()) {
            val item = elements.optJSONObject(i) ?: continue
            if (item.optString("type") != "way") continue

            val wayId = item.optLong("id", -1L)
            if (wayId < 0L) continue

            val tags = item.optJSONObject("tags") ?: JSONObject()
            val highwayType = tags.optString("highway", "unclassified")
            val name = tags.optString("name", "")
            val maxSpeed = parseMaxSpeedKmh(tags.optString("maxspeed", ""))
            val oneWayTag = tags.optString("oneway", "")
            val oneWay = oneWayTag == "yes" || oneWayTag == "1" || oneWayTag == "true"

            val geometry = item.optJSONArray("geometry") ?: continue
            val points = ArrayList<GeoPoint>(geometry.length())
            for (j in 0 until geometry.length()) {
                val pt = geometry.optJSONObject(j) ?: continue
                points.add(GeoPoint(pt.getDouble("lat"), pt.getDouble("lon")))
            }
            if (points.size >= 2) {
                ways.add(
                    OsmRoadWay(
                        wayId = wayId,
                        highwayType = highwayType,
                        name = name,
                        maxSpeedKmh = maxSpeed,
                        oneWay = oneWay,
                        points = points
                    )
                )
            }
        }
        return ways
    }

    internal fun parseMaxSpeedKmh(rawTag: String): Int {
        if (rawTag.isBlank()) return 0
        val match = Regex("""(\d+)""").find(rawTag) ?: return 0
        val numeric = match.groupValues[1].toIntOrNull() ?: return 0
        return if (numeric in 10..150) numeric else 0
    }
}
