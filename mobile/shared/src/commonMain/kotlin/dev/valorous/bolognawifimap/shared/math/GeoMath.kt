package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.DateHourMinute
import dev.valorous.bolognawifimap.shared.model.ViewType
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

object MaxValues {
    const val ATTENDANCE = 2970.0
    const val CROWDING = 5430.0
    const val MOVEMENTS = 1324.0
    const val MEDIANS = 6870.0

    // p99.5-calibrated historical ceilings (2021–2026 Bologna zone-hours) for area shading,
    // activity-weighted 2D opacity, and 3D Living Skyline heights
    const val CROWDING_AREA_REF = 1800.0
    const val ATTENDANCE_AREA_REF = 1200.0
    const val ZONE_TOTAL_FLOW_REF = 2200.0
    const val ZONE_ABS_NET_FLOW_REF = 90.0
    const val ZONE_AVG_MEDIAN_REF = 2400.0

    fun forView(view: ViewType): Double = when (view) {
        ViewType.Attendance -> ATTENDANCE
        ViewType.Crowding -> CROWDING
        ViewType.Movements -> MOVEMENTS
        ViewType.Medians -> MEDIANS
        ViewType.Areas -> 1.0
    }

    fun areaRefFor(view: ViewType): Double = when (view) {
        ViewType.Attendance -> ATTENDANCE_AREA_REF
        ViewType.Crowding -> CROWDING_AREA_REF
        ViewType.Movements -> ZONE_TOTAL_FLOW_REF
        ViewType.Medians -> ZONE_AVG_MEDIAN_REF
        ViewType.Areas -> 1.0
    }
}

object GeoMath {
    const val BOLOGNA_LAT = 44.4949
    const val BOLOGNA_LON = 11.3426
    const val DEFAULT_ZOOM = 12.6

    private const val MS_PER_MINUTE = 60_000L
    private const val MS_PER_HOUR = 3_600_000L
    private const val MS_PER_DAY = 86_400_000L

    val SYNC_WINDOWS_MAIN: List<Pair<Int, Int>> = listOf(6 to 15, 9 to 45)
    val SYNC_WINDOWS_WEATHER: List<Pair<Int, Int>> = listOf(6 to 15)

    /**
     * Returns milliseconds until the next scheduled UTC Worker sync window finishes
     * (e.g. 06:15 UTC and 09:45 UTC), matching Web's `msUntilNextSyncUtc()`.
     * Guards empty/invalid window lists with a safe 30-minute fallback and 5-minute floor.
     */
    fun msUntilNextSyncUtc(
        nowEpochMs: Long,
        windowsUtc: List<Pair<Int, Int>> = SYNC_WINDOWS_MAIN,
    ): Long {
        if (windowsUtc.isEmpty()) return 30L * MS_PER_MINUTE
        val msIntoUtcDay = ((nowEpochMs % MS_PER_DAY) + MS_PER_DAY) % MS_PER_DAY
        val utcDayStartMs = nowEpochMs - msIntoUtcDay
        var soonest = Long.MAX_VALUE

        for ((h, m) in windowsUtc) {
            if (h !in 0..23 || m !in 0..59) continue
            val target = utcDayStartMs + h * MS_PER_HOUR + m * MS_PER_MINUTE
            val candidate = if (target > nowEpochMs) target else target + MS_PER_DAY
            if (candidate < soonest) soonest = candidate
        }

        if (soonest == Long.MAX_VALUE) return 30L * MS_PER_MINUTE
        return maxOf(5L * MS_PER_MINUTE, soonest - nowEpochMs)
    }

    /**
     * Sample an hourly 24-element series either raw (exact integer hour) or linearly interpolated
     * between `hour` and `hour + 1` (or `nextDayHour0` when crossing 23:xx -> 00:00).
     *
     * When `treatZeroAsMissing` is true (median travel times where `0` means "No data"),
     * never linearly ramp toward/from `0`, avoiding near-zero duration and infinite speed spikes.
     */
    fun sampleHourlyValue(
        series: List<Double>?,
        hour: Int,
        minute: Int,
        interpolated: Boolean,
        nextDayHour0: Double? = null,
        treatZeroAsMissing: Boolean = false,
    ): Double {
        if (series == null || hour !in series.indices) return Double.NaN
        val v0 = series[hour]
        if (!v0.isFinite()) return Double.NaN
        if (!interpolated || minute <= 0) return v0

        val frac = (minute / 60.0).coerceIn(0.0, 1.0)
        val v1 = if (hour < 23) {
            series.getOrNull(hour + 1) ?: v0
        } else {
            nextDayHour0 ?: v0
        }

        if (treatZeroAsMissing && (v0 <= 0.0 || v1 <= 0.0)) {
            if (v0 <= 0.0 && v1 <= 0.0) return 0.0
            return if (frac < 0.5) v0 else v1
        }

        return v0 + (v1 - v0) * frac
    }

