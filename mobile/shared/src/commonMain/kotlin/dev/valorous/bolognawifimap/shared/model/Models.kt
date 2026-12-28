package dev.valorous.bolognawifimap.shared.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Wi-Fi coverage area with centroid and polygon ring coordinates ([lat, lon] pairs from API). */
@Serializable
data class Area(
    @SerialName("zone_id") val zoneId: String,
    @SerialName("zone_name") val zoneName: String,
    val latitude: Double,
    val longitude: Double,
    val coordinates: List<List<Double>>,
)

typealias HourlyData = List<Double>
typealias CrowdingMap = Map<String, HourlyData>
typealias AttendanceMap = Map<String, HourlyData>
typealias MovementsMap = Map<String, Map<String, HourlyData>>
typealias MediansMap = Map<String, Map<String, HourlyData>>

@Serializable
data class CrowdingAttendance(
    val crowding: CrowdingMap = emptyMap(),
    val attendance: AttendanceMap = emptyMap(),
)

@Serializable
data class MovementsMedians(
    @SerialName("tot_pass") val totPass: MovementsMap = emptyMap(),
    @SerialName("percentile_50") val percentile50: MediansMap = emptyMap(),
)

@Serializable
data class DateBounds(
    @SerialName("min_date") val minDate: String? = null,
    @SerialName("max_date") val maxDate: String? = null,
)

@Serializable
data class DateRangeMetadata(
    @SerialName("crowding_attendance") val crowdingAttendance: DateBounds = DateBounds(),
    val movements: DateBounds = DateBounds(),
)

@Serializable
data class YearlyZoneSeries(
    val c: List<Double> = emptyList(),
    val a: List<Double> = emptyList(),
    @SerialName("in") val inflow: List<Double> = emptyList(),
    val out: List<Double> = emptyList(),
)

@Serializable
data class YearlyPairSeries(
    val p: List<Double> = emptyList(),
    val m: List<Double> = emptyList(),
)

@Serializable
data class YearlyCitySeries(
    val crowding: List<Double> = emptyList(),
    val attendance: List<Double> = emptyList(),
    val movements: List<Double> = emptyList(),
)

@Serializable
data class YearlyStatsPayload(
    val year: Int,
    val slot: String,
    val generatedAt: String = "",
    val dates: List<String> = emptyList(),
    val city: YearlyCitySeries = YearlyCitySeries(),
    val zones: Map<String, YearlyZoneSeries> = emptyMap(),
    val pairs: Map<String, YearlyPairSeries>? = null,
)

@Serializable
data class WeekdayZoneProfile(
    val c: List<List<Double>> = emptyList(),
    val a: List<List<Double>> = emptyList(),
    val f: List<List<Double>> = emptyList(),
)

@Serializable
data class WeekdayCityProfile(
    val c: List<List<Double>> = emptyList(),
    val a: List<List<Double>> = emptyList(),
    val m: List<List<Double>> = emptyList(),
    val med: List<List<Double>> = emptyList(),
)

@Serializable
data class WeekdayZonesPayload(
    val generatedAt: String = "",
    val dayCounts: List<Int> = emptyList(),
    val city: WeekdayCityProfile? = null,
    val zones: Map<String, WeekdayZoneProfile> = emptyMap(),
)

@Serializable
data class WeekdayArcProfile(
    val p: List<Double> = emptyList(),
    val m: List<Double> = emptyList(),
)

@Serializable
data class WeekdayArcsPayload(
    val dow: Int = 0,
    val generatedAt: String = "",
    val dayCount: Int = 0,
    val pairs: Map<String, WeekdayArcProfile> = emptyMap(),
)

@Serializable
data class DailyWeatherHours(
    val t: List<Double> = emptyList(),
    val p: List<Double> = emptyList(),
    val w: List<Int> = emptyList(),
    val q: List<Int>? = null,
    val f: List<Double>? = null,
    val h: List<Int>? = null,
    val s: List<Int>? = null,
)

@Serializable
data class YearlyWeatherPayload(
    val year: Int = 0,
    val generatedAt: String = "",
    val days: Map<String, DailyWeatherHours> = emptyMap(),
)

enum class WeatherCategory {
    ClearDay,
    ClearNight,
    PartlyCloudyDay,
    PartlyCloudyNight,
    Cloudy,
    Fog,
    Drizzle,
    Rain,
    Snow,
    Storm,
}

data class ActiveWeatherSample(
    val tempC: Double,
    val actualTempC: Double = tempC,
    val feelsLikeC: Double? = null,
    val isFeelsLike: Boolean = false,
    val humidity: Int = -1,
    val windSpeedKmh: Int = -1,
    val precipMm: Double,
    val wmoCode: Int,
    val category: WeatherCategory,
    val conditionLabel: String,
    val tempLabel: String,
    val actualTempLabel: String = tempLabel,
    val feelsLikeLabel: String? = null,
    val precipLabel: String?,
    /** European AQI (0..100+), or -1 when unavailable (before Aug 2022) */
    val aqi: Int = -1,
    /** Formatted localized AQI text (e.g. "AQI 48 Moderate"), or null when unavailable */
    val aqiLabel: String? = null,
    /** Official EEA RGB hex color (e.g. 0x22C55E), or 0 when unavailable */
    val aqiColorHex: Long = 0L,
)

/** Single hour entry for the Google Maps-style Weather & Air Quality detail modal. */
data class HourlyWeatherEntry(
    val hour: Int,
    val tempC: Double,
    val tempLabel: String,
    val precipMm: Double,
    val precipLabel: String?,
    val category: WeatherCategory,
    val conditionLabel: String,
    val aqi: Int = -1,
    val aqiColorHex: Long = 0L,
)

