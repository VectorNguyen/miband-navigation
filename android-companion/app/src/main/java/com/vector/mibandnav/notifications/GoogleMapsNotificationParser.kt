package com.vector.mibandnav.notifications

import com.vector.mibandnav.protocol.NavigationDirection
import com.vector.mibandnav.protocol.NavigationInstruction
import com.vector.mibandnav.protocol.ProtocolSerializer
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Bilingual (Vietnamese + English) parser for Google Maps turn-by-turn notifications (AC-203).
 * Extracts direction enum, normalized distance in meters, and compact road name.
 */
object GoogleMapsNotificationParser {

    const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

    private val DISTANCE_REGEX = Regex(
        pattern = """(\d+(?:[.,]\d+)?)\s*(km|m|mi|ft|dặm)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val ROAD_PREFIX_REGEX = Regex(
        pattern = """(?i)^.*(?:^|\s)(?:vào|trên|tại|về phía|onto|on|toward|towards|into)\s+(.+)$"""
    )

    private val LEADING_MANEUVER_CLEANUP = Regex(
        pattern = """(?i)^(?:rẽ\s+ngoặt\s+sang\s+trái|rẽ\s+ngoặt\s+sang\s+phải|chếch\s+sang\s+trái|chếch\s+sang\s+phải|rẽ\s+trái|rẽ\s+phải|quay\s+đầu|đi\s+thẳng|tiếp\s+tục\s+đi\s+thẳng|vào\s+vòng\s+xuyến|sharp\s+left|sharp\s+right|slight\s+left|slight\s+right|keep\s+left|keep\s+right|turn\s+left|turn\s+right|make\s+a\s+u-?turn|u-?turn|roundabout|continue\s+straight|head\s+\w+)\s*[,:\-–]?\s*"""
    )

    fun parse(
        title: String?,
        text: String?,
        subText: String? = null,
        asciiFallback: Boolean = false
    ): NavigationInstruction? {
        val cleanTitle = title?.trim().orEmpty()
        val cleanText = text?.trim().orEmpty()
        val cleanSubText = subText?.trim().orEmpty()

        if (cleanTitle.isEmpty() && cleanText.isEmpty()) {
            return null
        }

        val combined = listOf(cleanTitle, cleanText, cleanSubText)
            .filter { it.isNotEmpty() }
            .joinToString(" · ")

        val direction = detectDirection(combined)
        val distanceMeters = extractDistanceMeters(cleanTitle)
            ?: extractDistanceMeters(cleanText)
            ?: extractDistanceMeters(cleanSubText)
            ?: 0

        if (direction == NavigationDirection.NONE && distanceMeters == 0 && cleanText.isEmpty()) {
            return null
        }

        val rawRoad = extractRoadName(cleanTitle, cleanText)
        val formattedRoad = if (asciiFallback) {
            stripVietnameseDiacritics(rawRoad)
        } else {
            rawRoad
        }.take(ProtocolSerializer.MAX_ROAD_NAME_LENGTH)

        return NavigationInstruction(
            direction = direction,
            distanceMeters = distanceMeters,
            roadName = formattedRoad
        )
    }

    internal fun detectDirection(combinedText: String): NavigationDirection {
        val lower = combinedText.lowercase(Locale.ROOT)
        val ascii = stripVietnameseDiacritics(lower)

        return when {
            containsAny(ascii, "da den", "ban da den", "arrived", "destination") ->
                NavigationDirection.ARRIVE

            containsAny(ascii, "vong xuyen", "vong xoay", "roundabout", "traffic circle") ->
                NavigationDirection.ROUNDABOUT

            containsAny(ascii, "quay dau", "u-turn", "uturn", "make a u turn") ->
                NavigationDirection.UTURN

            containsAny(ascii, "re ngoat sang trai", "re gap sang trai", "sharp left") ->
                NavigationDirection.SHARP_LEFT

            containsAny(ascii, "re ngoat sang phai", "re gap sang phai", "sharp right") ->
                NavigationDirection.SHARP_RIGHT

            containsAny(ascii, "chech sang trai", "giu ben trai", "slight left", "keep left", "bear left") ->
                NavigationDirection.SLIGHT_LEFT

            containsAny(ascii, "chech sang phai", "giu ben phai", "slight right", "keep right", "bear right") ->
                NavigationDirection.SLIGHT_RIGHT

            containsAny(ascii, "re trai", "turn left", "left onto", "left toward") ->
                NavigationDirection.LEFT

            containsAny(ascii, "re phai", "turn right", "right onto", "right toward") ->
                NavigationDirection.RIGHT

            containsAny(ascii, "di thang", "tiep tuc", "continue", "straight", "head ") ->
                NavigationDirection.STRAIGHT

            else -> NavigationDirection.NONE
        }
    }

    internal fun extractDistanceMeters(input: String): Int? {
        val match = DISTANCE_REGEX.find(input) ?: return null
        val numericPart = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase(Locale.ROOT)

        val meters = when (unit) {
            "km" -> numericPart * 1000.0
            "m" -> numericPart
            "mi", "dặm" -> numericPart * 1609.34
            "ft" -> numericPart * 0.3048
            else -> return null
        }
        return meters.roundToInt().coerceAtLeast(0)
    }

    internal fun extractRoadName(title: String, text: String): String {
        val candidates = listOf(text, title).filter { it.isNotBlank() }

        for (candidate in candidates) {
            val prefixMatch = ROAD_PREFIX_REGEX.find(candidate)
            if (prefixMatch != null) {
                val extracted = sanitizeRoadSegment(prefixMatch.groupValues[1])
                if (extracted.isNotEmpty()) {
                    return extracted
                }
            }
        }

        // Google Maps commonly places distance + road in title ("250 m · Lê Lợi") or road directly in text.
        for (candidate in candidates) {
            val withoutDistance = DISTANCE_REGEX.replace(candidate, "").trim()
            val cleaned = sanitizeRoadSegment(
                LEADING_MANEUVER_CLEANUP.replace(withoutDistance, "")
            )
            if (cleaned.isNotEmpty()) {
                return cleaned
            }
        }

        return ""
    }

    private fun sanitizeRoadSegment(raw: String): String {
        return raw
            .replace(Regex("""^[·\-–•:,\s]+"""), "")
            .replace(Regex("""\s*[·•]\s*.*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun stripVietnameseDiacritics(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean {
        return needles.any { haystack.contains(it) }
    }
}
