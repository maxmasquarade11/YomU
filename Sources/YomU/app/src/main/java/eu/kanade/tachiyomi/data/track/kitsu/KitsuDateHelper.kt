package eu.kanade.tachiyomi.data.track.kitsu

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object KitsuDateHelper {

    private val formatter: DateTimeFormatter = DateTimeFormatter
        .ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
        .withZone(ZoneOffset.UTC)

    fun convert(dateValue: Long): String? {
        if (dateValue <= 0L) return null

        return formatter.format(Instant.ofEpochMilli(dateValue))
    }

    fun parse(dateString: String?): Long {
        if (dateString.isNullOrBlank()) return 0L

        return runCatching { Instant.parse(dateString).toEpochMilli() }.getOrDefault(0L)
    }
}