    fun sampleHourlyMedian(
        series: List<Double>?,
        hour: Int,
        minute: Int,
        interpolated: Boolean,
        nextDayHour0: Double? = null,
    ): Double = sampleHourlyValue(
        series = series,
        hour = hour,
        minute = minute,
        interpolated = interpolated,
        nextDayHour0 = nextDayHour0,
        treatZeroAsMissing = true,
    )

    /** Great-circle (Haversine) distance in meters between two WGS-84 coordinates. */
    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val r = 6_371_000.0
        val dLat = (lat2 - lat1) * PI / 180.0
        val dLon = (lon2 - lon1) * PI / 180.0
        val sLat = sin(dLat / 2.0)
        val sLon = sin(dLon / 2.0)
        val a = sLat * sLat + cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sLon * sLon
        return 2.0 * r * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    }

    /** Format duration in seconds (e.g. "4m 12s" or "45s"). */
    fun formatDurationSeconds(seconds: Double): String {
        if (!seconds.isFinite() || seconds <= 0.0) return "0s"
        if (seconds < 60.0) return "${seconds.roundToInt()}s"
        val mins = floor(seconds / 60.0).toInt()
        val secs = (seconds % 60.0).roundToInt()
        if (mins < 60) {
            return if (secs > 0) "${mins}m ${secs}s" else "${mins}m"
        }
        val hrs = mins / 60
        val remMins = mins % 60
        return "${hrs}h ${remMins}m"
    }

    /** Compact vertical-axis tick label ("140", "1.2k", or "4m" / "45s" for durations). */
    fun formatChartAxisValue(value: Double, isDuration: Boolean): String {
        if (!value.isFinite() || value <= 0.0) return ""
        if (isDuration) {
            if (value < 60.0) return "${value.roundToInt()}s"
            val mins = (value / 60.0).roundToInt()
            if (mins < 60) return "${mins}m"
            val hrs = mins / 60
            val rem = mins % 60
            return if (rem > 0) "${hrs}h${rem}m" else "${hrs}h"
        }
        if (value < 1000.0) return "${value.roundToInt()}"
        val tenths = ((value / 1000.0) * 10.0).roundToInt()
        val whole = tenths / 10
        val frac = tenths % 10
        return if (frac == 0) "${whole}k" else "$whole.${frac}k"
    }

    /** Format meters cleanly ("240 m" or "1.24 km"). */
    fun formatDistanceMeters(meters: Double): String {
        if (!meters.isFinite() || meters <= 0.0) return "0 m"
        if (meters < 1000.0) return "${meters.roundToInt()} m"
        val km = (meters / 10.0).roundToInt() / 100.0
        val whole = km.toInt()
        val frac = ((km - whole) * 100.0).roundToInt().toString().padStart(2, '0')
        return "$whole.$frac km"
    }

    /** Compute & format effective travel speed in km/h from distance (m) and median time (s). */
    fun formatSpeedKmh(distanceMeters: Double, seconds: Double): String? {
        if (!distanceMeters.isFinite() || !seconds.isFinite() || distanceMeters <= 0.0 || seconds <= 0.0) {
            return null
        }
        val kmh = (distanceMeters / seconds) * 3.6
        return if (kmh < 10.0) {
            val tenths = (kmh * 10.0).roundToInt()
            "${tenths / 10}.${tenths % 10} km/h"
        } else {
            "${kmh.roundToInt()} km/h"
        }
    }

    /** Exact hour & minute (`14:05` in 24h, or `2:05 PM` in 12h). */
    fun formatTime(hour: Int, minute: Int, use24Hour: Boolean = true): String {
        val h = ((hour % 24) + 24) % 24
        val mm = minute.coerceIn(0, 59).toString().padStart(2, '0')
        if (use24Hour) return "${h.toString().padStart(2, '0')}:$mm"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12:$mm ${if (h < 12) "AM" else "PM"}"
    }

    /** Exact hour & minute with full AM/PM (`14:05` in 24h, or `2:05 PM` in 12h). */
    fun formatTimeAmPm(hour: Int, minute: Int, use24Hour: Boolean): String =
        formatTime(hour, minute, use24Hour)

    /** Compact whole-hour tick for daily charts (`00`..`23` in 24h, or `12A`, `3A`..`9P` in 12h). */
    fun formatHourTick(hour: Int, use24Hour: Boolean): String {
        val h = ((hour % 24) + 24) % 24
        if (use24Hour) return h.toString().padStart(2, '0')
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12${if (h < 12) "A" else "P"}"
    }

    /** Whole-hour tick with full AM/PM (`00`..`23` in 24h, or `12 AM`, `3 PM` in 12h). */
    fun formatHourAmPm(hour: Int, use24Hour: Boolean): String {
        val h = ((hour % 24) + 24) % 24
        if (use24Hour) return h.toString().padStart(2, '0')
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12 ${if (h < 12) "AM" else "PM"}"
    }

    /** Whole-hour clock label (`14:00` in 24h, or `2 PM` in 12h). */
    fun formatHourClock(hour: Int, use24Hour: Boolean): String {
        val h = ((hour % 24) + 24) % 24
        if (use24Hour) return "${h.toString().padStart(2, '0')}:00"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12 ${if (h < 12) "AM" else "PM"}"
    }

    /** Whole-hour clock label with full AM/PM (`14:00` in 24h, or `12 AM`, `1 PM` in 12h). */
    fun formatHourClockAmPm(hour: Int, use24Hour: Boolean): String =
        formatHourClock(hour, use24Hour)

    fun pad2(v: Int): String = v.toString().padStart(2, '0')

    /**
     * Pure civil-calendar math (Howard Hinnant's algorithm) so ISO date shifting & UTC epoch
     * conversion work identically across JVM, iOS, and macOS with zero platform quirks.
     */
    fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun civilFromDays(daysSinceEpoch: Long): Triple<Int, Int, Int> {
        val z = daysSinceEpoch + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (mp + (if (mp < 10) 3 else -9)).toInt()
        val yr = (y + (if (m <= 2) 1 else 0)).toInt()
        return Triple(yr, m, d)
    }

    fun parseIsoDate(isoDate: String): Triple<Int, Int, Int>? {
        val parts = isoDate.split('-')
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Triple(y, m, d)
    }

    fun formatIsoDate(year: Int, month: Int, day: Int): String =
        "${year.toString().padStart(4, '0')}-${pad2(month)}-${pad2(day)}"

    fun calculateDate(dateString: String, offsetDays: Int): String {
        val (y, m, d) = parseIsoDate(dateString) ?: return dateString
        val shifted = daysFromCivil(y, m, d) + offsetDays.toLong()
        val (ny, nm, nd) = civilFromDays(shifted)
        return formatIsoDate(ny, nm, nd)
    }

    fun dateHourToEpochMs(dateStr: String, hour: Int, minute: Int = 0): Long {
        val (y, m, d) = parseIsoDate(dateStr) ?: return 0L
        return daysFromCivil(y, m, d) * MS_PER_DAY + hour * MS_PER_HOUR + minute * MS_PER_MINUTE
    }

    fun epochMsToDateHour(epochMs: Long): DateHourMinute {
        val totalMinutes = floor(epochMs.toDouble() / MS_PER_MINUTE).roundToLong()
        val days = floor(totalMinutes.toDouble() / 1440.0).toLong()
        val remMin = (totalMinutes - days * 1440L).toInt().coerceIn(0, 1439)
        val (y, m, d) = civilFromDays(days)
        return DateHourMinute(
            date = formatIsoDate(y, m, d),
            hour = remMin / 60,
            minute = remMin % 60,
        )
    }

    /** Day of week: 0 = Monday .. 6 = Sunday (ISO weekday - 1). */
    fun dayOfWeekMonday0(year: Int, month: Int, day: Int): Int {
        val days = daysFromCivil(year, month, day) // 1970-01-01 was Thursday (index 3)
        return (((days + 3) % 7 + 7) % 7).toInt()
    }

    fun daysInMonth(year: Int, month: Int): Int {
        val start = daysFromCivil(year, month, 1)
        val next = if (month == 12) daysFromCivil(year + 1, 1, 1) else daysFromCivil(year, month + 1, 1)
        return (next - start).toInt()
    }

    fun isHistoricalDate(isoDate: String, nowEpochMs: Long): Boolean {
        val (y, m, d) = parseIsoDate(isoDate) ?: return false
        val dateMs = daysFromCivil(y, m, d) * MS_PER_DAY
        return nowEpochMs - dateMs > 4L * MS_PER_DAY
    }
}
