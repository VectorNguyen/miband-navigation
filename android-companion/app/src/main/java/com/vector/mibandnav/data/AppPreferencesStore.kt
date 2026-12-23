package com.vector.mibandnav.data

import android.content.Context
import com.vector.mibandnav.location.GeoPoint
import org.json.JSONArray
import org.json.JSONObject

enum class VehicleMode(val label: String) {
    MOTORCYCLE("Xe máy"),
    CAR("Ô tô")
}

enum class MapThemeMode(val label: String) {
    DAY("Ngày"),
    NIGHT("Đêm"),
    AUTO("Tự động")
}

data class SavedPlace(
    val name: String,
    val address: String,
    val location: GeoPoint
)

data class ParkedSpot(
    val label: String,
    val location: GeoPoint,
    val savedAtText: String
)

data class TripRecord(
    val id: String,
    val destinationName: String,
    val destination: GeoPoint,
    val distanceMeters: Int,
    val durationSeconds: Int,
    val vehicleMode: VehicleMode,
    val dateLabel: String
)

data class AppUserSettings(
    val onboardingCompleted: Boolean = false,
    val vehicleMode: VehicleMode = VehicleMode.MOTORCYCLE,
    val themeMode: MapThemeMode = MapThemeMode.DAY,
    val wakeDurationSeconds: Int = 60,
    val directionalVibration: Boolean = true,
    val homePlace: SavedPlace = SavedPlace(
        name = "Nhà riêng",
        address = "Nguyễn Đình Chiểu, Quận 3, TP.HCM",
        location = GeoPoint(10.7798, 106.6912)
    ),
    val workPlace: SavedPlace = SavedPlace(
        name = "Công ty",
        address = "Bitexco Tower, Quận 1, TP.HCM",
        location = GeoPoint(10.7716, 106.7044)
    ),
    val favorites: List<SavedPlace> = listOf(
        SavedPlace("Chợ Bến Thành", "Quận 1, TP. Hồ Chí Minh", GeoPoint(10.7725, 106.6980)),
        SavedPlace("Landmark 81", "Bình Thạnh, TP. Hồ Chí Minh", GeoPoint(10.7950, 106.7218)),
        SavedPlace("Sân bay Tân Sơn Nhất", "Tân Bình, TP. Hồ Chí Minh", GeoPoint(10.8185, 106.6588))
    ),
    val parkedSpot: ParkedSpot? = null,
    val trips: List<TripRecord> = listOf(
        TripRecord(
            id = "sample_1",
            destinationName = "Phố đi bộ Nguyễn Huệ",
            destination = GeoPoint(10.7758, 106.7034),
            distanceMeters = 1850,
            durationSeconds = 360,
            vehicleMode = VehicleMode.MOTORCYCLE,
            dateLabel = "Mẫu • Quận 1"
        )
    )
)

/**
 * Lightweight SharedPreferences-backed persistence for user preferences, saved places,
 * parked vehicle pin, and trip history (zero extra runtime dependencies).
 */
class AppPreferencesStore(context: Context) {

    private val prefs = context.getSharedPreferences("mibandnav_user_prefs", Context.MODE_PRIVATE)

