package dev.valorous.bolognawifimap.shared.state

import dev.valorous.bolognawifimap.shared.i18n.AppStrings
import dev.valorous.bolognawifimap.shared.i18n.Strings
import dev.valorous.bolognawifimap.shared.math.ColorScale
import dev.valorous.bolognawifimap.shared.math.DeepLink
import dev.valorous.bolognawifimap.shared.math.DistanceResult
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.math.MapDataBuilder
import dev.valorous.bolognawifimap.shared.math.SharePayload
import dev.valorous.bolognawifimap.shared.math.SnapshotMeta
import dev.valorous.bolognawifimap.shared.math.StreetRouter
import dev.valorous.bolognawifimap.shared.model.ActiveMovementArc
import dev.valorous.bolognawifimap.shared.model.ActiveWeatherSample
import dev.valorous.bolognawifimap.shared.model.ActiveZonePulse
import dev.valorous.bolognawifimap.shared.model.AppLocale
import dev.valorous.bolognawifimap.shared.model.AppSettings
import dev.valorous.bolognawifimap.shared.model.Area
import dev.valorous.bolognawifimap.shared.model.AttendanceMap
import dev.valorous.bolognawifimap.shared.model.ChartRange
import dev.valorous.bolognawifimap.shared.model.CrowdingMap
import dev.valorous.bolognawifimap.shared.model.DailyWeatherDetail
import dev.valorous.bolognawifimap.shared.model.DataDisplayMode
import dev.valorous.bolognawifimap.shared.model.DateRangeMetadata
import dev.valorous.bolognawifimap.shared.model.DockSnackbar
import dev.valorous.bolognawifimap.shared.model.GuideTab
import dev.valorous.bolognawifimap.shared.model.HourlyWeatherEntry
import dev.valorous.bolognawifimap.shared.model.LegalTab
import dev.valorous.bolognawifimap.shared.model.MapStyleType
import dev.valorous.bolognawifimap.shared.model.MediansMap
import dev.valorous.bolognawifimap.shared.model.MovementPathMode
import dev.valorous.bolognawifimap.shared.model.MovementsMap
import dev.valorous.bolognawifimap.shared.model.NotableMoment
import dev.valorous.bolognawifimap.shared.model.NotableMoments
import dev.valorous.bolognawifimap.shared.model.PickerTab
import dev.valorous.bolognawifimap.shared.model.RouteSearchItem
import dev.valorous.bolognawifimap.shared.model.SavedMapCamera
import dev.valorous.bolognawifimap.shared.model.SelectedMovement
import dev.valorous.bolognawifimap.shared.model.SnackbarAction
import dev.valorous.bolognawifimap.shared.model.StreetRoutesBundle
import dev.valorous.bolognawifimap.shared.model.ThemeMode
import dev.valorous.bolognawifimap.shared.model.TimeScrubMode
import dev.valorous.bolognawifimap.shared.model.TopConnectionItem
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.model.WeatherAlert
import dev.valorous.bolognawifimap.shared.model.WeatherAlertKind
import dev.valorous.bolognawifimap.shared.model.WeatherAlertSeverity
import dev.valorous.bolognawifimap.shared.model.WeatherCategory
import dev.valorous.bolognawifimap.shared.model.WeekdayArcsPayload
import dev.valorous.bolognawifimap.shared.model.WeekdayZonesPayload
import dev.valorous.bolognawifimap.shared.model.YearlySlotMode
import dev.valorous.bolognawifimap.shared.model.YearlyStatsPayload
import dev.valorous.bolognawifimap.shared.model.YearlyWeatherPayload
import dev.valorous.bolognawifimap.shared.model.ZoneNetFlow
import dev.valorous.bolognawifimap.shared.model.ZoneSearchItem
import dev.valorous.bolognawifimap.shared.model.ZoneTravelTime
import dev.valorous.bolognawifimap.shared.network.BolognaApiClient
import dev.valorous.bolognawifimap.shared.platform.KeyValueStorage
import dev.valorous.bolognawifimap.shared.platform.PlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

data class YearlyCurvePoint(
    val epochMs: Long,
    val value: Double,
)

data class AreaPreviewRecap(
    val title: String,
    val badge: String,
    val detail: String,
    val accentHex: String? = null,
)

/** Discrete 24-hour typical-weekday baseline histogram for Daily detail charts. */
data class WeekdayChartBaseline(
    val label: String,
    val values: List<Double>,
    val scaleWithSecondary: Boolean = false,
    val scaleFloor: Double = 0.0,
)

