package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.ChartRange
import dev.valorous.bolognawifimap.shared.model.MapStyleType
import dev.valorous.bolognawifimap.shared.model.SavedMapCamera
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.model.ZoneNetFlow
import dev.valorous.bolognawifimap.shared.model.ZoneTravelTime
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class ParsedDeepLink(
    val view: ViewType? = null,
    val date: String? = null,
    val hour: Int? = null,
    val minute: Int? = null,
    val chartRange: ChartRange? = null,
    val areaId: String? = null,
    val fromId: String? = null,
    val toId: String? = null,
    val mapStyle: MapStyleType? = null,
    val is3d: Boolean? = null,
    val camera: SavedMapCamera? = null,
    val bearing: Double? = null,
)

data class SharePayload(
    val url: String,
    val title: String,
)

data class SnapshotMeta(
    val url: String,
    val shareTitle: String,
    val viewLabel: String,
    val headline: String,
    val kpiLine: String?,
    val dateTimeLine: String,
    val weatherTemp: String?,
    val weatherCondition: String?,
    val aqiValue: Int,
    val aqiColorHex: Long,
    val watermark: String = "bolognawifimap.valorous.dev",
)

/**
 * Pure KMP Google Maps-style deep-link parser & serializer shared across Android and iOS:
 * `https://bolognawifimap.valorous.dev/@44.4949,11.3426,14.2z?view=movements&date=2026-06-24&time=21:30&from=12&to=34&style=satellite&3d=true`
 */
object DeepLink {
    const val CANONICAL_ORIGIN = "https://bolognawifimap.valorous.dev"
    private const val MIN_ISO_DATE = "2021-01-01"

    private fun clampLat(v: Double): Double = v.coerceIn(44.37, 44.63)
    private fun clampLon(v: Double): Double = v.coerceIn(11.13, 11.57)
    private fun clampZoom(v: Double): Double = v.coerceIn(10.5, 19.0)

    private fun normalizeBearing(deg: Double): Double {
        var b = deg % 360.0
        if (b > 180.0) b -= 360.0
        if (b <= -180.0) b += 360.0
        return b
    }

    private fun formatFixed(value: Double, decimals: Int): String {
        var scale = 1L
        repeat(decimals) { scale *= 10L }
        val scaled = (value * scale).roundToLong()
        val neg = scaled < 0L
        val absVal = if (neg) -scaled else scaled
        val whole = absVal / scale
        val frac = (absVal % scale).toString().padStart(decimals, '0')
        return "${if (neg) "-" else ""}$whole.$frac"
    }

    private fun formatTrimmedFixed(value: Double, decimals: Int): String {
        val raw = formatFixed(value, decimals)
        return raw.trimEnd('0').trimEnd('.')
    }