    fun load(): AppUserSettings {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null) ?: return AppUserSettings()
        return runCatching { decodeSettings(raw) }.getOrDefault(AppUserSettings())
    }

    fun save(settings: AppUserSettings) {
        prefs.edit().putString(KEY_SETTINGS_JSON, encodeSettings(settings)).apply()
    }

    internal fun encodeSettings(s: AppUserSettings): String {
        val root = JSONObject()
        root.put("onboardingCompleted", s.onboardingCompleted)
        root.put("vehicleMode", s.vehicleMode.name)
        root.put("themeMode", s.themeMode.name)
        root.put("wakeDurationSeconds", s.wakeDurationSeconds)
        root.put("directionalVibration", s.directionalVibration)
        root.put("homePlace", encodePlace(s.homePlace))
        root.put("workPlace", encodePlace(s.workPlace))

        val favArr = JSONArray()
        s.favorites.take(15).forEach { favArr.put(encodePlace(it)) }
        root.put("favorites", favArr)

        if (s.parkedSpot != null) {
            root.put(
                "parkedSpot",
                JSONObject()
                    .put("label", s.parkedSpot.label)
                    .put("lat", s.parkedSpot.location.latitude)
                    .put("lon", s.parkedSpot.location.longitude)
                    .put("savedAtText", s.parkedSpot.savedAtText)
            )
        }

        val tripArr = JSONArray()
        s.trips.take(20).forEach { t ->
            tripArr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("destinationName", t.destinationName)
                    .put("lat", t.destination.latitude)
                    .put("lon", t.destination.longitude)
                    .put("distanceMeters", t.distanceMeters)
                    .put("durationSeconds", t.durationSeconds)
                    .put("vehicleMode", t.vehicleMode.name)
                    .put("dateLabel", t.dateLabel)
            )
        }
        root.put("trips", tripArr)
        return root.toString()
    }

    internal fun decodeSettings(rawJson: String): AppUserSettings {
        val defaults = AppUserSettings()
        val root = JSONObject(rawJson)
        val onboardingCompleted = root.optBoolean("onboardingCompleted", defaults.onboardingCompleted)
        val vehicleMode = runCatching {
            VehicleMode.valueOf(root.optString("vehicleMode", defaults.vehicleMode.name))
        }.getOrDefault(defaults.vehicleMode)
        val themeMode = runCatching {
            MapThemeMode.valueOf(root.optString("themeMode", defaults.themeMode.name))
        }.getOrDefault(defaults.themeMode)
        val wakeSec = root.optInt("wakeDurationSeconds", defaults.wakeDurationSeconds)
        val dirVibe = root.optBoolean("directionalVibration", defaults.directionalVibration)

        val home = root.optJSONObject("homePlace")?.let(::decodePlace) ?: defaults.homePlace
        val work = root.optJSONObject("workPlace")?.let(::decodePlace) ?: defaults.workPlace

        val favs = ArrayList<SavedPlace>()
        val favArr = root.optJSONArray("favorites")
        if (favArr != null) {
            for (i in 0 until favArr.length()) {
                favArr.optJSONObject(i)?.let(::decodePlace)?.let(favs::add)
            }
        }

        val parked = root.optJSONObject("parkedSpot")?.let { obj ->
            val lat = obj.optDouble("lat", Double.NaN)
            val lon = obj.optDouble("lon", Double.NaN)
            if (!lat.isNaN() && !lon.isNaN()) {
                ParkedSpot(
                    label = obj.optString("label", "Vị trí đỗ xe"),
                    location = GeoPoint(lat, lon),
                    savedAtText = obj.optString("savedAtText", "")
                )
            } else {
                null
            }
        }

        val trips = ArrayList<TripRecord>()
        val tripArr = root.optJSONArray("trips")
        if (tripArr != null) {
            for (i in 0 until tripArr.length()) {
                val obj = tripArr.optJSONObject(i) ?: continue
                val lat = obj.optDouble("lat", Double.NaN)
                val lon = obj.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val mode = runCatching {
                    VehicleMode.valueOf(obj.optString("vehicleMode", VehicleMode.MOTORCYCLE.name))
                }.getOrDefault(VehicleMode.MOTORCYCLE)
                trips.add(
                    TripRecord(
                        id = obj.optString("id", "t_$i"),
                        destinationName = obj.optString("destinationName", "Điểm đến"),
                        destination = GeoPoint(lat, lon),
                        distanceMeters = obj.optInt("distanceMeters", 0),
                        durationSeconds = obj.optInt("durationSeconds", 60),
                        vehicleMode = mode,
                        dateLabel = obj.optString("dateLabel", "")
                    )
                )
            }
        }

        return AppUserSettings(
            onboardingCompleted = onboardingCompleted,
            vehicleMode = vehicleMode,
            themeMode = themeMode,
            wakeDurationSeconds = wakeSec,
            directionalVibration = dirVibe,
            homePlace = home,
            workPlace = work,
            favorites = if (favArr != null) favs else defaults.favorites,
            parkedSpot = parked,
            trips = if (tripArr != null) trips else defaults.trips
        )
    }

    private fun encodePlace(place: SavedPlace): JSONObject {
        return JSONObject()
            .put("name", place.name)
            .put("address", place.address)
            .put("lat", place.location.latitude)
            .put("lon", place.location.longitude)
    }

    private fun decodePlace(obj: JSONObject): SavedPlace? {
        val lat = obj.optDouble("lat", Double.NaN)
        val lon = obj.optDouble("lon", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return null
        return SavedPlace(
            name = obj.optString("name", "Địa điểm"),
            address = obj.optString("address", ""),
            location = GeoPoint(lat, lon)
        )
    }

    companion object {
        private const val KEY_SETTINGS_JSON = "settings_json_v2"
    }
}