data class BolognaUiState(
    val areas: List<Area> = emptyList(),
    val metadata: DateRangeMetadata? = null,
    val view: ViewType = ViewType.Areas,
    val mapStyle: MapStyleType = MapStyleType.Default,
    val date: String = "",
    val hour: Int = 12,
    val minute: Int = 0,
    val latestDate: String = "",
    val latestHour: Int = 12,
    val latestMinute: Int = 0,
    val chartRange: ChartRange = ChartRange.Day,
    val yearlySlotMode: YearlySlotMode = YearlySlotMode.Max,
    val yearlySlot: String = "max",
    val isPlaying: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val effectiveLocale: AppLocale = AppLocale.En,
    val strings: AppStrings = Strings.EN,
    val selectedAreaId: String? = null,
    val selectedMovement: SelectedMovement? = null,
    val crowdingByDate: Map<String, CrowdingMap> = emptyMap(),
    val attendanceByDate: Map<String, AttendanceMap> = emptyMap(),
    val movementsByDate: Map<String, MovementsMap> = emptyMap(),
    val mediansByDate: Map<String, MediansMap> = emptyMap(),
    val yearlyCache: Map<String, YearlyStatsPayload> = emptyMap(),
    val weatherByYear: Map<Int, YearlyWeatherPayload> = emptyMap(),
    val weekdayZoneProfiles: WeekdayZonesPayload? = null,
    val weekdayArcProfilesByDow: Map<Int, WeekdayArcsPayload> = emptyMap(),
    val streetRoutes: StreetRoutesBundle? = null,
    val areasGeoJson: String = MapDataBuilder.EMPTY_FEATURE_COLLECTION,
    val movementsGeoJson: String = MapDataBuilder.EMPTY_FEATURE_COLLECTION,
    val activePulses: List<ActiveZonePulse> = emptyList(),
    val activeArcs: List<ActiveMovementArc> = emptyList(),
    val timeMachineCurve: List<Double> = emptyList(),
    val hourlyActivity: List<Double> = emptyList(),
    val hourlyActivityPoints: List<YearlyCurvePoint> = emptyList(),
    val timeMachineWeekdayBaseline: List<List<Double>> = emptyList(),
    val yearlyActivityPoints: List<YearlyCurvePoint> = emptyList(),
    val isLoadingData: Boolean = false,
    val isLoadingYearly: Boolean = false,
    val fetchErrorDate: String? = null,
    val snackbar: DockSnackbar? = null,
    // Modals
    val showDateTimePicker: Boolean = false,
    val pickerInitialTab: PickerTab = PickerTab.Date,
    val pickerHourOnly: Boolean = false,
    val showSettings: Boolean = false,
    val showGuide: Boolean = false,
    val guideTab: GuideTab = GuideTab.Guide,
    val showOpenData: Boolean = false,
    val showWeatherModal: Boolean = false,
    val showShareModal: Boolean = false,
    val showZoneSearch: Boolean = false,
    val showLegal: Boolean = false,
    val legalTab: LegalTab = LegalTab.Privacy,
    val showLayerPicker: Boolean = false,
    val cameraRestoreToken: Int = 0,
    val cameraJumpToken: Int = 0,
    val initialCamera: SavedMapCamera = SavedMapCamera(),
    val deepLinkCamera: SavedMapCamera? = null,
    val deepLinkBearing: Double = 0.0,
    val liveCamera: SavedMapCamera = SavedMapCamera(),
    val liveBearing: Double = 0.0,
) {
    val interpolated: Boolean get() = settings.dataMode == DataDisplayMode.Interpolated
    val isContinuousTime: Boolean get() = interpolated && settings.timeScrubMode == TimeScrubMode.Continuous
    val use24HourTime: Boolean get() = settings.use24HourTime ?: PlatformContext.systemUses24HourClock()
    val selectedArea: Area? get() = selectedAreaId?.let { id -> areas.firstOrNull { it.zoneId == id } }
    val selectedFromArea: Area? get() = selectedMovement?.let { m -> areas.firstOrNull { it.zoneId == m.fromId } }
    val selectedToArea: Area? get() = selectedMovement?.let { m -> areas.firstOrNull { it.zoneId == m.toId } }
    val hasSelection: Boolean get() = selectedAreaId != null || selectedMovement != null
    val currentYear: Int get() = GeoMath.parseIsoDate(date)?.first ?: PlatformContext.currentUtcYear()
    val currentYearlyPayload: YearlyStatsPayload? get() = yearlyCache["$currentYear:$yearlySlot"]
    val minDate: String get() {
        val candidate = when (view) {
            ViewType.Movements, ViewType.Medians -> metadata?.movements?.minDate
            else -> metadata?.crowdingAttendance?.minDate
        }
        return if (candidate != null && candidate < "2021-01-01") candidate else "2021-01-01"
    }
    val maxDate: String get() {
        val candidates = listOfNotNull(
            latestDate.ifEmpty { null },
            metadata?.crowdingAttendance?.maxDate,
            metadata?.movements?.maxDate,
            date.ifEmpty { null },
        )
        return candidates.maxOrNull() ?: date
    }
    val isAtLatest: Boolean get() = date == latestDate && hour == latestHour && minute == latestMinute
    val hasReverseMovement: Boolean get() {
        val m = selectedMovement ?: return false
        val revPass = movementsByDate[date]?.get(m.toId)?.get(m.fromId)
        val revMed = mediansByDate[date]?.get(m.toId)?.get(m.fromId)
        return (revPass?.any { it > 0.0 } == true) || (revMed?.any { it > 0.0 } == true)
    }

    val activeDateDow: Int get() {
        val p = GeoMath.parseIsoDate(date) ?: return 0
        return GeoMath.dayOfWeekMonday0(p.first, p.second, p.third)
    }

    /** Active Bologna weather sample for `(date, hour, minute)` with smooth hourly interpolation. */
    val activeWeather: ActiveWeatherSample? get() {
        val dayData = weatherByYear[currentYear]?.days?.get(date) ?: return null
        if (dayData.t.size < 24 || dayData.p.size < 24 || dayData.w.size < 24) return null
        val h = hour.coerceIn(0, 23)
        val t0 = dayData.t[h]
        val p0 = dayData.p[h]
        val w0 = dayData.w[h]

        var actualTempC = t0
        var feelsRaw: Double? = dayData.f?.takeIf { it.size >= 24 }?.get(h)
        var humidRaw: Double? = dayData.h?.takeIf { it.size >= 24 }?.get(h)?.toDouble()
        var windRaw: Double? = dayData.s?.takeIf { it.size >= 24 }?.get(h)?.toDouble()
        var precipMm = p0
        var wmoCode = w0
        var aqiRaw: Double? = dayData.q?.takeIf { it.size >= 24 }?.get(h)?.toDouble()

        if (interpolated && minute > 0) {
            val frac = (minute / 60.0).coerceIn(0.0, 1.0)
            var t1 = t0
            var f1 = feelsRaw
            var h1 = humidRaw
            var s1 = windRaw
            var p1 = p0
            var w1 = w0
            var q1 = aqiRaw
            if (h < 23) {
                t1 = dayData.t[h + 1]
                p1 = dayData.p[h + 1]
                w1 = dayData.w[h + 1]
                dayData.f?.takeIf { it.size >= 24 }?.let { f1 = it[h + 1] }
                dayData.h?.takeIf { it.size >= 24 }?.let { h1 = it[h + 1].toDouble() }
                dayData.s?.takeIf { it.size >= 24 }?.let { s1 = it[h + 1].toDouble() }
                dayData.q?.takeIf { it.size >= 24 }?.let { q1 = it[h + 1].toDouble() }
            } else {
                val nextDate = GeoMath.calculateDate(date, 1)
                val nextYear = GeoMath.parseIsoDate(nextDate)?.first ?: currentYear
                val nextDay = weatherByYear[nextYear]?.days?.get(nextDate)
                if (nextDay != null && nextDay.t.isNotEmpty()) {
                    t1 = nextDay.t[0]
                    p1 = nextDay.p.firstOrNull() ?: p0
                    w1 = nextDay.w.firstOrNull() ?: w0
                    nextDay.f?.firstOrNull()?.let { f1 = it }
                    nextDay.h?.firstOrNull()?.let { h1 = it.toDouble() }
                    nextDay.s?.firstOrNull()?.let { s1 = it.toDouble() }
                    nextDay.q?.firstOrNull()?.let { q1 = it.toDouble() }
                }
            }
            actualTempC = t0 + (t1 - t0) * frac
            if (feelsRaw != null && f1 != null) feelsRaw = feelsRaw + (f1 - feelsRaw) * frac
            if (humidRaw != null && h1 != null) humidRaw = humidRaw + (h1 - humidRaw) * frac
            if (windRaw != null && s1 != null) windRaw = windRaw + (s1 - windRaw) * frac
            precipMm = maxOf(0.0, p0 + (p1 - p0) * frac)
            wmoCode = if (frac >= 0.5) w1 else w0
            if (aqiRaw != null && q1 != null) {
                aqiRaw = aqiRaw + (q1 - aqiRaw) * frac
            }
        }

        val isNight = h < 6 || h >= 20
        val category = when {
            wmoCode == 0 -> if (isNight) WeatherCategory.ClearNight else WeatherCategory.ClearDay
            wmoCode == 1 || wmoCode == 2 -> if (isNight) WeatherCategory.PartlyCloudyNight else WeatherCategory.PartlyCloudyDay
            wmoCode == 3 -> WeatherCategory.Cloudy
            wmoCode == 45 || wmoCode == 48 -> WeatherCategory.Fog
            wmoCode in 51..57 -> WeatherCategory.Drizzle
            wmoCode in 61..67 || wmoCode in 80..82 -> WeatherCategory.Rain
            wmoCode in 71..77 || wmoCode == 85 || wmoCode == 86 -> WeatherCategory.Snow
            wmoCode in 95..99 -> WeatherCategory.Storm
            else -> WeatherCategory.Cloudy
        }
        val feelsLikeC = feelsRaw?.takeIf { it.isFinite() }
        val isFeelsLike = settings.useFeelsLikeTemp && feelsLikeC != null
        val displayTempC = if (isFeelsLike) feelsLikeC else actualTempC
        val actualTempLabel = "${actualTempC.roundToInt()}°C"
        val feelsLikeLabel = feelsLikeC?.let { "${it.roundToInt()}°C" }
        val tempLabel = "${displayTempC.roundToInt()}°C"
        val humidityVal = humidRaw?.takeIf { it.isFinite() }?.roundToInt()?.coerceIn(0, 100) ?: -1
        val windVal = windRaw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: -1
        val precipTenths = (precipMm * 10.0).roundToInt()
        val precipLabel = if (precipMm >= 0.2) "${precipTenths / 10}.${precipTenths % 10} mm" else null
        val aqiVal = aqiRaw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: -1
        val aqiColorHex = when {
            aqiVal < 0 -> 0L
            aqiVal <= 20 -> 0x22C55EL
            aqiVal <= 40 -> 0x84CC16L
            aqiVal <= 60 -> 0xF59E0BL
            aqiVal <= 80 -> 0xF97316L
            aqiVal <= 100 -> 0xEF4444L
            else -> 0xA855F7L
        }

        return ActiveWeatherSample(
            tempC = displayTempC,
            actualTempC = actualTempC,
            feelsLikeC = feelsLikeC,
            isFeelsLike = isFeelsLike,
            humidity = humidityVal,
            windSpeedKmh = windVal,
            precipMm = precipMm,
            wmoCode = wmoCode,
            category = category,
            conditionLabel = strings.weatherLabel(category),
            tempLabel = tempLabel,
            actualTempLabel = actualTempLabel,
            feelsLikeLabel = feelsLikeLabel,
            precipLabel = precipLabel,
            aqi = aqiVal,
            aqiLabel = if (aqiVal >= 0) strings.formatAqiLabel(aqiVal) else null,
            aqiColorHex = aqiColorHex,
        )
    }

    /** Daily total precipitation (mm) aligned with a yearly chart's `dates` list (empty if no notable rain). */
    fun yearlyDailyPrecipTotals(dates: List<String>): List<Double> {
        val weather = weatherByYear[currentYear] ?: return emptyList()
        if (dates.isEmpty()) return emptyList()
        var hasRain = false
        val out = dates.map { d ->
            val sum = weather.days[d]?.p?.sum() ?: 0.0
            if (sum >= 5.0) hasRain = true
            sum
        }
        return if (hasRain) out else emptyList()
    }

    /** Full 24-hour weather & AQI breakdown for the active date (powers WeatherModal). */
    fun activeWeatherDetail(): DailyWeatherDetail? {
        val active = activeWeather ?: return null
        val dayData = weatherByYear[currentYear]?.days?.get(date) ?: return null
        if (dayData.t.size < 24 || dayData.p.size < 24 || dayData.w.size < 24) return null

        val hasFeelsLike = dayData.f != null && dayData.f.size >= 24
        val tempSeries = if (settings.useFeelsLikeTemp && hasFeelsLike) dayData.f else dayData.t

        var minT = Double.POSITIVE_INFINITY
        var maxT = Double.NEGATIVE_INFINITY
        var totalP = 0.0
        var hasAqi = false

        val hours = List(24) { hr ->
            val tVal = tempSeries[hr]
            val pVal = maxOf(0.0, dayData.p[hr])
            val wVal = dayData.w[hr]
            if (tVal < minT) minT = tVal
            if (tVal > maxT) maxT = tVal
            totalP += pVal

            val isNight = hr < 6 || hr >= 20
            val cat = when {
                wVal == 0 -> if (isNight) WeatherCategory.ClearNight else WeatherCategory.ClearDay
                wVal == 1 || wVal == 2 -> if (isNight) WeatherCategory.PartlyCloudyNight else WeatherCategory.PartlyCloudyDay
                wVal == 3 -> WeatherCategory.Cloudy
                wVal == 45 || wVal == 48 -> WeatherCategory.Fog
                wVal in 51..57 -> WeatherCategory.Drizzle
                wVal in 61..67 || wVal in 80..82 -> WeatherCategory.Rain
                wVal in 71..77 || wVal == 85 || wVal == 86 -> WeatherCategory.Snow
                wVal in 95..99 -> WeatherCategory.Storm
                else -> WeatherCategory.Cloudy
            }
            val qVal = dayData.q?.takeIf { it.size >= 24 }?.get(hr)?.coerceAtLeast(0) ?: -1
            if (qVal >= 0) hasAqi = true
            val qColor = when {
                qVal < 0 -> 0L
                qVal <= 20 -> 0x22C55EL
                qVal <= 40 -> 0x84CC16L
                qVal <= 60 -> 0xF59E0BL
                qVal <= 80 -> 0xF97316L
                qVal <= 100 -> 0xEF4444L
                else -> 0xA855F7L
            }
            val pTenths = (pVal * 10.0).roundToInt()
            HourlyWeatherEntry(
                hour = hr,
                tempC = tVal,
                tempLabel = "${tVal.roundToInt()}°",
                precipMm = pVal,
                precipLabel = if (pVal >= 0.2) "${pTenths / 10}.${pTenths % 10} mm" else null,
                category = cat,
                conditionLabel = strings.weatherLabel(cat),
                aqi = qVal,
                aqiColorHex = qColor,
            )
        }

        return DailyWeatherDetail(
            date = date,
            active = active,
            minTempC = if (minT.isFinite()) minT else active.tempC,
            maxTempC = if (maxT.isFinite()) maxT else active.tempC,
            totalPrecipMm = totalP,
            hasFeelsLike = hasFeelsLike,
            hasAqi = hasAqi,
            aqiRatingLabel = if (active.aqi >= 0) strings.aqiRating(active.aqi) else null,
            alerts = deriveWeatherAlerts(active, totalP),
            hours = hours,
        )
    }

    private fun deriveWeatherAlerts(
        active: ActiveWeatherSample,
        dayPrecipMm: Double,
    ): List<WeatherAlert> {
        val alerts = mutableListOf<WeatherAlert>()
        fun fmtTenths(v: Double): String {
            val t = (v * 10.0).roundToInt()
            return "${t / 10}.${t % 10}"
        }
        fun push(kind: WeatherAlertKind, severity: WeatherAlertSeverity) {
            val desc = when (kind) {
                WeatherAlertKind.Heat, WeatherAlertKind.Cold -> {
                    val fl = active.feelsLikeLabel
                    if (fl != null) "${active.actualTempLabel} · ${strings.weatherFeelsLike} $fl"
                    else active.actualTempLabel
                }
                WeatherAlertKind.Rain -> {
                    val parts = mutableListOf<String>()
                    if (active.precipMm >= 0.5) parts += "${fmtTenths(active.precipMm)} mm/h"
                    if (dayPrecipMm >= 0.5) parts += "${strings.weatherDayTotal} ${fmtTenths(dayPrecipMm)} mm"
                    parts.joinToString(" · ")
                }
                WeatherAlertKind.Storm -> {
                    val parts = mutableListOf<String>()
                    if (active.precipMm >= 0.5) parts += "${fmtTenths(active.precipMm)} mm/h"
                    if (active.windSpeedKmh >= 15) parts += "${strings.weatherWind} ${active.windSpeedKmh} km/h"
                    if (parts.isNotEmpty()) parts.joinToString(" · ") else strings.weatherStorm
                }
                WeatherAlertKind.Snow -> {
                    val parts = mutableListOf<String>()
                    if (active.precipMm >= 0.2) parts += "${fmtTenths(active.precipMm)} mm/h"
                    if (dayPrecipMm >= 0.5) parts += "${strings.weatherDayTotal} ${fmtTenths(dayPrecipMm)} mm"
                    if (parts.isNotEmpty()) parts.joinToString(" · ") else active.actualTempLabel
                }
                WeatherAlertKind.Wind -> "${strings.weatherWind} ${active.windSpeedKmh} km/h"
                WeatherAlertKind.Aqi -> "AQI ${active.aqi} · ${strings.aqiRating(active.aqi)}"
            }
            alerts += WeatherAlert(
                kind = kind,
                severity = severity,
                title = strings.weatherAlertTitle(kind),
                severityLabel = strings.weatherAlertSeverityLabel(severity),
                detailText = desc,
            )
        }

        val t = active.actualTempC
        val f = active.feelsLikeC
        val p = active.precipMm
        val w = active.wmoCode
        val s = active.windSpeedKmh
        val q = active.aqi

        // 1. Heat (35°C actual or 37°C feels like = Severe Heatwave; 38°C / 41°C = Extreme)
        when {
            t >= 38.0 || (f != null && f >= 41.0) -> push(WeatherAlertKind.Heat, WeatherAlertSeverity.Extreme)
            t >= 35.0 || (f != null && f >= 37.0) -> push(WeatherAlertKind.Heat, WeatherAlertSeverity.Severe)
            t >= 32.0 || (f != null && f >= 34.0) -> push(WeatherAlertKind.Heat, WeatherAlertSeverity.Moderate)
        }

        // 2. Cold / Freeze
        when {
            t <= -5.0 || (f != null && f <= -9.0) -> push(WeatherAlertKind.Cold, WeatherAlertSeverity.Extreme)
            t <= -3.0 || (f != null && f <= -7.0) -> push(WeatherAlertKind.Cold, WeatherAlertSeverity.Severe)
            t <= 0.0 || (f != null && f <= -3.0) -> push(WeatherAlertKind.Cold, WeatherAlertSeverity.Moderate)
        }

        // 3. Thunderstorm (WMO 95 / 96 / 99)
        when {
            w == 99 || (w == 96 && p >= 15.0) -> push(WeatherAlertKind.Storm, WeatherAlertSeverity.Extreme)
            w == 96 || (w == 95 && (p >= 9.0 || s >= 30)) -> push(WeatherAlertKind.Storm, WeatherAlertSeverity.Severe)
            w == 95 -> push(WeatherAlertKind.Storm, WeatherAlertSeverity.Moderate)
        }

        // 4. Heavy Rain / Flood risk (ERA5 hourly rate & daily accumulation)
        when {
            p >= 15.0 || dayPrecipMm >= 55.0 -> push(WeatherAlertKind.Rain, WeatherAlertSeverity.Extreme)
            p >= 9.0 || dayPrecipMm >= 45.0 -> push(WeatherAlertKind.Rain, WeatherAlertSeverity.Severe)
            p >= 4.0 || dayPrecipMm >= 25.0 -> push(WeatherAlertKind.Rain, WeatherAlertSeverity.Moderate)
        }

        // 5. Snowfall
        when {
            (w == 75 || w == 86) && dayPrecipMm >= 15.0 -> push(WeatherAlertKind.Snow, WeatherAlertSeverity.Extreme)
            w == 75 || w == 86 -> push(WeatherAlertKind.Snow, WeatherAlertSeverity.Severe)
            w == 71 || w == 73 || w == 77 || w == 85 -> push(WeatherAlertKind.Snow, WeatherAlertSeverity.Moderate)
        }

        // 6. Strong Wind (ERA5 10m hourly mean speed)
        if (s >= 0) {
            when {
                s >= 42 -> push(WeatherAlertKind.Wind, WeatherAlertSeverity.Extreme)
                s >= 36 -> push(WeatherAlertKind.Wind, WeatherAlertSeverity.Severe)
                s >= 28 -> push(WeatherAlertKind.Wind, WeatherAlertSeverity.Moderate)
            }
        }

        // 7. Air Quality (EEA European AQI scale)
        if (q >= 0) {
            when {
                q > 100 -> push(WeatherAlertKind.Aqi, WeatherAlertSeverity.Extreme)
                q > 80 -> push(WeatherAlertKind.Aqi, WeatherAlertSeverity.Severe)
                q > 60 -> push(WeatherAlertKind.Aqi, WeatherAlertSeverity.Moderate)
            }
        }

        return alerts.sortedByDescending {
            when (it.severity) {
                WeatherAlertSeverity.Extreme -> 3
                WeatherAlertSeverity.Severe -> 2
                WeatherAlertSeverity.Moderate -> 1
            }
        }
    }

    /**
     * Resolve the 24-element discrete hourly typical-weekday histogram for the currently
     * selected Area or Movement arc and active metric view (Daily chart only).
     */
    fun activeWeekdayBaseline(): WeekdayChartBaseline? {
        val dow = activeDateDow
        val dayName = strings.weekdayAbbrev.getOrElse(dow) { "" }
        val label = strings.typicalWeekdayTemplate.replace("{day}", dayName)

        val mov = selectedMovement
        if (mov != null) {
            val arcPayload = weekdayArcProfilesByDow[dow] ?: return null
            val key = "${mov.fromId}|${mov.toId}"
            val ap = arcPayload.pairs[key] ?: return null
            val isMed = view == ViewType.Medians
            val vals = if (isMed) ap.m else ap.p
            if (vals.size != 24 || vals.none { it > 0.0 }) return null
            // Stable Y-axis ceiling across all loaded weekdays for this pair
            var weekPeak = vals.maxOrNull() ?: 0.0
            for (p in weekdayArcProfilesByDow.values) {
                val pair = p.pairs[key] ?: continue
                val m = (if (isMed) pair.m else pair.p).maxOrNull() ?: 0.0
                if (m > weekPeak) weekPeak = m
            }
            return WeekdayChartBaseline(
                label = label,
                values = vals,
                scaleWithSecondary = isMed,
                scaleFloor = weekPeak * 1.15,
            )
        }

        val zoneId = selectedAreaId ?: return null
        if (view == ViewType.Medians) return null
        val zp = weekdayZoneProfiles?.zones?.get(zoneId) ?: return null
        val vals = when (view) {
            ViewType.Attendance -> zp.a.getOrNull(dow)
            ViewType.Movements -> zp.f.getOrNull(dow)
            else -> zp.c.getOrNull(dow)
        } ?: return null
        if (vals.size != 24 || vals.none { it > 0.0 }) return null
        val weekPeak = when (view) {
            ViewType.Movements ->
                zp.f.maxOfOrNull { row -> row.maxOrNull() ?: 0.0 } ?: 0.0
            else -> maxOf(
                zp.c.maxOfOrNull { row -> row.maxOrNull() ?: 0.0 } ?: 0.0,
                zp.a.maxOfOrNull { row -> row.maxOrNull() ?: 0.0 } ?: 0.0,
            )
        }
        return WeekdayChartBaseline(
            label = label,
            values = vals,
            scaleWithSecondary = false,
            scaleFloor = weekPeak * 1.15,
        )
    }
}

/**
 * Shared KMP reactive state store driving both Android (Jetpack Compose) and iOS (SwiftUI).
 */