    private fun decodeComponent(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '+') {
                out.append(' ')
                i++
            } else if (ch == '%' && i + 2 < s.length) {
                val hex = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    out.append(hex.toChar())
                    i += 3
                } else {
                    out.append(ch)
                    i++
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = decodeComponent(if (eq >= 0) pair.substring(0, eq) else pair).trim().lowercase()
            val value = if (eq >= 0) decodeComponent(pair.substring(eq + 1)).trim() else ""
            if (key.isNotEmpty()) map[key] = value
        }
        return map
    }

    private fun parseAtCoords(path: String): SavedMapCamera? {
        val atIdx = path.indexOf("/@")
        if (atIdx < 0) return null
        val rest = path.substring(atIdx + 2)
        val segEnd = rest.indexOf('/')
        val segment = if (segEnd >= 0) rest.substring(0, segEnd) else rest
        val parts = segment.split(',')
        if (parts.size < 3) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lon = parts[1].toDoubleOrNull() ?: return null
        val zRaw = parts[2].trimEnd('z', 'Z')
        val zoom = zRaw.toDoubleOrNull() ?: return null
        if (!lat.isFinite() || !lon.isFinite() || !zoom.isFinite()) return null
        return SavedMapCamera(clampLat(lat), clampLon(lon), clampZoom(zoom))
    }

    private fun parseView(raw: String?): ViewType? = when (raw?.trim()?.lowercase()) {
        "areas" -> ViewType.Areas
        "crowding" -> ViewType.Crowding
        "attendance" -> ViewType.Attendance
        "movements", "passengers" -> ViewType.Movements
        "medians", "traveltime", "travel_time", "travel-time" -> ViewType.Medians
        else -> null
    }

    private fun serializeView(v: ViewType): String = when (v) {
        ViewType.Areas -> "areas"
        ViewType.Crowding -> "crowding"
        ViewType.Attendance -> "attendance"
        ViewType.Movements -> "movements"
        ViewType.Medians -> "medians"
    }

    private fun parseStyle(raw: String?): MapStyleType? = when (raw?.trim()?.lowercase()) {
        "default", "streets" -> MapStyleType.Default
        "satellite" -> MapStyleType.Satellite
        "terrain" -> MapStyleType.Terrain
        else -> null
    }

    private fun parseIsoDate(raw: String?, maxDate: String?): String? {
        val clean = raw?.trim() ?: return null
        val p = GeoMath.parseIsoDate(clean) ?: return null
        val (y, m, d) = p
        if (m !in 1..12 || d !in 1..31) return null
        val roundTrip = GeoMath.civilFromDays(GeoMath.daysFromCivil(y, m, d))
        if (roundTrip.first != y || roundTrip.second != m || roundTrip.third != d) return null
        val iso = GeoMath.formatIsoDate(y, m, d)
        if (iso < MIN_ISO_DATE) return MIN_ISO_DATE
        if (maxDate != null && maxDate.isNotEmpty() && iso > maxDate) return maxDate
        return iso
    }

    private fun parseTime(raw: String?): Pair<Int, Int>? {
        val clean = raw?.trim() ?: return null
        if (clean.isEmpty()) return null
        val parts = clean.split(':')
        if (parts.size > 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = if (parts.size == 2) (parts[1].toIntOrNull() ?: return null) else 0
        if (h !in 0..23 || m !in 0..59) return null
        return h to m
    }

    private fun sanitizeZoneId(raw: String?): String? {
        val clean = raw?.trim() ?: return null
        if (clean.isEmpty() || clean.length > 32) return null
        if (!clean.all { it.isLetterOrDigit() || it == '_' || it == '-' }) return null
        return clean
    }

    fun parse(rawUrl: String, maxDate: String? = null): ParsedDeepLink? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null

        // Strip fragment (#...)
        val noFrag = trimmed.substringBefore('#')
        val qIdx = noFrag.indexOf('?')
        val beforeQuery = if (qIdx >= 0) noFrag.substring(0, qIdx) else noFrag
        val queryStr = if (qIdx >= 0) noFrag.substring(qIdx + 1) else ""

        // Extract path after scheme://host
        val schemeIdx = beforeQuery.indexOf("://")
        val path = if (schemeIdx >= 0) {
            val slashIdx = beforeQuery.indexOf('/', schemeIdx + 3)
            if (slashIdx >= 0) beforeQuery.substring(slashIdx) else "/"
        } else {
            beforeQuery
        }

        val params = parseQueryParams(queryStr)
        var hasAny = false

        var camera = parseAtCoords(path)
        if (camera != null) {
            hasAny = true
        } else {
            val lat = params["lat"]?.toDoubleOrNull()
            val lon = (params["lon"] ?: params["lng"])?.toDoubleOrNull()
            val zoom = (params["z"] ?: params["zoom"])?.toDoubleOrNull() ?: 13.0
            if (lat != null && lon != null && lat.isFinite() && lon.isFinite() && zoom.isFinite()) {
                camera = SavedMapCamera(clampLat(lat), clampLon(lon), clampZoom(zoom))
                hasAny = true
            }
        }

        val bearing = (params["b"] ?: params["bearing"])?.toDoubleOrNull()?.takeIf { it.isFinite() }?.let {
            hasAny = true
            normalizeBearing(it)
        }

        val view = parseView(params["view"] ?: params["v"])?.also { hasAny = true }
        val date = parseIsoDate(params["date"] ?: params["d"], maxDate)?.also { hasAny = true }
        val time = parseTime(params["time"] ?: params["t"])?.also { hasAny = true }
        val range = when (params["range"]?.lowercase()) {
            "year" -> { hasAny = true; ChartRange.Year }
            "day" -> { hasAny = true; ChartRange.Day }
            else -> null
        }

        val rawFrom = sanitizeZoneId(params["from"])
        val rawTo = sanitizeZoneId(params["to"])
        val rawArea = sanitizeZoneId(params["area"])
        val fromId: String?
        val toId: String?
        val areaId: String?
        if (rawFrom != null && rawTo != null && rawFrom != rawTo) {
            fromId = rawFrom
            toId = rawTo
            areaId = null
            hasAny = true
        } else if (rawArea != null) {
            fromId = null
            toId = null
            areaId = rawArea
            hasAny = true
        } else {
            fromId = null
            toId = null
            areaId = null
        }

        val style = parseStyle(params["style"])?.also { hasAny = true }
        val is3d = when (params["3d"]?.lowercase()) {
            "1", "true" -> { hasAny = true; true }
            "0", "false" -> { hasAny = true; false }
            else -> null
        }

        if (!hasAny) return null
        return ParsedDeepLink(
            view = view,
            date = date,
            hour = time?.first,
            minute = time?.second,
            chartRange = range,
            areaId = areaId,
            fromId = fromId,
            toId = toId,
            mapStyle = style,
            is3d = is3d,
            camera = camera,
            bearing = bearing,
        )
    }

    fun buildShareUrl(
        state: BolognaUiState,
        lat: Double = state.liveCamera.lat,
        lon: Double = state.liveCamera.lon,
        zoom: Double = state.liveCamera.zoom,
        bearing: Double = state.liveBearing,
    ): String {
        val latStr = formatFixed(clampLat(lat), 4)
        val lonStr = formatFixed(clampLon(lon), 4)
        val zoomStr = formatTrimmedFixed(clampZoom(zoom), 2)
        val path = "/@$latStr,$lonStr,${zoomStr}z"

        val parts = ArrayList<String>(8)
        parts.add("view=${serializeView(state.view)}")
        if (state.date.length == 10) {
            parts.add("date=${state.date}")
        }
        parts.add("time=${GeoMath.pad2(state.hour.coerceIn(0, 23))}:${GeoMath.pad2(state.minute.coerceIn(0, 59))}")

        if (state.chartRange == ChartRange.Year) {
            parts.add("range=year")
        }

        val mov = state.selectedMovement
        val areaId = state.selectedAreaId
        if (mov != null) {
            parts.add("from=${mov.fromId}")
            parts.add("to=${mov.toId}")
        } else if (areaId != null) {
            parts.add("area=$areaId")
        }

        when (state.mapStyle) {
            MapStyleType.Satellite -> parts.add("style=satellite")
            MapStyleType.Terrain -> parts.add("style=terrain")
            MapStyleType.Default -> Unit
        }

        if (state.settings.is3d) {
            parts.add("3d=true")
        }

        val normB = normalizeBearing(bearing)
        if (abs(normB) > 1.5) {
            parts.add("b=${normB.roundToInt()}")
        }

        return "$CANONICAL_ORIGIN$path?${parts.joinToString("&")}"
    }

    fun buildShareTitle(state: BolognaUiState): String {
        val s = state.strings
        val viewLabel = s.viewName(state.view)
        val dateLabel = s.formatDisplayDate(state.date)
        val timeLabel = GeoMath.formatTime(state.hour, state.minute, state.use24HourTime)

        val fromArea = state.selectedFromArea
        val toArea = state.selectedToArea
        if (fromArea != null && toArea != null) {
            return "${fromArea.zoneName} \u2192 ${toArea.zoneName} · $viewLabel ($dateLabel, $timeLabel)"
        }
        val area = state.selectedArea
        if (area != null) {
            return if (state.view == ViewType.Areas) {
                "${area.zoneName} · ${s.appTitle}"
            } else {
                "${area.zoneName} · $viewLabel ($dateLabel, $timeLabel)"
            }
        }
        if (state.view == ViewType.Areas) {
            return s.appTitle
        }
        return "${s.appTitle} · $viewLabel ($dateLabel, $timeLabel)"
    }

    /**
     * Build editorial snapshot card metadata shared identically by Android and iOS
     * (mirroring Web's `src/frontend/utils/snapshot.ts`).
     */
    fun buildSnapshotMeta(
        state: BolognaUiState,
        zoneNetFlow: ZoneNetFlow? = null,
        zoneTravelTime: ZoneTravelTime? = null,
    ): SnapshotMeta {
        val s = state.strings
        val viewLabel = s.viewName(state.view)
        val dateLabel = s.formatDisplayDate(state.date)
        val timeLabel = GeoMath.formatTimeAmPm(state.hour, state.minute, state.use24HourTime)
        val fullDateTime = "$dateLabel · $timeLabel"
        val url = buildShareUrl(state)
        val shareTitle = buildShareTitle(state)

        val nextDate = if (state.hour == 23 && state.interpolated && state.minute > 0) {
            GeoMath.calculateDate(state.date, 1)
        } else {
            null
        }

        val fromArea = state.selectedFromArea
        val toArea = state.selectedToArea
        val area = state.selectedArea

        val headline: String
        val kpiLine: String?
        val dateTimeLine: String

        if (fromArea != null && toArea != null) {
            headline = "${fromArea.zoneName} \u2192 ${toArea.zoneName}"
            val passVal = GeoMath.sampleHourlyValue(
                series = state.movementsByDate[state.date]?.get(fromArea.zoneId)?.get(toArea.zoneId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.movementsByDate[it]?.get(fromArea.zoneId)?.get(toArea.zoneId)?.firstOrNull() },
            )
            val medVal = GeoMath.sampleHourlyMedian(
                series = state.mediansByDate[state.date]?.get(fromArea.zoneId)?.get(toArea.zoneId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.mediansByDate[it]?.get(fromArea.zoneId)?.get(toArea.zoneId)?.firstOrNull() },
            )
            val pass = if (passVal.isFinite() && passVal > 0.0) passVal.roundToInt() else 0
            val med = if (medVal.isFinite() && medVal > 0.0) medVal.roundToInt() else 0
            kpiLine = when {
                pass > 0 && med > 0 -> "$pass ${s.passengers.lowercase()} · ${GeoMath.formatDurationSeconds(med.toDouble())}"
                pass > 0 -> "$pass ${s.passengers.lowercase()}"
                med > 0 -> GeoMath.formatDurationSeconds(med.toDouble())
                else -> null
            }
            dateTimeLine = fullDateTime
        } else if (area != null) {
            headline = area.zoneName
            val crowdVal = GeoMath.sampleHourlyValue(
                series = state.crowdingByDate[state.date]?.get(area.zoneId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.crowdingByDate[it]?.get(area.zoneId)?.firstOrNull() },
            )
            val attVal = GeoMath.sampleHourlyValue(
                series = state.attendanceByDate[state.date]?.get(area.zoneId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.attendanceByDate[it]?.get(area.zoneId)?.firstOrNull() },
            )
            val crowd = if (crowdVal.isFinite() && crowdVal > 0.0) crowdVal.roundToInt() else 0
            val att = if (attVal.isFinite() && attVal > 0.0) attVal.roundToInt() else 0

            kpiLine = when (state.view) {
                ViewType.Crowding -> when {
                    crowd > 0 && att > 0 -> "$crowd ${s.crowding.lowercase()} · $att ${s.attendance.lowercase()}"
                    crowd > 0 -> "$crowd ${s.crowding.lowercase()}"
                    else -> null
                }
                ViewType.Attendance -> when {
                    att > 0 && crowd > 0 -> "$att ${s.attendance.lowercase()} · $crowd ${s.crowding.lowercase()}"
                    att > 0 -> "$att ${s.attendance.lowercase()}"
                    else -> null
                }
                ViewType.Movements -> {
                    val nf = zoneNetFlow
                    if (nf != null && (nf.inflow + nf.outflow) > 0.0) {
                        val net = (nf.inflow - nf.outflow).roundToInt()
                        val netStr = if (net > 0) "+$net" else "$net"
                        "${s.netFlow} $netStr · ${nf.inflow.roundToInt()} ${s.inflow.lowercase()} / ${nf.outflow.roundToInt()} ${s.outflow.lowercase()}"
                    } else null
                }
                ViewType.Medians -> {
                    val tt = zoneTravelTime
                    if (tt != null && tt.hasData) {
                        val dur = GeoMath.formatDurationSeconds(tt.avgOverallSec)
                        val spd = if (tt.avgSpeedKmh > 0.0) {
                            if (tt.avgSpeedKmh < 10.0) {
                                val tenths = (tt.avgSpeedKmh * 10.0).roundToInt()
                                "${tenths / 10}.${tenths % 10} km/h"
                            } else {
                                "${tt.avgSpeedKmh.roundToInt()} km/h"
                            }
                        } else ""
                        if (spd.isNotEmpty()) "${s.avgTrip} $dur · $spd" else "${s.avgTrip} $dur"
                    } else null
                }
                ViewType.Areas -> when {
                    crowd > 0 && att > 0 -> "$crowd ${s.crowding.lowercase()} · $att ${s.attendance.lowercase()}"
                    crowd > 0 -> "$crowd ${s.crowding.lowercase()}"
                    att > 0 -> "$att ${s.attendance.lowercase()}"
                    else -> null
                }
            }
            dateTimeLine = if (state.view == ViewType.Areas) "Bologna" else fullDateTime
        } else {
            if (state.view == ViewType.Areas) {
                headline = "Bologna"
                kpiLine = if (state.areas.isNotEmpty()) "${state.areas.size} ${s.viewAreas.lowercase()}" else null
                dateTimeLine = ""
            } else {
                headline = fullDateTime
                kpiLine = null
                dateTimeLine = "Bologna"
            }
        }

        val weather = if (state.view == ViewType.Areas) null else state.activeWeather
        return SnapshotMeta(
            url = url,
            shareTitle = shareTitle,
            viewLabel = viewLabel,
            headline = headline,
            kpiLine = kpiLine,
            dateTimeLine = dateTimeLine,
            weatherTemp = weather?.tempLabel,
            weatherCondition = weather?.conditionLabel,
            aqiValue = weather?.aqi ?: -1,
            aqiColorHex = weather?.aqiColorHex ?: 0L,
        )
    }
}