enum class WeatherAlertSeverity {
    Moderate,
    Severe,
    Extreme,
}

enum class WeatherAlertKind {
    Heat,
    Rain,
    Storm,
    Wind,
    Cold,
    Snow,
    Aqi,
}

/** Client-derived historical severe-weather alert banner shown inside WeatherModal. */
data class WeatherAlert(
    val kind: WeatherAlertKind,
    val severity: WeatherAlertSeverity,
    val title: String,
    val severityLabel: String,
    val detailText: String,
)

/** Full daily weather & AQI summary backing the WeatherModal on Android and iOS. */
data class DailyWeatherDetail(
    val date: String,
    val active: ActiveWeatherSample,
    val minTempC: Double,
    val maxTempC: Double,
    val totalPrecipMm: Double,
    val hasFeelsLike: Boolean = false,
    val hasAqi: Boolean,
    val aqiRatingLabel: String?,
    val alerts: List<WeatherAlert> = emptyList(),
    val hours: List<HourlyWeatherEntry>,
)

@Serializable
data class ApiEnvelope<T>(
    val success: Boolean,
    val results: T? = null,
    val message: String? = null,
)

@Serializable
data class StreetSegment(
    val n: String = "",
    val d: Double = 0.0,
    val c: List<List<Double>> = emptyList(),
)

@Serializable
data class StreetRouteEntry(
    val d: Double = 0.0,
    val s: List<Int> = emptyList(),
)

@Serializable
data class StreetRoutesBundle(
    val version: Int = 1,
    val generatedAt: String = "",
    val segments: List<StreetSegment> = emptyList(),
    val routes: Map<String, StreetRouteEntry> = emptyMap(),
)

enum class ViewType {
    Areas,
    Crowding,
    Attendance,
    Movements,
    Medians,
}

enum class MapStyleType {
    Default,
    Satellite,
    Terrain,
}

enum class DataDisplayMode {
    Raw,
    Interpolated,
}

enum class TimeScrubMode {
    Continuous,
    Discrete,
}

enum class MovementPathMode {
    Arteries,
    Hybrid,
    Arcs,
}

enum class ThemeMode {
    System,
    Light,
    Dark,
}

enum class AppLocale(val code: String) {
    En("en"),
    It("it"),
}

enum class ChartRange {
    Day,
    Year,
}

enum class PickerTab {
    Date,
    Time,
}

enum class YearlySlotMode {
    Max,
    Hour,
}

enum class LegalTab {
    Privacy,
    Terms,
    Thanks,
}

enum class GuideTab {
    Guide,
    About,
}

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val locale: AppLocale? = null, // null = follow device language
    val use24HourTime: Boolean? = null, // null = follow device 12/24h setting
    val useFeelsLikeTemp: Boolean = false,
    val mapStyle: MapStyleType = MapStyleType.Default,
    val dataMode: DataDisplayMode = DataDisplayMode.Interpolated,
    val timeScrubMode: TimeScrubMode = TimeScrubMode.Continuous,
    val movementPathMode: MovementPathMode = MovementPathMode.Arteries,
    val fullStreetWidth: Boolean = true,
    val showPlaceLabels: Boolean = true,
    val is3d: Boolean = false,
    val ambientAnimations: Boolean = true,
    val timelapseSpeed: Double = 1.0,
)

@Serializable
data class SavedMapCamera(
    val lat: Double = 44.4949,
    val lon: Double = 11.3426,
    val zoom: Double = 12.6,
)

data class SelectedMovement(
    val fromId: String,
    val toId: String,
)

data class DockSnackbar(
    val message: String,
    val actionLabel: String? = null,
    val actionType: SnackbarAction = SnackbarAction.None,
)

enum class SnackbarAction {
    None,
    JumpToLatest,
    Retry,
}

data class LonLat(
    val lon: Double,
    val lat: Double,
)

data class ActiveZonePulse(
    val zoneId: String,
    val coord: LonLat,
    val color: String,
    val intensity: Double,
    val radiusMeters: Double = 44.0,
)

data class ResolvedStreetPolyline(
    val coords: List<LonLat>,
    val cumDist: List<Double>,
    val totalDist: Double,
    val distMeters: Double,
)

data class ActiveMovementArc(
    val arcKey: String,
    val from: LonLat,
    val to: LonLat,
    val polyline: ResolvedStreetPolyline? = null,
    val color: String,
    val weight: Double,
    val passengers: Double,
    val medianSeconds: Double,
    val distanceMeters: Double,
    val selected: Boolean,
    val dimmed: Boolean,
)

data class ZoneSearchItem(
    val zoneId: String,
    val zoneName: String,
    val value: Double,
    val valueLabel: String,
    val secondaryLabel: String,
    val ratio: Double = 0.0,
)

data class RouteSearchItem(
    val fromId: String,
    val toId: String,
    val fromName: String,
    val toName: String,
    val value: Double,
    val primaryLabel: String,
    val secondaryLabel: String,
    val ratio: Double = 0.0,
)

data class TopConnectionItem(
    val fromId: String,
    val toId: String,
    val zoneName: String,
    val isOutgoing: Boolean,
    val passengers: Int,
    val medianSeconds: Int,
)

data class ZoneNetFlow(
    val inflow: Double,
    val outflow: Double,
) {
    val total: Double get() = inflow + outflow
    val net: Double get() = inflow - outflow
}

data class ZoneTravelTime(
    val avgIncomingSec: Double,
    val avgOutgoingSec: Double,
    val avgOverallSec: Double,
    val avgSpeedKmh: Double,
) {
    val hasData: Boolean get() = avgOverallSec > 0.0
}

data class DateHourMinute(
    val date: String,
    val hour: Int,
    val minute: Int,
)