class BolognaMapStore(
    private val api: BolognaApiClient = BolognaApiClient(),
    private val storage: KeyValueStorage = PlatformContext.createKeyValueStorage(),
) {
    val router = StreetRouter()
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<BolognaUiState> = _state.asStateFlow()

    private var playJob: Job? = null
    private var attemptedZoneProfiles = false
    private val attemptedArcProfileDows = mutableSetOf<Int>()
    private val attemptedWeatherYears = mutableSetOf<Int>()

    // Non-clobbering deep-link session overrides (never overwrite saved user defaults unless changed manually)
    private var persistedStyleSnapshot: MapStyleType = _state.value.settings.mapStyle
    private var persisted3dSnapshot: Boolean = _state.value.settings.is3d
    private var deepLinkOverridesStyle = false
    private var deepLinkOverrides3d = false
    private var deepLinkOverridesCamera = false
    private var hasDeepLinkDate = false
    private var pendingDeepLinkAreaId: String? = null
    private var pendingDeepLinkMovement: SelectedMovement? = null
    private var started = false

    private fun initialState(): BolognaUiState {
        val savedSettings = storage.getString(SETTINGS_KEY)?.let {
            runCatching { json.decodeFromString(AppSettings.serializer(), it) }.getOrNull()
        } ?: AppSettings()
        val savedCamera = storage.getString(CAMERA_KEY)?.let { raw ->
            runCatching { json.decodeFromString(SavedMapCamera.serializer(), raw) }.getOrNull()
        }?.let { cam ->
            if (cam.lat.isFinite() && cam.lon.isFinite() && cam.zoom.isFinite()) {
                SavedMapCamera(
                    lat = cam.lat.coerceIn(44.37, 44.63),
                    lon = cam.lon.coerceIn(11.13, 11.57),
                    zoom = cam.zoom.coerceIn(10.5, 19.0),
                )
            } else null
        } ?: SavedMapCamera(GeoMath.BOLOGNA_LAT, GeoMath.BOLOGNA_LON, GeoMath.DEFAULT_ZOOM)
        val seenGuide = storage.getString(SEEN_GUIDE_KEY) == "1"
        val locale = savedSettings.locale ?: PlatformContext.systemLocale()
        val initialDate = computeLatestExpectedDate(ViewType.Areas)
        val (h, m) = PlatformContext.currentLocalHourMinute()
        val minute = if (savedSettings.dataMode == DataDisplayMode.Interpolated) m else 0

        return BolognaUiState(
            view = ViewType.Areas, // Always open fresh on Areas view
            mapStyle = savedSettings.mapStyle,
            date = initialDate,
            hour = h,
            minute = minute,
            latestDate = initialDate,
            latestHour = h,
            latestMinute = minute,
            settings = savedSettings,
            effectiveLocale = locale,
            strings = Strings.forLocale(locale),
            showGuide = !seenGuide,
            initialCamera = savedCamera,
            liveCamera = savedCamera,
        )
    }

    /** Start initial network + cache hydration. */
    fun start() {
        started = true
        scope.launch {
            _state.update { it.copy(isLoadingData = true) }
            val metaJob = launch {
                val meta = api.fetchMetadata()
                if (meta != null) {
                    val bootDate = computeLatestExpectedDate(ViewType.Areas)
                    _state.update { cur ->
                        val nextState = cur.copy(metadata = meta)
                        val resolvedLatest = latestDateForView(nextState)
                        // If no deep-link date was applied and user hasn't scrubbed away yet, align to actual published latest
                        val updatedDate = when {
                            hasDeepLinkDate -> if (cur.date > nextState.maxDate) nextState.maxDate else cur.date
                            cur.date == bootDate -> resolvedLatest
                            else -> cur.date
                        }
                        nextState.copy(date = updatedDate, latestDate = resolvedLatest)
                    }
                }
            }
            val routesJob = launch {
                val routes = api.fetchStreetRoutes()
                if (routes != null) {
                    _state.update { it.copy(streetRoutes = routes) }
                    rebuildMapData()
                }
            }
            val areas = api.fetchAreas()
            if (areas != null) {
                _state.update { it.copy(areas = areas) }
                resolvePendingDeepLinkSelection()
            }
            metaJob.join()
            val weatherJob = launch { ensureWeatherYearLoaded(_state.value.currentYear) }
            ensureCurrentDataLoaded()
            ensureWeekdayZoneProfilesLoaded()
            if (_state.value.selectedMovement != null) {
                ensureWeekdayArcProfilesLoaded(_state.value.activeDateDow)
            }
            if (_state.value.chartRange == ChartRange.Year) {
                ensureYearlyLoaded()
            }
            routesJob.join()
            weatherJob.join()
            _state.update { it.copy(isLoadingData = false) }
        }
    }

    /**
     * Parse and apply an incoming Bologna Wi-Fi Map URL (both cold launch and warm onNewIntent / onOpenURL)
     * without clobbering the user's persisted mapStyle, 3D, or home camera preferences.
     */
    fun applyDeepLink(rawUrl: String): Boolean {
        val parsed = DeepLink.parse(rawUrl, maxDate = _state.value.maxDate.ifEmpty { null }) ?: return false
        stopPlay()

        val cur = _state.value
        val nextView = parsed.view ?: if (parsed.fromId != null && parsed.toId != null) ViewType.Movements else cur.view
        val nextDate = parsed.date ?: cur.date
        if (parsed.date != null) hasDeepLinkDate = true

        val nextHour = parsed.hour ?: cur.hour
        val nextMinute = when {
            parsed.minute != null -> if (cur.isContinuousTime) parsed.minute else 0
            parsed.hour != null -> 0
            else -> cur.minute
        }
        val nextRange = parsed.chartRange ?: cur.chartRange
        val nextSlot = if (cur.yearlySlotMode == YearlySlotMode.Hour) GeoMath.pad2(nextHour) else "max"

        var nextSettings = cur.settings
        var nextStyle = cur.mapStyle
        if (parsed.mapStyle != null) {
            if (!deepLinkOverridesStyle) persistedStyleSnapshot = cur.settings.mapStyle
            deepLinkOverridesStyle = true
            nextStyle = parsed.mapStyle
            nextSettings = nextSettings.copy(mapStyle = parsed.mapStyle)
        }
        if (parsed.is3d != null) {
            if (!deepLinkOverrides3d) persisted3dSnapshot = cur.settings.is3d
            deepLinkOverrides3d = true
            nextSettings = nextSettings.copy(is3d = parsed.is3d)
        }

        val nextCam = parsed.camera
        val nextBearing = parsed.bearing ?: 0.0
        if (nextCam != null || parsed.bearing != null) {
            deepLinkOverridesCamera = true
        }

        pendingDeepLinkAreaId = parsed.areaId
        pendingDeepLinkMovement = if (parsed.fromId != null && parsed.toId != null) {
            SelectedMovement(parsed.fromId, parsed.toId)
        } else null

        _state.update { s ->
            val targetCam = nextCam ?: s.liveCamera
            s.copy(
                view = nextView,
                mapStyle = nextStyle,
                settings = nextSettings,
                date = nextDate,
                hour = nextHour,
                minute = nextMinute,
                chartRange = nextRange,
                yearlySlot = nextSlot,
                selectedAreaId = if (pendingDeepLinkAreaId == null && pendingDeepLinkMovement == null) null else s.selectedAreaId,
                selectedMovement = if (pendingDeepLinkAreaId == null && pendingDeepLinkMovement == null) null else s.selectedMovement,
                showGuide = false,
                showLayerPicker = false,
                initialCamera = nextCam ?: s.initialCamera,
                deepLinkCamera = if (nextCam != null || parsed.bearing != null) targetCam else s.deepLinkCamera,
                deepLinkBearing = if (nextCam != null || parsed.bearing != null) nextBearing else s.deepLinkBearing,
                liveCamera = targetCam,
                liveBearing = if (nextCam != null || parsed.bearing != null) nextBearing else s.liveBearing,
                cameraJumpToken = if (nextCam != null || parsed.bearing != null) s.cameraJumpToken + 1 else s.cameraJumpToken,
                fetchErrorDate = null,
            )
        }

        if (_state.value.areas.isNotEmpty()) {
            resolvePendingDeepLinkSelection()
        }

        rebuildMapData()

        if (started) {
            scope.launch {
                ensureCurrentDataLoaded()
                ensureWeatherYearLoaded(_state.value.currentYear)
                ensureWeekdayZoneProfilesLoaded()
                if (_state.value.selectedMovement != null) {
                    ensureWeekdayArcProfilesLoaded(_state.value.activeDateDow)
                }
                if (_state.value.chartRange == ChartRange.Year) {
                    ensureYearlyLoaded()
                }
            }
        }
        return true
    }

    private fun resolvePendingDeepLinkSelection() {
        val pendingMov = pendingDeepLinkMovement
        val pendingArea = pendingDeepLinkAreaId
        if (pendingMov == null && pendingArea == null) return
        val validIds = _state.value.areas.mapTo(HashSet()) { it.zoneId }
        pendingDeepLinkMovement = null
        pendingDeepLinkAreaId = null
        if (pendingMov != null && pendingMov.fromId in validIds && pendingMov.toId in validIds) {
            _state.update { cur ->
                val v = if (cur.view == ViewType.Areas || cur.view == ViewType.Movements || cur.view == ViewType.Medians) cur.view else ViewType.Movements
                cur.copy(view = v, selectedAreaId = null, selectedMovement = pendingMov)
            }
            rebuildMapData()
        } else if (pendingArea != null && pendingArea in validIds) {
            _state.update { cur ->
                cur.copy(selectedAreaId = pendingArea, selectedMovement = null)
            }
            rebuildMapData()
        }
    }

    /** Build canonical share URL + localized title for the current map/details state. */
    fun buildSharePayload(): SharePayload {
        val s = _state.value
        return SharePayload(
            url = DeepLink.buildShareUrl(s),
            title = DeepLink.buildShareTitle(s),
        )
    }

    /** Build editorial snapshot overlay metadata for the Share modal & native card renderer. */
    fun buildSnapshotMeta(): SnapshotMeta {
        val s = _state.value
        val netFlow = s.selectedAreaId?.let { id ->
            if (s.view == ViewType.Movements) zoneNetFlow(id) else null
        }
        val travelTime = s.selectedAreaId?.let { id ->
            if (s.view == ViewType.Medians) zoneTravelTime(id) else null
        }
        return DeepLink.buildSnapshotMeta(s, netFlow, travelTime)
    }

    /** Check whether a curated Bologna moment's date is currently loaded in D1 (or locally cached). */
    fun isMomentAvailable(moment: NotableMoment): Boolean {
        val s = _state.value
        if (NotableMoments.isAvailable(moment, s.metadata)) return true
        return when (moment.view) {
            ViewType.Movements, ViewType.Medians -> s.movementsByDate.containsKey(moment.date)
            else -> s.crowdingByDate.containsKey(moment.date) || s.attendanceByDate.containsKey(moment.date)
        }
    }

    /** Jump directly to a curated Notable Bologna Moment (view, date, hour) and close the date picker. */
    fun jumpToMoment(moment: NotableMoment) {
        if (!isMomentAvailable(moment)) return
        stopPlay()
        val s = _state.value
        val cleanHour = moment.hour.coerceIn(0, 23)
        val nextSlot = if (s.yearlySlotMode == YearlySlotMode.Hour) GeoMath.pad2(cleanHour) else "max"
        _state.update { cur ->
            cur.copy(
                view = moment.view,
                date = moment.date,
                hour = cleanHour,
                minute = 0,
                selectedAreaId = null,
                selectedMovement = null,
                yearlySlot = nextSlot,
                showDateTimePicker = false,
                fetchErrorDate = null,
            )
        }
        rebuildMapData()
        scope.launch {
            ensureCurrentDataLoaded()
            ensureWeatherYearLoaded(_state.value.currentYear)
            ensureWeekdayZoneProfilesLoaded()
            if (_state.value.chartRange == ChartRange.Year) {
                ensureYearlyLoaded()
            }
        }
    }

    /**
     * Step to a specific `(hour, minute)` on the active date during native MP4 timelapse export,
     * rebuilding GeoJSON synchronously without triggering network requests or persistence.
     */
    fun setTimelapseFrame(hour: Int, minute: Int): SnapshotMeta {
        stopPlay()
        val s = _state.value
        val cleanHour = hour.coerceIn(0, 23)
        val cleanMin = if (s.interpolated) minute.coerceIn(0, 59) else 0
        _state.update {
            it.copy(
                hour = cleanHour,
                minute = cleanMin,
            )
        }
        rebuildMapData()
        return buildSnapshotMeta()
    }

    /** Restore original `(hour, minute)` after timelapse export finishes or is cancelled. */
    fun restoreAfterTimelapse(hour: Int, minute: Int) {
        applyDateTime(_state.value.date, hour, minute)
    }

    /** Swift-friendly StateFlow observer returning a cancellation handle. */
    fun observe(onChange: (BolognaUiState) -> Unit): () -> Unit {
        val job = scope.launch {
            state.collect { onChange(it) }
        }
        return { job.cancel() }
    }

    fun dispose() {
        playJob?.cancel()
        scope.cancel()
    }

    fun computeLatestExpectedDate(view: ViewType = _state.value.view): String {
        val romeToday = PlatformContext.currentRomeIsoDate()
        // Covers BOTH 00:00..00:59/01:59 Rome time (when UTC is still 22..23 of prev day) AND 00:00..09:59 UTC
        val beforePublish = PlatformContext.currentUtcHour() < 10 || PlatformContext.currentRomeHour() < 10
        val lagDays = when (view) {
            ViewType.Areas, ViewType.Movements, ViewType.Medians -> if (beforePublish) -4 else -3
            else -> if (beforePublish) -3 else -2
        }
        return GeoMath.calculateDate(romeToday, lagDays)
    }

    private fun latestDateForView(s: BolognaUiState): String {
        val meta = s.metadata
        val maxDate = when (s.view) {
            ViewType.Areas -> {
                val cMax = meta?.crowdingAttendance?.maxDate
                val mMax = meta?.movements?.maxDate
                when {
                    cMax != null && mMax != null -> if (cMax <= mMax) cMax else mMax
                    else -> mMax ?: cMax
                }
            }
            ViewType.Movements, ViewType.Medians -> meta?.movements?.maxDate
            else -> meta?.crowdingAttendance?.maxDate
        }
        return maxDate ?: computeLatestExpectedDate(s.view)
    }

    fun latestDateForActiveView(): String = latestDateForView(_state.value)

    // --- User Actions ---

    fun setView(view: ViewType) {
        _state.update { cur ->
            val clearMovement = view == ViewType.Crowding || view == ViewType.Attendance
            cur.copy(
                view = view,
                selectedMovement = if (clearMovement) null else cur.selectedMovement,
            )
        }
        scope.launch {
            ensureCurrentDataLoaded()
            ensureWeekdayZoneProfilesLoaded()
            if (_state.value.chartRange == ChartRange.Year) {
                ensureYearlyLoaded()
            }
        }
    }

    fun setMapStyle(style: MapStyleType) {
        deepLinkOverridesStyle = false
        persistedStyleSnapshot = style
        updateSettings { it.copy(mapStyle = style) }
        _state.update { it.copy(mapStyle = style, showLayerPicker = false) }
    }

    /** Update live map camera (for deep-link sharing) and persist only when user-initiated. */
    fun updateLiveCamera(
        lat: Double,
        lon: Double,
        zoom: Double,
        bearing: Double = 0.0,
        persist: Boolean = true,
    ) {
        if (!lat.isFinite() || !lon.isFinite() || !zoom.isFinite()) return
        val clamped = SavedMapCamera(
            lat = ((lat.coerceIn(44.37, 44.63)) * 100_000.0).roundToInt() / 100_000.0,
            lon = ((lon.coerceIn(11.13, 11.57)) * 100_000.0).roundToInt() / 100_000.0,
            zoom = ((zoom.coerceIn(10.5, 19.0)) * 100.0).roundToInt() / 100.0,
        )
        val cleanBearing = if (bearing.isFinite()) bearing else 0.0
        _state.update { it.copy(liveCamera = clamped, liveBearing = cleanBearing) }
        if (persist && !deepLinkOverridesCamera) {
            runCatching {
                storage.putString(CAMERA_KEY, json.encodeToString(SavedMapCamera.serializer(), clamped))
            }
        }
    }

    /** Mark that the user manually moved the camera, clearing any deep-link camera persistence guard. */
    fun onUserCameraGesture() {
        deepLinkOverridesCamera = false
    }

    /** Persist the user's current map center & zoom so reopening resumes where they left off. */
    fun saveMapCamera(lat: Double, lon: Double, zoom: Double, bearing: Double = 0.0) {
        updateLiveCamera(lat, lon, zoom, bearing, persist = true)
    }

    fun toggleLayerPicker() {
        _state.update { it.copy(showLayerPicker = !it.showLayerPicker) }
    }

    fun closeLayerPicker() {
        _state.update { it.copy(showLayerPicker = false) }
    }

    fun setDateTime(date: String, hour: Int, minute: Int) {
        stopPlay()
        applyDateTime(date, hour, minute)
    }

    private fun applyDateTime(date: String, hour: Int, minute: Int) {
        val s = _state.value
        val cleanHour = hour.coerceIn(0, 23)
        val cleanMin = if (s.interpolated && s.settings.timeScrubMode == TimeScrubMode.Continuous) {
            minute.coerceIn(0, 59)
        } else 0

        val prevDate = s.date
        val prevYear = s.currentYear
        val prevHour = s.hour
        val nextSlot = if (s.yearlySlotMode == YearlySlotMode.Hour) GeoMath.pad2(cleanHour) else "max"
        _state.update {
            it.copy(
                date = date,
                hour = cleanHour,
                minute = cleanMin,
                yearlySlot = nextSlot,
                fetchErrorDate = null,
            )
        }
        rebuildMapData()

        if (date != prevDate || (cleanHour == 23 && cleanMin > 0 && s.interpolated) ||
            (s.chartRange == ChartRange.Year && (s.yearlySlotMode == YearlySlotMode.Hour && cleanHour != prevHour))
        ) {
            scope.launch {
                ensureCurrentDataLoaded()
                ensureWeatherYearLoaded(_state.value.currentYear)
                if (_state.value.selectedMovement != null) {
                    ensureWeekdayArcProfilesLoaded(_state.value.activeDateDow)
                }
                if (_state.value.chartRange == ChartRange.Year &&
                    (_state.value.currentYear != prevYear || nextSlot != s.yearlySlot)
                ) {
                    ensureYearlyLoaded()
                }
            }
        }
    }

    fun stepTimeByMinutes(deltaMinutes: Int) {
        val s = _state.value
        val currentMs = GeoMath.dateHourToEpochMs(s.date, s.hour, s.minute)
        val next = GeoMath.epochMsToDateHour(currentMs + deltaMinutes * 60_000L)
        setDateTime(next.date, next.hour, next.minute)
    }

    fun resetToLatestNow() {
        stopPlay()
        val latest = latestDateForActiveView()
        val (h, m) = PlatformContext.currentLocalHourMinute()
        val min = if (_state.value.isContinuousTime) m else 0
        _state.update { it.copy(latestDate = latest, latestHour = h, latestMinute = min) }
        setDateTime(latest, h, min)
    }

    fun setChartRange(range: ChartRange) {
        stopPlay()
        _state.update { it.copy(chartRange = range) }
        if (range == ChartRange.Year) {
            scope.launch { ensureYearlyLoaded() }
        } else {
            rebuildCurveAndSnackbar()
        }
    }

    fun setYearlySlot(slot: String) {
        val mode = if (slot == "max") YearlySlotMode.Max else YearlySlotMode.Hour
        _state.update { it.copy(yearlySlotMode = mode, yearlySlot = slot) }
        scope.launch { ensureYearlyLoaded() }
    }

    fun setYearlySlotMode(mode: YearlySlotMode) {
        val s = _state.value
        val slot = if (mode == YearlySlotMode.Max) "max" else GeoMath.pad2(s.hour)
        _state.update { it.copy(yearlySlotMode = mode, yearlySlot = slot) }
        scope.launch { ensureYearlyLoaded() }
    }

    fun togglePlay() {
        if (_state.value.isPlaying) {
            stopPlay()
        } else {
            startPlay()
        }
    }

    fun stopPlayback() = stopPlay()

    private fun stopPlay() {
        playJob?.cancel()
        playJob = null
        _state.update { it.copy(isPlaying = false) }
    }

    private fun startPlay() {
        playJob?.cancel()
        _state.update { it.copy(isPlaying = true) }
        playJob = scope.launch {
            while (true) {
                val s = _state.value
                val speed = s.settings.timelapseSpeed.coerceIn(0.5, 4.0)
                val maxD = s.maxDate
                if (s.chartRange == ChartRange.Year) {
                    delay((360.0 / speed).toLong().coerceAtLeast(60L))
                    val nextDate = GeoMath.calculateDate(s.date, 1)
                    val wrapped = if (nextDate > maxD) "${s.currentYear}-01-01" else nextDate
                    applyDateTime(wrapped, s.hour, s.minute)
                } else if (s.isContinuousTime) {
                    // Exact match to Web TimeMachine.vue: 1 simulated hour every 1.6s at 1x speed, 1-minute steps
                    delay((27.0 / speed).toLong().coerceAtLeast(16L))
                    val nextMs = GeoMath.dateHourToEpochMs(s.date, s.hour, s.minute) + 60_000L
                    val maxMs = GeoMath.dateHourToEpochMs(maxD, 23, 59)
                    if (nextMs > maxMs) {
                        applyDateTime(maxD, 0, 0)
                    } else {
                        val next = GeoMath.epochMsToDateHour(nextMs)
                        applyDateTime(next.date, next.hour, next.minute)
                    }
                } else {
                    // Exact match to Web discrete playback: 1 hour every 750ms at 1x speed
                    delay((750.0 / speed).toLong().coerceAtLeast(120L))
                    val nextMs = GeoMath.dateHourToEpochMs(s.date, s.hour, 0) + 3_600_000L
                    val maxMs = GeoMath.dateHourToEpochMs(maxD, 23, 0)
                    if (nextMs > maxMs) {
                        applyDateTime(maxD, 0, 0)
                    } else {
                        val next = GeoMath.epochMsToDateHour(nextMs)
                        applyDateTime(next.date, next.hour, 0)
                    }
                }
            }
        }
    }

    fun selectArea(zoneId: String) {
        _state.update {
            it.copy(
                selectedAreaId = zoneId,
                selectedMovement = null,
                showLayerPicker = false,
            )
        }
        rebuildMapData()
        scope.launch {
            ensureWeekdayZoneProfilesLoaded()
            if (_state.value.chartRange == ChartRange.Year) {
                ensureYearlyLoaded()
            }
        }
    }

    fun selectMovement(fromId: String, toId: String) {
        _state.update {
            val view = if (it.view == ViewType.Crowding || it.view == ViewType.Attendance) ViewType.Movements else it.view
            it.copy(
                view = view,
                selectedAreaId = null,
                selectedMovement = SelectedMovement(fromId, toId),
                showLayerPicker = false,
            )
        }
        scope.launch {
            ensureCurrentDataLoaded()
            ensureWeekdayArcProfilesLoaded(_state.value.activeDateDow)
            if (_state.value.chartRange == ChartRange.Year) {
                ensureYearlyLoaded()
            }
        }
    }

    fun swapSelectedMovement() {
        val m = _state.value.selectedMovement ?: return
        selectMovement(m.toId, m.fromId)
    }

    fun clearSelection(restoreCamera: Boolean = true) {
        _state.update {
            it.copy(
                selectedAreaId = null,
                selectedMovement = null,
                cameraRestoreToken = if (restoreCamera) it.cameraRestoreToken + 1 else it.cameraRestoreToken,
            )
        }
        rebuildMapData()
    }

    fun retryLoad() {
        _state.update { it.copy(fetchErrorDate = null, snackbar = null) }
        scope.launch { ensureCurrentDataLoaded(force = true) }
    }

    // --- Settings ---

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_state.value.settings)
        val locale = updated.locale ?: PlatformContext.systemLocale()
        val minute = if (updated.dataMode == DataDisplayMode.Raw || updated.timeScrubMode == TimeScrubMode.Discrete) {
            0
        } else {
            _state.value.minute
        }
        _state.update {
            it.copy(
                settings = updated,
                minute = minute,
                effectiveLocale = locale,
                strings = Strings.forLocale(locale),
            )
        }
        val toPersist = updated.copy(
            mapStyle = if (deepLinkOverridesStyle) persistedStyleSnapshot else updated.mapStyle,
            is3d = if (deepLinkOverrides3d) persisted3dSnapshot else updated.is3d,
        )
        runCatching {
            storage.putString(SETTINGS_KEY, json.encodeToString(AppSettings.serializer(), toPersist))
        }
        rebuildMapData()
    }

    fun toggle3d() {
        deepLinkOverrides3d = false
        val next3d = !_state.value.settings.is3d
        persisted3dSnapshot = next3d
        updateSettings { it.copy(is3d = next3d) }
    }
    fun setTheme(mode: ThemeMode) = updateSettings { it.copy(theme = mode) }
    fun setLocale(locale: AppLocale?) = updateSettings { it.copy(locale = locale) }
    fun setUse24HourTime(enabled: Boolean) = updateSettings { it.copy(use24HourTime = enabled) }
    fun setUseFeelsLikeTemp(enabled: Boolean) = updateSettings { it.copy(useFeelsLikeTemp = enabled) }
    fun setDataMode(mode: DataDisplayMode) = updateSettings { it.copy(dataMode = mode) }
    fun setTimeScrubMode(mode: TimeScrubMode) = updateSettings { it.copy(timeScrubMode = mode) }
    fun setMovementPathMode(mode: MovementPathMode) = updateSettings { it.copy(movementPathMode = mode) }
    fun setFullStreetWidth(enabled: Boolean) = updateSettings { it.copy(fullStreetWidth = enabled) }
    fun setShowPlaceLabels(enabled: Boolean) = updateSettings { it.copy(showPlaceLabels = enabled) }
    fun setAmbientAnimations(enabled: Boolean) = updateSettings { it.copy(ambientAnimations = enabled) }
    fun setTimelapseSpeed(speed: Double) = updateSettings { it.copy(timelapseSpeed = speed) }

    // --- Modals ---

    fun openDateTimePicker(initialTab: PickerTab = PickerTab.Date) {
        stopPlay()
        _state.update {
            it.copy(
                showDateTimePicker = true,
                pickerInitialTab = initialTab,
                pickerHourOnly = false,
                showLayerPicker = false,
            )
        }
    }
    fun openHourOnlyPicker() {
        stopPlay()
        _state.update {
            it.copy(
                showDateTimePicker = true,
                pickerInitialTab = PickerTab.Time,
                pickerHourOnly = true,
                showLayerPicker = false,
            )
        }
    }
    fun closeDateTimePicker() = _state.update { it.copy(showDateTimePicker = false, pickerHourOnly = false) }
    fun openSettings() = _state.update { it.copy(showSettings = true, showLayerPicker = false) }
    fun closeSettings() = _state.update { it.copy(showSettings = false) }
    fun openGuide(tab: GuideTab = GuideTab.Guide) = _state.update {
        it.copy(showGuide = true, guideTab = tab, showSettings = false, showLayerPicker = false)
    }
    fun setGuideTab(tab: GuideTab) = _state.update { it.copy(guideTab = tab) }
    fun closeGuide() {
        storage.putString(SEEN_GUIDE_KEY, "1")
        _state.update { it.copy(showGuide = false) }
    }
    fun openOpenData() = _state.update { it.copy(showOpenData = true, showLayerPicker = false) }
    fun closeOpenData() = _state.update { it.copy(showOpenData = false) }

    fun openWeatherModal() = _state.update { it.copy(showWeatherModal = true, showLayerPicker = false) }
    fun closeWeatherModal() = _state.update { it.copy(showWeatherModal = false) }
    fun openShareModal() = _state.update { it.copy(showShareModal = true, showLayerPicker = false) }
    fun closeShareModal() = _state.update { it.copy(showShareModal = false) }
    fun openZoneSearch() = _state.update { it.copy(showZoneSearch = true, showLayerPicker = false) }
    fun closeZoneSearch() = _state.update { it.copy(showZoneSearch = false) }
    fun selectAreaFromSearch(zoneId: String) {
        _state.update { it.copy(showZoneSearch = false) }
        selectArea(zoneId)
    }
    fun selectMovementFromSearch(fromId: String, toId: String) {
        _state.update { it.copy(showZoneSearch = false) }
        selectMovement(fromId, toId)
    }

    // --- Local Zone Search & Busiest Spots (0 API calls) ---

    fun allZoneSearchItems(): List<ZoneSearchItem> {
        val s = _state.value
        val nextDate = if (s.hour == 23 && s.interpolated && s.minute > 0) GeoMath.calculateDate(s.date, 1) else null

        val flowMap: Map<String, Pair<Double, Double>>? = if (s.view == ViewType.Movements) {
            val daily = s.movementsByDate[s.date]
            val nextDay = nextDate?.let { s.movementsByDate[it] }
            val inf = HashMap<String, Double>()
            val outf = HashMap<String, Double>()
            if (daily != null) {
                for ((fromId, dests) in daily) {
                    for ((toId, series) in dests) {
                        if (toId == fromId) continue
                        val v = GeoMath.sampleHourlyValue(
                            series, s.hour, s.minute, s.interpolated,
                            nextDay?.get(fromId)?.get(toId)?.firstOrNull(),
                        )
                        if (v.isFinite() && v > 0.0) {
                            outf[fromId] = (outf[fromId] ?: 0.0) + v
                            inf[toId] = (inf[toId] ?: 0.0) + v
                        }
                    }
                }
            }
            val keys = inf.keys + outf.keys
            keys.associateWith { id -> (inf[id] ?: 0.0) to (outf[id] ?: 0.0) }
        } else null

        val medMap: Map<String, Double>? = if (s.view == ViewType.Medians) {
            val dailyMed = s.mediansByDate[s.date]
            val dailyPass = s.movementsByDate[s.date]
            val nextDayMed = nextDate?.let { s.mediansByDate[it] }
            val nextDayPass = nextDate?.let { s.movementsByDate[it] }
            val wSum = HashMap<String, Double>()
            val wTot = HashMap<String, Double>()
            if (dailyMed != null) {
                for ((fromId, dests) in dailyMed) {
                    for ((toId, series) in dests) {
                        if (toId == fromId) continue
                        val med = GeoMath.sampleHourlyMedian(
                            series, s.hour, s.minute, s.interpolated,
                            nextDayMed?.get(fromId)?.get(toId)?.firstOrNull(),
                        )
                        if (!med.isFinite() || med <= 0.0) continue
                        val pass = GeoMath.sampleHourlyValue(
                            dailyPass?.get(fromId)?.get(toId), s.hour, s.minute, s.interpolated,
                            nextDayPass?.get(fromId)?.get(toId)?.firstOrNull(),
                        )
                        val w = if (pass.isFinite() && pass > 0.0) pass else 1.0
                        wSum[fromId] = (wSum[fromId] ?: 0.0) + med * w
                        wTot[fromId] = (wTot[fromId] ?: 0.0) + w
                        wSum[toId] = (wSum[toId] ?: 0.0) + med * w
                        wTot[toId] = (wTot[toId] ?: 0.0) + w
                    }
                }
            }
            wTot.entries.associate { (zId, wt) -> zId to (if (wt > 0.0) (wSum[zId] ?: 0.0) / wt else 0.0) }
        } else null

        return s.areas.map { area ->
            var value = 0.0
            var valueLabel = ""
            var secondaryLabel = ""

            if (s.view == ViewType.Movements && flowMap != null) {
                val pair = flowMap[area.zoneId]
                if (pair != null) {
                    val total = pair.first + pair.second
                    if (total > 0.0) {
                        value = total
                        valueLabel = "${total.roundToInt()}"
                        val net = (pair.first - pair.second).roundToInt()
                        secondaryLabel = if (net > 0) "+$net" else "$net"
                    }
                }
            } else if (s.view == ViewType.Medians && medMap != null) {
                val avgMed = medMap[area.zoneId] ?: 0.0
                if (avgMed > 0.0) {
                    value = avgMed
                    valueLabel = GeoMath.formatDurationSeconds(avgMed)
                }
            } else if (s.view == ViewType.Attendance) {
                val v = GeoMath.sampleHourlyValue(
                    s.attendanceByDate[s.date]?.get(area.zoneId),
                    s.hour, s.minute, s.interpolated,
                    nextDate?.let { s.attendanceByDate[it]?.get(area.zoneId)?.firstOrNull() },
                )
                if (v.isFinite() && v > 0.0) {
                    value = v
                    valueLabel = "${v.roundToInt()}"
                }
            } else {
                val v = GeoMath.sampleHourlyValue(
                    s.crowdingByDate[s.date]?.get(area.zoneId),
                    s.hour, s.minute, s.interpolated,
                    nextDate?.let { s.crowdingByDate[it]?.get(area.zoneId)?.firstOrNull() },
                )
                if (v.isFinite() && v > 0.0) {
                    value = v
                    valueLabel = "${v.roundToInt()}"
                }
            }

            ZoneSearchItem(
                zoneId = area.zoneId,
                zoneName = area.zoneName,
                value = value,
                valueLabel = valueLabel,
                secondaryLabel = secondaryLabel,
                ratio = 0.0,
            )
        }.sortedBy { it.zoneName.lowercase() }
    }

    fun busiestZonesAtActiveTime(limit: Int = 5): List<ZoneSearchItem> {
        val ranked = allZoneSearchItems()
            .filter { it.value > 0.0 }
            .sortedWith(compareByDescending<ZoneSearchItem> { it.value }.thenBy { it.zoneName.lowercase() })
            .take(limit.coerceAtLeast(1))
        val peak = ranked.firstOrNull()?.value ?: return emptyList()
        if (peak <= 0.0) return emptyList()
        return ranked.map { item ->
            item.copy(ratio = (item.value / peak).coerceIn(0.06, 1.0))
        }
    }

    fun busiestRoutesAtActiveTime(limit: Int = 5): List<RouteSearchItem> {
        val s = _state.value
        if (s.view != ViewType.Movements && s.view != ViewType.Medians) return emptyList()

        val dailyPass = s.movementsByDate[s.date]
        val dailyMed = s.mediansByDate[s.date]
        val source = if (s.view == ViewType.Medians) (dailyMed ?: dailyPass) else dailyPass
        if (source == null) return emptyList()

        val nextDate = if (s.hour == 23 && s.interpolated && s.minute > 0) GeoMath.calculateDate(s.date, 1) else null
        val areaById = s.areas.associate { it.zoneId to it.zoneName }
        val passUnit = s.strings.passengers.lowercase()

        data class RawRoute(val fromId: String, val toId: String, val pass: Double, val med: Double)
        val candidates = ArrayList<RawRoute>()

        for ((fromId, dests) in source) {
            for ((toId, _) in dests) {
                if (toId == fromId) continue
                val passRaw = GeoMath.sampleHourlyValue(
                    dailyPass?.get(fromId)?.get(toId),
                    s.hour, s.minute, s.interpolated,
                    nextDate?.let { s.movementsByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
                )
                val medRaw = GeoMath.sampleHourlyMedian(
                    dailyMed?.get(fromId)?.get(toId),
                    s.hour, s.minute, s.interpolated,
                    nextDate?.let { s.mediansByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
                )
                val pass = if (passRaw.isFinite() && passRaw > 0.0) passRaw else 0.0
                val med = if (medRaw.isFinite() && medRaw > 0.0) medRaw else 0.0

                if (s.view == ViewType.Movements && pass >= 1.0) {
                    candidates.add(RawRoute(fromId, toId, pass, med))
                } else if (s.view == ViewType.Medians && med > 0.0) {
                    candidates.add(RawRoute(fromId, toId, pass, med))
                }
            }
        }
        if (candidates.isEmpty()) return emptyList()

        val pool = if (s.view == ViewType.Medians) {
            val active = candidates.filter { it.pass >= 5.0 }
            if (active.size >= 3) active else candidates
        } else {
            candidates
        }

        val sorted = pool
            .sortedByDescending { if (s.view == ViewType.Medians) it.med else it.pass }
            .take(limit.coerceAtLeast(1))
        val peak = sorted.firstOrNull()?.let { if (s.view == ViewType.Medians) it.med else it.pass } ?: return emptyList()
        if (peak <= 0.0) return emptyList()

        return sorted.map { c ->
            val v = if (s.view == ViewType.Medians) c.med else c.pass
            val primaryLabel = if (s.view == ViewType.Medians) {
                GeoMath.formatDurationSeconds(c.med)
            } else {
                "${c.pass.roundToInt()}"
            }
            val secondaryLabel = if (s.view == ViewType.Medians) {
                if (c.pass >= 1.0) "${c.pass.roundToInt()} $passUnit" else ""
            } else {
                if (c.med > 0.0) GeoMath.formatDurationSeconds(c.med) else ""
            }
            RouteSearchItem(
                fromId = c.fromId,
                toId = c.toId,
                fromName = areaById[c.fromId] ?: c.fromId,
                toName = areaById[c.toId] ?: c.toId,
                value = v,
                primaryLabel = primaryLabel,
                secondaryLabel = secondaryLabel,
                ratio = (v / peak).coerceIn(0.08, 1.0),
            )
        }
    }

    fun searchZones(query: String): List<ZoneSearchItem> {
        val all = allZoneSearchItems()
        val normQuery = foldSearchText(query)
        if (normQuery.isEmpty()) return all
        val tokens = normQuery.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return all

        return all.mapNotNull { item ->
            val nameNorm = foldSearchText(item.zoneName)
            val idNorm = item.zoneId.lowercase()
            if (!tokens.all { tok -> nameNorm.contains(tok) || idNorm == tok }) return@mapNotNull null
            val rank = when {
                nameNorm.startsWith(normQuery) -> 0
                nameNorm.contains(" $normQuery") ||
                    tokens.all { tok -> nameNorm.startsWith(tok) || nameNorm.contains(" $tok") } -> 1
                else -> 2
            }
            rank to item
        }
            .sortedWith(compareBy<Pair<Int, ZoneSearchItem>> { it.first }.thenBy { it.second.zoneName.lowercase() })
            .map { it.second }
    }

    private fun foldSearchText(raw: String): String {
        val sb = StringBuilder(raw.length)
        var lastSpace = true
        for (ch in raw.lowercase()) {
            val mapped = when (ch) {
                'à', 'á', 'â', 'ä', 'ã' -> 'a'
                'è', 'é', 'ê', 'ë' -> 'e'
                'ì', 'í', 'î', 'ï' -> 'i'
                'ò', 'ó', 'ô', 'ö', 'õ' -> 'o'
                'ù', 'ú', 'û', 'ü' -> 'u'
                'ç' -> 'c'
                'ñ' -> 'n'
                else -> ch
            }
            if (mapped.isWhitespace()) {
                if (!lastSpace) {
                    sb.append(' ')
                    lastSpace = true
                }
            } else {
                sb.append(mapped)
                lastSpace = false
            }
        }
        return sb.toString().trim()
    }
    fun openLegal(tab: LegalTab = LegalTab.Privacy) = _state.update {
        it.copy(showLegal = true, legalTab = tab, showGuide = false)
    }
    fun setLegalTab(tab: LegalTab) = _state.update { it.copy(legalTab = tab) }
    fun closeLegal() = _state.update { it.copy(showLegal = false) }

    // --- Derived Metrics for Details Sheet ---

    fun zoneNetFlow(zoneId: String): ZoneNetFlow {
        val s = _state.value
        val daily = s.movementsByDate[s.date] ?: return ZoneNetFlow(0.0, 0.0)
        val nextDate = if (s.hour == 23 && s.interpolated && s.minute > 0) GeoMath.calculateDate(s.date, 1) else null
        val nextDay = nextDate?.let { s.movementsByDate[it] }
        var inf = 0.0
        var outf = 0.0
        for ((fromId, dests) in daily) {
            if (fromId == zoneId) {
                for ((toId, series) in dests) {
                    if (toId == fromId) continue
                    val v = GeoMath.sampleHourlyValue(series, s.hour, s.minute, s.interpolated, nextDay?.get(fromId)?.get(toId)?.firstOrNull())
                    if (v.isFinite() && v > 0.0) outf += v
                }
            } else {
                val series = dests[zoneId] ?: continue
                val v = GeoMath.sampleHourlyValue(series, s.hour, s.minute, s.interpolated, nextDay?.get(fromId)?.get(zoneId)?.firstOrNull())
                if (v.isFinite() && v > 0.0) inf += v
            }
        }
        return ZoneNetFlow(inf, outf)
    }

    fun zoneHourlyFlow(zoneId: String): Pair<List<Double>, List<Double>> {
        val s = _state.value
        val daily = s.movementsByDate[s.date] ?: return List(24) { 0.0 } to List(24) { 0.0 }
        val inflow = DoubleArray(24)
        val outflow = DoubleArray(24)
        for ((fromId, dests) in daily) {
            if (fromId == zoneId) {
                for ((toId, series) in dests) {
                    if (toId == fromId) continue
                    for (h in 0 until minOf(24, series.size)) {
                        if (series[h] > 0.0) outflow[h] += series[h]
                    }
                }
            } else {
                val series = dests[zoneId] ?: continue
                for (h in 0 until minOf(24, series.size)) {
                    if (series[h] > 0.0) inflow[h] += series[h]
                }
            }
        }
        return inflow.toList() to outflow.toList()
    }

    fun zoneTravelTime(zoneId: String): ZoneTravelTime =
        computeZoneTravelTime(_state.value, zoneId)

    fun zoneHourlyTravelTime(zoneId: String): Pair<List<Double>, List<Double>> {
        val s = _state.value
        val dailyMed = s.mediansByDate[s.date] ?: return List(24) { 0.0 } to List(24) { 0.0 }
        val dailyPass = s.movementsByDate[s.date]
        val inSum = DoubleArray(24)
        val inW = DoubleArray(24)
        val outSum = DoubleArray(24)
        val outW = DoubleArray(24)

        for ((fromId, dests) in dailyMed) {
            if (fromId == zoneId) {
                for ((toId, medArr) in dests) {
                    if (toId == fromId) continue
                    val passArr = dailyPass?.get(fromId)?.get(toId)
                    for (h in 0 until minOf(24, medArr.size)) {
                        val m = medArr[h]
                        if (m <= 0.0) continue
                        val p = passArr?.getOrNull(h) ?: 0.0
                        val w = if (p > 0.0) p else 1.0
                        outSum[h] += m * w
                        outW[h] += w
                    }
                }
            } else {
                val medArr = dests[zoneId] ?: continue
                val passArr = dailyPass?.get(fromId)?.get(zoneId)
                for (h in 0 until minOf(24, medArr.size)) {
                    val m = medArr[h]
                    if (m <= 0.0) continue
                    val p = passArr?.getOrNull(h) ?: 0.0
                    val w = if (p > 0.0) p else 1.0
                    inSum[h] += m * w
                    inW[h] += w
                }
            }
        }
        val incoming = List(24) { h -> if (inW[h] > 0.0) inSum[h] / inW[h] else 0.0 }
        val outgoing = List(24) { h -> if (outW[h] > 0.0) outSum[h] / outW[h] else 0.0 }
        return incoming to outgoing
    }

    fun zoneYearlyTravelTime(zoneId: String): Pair<List<Double>, List<Double>> {
        val payload = _state.value.currentYearlyPayload ?: return emptyList<Double>() to emptyList()
        val pairs = payload.pairs ?: return emptyList<Double>() to emptyList()
        val n = payload.dates.size
        if (n == 0) return emptyList<Double>() to emptyList()
        val inSum = DoubleArray(n)
        val inW = DoubleArray(n)
        val outSum = DoubleArray(n)
        val outW = DoubleArray(n)

        for ((key, ps) in pairs) {
            val sep = key.indexOf('|')
            if (sep <= 0) continue
            val fromId = key.substring(0, sep)
            val toId = key.substring(sep + 1)
            if (fromId != zoneId && toId != zoneId) continue
            val len = minOf(n, ps.m.size)
            val isOut = fromId == zoneId
            for (i in 0 until len) {
                val m = ps.m[i]
                if (m <= 0.0) continue
                val p = ps.p.getOrNull(i) ?: 0.0
                val w = if (p > 0.0) p else 1.0
                if (isOut) {
                    outSum[i] += m * w
                    outW[i] += w
                } else {
                    inSum[i] += m * w
                    inW[i] += w
                }
            }
        }
        val incoming = List(n) { i -> if (inW[i] > 0.0) inSum[i] / inW[i] else 0.0 }
        val outgoing = List(n) { i -> if (outW[i] > 0.0) outSum[i] / outW[i] else 0.0 }
        return incoming to outgoing
    }

    fun topConnectionsForZone(zoneId: String, limit: Int = 8): List<TopConnectionItem> {
        val s = _state.value
        val dailyPass = s.movementsByDate[s.date]
        val dailyMed = s.mediansByDate[s.date]
        if (dailyPass == null && dailyMed == null) return emptyList()
        val nextDate = if (s.hour == 23 && s.interpolated && s.minute > 0) GeoMath.calculateDate(s.date, 1) else null
        val areaById = s.areas.associateBy { it.zoneId }
        val items = ArrayList<TopConnectionItem>()
        val isMedView = s.view == ViewType.Medians

        // Outgoing
        val outIds = LinkedHashSet<String>()
        dailyPass?.get(zoneId)?.keys?.let { outIds.addAll(it) }
        dailyMed?.get(zoneId)?.keys?.let { outIds.addAll(it) }
        for (toId in outIds) {
            if (toId == zoneId) continue
            val pass = GeoMath.sampleHourlyValue(
                dailyPass?.get(zoneId)?.get(toId), s.hour, s.minute, s.interpolated,
                nextDate?.let { s.movementsByDate[it]?.get(zoneId)?.get(toId)?.firstOrNull() },
            )
            val med = GeoMath.sampleHourlyMedian(
                dailyMed?.get(zoneId)?.get(toId), s.hour, s.minute, s.interpolated,
                nextDate?.let { s.mediansByDate[it]?.get(zoneId)?.get(toId)?.firstOrNull() },
            )
            val passInt = if (pass.isFinite() && pass >= 1.0) pass.roundToInt() else 0
            val medInt = if (med.isFinite() && med > 0.0) med.roundToInt() else 0
            if (if (isMedView) medInt > 0 else passInt >= 1) {
                items.add(
                    TopConnectionItem(
                        fromId = zoneId,
                        toId = toId,
                        zoneName = areaById[toId]?.zoneName ?: toId,
                        isOutgoing = true,
                        passengers = passInt,
                        medianSeconds = medInt,
                    )
                )
            }
        }
        // Incoming
        val inFromIds = LinkedHashSet<String>()
        dailyPass?.forEach { (fromId, dests) -> if (fromId != zoneId && dests.containsKey(zoneId)) inFromIds.add(fromId) }
        dailyMed?.forEach { (fromId, dests) -> if (fromId != zoneId && dests.containsKey(zoneId)) inFromIds.add(fromId) }
        for (fromId in inFromIds) {
            val pass = GeoMath.sampleHourlyValue(
                dailyPass?.get(fromId)?.get(zoneId), s.hour, s.minute, s.interpolated,
                nextDate?.let { s.movementsByDate[it]?.get(fromId)?.get(zoneId)?.firstOrNull() },
            )
            val med = GeoMath.sampleHourlyMedian(
                dailyMed?.get(fromId)?.get(zoneId), s.hour, s.minute, s.interpolated,
                nextDate?.let { s.mediansByDate[it]?.get(fromId)?.get(zoneId)?.firstOrNull() },
            )
            val passInt = if (pass.isFinite() && pass >= 1.0) pass.roundToInt() else 0
            val medInt = if (med.isFinite() && med > 0.0) med.roundToInt() else 0
            if (if (isMedView) medInt > 0 else passInt >= 1) {
                items.add(
                    TopConnectionItem(
                        fromId = fromId,
                        toId = zoneId,
                        zoneName = areaById[fromId]?.zoneName ?: fromId,
                        isOutgoing = false,
                        passengers = passInt,
                        medianSeconds = medInt,
                    )
                )
            }
        }
        return if (isMedView) {
            items.sortedWith(compareByDescending<TopConnectionItem> { it.medianSeconds }.thenByDescending { it.passengers }).take(limit)
        } else {
            items.sortedByDescending { it.passengers }.take(limit)
        }
    }

    fun selectedMovementDistance(): DistanceResult? {
        val s = _state.value
        val from = s.selectedFromArea ?: return null
        val to = s.selectedToArea ?: return null
        val useStreet = s.settings.movementPathMode != MovementPathMode.Arcs
        return router.getMovementDistanceMeters(
            fromId = from.zoneId,
            toId = to.zoneId,
            fromLat = from.latitude,
            fromLon = from.longitude,
            toLat = to.latitude,
            toLon = to.longitude,
            useStreetDistance = useStreet,
            bundle = s.streetRoutes,
        )
    }

    // --- Internal Hydration & GeoJSON Rebuild ---

    private suspend fun ensureCurrentDataLoaded(force: Boolean = false) {
        val s = _state.value
        val date = s.date
        val needMov = s.view == ViewType.Areas || s.view == ViewType.Movements || s.view == ViewType.Medians || s.selectedMovement != null || s.selectedAreaId != null
        val needCA = s.view == ViewType.Crowding || s.view == ViewType.Attendance || s.view == ViewType.Areas || s.selectedAreaId != null

        var failed = false
        _state.update { it.copy(isLoadingData = true) }

        coroutineScope {
            val caJob = if (needCA && (force || !s.crowdingByDate.containsKey(date))) {
                launch {
                    val res = api.fetchCrowdingAttendance(date)
                    if (res != null) {
                        _state.update {
                            it.copy(
                                crowdingByDate = it.crowdingByDate + (date to res.crowding),
                                attendanceByDate = it.attendanceByDate + (date to res.attendance),
                            )
                        }
                    } else {
                        failed = true
                    }
                }
            } else null

            val movJob = if (needMov && (force || !s.movementsByDate.containsKey(date))) {
                launch {
                    val res = api.fetchMovements(date)
                    if (res != null) {
                        _state.update {
                            it.copy(
                                movementsByDate = it.movementsByDate + (date to res.totPass),
                                mediansByDate = it.mediansByDate + (date to res.percentile50),
                            )
                        }
                    } else {
                        failed = true
                    }
                }
            } else null

            caJob?.join()
            movJob?.join()
        }

        // Prefetch next day's hour 00 for smooth 23:xx -> 00:00 interpolation
        val cur = _state.value
        if (cur.interpolated && cur.hour == 23 && cur.minute > 0) {
            val nextDate = GeoMath.calculateDate(date, 1)
            if (needCA && !cur.crowdingByDate.containsKey(nextDate)) {
                api.fetchCrowdingAttendance(nextDate)?.let { res ->
                    _state.update {
                        it.copy(
                            crowdingByDate = it.crowdingByDate + (nextDate to res.crowding),
                            attendanceByDate = it.attendanceByDate + (nextDate to res.attendance),
                        )
                    }
                }
            }
            if (needMov && !cur.movementsByDate.containsKey(nextDate)) {
                api.fetchMovements(nextDate)?.let { res ->
                    _state.update {
                        it.copy(
                            movementsByDate = it.movementsByDate + (nextDate to res.totPass),
                            mediansByDate = it.mediansByDate + (nextDate to res.percentile50),
                        )
                    }
                }
            }
        }

        _state.update {
            it.copy(
                isLoadingData = false,
                fetchErrorDate = if (failed) date else null,
            )
        }
        rebuildMapData()
    }

    private suspend fun ensureYearlyLoaded() {
        val s = _state.value
        val year = s.currentYear
        val slot = s.yearlySlot
        val key = "$year:$slot"
        if (s.yearlyCache.containsKey(key)) {
            rebuildCurveAndSnackbar()
            return
        }
        _state.update { it.copy(isLoadingYearly = true) }
        val payload = api.fetchYearlyStats(year, slot)
        _state.update {
            it.copy(
                isLoadingYearly = false,
                yearlyCache = if (payload != null) it.yearlyCache + (key to payload) else it.yearlyCache,
            )
        }
        rebuildCurveAndSnackbar()
    }

    private suspend fun ensureWeekdayZoneProfilesLoaded() {
        if (_state.value.weekdayZoneProfiles != null || attemptedZoneProfiles) return
        attemptedZoneProfiles = true
        val payload = api.fetchWeekdayZoneProfiles()
        if (payload != null) {
            _state.update { it.copy(weekdayZoneProfiles = payload) }
            rebuildCurveAndSnackbar()
        }
    }

    private suspend fun ensureWeekdayArcProfilesLoaded(dow: Int) {
        val cleanDow = dow.coerceIn(0, 6)
        if (_state.value.weekdayArcProfilesByDow.containsKey(cleanDow) || !attemptedArcProfileDows.add(cleanDow)) return
        val payload = api.fetchWeekdayArcProfiles(cleanDow)
        if (payload != null) {
            _state.update {
                it.copy(weekdayArcProfilesByDow = it.weekdayArcProfilesByDow + (cleanDow to payload))
            }
            rebuildCurveAndSnackbar()
        }
    }

    private suspend fun ensureWeatherYearLoaded(year: Int) {
        if (year < 2021) return
        if (_state.value.weatherByYear.containsKey(year) || !attemptedWeatherYears.add(year)) return
        val payload = api.fetchYearlyWeather(year)
        if (payload != null) {
            _state.update {
                it.copy(weatherByYear = it.weatherByYear + (year to payload))
            }
        }
    }

    private fun rebuildMapData() {
        val s = _state.value
        val areasBuild = MapDataBuilder.buildAreasGeoJson(
            areas = s.areas,
            view = s.view,
            date = s.date,
            hour = s.hour,
            minute = s.minute,
            interpolated = s.interpolated,
            crowdingByDate = s.crowdingByDate,
            attendanceByDate = s.attendanceByDate,
            movementsByDate = s.movementsByDate,
            mediansByDate = s.mediansByDate,
            selectedAreaId = s.selectedAreaId,
            selectedMovement = s.selectedMovement,
        )
        val movBuild = MapDataBuilder.buildMovementsGeoJson(
            areas = s.areas,
            view = s.view,
            date = s.date,
            hour = s.hour,
            minute = s.minute,
            interpolated = s.interpolated,
            movementsByDate = s.movementsByDate,
            mediansByDate = s.mediansByDate,
            selectedMovement = s.selectedMovement,
            pathMode = s.settings.movementPathMode,
            fullStreetWidth = s.settings.fullStreetWidth,
            streetRoutes = s.streetRoutes,
            router = router,
        )
        _state.update {
            it.copy(
                areasGeoJson = areasBuild.geoJson,
                activePulses = areasBuild.pulses,
                movementsGeoJson = movBuild.geoJson,
                activeArcs = movBuild.arcs,
            )
        }
        rebuildCurveAndSnackbar()
    }

    private fun rebuildCurveAndSnackbar() {
        val s = _state.value
        val (hourlyPts, weekdayBaseline) = computeHourlyRibbonData(s)
        val yearlyPts = computeYearlyActivityPoints(s)
        val curve = if (s.chartRange == ChartRange.Year) yearlyPts.map { it.value } else hourlyPts.map { it.value }
        val snack = computeSnackbar(s)
        val latestD = latestDateForActiveView()
        _state.update {
            it.copy(
                timeMachineCurve = curve,
                hourlyActivityPoints = hourlyPts,
                timeMachineWeekdayBaseline = weekdayBaseline,
                yearlyActivityPoints = yearlyPts,
                latestDate = latestD,
                snackbar = snack,
            )
        }
    }

    /**
     * Merge ALL cached years for the active yearlySlot (zero extra API calls!),
     * omitting empty/zero days so the Year TimeMachine ribbon flows continuously
     * across adjacent cached years and stays blank across uncached gaps.
     */
    private fun computeYearlyActivityPoints(s: BolognaUiState): List<YearlyCurvePoint> {
        val suffix = ":${s.yearlySlot}"
        val loadedYears = s.yearlyCache.keys
            .filter { it.endsWith(suffix) }
            .mapNotNull { it.removeSuffix(suffix).toIntOrNull() }
            .sorted()
        if (loadedYears.isEmpty()) return emptyList()

        val rawPoints = ArrayList<YearlyCurvePoint>(loadedYears.size * 365)
        var peak = 0.0

        for (yr in loadedYears) {
            val payload = s.yearlyCache["$yr$suffix"] ?: continue
            val series: List<Double>? = when {
                s.selectedMovement != null -> {
                    val pair = payload.pairs?.get("${s.selectedMovement.fromId}|${s.selectedMovement.toId}")
                    if (s.view == ViewType.Medians) pair?.m else pair?.p
                }
                s.selectedAreaId != null -> {
                    if (s.view == ViewType.Medians) {
                        val pairs = payload.pairs
                        val n = payload.dates.size
                        if (pairs != null && n > 0) {
                            val wSum = DoubleArray(n)
                            val wTot = DoubleArray(n)
                            for ((key, ps) in pairs) {
                                val sep = key.indexOf('|')
                                if (sep <= 0) continue
                                val fId = key.substring(0, sep)
                                val tId = key.substring(sep + 1)
                                if (fId != s.selectedAreaId && tId != s.selectedAreaId) continue
                                val len = minOf(n, ps.m.size)
                                for (i in 0 until len) {
                                    val m = ps.m[i]
                                    if (m <= 0.0) continue
                                    val p = ps.p.getOrNull(i) ?: 0.0
                                    val w = if (p > 0.0) p else 1.0
                                    wSum[i] += m * w
                                    wTot[i] += w
                                }
                            }
                            List(n) { i -> if (wTot[i] > 0.0) wSum[i] / wTot[i] else 0.0 }
                        } else null
                    } else {
                        val z = payload.zones[s.selectedAreaId]
                        when (s.view) {
                            ViewType.Areas -> z?.let { zs ->
                                val n = minOf(payload.dates.size, maxOf(zs.c.size, zs.a.size))
                                List(n) { i ->
                                    0.5 * ((zs.c.getOrNull(i) ?: 0.0) / dev.valorous.bolognawifimap.shared.math.MaxValues.CROWDING_AREA_REF) +
                                        0.5 * ((zs.a.getOrNull(i) ?: 0.0) / dev.valorous.bolognawifimap.shared.math.MaxValues.ATTENDANCE_AREA_REF)
                                }
                            }
                            ViewType.Crowding -> z?.c
                            ViewType.Attendance -> z?.a
                            ViewType.Movements -> z?.let { zs ->
                                zs.inflow.indices.map { i -> zs.inflow[i] + (zs.out.getOrNull(i) ?: 0.0) }
                            }
                            ViewType.Medians -> null
                        }
                    }
                }
                else -> when (s.view) {
                    ViewType.Areas -> {
                        val n = minOf(payload.dates.size, maxOf(payload.city.crowding.size, payload.city.attendance.size))
                        List(n) { i ->
                            0.5 * ((payload.city.crowding.getOrNull(i) ?: 0.0) / dev.valorous.bolognawifimap.shared.math.MaxValues.CROWDING_AREA_REF) +
                                0.5 * ((payload.city.attendance.getOrNull(i) ?: 0.0) / dev.valorous.bolognawifimap.shared.math.MaxValues.ATTENDANCE_AREA_REF)
                        }
                    }
                    ViewType.Crowding -> payload.city.crowding
                    ViewType.Attendance -> payload.city.attendance
                    ViewType.Movements -> payload.city.movements
                    ViewType.Medians -> {
                        val pairs = payload.pairs
                        val n = payload.dates.size
                        if (pairs != null && n > 0) {
                            val wSum = DoubleArray(n)
                            val wTot = DoubleArray(n)
                            for (ps in pairs.values) {
                                val len = minOf(n, ps.m.size)
                                for (i in 0 until len) {
                                    val m = ps.m[i]
                                    if (m <= 0.0) continue
                                    val p = ps.p.getOrNull(i) ?: 0.0
                                    val w = if (p > 0.0) p else 1.0
                                    wSum[i] += m * w
                                    wTot[i] += w
                                }
                            }
                            List(n) { i -> if (wTot[i] > 0.0) wSum[i] / wTot[i] else 0.0 }
                        } else null
                    }
                }
            }
            if (series == null) continue

            val count = minOf(payload.dates.size, series.size)
            for (i in 0 until count) {
                val v = series[i]
                if (!v.isFinite() || v <= 0.0) continue
                if (v > peak) peak = v
                rawPoints.add(
                    YearlyCurvePoint(
                        epochMs = GeoMath.dateHourToEpochMs(payload.dates[i], 12, 0),
                        value = v,
                    )
                )
            }
        }

        if (peak <= 0.0 || rawPoints.isEmpty()) return emptyList()
        rawPoints.sortBy { it.epochMs }
        return rawPoints.map { YearlyCurvePoint(it.epochMs, (it.value / peak).coerceIn(0.0, 1.0)) }
    }

    /**
     * Build continuous multi-day hourly activity points AND the 7x24 typical-weekday background
     * histogram normalized against the exact same shared peak (zero extra API calls!).
     * Empty/unloaded days are omitted from points while weekday bars still show context across gaps.
     */
    private fun computeHourlyRibbonData(s: BolognaUiState): Pair<List<YearlyCurvePoint>, List<List<Double>>> {
        val crowdRef = dev.valorous.bolognawifimap.shared.math.MaxValues.CROWDING_AREA_REF
        val attRef = dev.valorous.bolognawifimap.shared.math.MaxValues.ATTENDANCE_AREA_REF
        val cachedDates = when {
            s.selectedMovement != null -> if (s.view == ViewType.Medians) s.mediansByDate.keys else s.movementsByDate.keys
            s.view == ViewType.Areas -> s.crowdingByDate.keys + s.attendanceByDate.keys
            s.view == ViewType.Crowding -> s.crowdingByDate.keys
            s.view == ViewType.Attendance -> s.attendanceByDate.keys
            s.view == ViewType.Movements -> s.movementsByDate.keys
            s.view == ViewType.Medians -> s.mediansByDate.keys
            else -> emptySet()
        }.sorted()

        val rawPoints = ArrayList<YearlyCurvePoint>(cachedDates.size * 24)
        var peak = 0.0

        for (d in cachedDates) {
            val raw = DoubleArray(24)
            when {
                s.selectedMovement != null -> {
                    val m = s.selectedMovement
                    val series = if (s.view == ViewType.Medians) {
                        s.mediansByDate[d]?.get(m.fromId)?.get(m.toId)
                    } else {
                        s.movementsByDate[d]?.get(m.fromId)?.get(m.toId)
                    }
                    if (series != null) {
                        for (h in 0 until minOf(24, series.size)) raw[h] = maxOf(0.0, series[h])
                    }
                }
                s.selectedAreaId != null -> {
                    val z = s.selectedAreaId
                    when (s.view) {
                        ViewType.Crowding -> s.crowdingByDate[d]?.get(z)?.forEachIndexed { h, v -> if (h < 24) raw[h] = maxOf(0.0, v) }
                        ViewType.Attendance -> s.attendanceByDate[d]?.get(z)?.forEachIndexed { h, v -> if (h < 24) raw[h] = maxOf(0.0, v) }
                        ViewType.Movements -> {
                            val daily = s.movementsByDate[d]
                            if (daily != null) {
                                for ((fromId, dests) in daily) {
                                    if (fromId == z) {
                                        for ((toId, series) in dests) {
                                            if (toId == fromId) continue
                                            for (h in 0 until minOf(24, series.size)) {
                                                if (series[h] > 0.0) raw[h] += series[h]
                                            }
                                        }
                                    } else {
                                        val series = dests[z] ?: continue
                                        for (h in 0 until minOf(24, series.size)) {
                                            if (series[h] > 0.0) raw[h] += series[h]
                                        }
                                    }
                                }
                            }
                        }
                        ViewType.Medians -> {
                            val dailyMed = s.mediansByDate[d]
                            val dailyPass = s.movementsByDate[d]
                            if (dailyMed != null) {
                                val wSums = DoubleArray(24)
                                val wTots = DoubleArray(24)
                                for ((fromId, dests) in dailyMed) {
                                    if (fromId == z) {
                                        for ((toId, medArr) in dests) {
                                            if (toId == fromId) continue
                                            val passArr = dailyPass?.get(fromId)?.get(toId)
                                            for (h in 0 until minOf(24, medArr.size)) {
                                                val m = medArr[h]
                                                if (m <= 0.0) continue
                                                val p = passArr?.getOrNull(h) ?: 0.0
                                                val w = if (p > 0.0) p else 1.0
                                                wSums[h] += m * w
                                                wTots[h] += w
                                            }
                                        }
                                    } else {
                                        val medArr = dests[z] ?: continue
                                        val passArr = dailyPass?.get(fromId)?.get(z)
                                        for (h in 0 until minOf(24, medArr.size)) {
                                            val m = medArr[h]
                                            if (m <= 0.0) continue
                                            val p = passArr?.getOrNull(h) ?: 0.0
                                            val w = if (p > 0.0) p else 1.0
                                            wSums[h] += m * w
                                            wTots[h] += w
                                        }
                                    }
                                }
                                for (h in 0 until 24) {
                                    raw[h] = if (wTots[h] > 0.0) wSums[h] / wTots[h] else 0.0
                                }
                            }
                        }
                        ViewType.Areas -> {
                            val cArr = s.crowdingByDate[d]?.get(z)
                            val aArr = s.attendanceByDate[d]?.get(z)
                            for (h in 0 until 24) {
                                val c = maxOf(0.0, cArr?.getOrNull(h) ?: 0.0)
                                val a = maxOf(0.0, aArr?.getOrNull(h) ?: 0.0)
                                raw[h] = 0.5 * (c / crowdRef) + 0.5 * (a / attRef)
                            }
                        }
                    }
                }
                else -> {
                    when (s.view) {
                        ViewType.Crowding -> s.crowdingByDate[d]?.values?.forEach { arr ->
                            for (h in 0 until minOf(24, arr.size)) raw[h] += maxOf(0.0, arr[h])
                        }
                        ViewType.Attendance -> s.attendanceByDate[d]?.values?.forEach { arr ->
                            for (h in 0 until minOf(24, arr.size)) raw[h] += maxOf(0.0, arr[h])
                        }
                        ViewType.Movements -> {
                            s.movementsByDate[d]?.values?.forEach { dests ->
                                dests.values.forEach { arr ->
                                    for (h in 0 until minOf(24, arr.size)) raw[h] += maxOf(0.0, arr[h])
                                }
                            }
                        }
                        ViewType.Medians -> {
                            val counts = IntArray(24)
                            s.mediansByDate[d]?.values?.forEach { dests ->
                                dests.values.forEach { arr ->
                                    for (h in 0 until minOf(24, arr.size)) {
                                        if (arr[h] > 0.0) {
                                            raw[h] += arr[h]
                                            counts[h] += 1
                                        }
                                    }
                                }
                            }
                            for (h in 0 until 24) {
                                raw[h] = if (counts[h] > 0) raw[h] / counts[h] else 0.0
                            }
                        }
                        ViewType.Areas -> {
                            s.crowdingByDate[d]?.values?.forEach { arr ->
                                for (h in 0 until minOf(24, arr.size)) raw[h] += 0.5 * (maxOf(0.0, arr[h]) / crowdRef)
                            }
                            s.attendanceByDate[d]?.values?.forEach { arr ->
                                for (h in 0 until minOf(24, arr.size)) raw[h] += 0.5 * (maxOf(0.0, arr[h]) / attRef)
                            }
                        }
                    }
                }
            }

            val dayPeak = raw.maxOrNull() ?: 0.0
            if (dayPeak <= 0.0) continue
            if (dayPeak > peak) peak = dayPeak

            val baseMs = GeoMath.dateHourToEpochMs(d, 0, 0)
            for (h in 0 until 24) {
                rawPoints.add(
                    YearlyCurvePoint(
                        epochMs = baseMs + h * 3_600_000L,
                        value = raw[h],
                    )
                )
            }
        }

        // Resolve 7x24 raw weekday baseline matching the exact same scope & unit as rawPoints
        val rawBaseline = arrayOfNulls<DoubleArray>(7)
        var hasBaseline = false

        when {
            s.selectedMovement != null -> {
                val pairKey = "${s.selectedMovement.fromId}|${s.selectedMovement.toId}"
                for (dow in 0 until 7) {
                    val pair = s.weekdayArcProfilesByDow[dow]?.pairs?.get(pairKey) ?: continue
                    val arr = if (s.view == ViewType.Medians) pair.m else pair.p
                    if (arr.size == 24) {
                        val row = DoubleArray(24) { h -> maxOf(0.0, arr[h]) }
                        rawBaseline[dow] = row
                        for (v in row) {
                            if (v > 0.0) hasBaseline = true
                            if (v > peak) peak = v
                        }
                    }
                }
            }
            s.selectedAreaId != null && s.view != ViewType.Medians -> {
                val zp = s.weekdayZoneProfiles?.zones?.get(s.selectedAreaId)
                if (zp != null) {
                    if (s.view == ViewType.Areas) {
                        for (dow in 0 until 7) {
                            val cSrc = zp.c.getOrNull(dow)
                            val aSrc = zp.a.getOrNull(dow)
                            if (cSrc == null && aSrc == null) continue
                            val row = DoubleArray(24) { h ->
                                0.5 * (maxOf(0.0, cSrc?.getOrNull(h) ?: 0.0) / crowdRef) +
                                    0.5 * (maxOf(0.0, aSrc?.getOrNull(h) ?: 0.0) / attRef)
                            }
                            rawBaseline[dow] = row
                            for (v in row) {
                                if (v > 0.0) hasBaseline = true
                                if (v > peak) peak = v
                            }
                        }
                    } else {
                        val mat = when (s.view) {
                            ViewType.Attendance -> zp.a
                            ViewType.Movements -> zp.f
                            else -> zp.c
                        }
                        val scale = if (s.view == ViewType.Movements) 2.0 else 1.0 // zp.f stores (in + out) / 2 while rawPoints sums in + out
                        for (dow in 0 until 7) {
                            val src = mat.getOrNull(dow) ?: continue
                            if (src.size != 24) continue
                            val row = DoubleArray(24) { h -> maxOf(0.0, src[h] * scale) }
                            rawBaseline[dow] = row
                            for (v in row) {
                                if (v > 0.0) hasBaseline = true
                                if (v > peak) peak = v
                            }
                        }
                    }
                }
            }
            s.selectedAreaId == null && s.weekdayZoneProfiles != null -> {
                val city = s.weekdayZoneProfiles.city
                if (city != null) {
                    if (s.view == ViewType.Areas) {
                        for (dow in 0 until 7) {
                            val cSrc = city.c.getOrNull(dow)
                            val aSrc = city.a.getOrNull(dow)
                            if (cSrc == null && aSrc == null) continue
                            val row = DoubleArray(24) { h ->
                                0.5 * (maxOf(0.0, cSrc?.getOrNull(h) ?: 0.0) / crowdRef) +
                                    0.5 * (maxOf(0.0, aSrc?.getOrNull(h) ?: 0.0) / attRef)
                            }
                            rawBaseline[dow] = row
                            for (v in row) {
                                if (v > 0.0) hasBaseline = true
                                if (v > peak) peak = v
                            }
                        }
                    } else {
                        val mat = when (s.view) {
                            ViewType.Attendance -> city.a
                            ViewType.Movements -> city.m
                            ViewType.Medians -> city.med
                            else -> city.c
                        }
                        for (dow in 0 until 7) {
                            val src = mat.getOrNull(dow) ?: continue
                            if (src.size != 24) continue
                            val row = DoubleArray(24) { h -> maxOf(0.0, src[h]) }
                            rawBaseline[dow] = row
                            for (v in row) {
                                if (v > 0.0) hasBaseline = true
                                if (v > peak) peak = v
                            }
                        }
                    }
                } else if (s.view != ViewType.Medians) {
                    // Fallback for older cached weekday_zones.json before `city` was added
                    val zones = s.weekdayZoneProfiles.zones.values
                    for (dow in 0 until 7) {
                        val row = DoubleArray(24)
                        for (zp in zones) {
                            if (s.view == ViewType.Areas) {
                                val cSrc = zp.c.getOrNull(dow)
                                val aSrc = zp.a.getOrNull(dow)
                                for (h in 0 until 24) {
                                    row[h] += 0.5 * (maxOf(0.0, cSrc?.getOrNull(h) ?: 0.0) / crowdRef) +
                                        0.5 * (maxOf(0.0, aSrc?.getOrNull(h) ?: 0.0) / attRef)
                                }
                            } else {
                                val src = when (s.view) {
                                    ViewType.Attendance -> zp.a.getOrNull(dow)
                                    ViewType.Movements -> zp.f.getOrNull(dow)
                                    else -> zp.c.getOrNull(dow)
                                } ?: continue
                                for (h in 0 until minOf(24, src.size)) {
                                    row[h] += maxOf(0.0, src[h])
                                }
                            }
                        }
                        rawBaseline[dow] = row
                        for (v in row) {
                            if (v > 0.0) hasBaseline = true
                            if (v > peak) peak = v
                        }
                    }
                }
            }
        }

        if (peak <= 0.0) return emptyList<YearlyCurvePoint>() to emptyList()

        val normPoints = rawPoints.map { YearlyCurvePoint(it.epochMs, (it.value / peak).coerceIn(0.0, 1.0)) }
        val normBaseline = if (hasBaseline) {
            List(7) { dow ->
                val row = rawBaseline[dow]
                if (row == null) emptyList() else List(24) { h -> (row[h] / peak).coerceIn(0.0, 1.0) }
            }
        } else {
            emptyList()
        }
        return normPoints to normBaseline
    }

    private fun computeSnackbar(s: BolognaUiState): DockSnackbar? {
        if (s.fetchErrorDate == s.date) {
            return DockSnackbar(
                message = s.strings.formatFetchError(s.date),
                actionLabel = s.strings.retry,
                actionType = SnackbarAction.Retry,
            )
        }
        if (s.isLoadingData) return null

        val hasData = when (s.view) {
            ViewType.Areas ->
                s.crowdingByDate[s.date]?.isNotEmpty() == true ||
                    s.attendanceByDate[s.date]?.isNotEmpty() == true ||
                    s.movementsByDate[s.date]?.isNotEmpty() == true
            ViewType.Crowding -> s.crowdingByDate[s.date]?.isNotEmpty() == true
            ViewType.Attendance -> s.attendanceByDate[s.date]?.isNotEmpty() == true
            ViewType.Movements -> s.movementsByDate[s.date]?.isNotEmpty() == true
            ViewType.Medians -> s.mediansByDate[s.date]?.isNotEmpty() == true
        }
        if (hasData) return null

        val isLoaded = when (s.view) {
            ViewType.Areas -> s.crowdingByDate.containsKey(s.date) && s.movementsByDate.containsKey(s.date)
            ViewType.Crowding, ViewType.Attendance -> s.crowdingByDate.containsKey(s.date)
            ViewType.Movements, ViewType.Medians -> s.movementsByDate.containsKey(s.date)
        }
        if (!isLoaded) return null

        val metric = s.strings.viewName(s.view)
        val latest = latestDateForActiveView()
        val msg = if (s.date > latest) {
            s.strings.formatNotPublished(metric, s.date)
        } else {
            s.strings.formatNoData(metric, s.date)
        }
        return DockSnackbar(
            message = msg,
            actionLabel = s.strings.jumpToLatest,
            actionType = SnackbarAction.JumpToLatest,
        )
    }

    companion object {
        private const val SETTINGS_KEY = "app_settings_v1"
        private const val CAMERA_KEY = "map_camera_v1"
        private const val SEEN_GUIDE_KEY = "seen_guide_v1"

        /**
         * Pure passenger-weighted incoming/outgoing/overall travel time (seconds) and distance-weighted
         * estimated speed (km/h) for a single zone at the active `(date, hour, minute)`.
         */
        fun computeZoneTravelTime(state: BolognaUiState, zoneId: String): ZoneTravelTime {
            val dailyMed = state.mediansByDate[state.date] ?: return ZoneTravelTime(0.0, 0.0, 0.0, 0.0)
            val dailyPass = state.movementsByDate[state.date]
            val nextDate = if (state.hour == 23 && state.interpolated && state.minute > 0) {
                GeoMath.calculateDate(state.date, 1)
            } else null
            val nextDayMed = nextDate?.let { state.mediansByDate[it] }
            val nextDayPass = nextDate?.let { state.movementsByDate[it] }
            val areaById = state.areas.associateBy { it.zoneId }
            val useStreet = state.settings.movementPathMode != MovementPathMode.Arcs
            val routes = state.streetRoutes?.routes

            fun distanceMeters(fId: String, tId: String): Double {
                if (useStreet && routes != null) {
                    val key = if (fId < tId) "$fId|$tId" else "$tId|$fId"
                    val d = routes[key]?.d
                    if (d != null && d > 0.0) return d
                }
                val fa = areaById[fId] ?: return 0.0
                val ta = areaById[tId] ?: return 0.0
                return GeoMath.haversineDistanceMeters(fa.latitude, fa.longitude, ta.latitude, ta.longitude)
            }

            var inSum = 0.0
            var inW = 0.0
            var outSum = 0.0
            var outW = 0.0
            var totalDistW = 0.0
            var totalSecW = 0.0

            for ((fromId, dests) in dailyMed) {
                if (fromId == zoneId) {
                    for ((toId, series) in dests) {
                        if (toId == fromId) continue
                        val med = GeoMath.sampleHourlyMedian(
                            series, state.hour, state.minute, state.interpolated,
                            nextDayMed?.get(fromId)?.get(toId)?.firstOrNull(),
                        )
                        if (!med.isFinite() || med <= 0.0) continue
                        val pass = GeoMath.sampleHourlyValue(
                            dailyPass?.get(fromId)?.get(toId), state.hour, state.minute, state.interpolated,
                            nextDayPass?.get(fromId)?.get(toId)?.firstOrNull(),
                        )
                        val w = if (pass.isFinite() && pass > 0.0) pass else 1.0
                        outSum += med * w
                        outW += w
                        val dist = distanceMeters(fromId, toId)
                        if (dist > 0.0) {
                            totalDistW += dist * w
                            totalSecW += med * w
                        }
                    }
                } else {
                    val series = dests[zoneId] ?: continue
                    val med = GeoMath.sampleHourlyMedian(
                        series, state.hour, state.minute, state.interpolated,
                        nextDayMed?.get(fromId)?.get(zoneId)?.firstOrNull(),
                    )
                    if (!med.isFinite() || med <= 0.0) continue
                    val pass = GeoMath.sampleHourlyValue(
                        dailyPass?.get(fromId)?.get(zoneId), state.hour, state.minute, state.interpolated,
                        nextDayPass?.get(fromId)?.get(zoneId)?.firstOrNull(),
                    )
                    val w = if (pass.isFinite() && pass > 0.0) pass else 1.0
                    inSum += med * w
                    inW += w
                    val dist = distanceMeters(fromId, zoneId)
                    if (dist > 0.0) {
                        totalDistW += dist * w
                        totalSecW += med * w
                    }
                }
            }

            val totalW = inW + outW
            return ZoneTravelTime(
                avgIncomingSec = if (inW > 0.0) inSum / inW else 0.0,
                avgOutgoingSec = if (outW > 0.0) outSum / outW else 0.0,
                avgOverallSec = if (totalW > 0.0) (inSum + outSum) / totalW else 0.0,
                avgSpeedKmh = if (totalSecW > 0.0) (totalDistW / totalSecW) * 3.6 else 0.0,
            )
        }

        /**
         * Build the brief preview recap for an area (matching Web's hover tooltip in `Map.vue`),
         * shared identically by Android and iOS long-press map previews.
         */
        fun buildAreaPreview(state: BolognaUiState, zoneId: String): AreaPreviewRecap? {
            val area = state.areas.firstOrNull { it.zoneId == zoneId } ?: return null
            val s = state.strings
            val nextDate = if (state.hour == 23 && state.interpolated && state.minute > 0) {
                GeoMath.calculateDate(state.date, 1)
            } else {
                null
            }
            val crowdVal = GeoMath.sampleHourlyValue(
                series = state.crowdingByDate[state.date]?.get(zoneId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.crowdingByDate[it]?.get(zoneId)?.firstOrNull() },
            )
            val attVal = GeoMath.sampleHourlyValue(
                series = state.attendanceByDate[state.date]?.get(zoneId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.attendanceByDate[it]?.get(zoneId)?.firstOrNull() },
            )
            val crowd = if (crowdVal.isFinite() && crowdVal > 0.0) crowdVal.roundToInt() else 0
            val att = if (attVal.isFinite() && attVal > 0.0) attVal.roundToInt() else 0

            var badge = ""
            var detail = ""

            when (state.view) {
                ViewType.Crowding -> {
                    badge = if (crowd > 0) "$crowd" else s.noData
                    detail = if (crowd > 0) s.crowding else ""
                }
                ViewType.Attendance -> {
                    badge = if (att > 0) "$att" else s.noData
                    detail = if (att > 0) s.attendance else ""
                }
                ViewType.Movements -> {
                    val daily = state.movementsByDate[state.date]
                    val nextDay = nextDate?.let { state.movementsByDate[it] }
                    var inflow = 0.0
                    var outflow = 0.0
                    if (daily != null) {
                        for ((fromId, dests) in daily) {
                            if (fromId == zoneId) {
                                for ((toId, series) in dests) {
                                    if (toId == fromId) continue
                                    val v = GeoMath.sampleHourlyValue(
                                        series, state.hour, state.minute, state.interpolated,
                                        nextDay?.get(fromId)?.get(toId)?.firstOrNull(),
                                    )
                                    if (v.isFinite() && v > 0.0) outflow += v
                                }
                            } else {
                                val series = dests[zoneId] ?: continue
                                val v = GeoMath.sampleHourlyValue(
                                    series, state.hour, state.minute, state.interpolated,
                                    nextDay?.get(fromId)?.get(zoneId)?.firstOrNull(),
                                )
                                if (v.isFinite() && v > 0.0) inflow += v
                            }
                        }
                    }
                    val total = inflow + outflow
                    if (total > 0.0) {
                        val net = (inflow - outflow).roundToInt()
                        badge = if (net > 0) "+$net" else "$net"
                        detail = when {
                            net > 0 -> s.filling
                            net < 0 -> s.emptying
                            else -> s.balanced
                        }
                    } else {
                        badge = s.noData
                        detail = s.netFlow
                    }
                }
                ViewType.Medians -> {
                    val tt = computeZoneTravelTime(state, zoneId)
                    if (tt.hasData) {
                        badge = GeoMath.formatDurationSeconds(tt.avgOverallSec)
                        val spd = if (tt.avgSpeedKmh > 0.0) {
                            if (tt.avgSpeedKmh < 10.0) {
                                val tenths = (tt.avgSpeedKmh * 10.0).roundToInt()
                                "${tenths / 10}.${tenths % 10} km/h"
                            } else {
                                "${tt.avgSpeedKmh.roundToInt()} km/h"
                            }
                        } else ""
                        detail = if (spd.isNotEmpty()) "${s.avgTrip} · $spd" else s.avgTrip
                    } else {
                        badge = s.noData
                        detail = s.avgTrip
                    }
                }
                ViewType.Areas -> {
                    val daily = state.movementsByDate[state.date]
                    val nextDay = nextDate?.let { state.movementsByDate[it] }
                    var inflow = 0.0
                    var outflow = 0.0
                    if (daily != null) {
                        for ((fromId, dests) in daily) {
                            if (fromId == zoneId) {
                                for ((toId, series) in dests) {
                                    if (toId == fromId) continue
                                    val v = GeoMath.sampleHourlyValue(
                                        series, state.hour, state.minute, state.interpolated,
                                        nextDay?.get(fromId)?.get(toId)?.firstOrNull(),
                                    )
                                    if (v.isFinite() && v > 0.0) outflow += v
                                }
                            } else {
                                val series = dests[zoneId] ?: continue
                                val v = GeoMath.sampleHourlyValue(
                                    series, state.hour, state.minute, state.interpolated,
                                    nextDay?.get(fromId)?.get(zoneId)?.firstOrNull(),
                                )
                                if (v.isFinite() && v > 0.0) inflow += v
                            }
                        }
                    }
                    val netPart = if (inflow + outflow > 0.0) {
                        val net = (inflow - outflow).roundToInt()
                        " · ${if (net > 0) "+$net" else "$net"} ${s.netFlow.lowercase()}"
                    } else ""
                    if (crowd > 0 && att > 0) {
                        badge = "$crowd"
                        detail = "${s.crowding} · $att ${s.attendance}$netPart"
                    } else if (crowd > 0) {
                        badge = "$crowd"
                        detail = "${s.crowding}$netPart"
                    } else if (att > 0) {
                        badge = "$att"
                        detail = "${s.attendance}$netPart"
                    } else if (inflow + outflow > 0.0) {
                        val net = (inflow - outflow).roundToInt()
                        badge = if (net > 0) "+$net" else "$net"
                        detail = s.netFlow
                    } else {
                        badge = s.noData
                        detail = ""
                    }
                }
            }

            return AreaPreviewRecap(
                title = area.zoneName,
                badge = badge,
                detail = detail,
                accentHex = if (state.view == ViewType.Areas) {
                    ColorScale.overviewAreaOptions(crowd.toDouble(), att.toDouble()).color
                } else null,
            )
        }

        /**
         * Build the brief preview recap for a movement O-D arc (matching Web's hover tooltip in `Map.vue`).
         */
        fun buildMovementPreview(state: BolognaUiState, fromId: String, toId: String): AreaPreviewRecap? {
            if (fromId.isEmpty() || toId.isEmpty()) return null
            val fromArea = state.areas.firstOrNull { it.zoneId == fromId }
            val toArea = state.areas.firstOrNull { it.zoneId == toId }
            val fromName = fromArea?.zoneName ?: fromId
            val toName = toArea?.zoneName ?: toId
            val s = state.strings
            val nextDate = if (state.hour == 23 && state.interpolated && state.minute > 0) {
                GeoMath.calculateDate(state.date, 1)
            } else null

            val passVal = GeoMath.sampleHourlyValue(
                series = state.movementsByDate[state.date]?.get(fromId)?.get(toId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.movementsByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
            )
            val medVal = GeoMath.sampleHourlyMedian(
                series = state.mediansByDate[state.date]?.get(fromId)?.get(toId),
                hour = state.hour,
                minute = state.minute,
                interpolated = state.interpolated,
                nextDayHour0 = nextDate?.let { state.mediansByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
            )
            val pass = if (passVal.isFinite() && passVal > 0.0) passVal.roundToInt() else 0
            val med = if (medVal.isFinite() && medVal > 0.0) medVal.roundToInt() else 0
            val distM = state.streetRoutes?.routes?.get("$fromId|$toId")?.d
                ?: if (fromArea != null && toArea != null) {
                    GeoMath.haversineDistanceMeters(
                        fromArea.latitude, fromArea.longitude,
                        toArea.latitude, toArea.longitude,
                    )
                } else 0.0
            val movSpeedKmh = if (distM > 0.0 && med > 0) (distM / med.toDouble()) * 3.6 else 0.0
            val spdStr = formatSpeedKmhLabel(movSpeedKmh)

            val badge: String
            val detail: String
            if (state.view == ViewType.Medians) {
                badge = if (med > 0) GeoMath.formatDurationSeconds(med.toDouble()) else s.noData
                detail = listOf(
                    spdStr,
                    if (pass > 0) "$pass ${s.passengers.lowercase()}" else "",
                ).filter { it.isNotEmpty() }.joinToString(" · ")
            } else {
                badge = if (pass > 0) "$pass" else s.noData
                detail = if (pass > 0) {
                    listOf(
                        s.passengers.lowercase(),
                        if (med > 0) GeoMath.formatDurationSeconds(med.toDouble()) else "",
                        if (state.view == ViewType.Areas) spdStr else "",
                    ).filter { it.isNotEmpty() }.joinToString(" · ")
                } else ""
            }

            return AreaPreviewRecap(
                title = "$fromName → $toName",
                badge = badge,
                detail = detail,
                accentHex = if (state.view == ViewType.Areas) {
                    ColorScale.overviewPathOptions(pass.toDouble(), movSpeedKmh).color
                } else null,
            )
        }

        private fun formatSpeedKmhLabel(speedKmh: Double): String {
            if (!speedKmh.isFinite() || speedKmh <= 0.0) return ""
            return if (speedKmh < 10.0) {
                val rounded1 = (speedKmh * 10.0).roundToInt() / 10.0
                "$rounded1 km/h"
            } else {
                "${speedKmh.roundToInt()} km/h"
            }
        }

        /**
         * Build the brief preview recap for an aggregated street corridor segment (matching Web's hover tooltip).
         */
        fun buildCorridorPreview(
            state: BolognaUiState,
            streetName: String,
            fromId: String,
            toId: String,
            value: Double,
            medianSec: Double = 0.0,
            speedKmh: Double = 0.0,
        ): AreaPreviewRecap? {
            if (fromId.isEmpty() || toId.isEmpty()) return null
            val fromName = state.areas.firstOrNull { it.zoneId == fromId }?.zoneName ?: fromId
            val toName = state.areas.firstOrNull { it.zoneId == toId }?.zoneName ?: toId
            val s = state.strings
            val streetTitle = streetName.ifBlank { s.unnamedStreet }
            val rounded = if (value.isFinite() && value > 0.0) value.roundToInt() else 0
            val spdStr = formatSpeedKmhLabel(speedKmh)

            val badge: String
            val detail: String
            if (state.view == ViewType.Medians) {
                badge = if (rounded > 0) GeoMath.formatDurationSeconds(rounded.toDouble()) else s.noData
                detail = if (spdStr.isNotEmpty()) "$spdStr · $fromName → $toName" else "$fromName → $toName"
            } else if (state.view == ViewType.Areas) {
                badge = if (rounded > 0) "$rounded" else s.noData
                detail = listOf(
                    if (medianSec.isFinite() && medianSec > 0.0) GeoMath.formatDurationSeconds(medianSec) else "",
                    spdStr,
                    "$fromName → $toName",
                ).filter { it.isNotEmpty() }.joinToString(" · ")
            } else {
                badge = if (rounded > 0) "$rounded" else s.noData
                detail = "${s.corridorFlow} · $fromName → $toName"
            }

            return AreaPreviewRecap(
                title = streetTitle,
                badge = badge,
                detail = detail,
                accentHex = if (state.view == ViewType.Areas) {
                    ColorScale.overviewPathOptions(value, speedKmh).color
                } else null,
            )
        }
    }
}
