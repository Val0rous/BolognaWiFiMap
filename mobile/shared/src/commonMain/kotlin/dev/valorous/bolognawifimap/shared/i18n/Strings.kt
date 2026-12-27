package dev.valorous.bolognawifimap.shared.i18n

import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.model.AppLocale
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.model.WeatherAlertKind
import dev.valorous.bolognawifimap.shared.model.WeatherAlertSeverity
import dev.valorous.bolognawifimap.shared.model.WeatherCategory

/**
 * Bilingual English & Italian copy mirroring `src/frontend/i18n/en.ts` and `it.ts`.
 * Strictly follows Bologna Wi-Fi Map copy guidelines:
 * - Always hyphenated "Wi-Fi"
 * - Zero em-dashes and zero semicolons
 * - All Rights Reserved (source-available)
 */
abstract class AppStrings {
    abstract val appTitle: String
    abstract val openDataAlt: String
    // Theme
    abstract val themeLabel: String
    abstract val themeDesc: String
    abstract val themeSystem: String
    abstract val themeLight: String
    abstract val themeDark: String
    // Open Data
    abstract val openDataTitle: String
    abstract val openDataIntro: String
    abstract val openDataBolognaDetail: String
    abstract val openDataDatasetsTitle: String
    abstract val datasetCrowdingTitle: String
    abstract val datasetCrowding: String
    abstract val datasetAttendanceTitle: String
    abstract val datasetAttendance: String
    abstract val datasetMovementsTitle: String
    abstract val datasetMovements: String
    abstract val externalWeatherTitle: String
    abstract val datasetWeatherTitle: String
    abstract val datasetWeather: String
    abstract val visitOpenMeteo: String
    abstract val visitPortal: String
    // Guide & About
    abstract val guideTitle: String
    abstract val tabGuide: String
    abstract val tabAbout: String
    abstract val guideSubtitle: String
    abstract val viewsTitle: String
    abstract val areasDesc: String
    abstract val crowdingDesc: String
    abstract val attendanceDesc: String
    abstract val passengersDesc: String
    abstract val mediansDesc: String
    abstract val controlsTitle: String
    abstract val tipTimeMachineTitle: String
    abstract val tipTimeMachine: String
    abstract val tipPacketsTitle: String
    abstract val tipPackets: String
    abstract val tipInteractTitle: String
    abstract val tipInteract: String
    abstract val aboutTitle: String
    abstract val aboutStory: String
    abstract val statZonesValue: String
    abstract val statZonesLabel: String
    abstract val statArchiveValue: String
    abstract val statArchiveLabel: String
    abstract val statSyncValue: String
    abstract val statSyncLabel: String
    abstract val archTitle: String
    abstract val archMapsTitle: String
    abstract val archMapsDesc: String
    abstract val archStackTitle: String
    abstract val archStackDesc: String
    abstract val archPrivacyTitle: String
    abstract val archPrivacyDesc: String
    abstract val sourceCode: String
    abstract val followGithub: String
    abstract val attributionsLabel: String
    abstract val copyrightLine: String
    abstract val gotIt: String
    // Views
    abstract val viewAreas: String
    abstract val viewCrowding: String
    abstract val viewAttendance: String
    abstract val viewMovements: String
    abstract val viewMovementsTitle: String
    abstract val viewMedians: String
    // Layers
    abstract val mapStyleTitle: String
    abstract val layerStreets: String
    abstract val layerSatellite: String
    abstract val layerTerrain: String
    abstract val resetNorth: String
    // TimeMachine
    abstract val tmDay: String
    abstract val tmYear: String
    abstract val tmLatest: String
    abstract val tmPlay: String
    abstract val tmPause: String
    // Settings
    abstract val settingsTitle: String
    abstract val languageLabel: String
    abstract val languageDesc: String
    abstract val use24HourTimeLabel: String
    abstract val use24HourTimeDesc: String
    abstract val showFeelsLikeTildeLabel: String
    abstract val showFeelsLikeTildeDesc: String
    abstract val dataModeLabel: String
    abstract val dataModeDesc: String
    abstract val rawHourly: String
    abstract val interpolated: String
    abstract val timeScrubLabel: String
    abstract val timeScrubDesc: String
    abstract val continuous: String
    abstract val discreteHours: String
    abstract val movementStyleLabel: String
    abstract val movementStyleDesc: String
    abstract val modeArteries: String
    abstract val modeHybrid: String
    abstract val modeArcs: String
    abstract val fullStreetWidthLabel: String
    abstract val fullStreetWidthDesc: String
    abstract val placeLabelsLabel: String
    abstract val placeLabelsDesc: String
    abstract val corridorFlow: String
    abstract val unnamedStreet: String
    abstract val skyline3dLabel: String
    abstract val skyline3dDesc: String
    abstract val ambientLabel: String
    abstract val ambientDesc: String
    abstract val timelapseSpeedLabel: String
    abstract val aboutLinkDesc: String
    // Picker
    abstract val pickerDateTab: String
    abstract val pickerTimeTab: String
    abstract val pickerCalendarTab: String
    abstract val pickerMomentsTab: String
    abstract val pickerMomentsSubtitle: String
    abstract val pickerMomentUnavailable: String
    abstract val pickerMomentBackfillHint: String
    abstract val pickerLatest: String
    abstract val pickerNow: String
    abstract val pickerDone: String
    abstract val pickerHour: String
    abstract val pickerMinutes: String
    abstract val pickerDialMode: String
    abstract val pickerKeyboardMode: String
    abstract val pickerMinutesLocked: String
    abstract val pickerChooseYearMonth: String
    abstract val pickerNight: String
    abstract val pickerMorning: String
    abstract val pickerAfternoon: String
    abstract val pickerEvening: String
    abstract val weekdayShort: List<String>
    abstract val weekdayAbbrev: List<String>
    abstract val monthNames: List<String>
    abstract val monthShort: List<String>
    // Details Sheet
    abstract val hourlyProfile: String
    abstract val yearlyProfile: String
    abstract val yearlyFlow: String
    abstract val chartDay: String
    abstract val chartYear: String
    abstract val yearlyMax: String
    abstract val tapHourHint: String
    abstract val tapDateHint: String
    abstract val crowding: String
    abstract val attendance: String
    abstract val passengers: String
    abstract val medianTime: String
    abstract val peak: String
    abstract val average: String
    abstract val dailyTotal: String
    abstract val noData: String
    abstract val topConnectionsAt: String
    abstract val noConnections: String
    abstract val netFlow: String
    abstract val filling: String
    abstract val emptying: String
    abstract val balanced: String
    abstract val inflow: String
    abstract val outflow: String
    abstract val streetDistance: String
    abstract val directDistance: String
    abstract val avgSpeed: String
    abstract val fromBadge: String
    abstract val toBadge: String
    abstract val totalTrips: String
    abstract val hourlyFlow: String
    abstract val swapDirection: String
    abstract val typicalWeekdayTemplate: String
    // Snackbar & Loading
    abstract val noDataTemplate: String
    abstract val notPublishedTemplate: String
    abstract val jumpToLatest: String
    abstract val fetchErrorTemplate: String
    abstract val retry: String
    abstract val fetchingData: String
    abstract val chartLoading: String
    // Legal
    abstract val legalTitle: String
    abstract val privacyTab: String
    abstract val termsTab: String
    abstract val thanksTab: String
    abstract val privacyTitle: String
    abstract val privacyUpdated: String
    abstract val privacyZeroTitle: String
    abstract val privacyZeroBody: String
    abstract val privacyLocalTitle: String
    abstract val privacyLocalBody: String
    abstract val privacyEdgeTitle: String
    abstract val privacyEdgeBody: String
    abstract val privacyDataTitle: String
    abstract val privacyDataBody: String
    abstract val termsTitle: String
    abstract val termsLicenseTitle: String
    abstract val termsLicenseBody: String
    abstract val termsDisclaimerTitle: String
    abstract val termsDisclaimerBody: String
    abstract val termsThirdPartyTitle: String
    abstract val termsThirdPartyBody: String
    abstract val termsContactTitle: String
    abstract val termsContactBody: String
    abstract val openGithubIssues: String
    abstract val thanksTitle: String
    abstract val thanksIntro: String
    abstract val thanksOpenDataTitle: String
    abstract val thanksOpenDataBody: String
    abstract val thanksMapsTitle: String
    abstract val thanksMapsBody: String
    abstract val thanksEcosystemTitle: String
    abstract val thanksEcosystemBody: String
    abstract val close: String
    // Weather
    abstract val weatherClear: String
    abstract val weatherPartlyCloudy: String
    abstract val weatherCloudy: String
    abstract val weatherFog: String
    abstract val weatherDrizzle: String
    abstract val weatherRain: String
    abstract val weatherSnow: String
    abstract val weatherStorm: String
    abstract val aqiGood: String
    abstract val aqiFair: String
    abstract val aqiModerate: String
    abstract val aqiPoor: String
    abstract val aqiVeryPoor: String
    abstract val aqiExtremelyPoor: String
    abstract val weatherModalTitle: String
    abstract val weatherHourlyTitle: String
    abstract val weatherAqiTitle: String
    abstract val weatherAqiScaleLabel: String
    abstract val weatherMinMax: String
    abstract val weatherPrecipitation: String
    abstract val weatherHumidity: String
    abstract val weatherWind: String
    abstract val weatherActualTemp: String
    abstract val weatherFeelsLike: String
    abstract val weatherSwitchTempMode: String
    abstract val weatherDayTotal: String
    abstract val weatherNoRain: String
    abstract val weatherTapHourHint: String
    abstract val weatherAttribution: String
    abstract val weatherAlertModerate: String
    abstract val weatherAlertSevere: String
    abstract val weatherAlertExtreme: String
    abstract val weatherAlertHeatModerate: String
    abstract val weatherAlertHeatSevere: String
    abstract val weatherAlertHeatExtreme: String
    abstract val weatherAlertRainModerate: String
    abstract val weatherAlertRainSevere: String
    abstract val weatherAlertRainExtreme: String
    abstract val weatherAlertStormModerate: String
    abstract val weatherAlertStormSevere: String
    abstract val weatherAlertStormExtreme: String
    abstract val weatherAlertWindModerate: String
    abstract val weatherAlertWindSevere: String
    abstract val weatherAlertWindExtreme: String
    abstract val weatherAlertColdModerate: String
    abstract val weatherAlertColdSevere: String
    abstract val weatherAlertColdExtreme: String
    abstract val weatherAlertSnowModerate: String
    abstract val weatherAlertSnowSevere: String
    abstract val weatherAlertSnowExtreme: String
    abstract val weatherAlertAqiModerate: String
    abstract val weatherAlertAqiSevere: String
    abstract val weatherAlertAqiExtreme: String
    abstract val shareButton: String
    abstract val shareMapTooltip: String
    abstract val shareDetailsTooltip: String
    abstract val shareModalTitle: String
    abstract val shareLinkLabel: String
    abstract val shareCopyLinkLabel: String
    abstract val shareImageLabel: String
    abstract val shareRendering: String
    abstract val shareShowPlaceLabels: String
    abstract val shareCopied: String
    abstract val shareTimelapseTitle: String
    abstract val shareTimelapseFullDay: String
    abstract val shareTimelapseInterval: String
    abstract val shareTimelapseFrom: String
    abstract val shareTimelapseTo: String
    abstract val shareExportTimelapse: String
    abstract val shareShareTimelapse: String
    abstract val shareRecordingTimelapse: String
    abstract val shareEncodingTimelapse: String
    abstract val shareTimelapseCancel: String
    abstract val shareTimelapseSaved: String
    abstract val shareTimelapseFailed: String
    abstract val shareTimelapseAreasHint: String
    // Zone search & busiest spots
    abstract val searchOpenTooltip: String
    abstract val searchTitle: String
    abstract val searchPlaceholder: String
    abstract val searchBusiestZonesAt: String
    abstract val searchBusiestRoutesAt: String
    abstract val searchSlowestRoutesAt: String
    abstract val searchAllZones: String
    abstract val searchMatchingZones: String
    abstract val searchNoMatches: String
    abstract val searchNoActivityHint: String
    abstract val searchClear: String

    fun viewName(view: ViewType): String = when (view) {
        ViewType.Areas -> viewAreas
        ViewType.Crowding -> viewCrowding
        ViewType.Attendance -> viewAttendance
        ViewType.Movements -> viewMovements
        ViewType.Medians -> viewMedians
    }

    fun topBarTitle(view: ViewType): String = when (view) {
        ViewType.Areas -> appTitle
        ViewType.Crowding -> viewCrowding
        ViewType.Attendance -> viewAttendance
        ViewType.Movements -> viewMovementsTitle
        ViewType.Medians -> viewMedians
    }

    fun formatNoData(metric: String, date: String): String =
        noDataTemplate.replace("{metric}", metric).replace("{date}", date)

    fun formatNotPublished(metric: String, date: String): String =
        notPublishedTemplate.replace("{metric}", metric).replace("{date}", date)

    fun formatFetchError(date: String): String =
        fetchErrorTemplate.replace("{date}", date)

    fun weatherLabel(category: WeatherCategory): String = when (category) {
        WeatherCategory.ClearDay, WeatherCategory.ClearNight -> weatherClear
        WeatherCategory.PartlyCloudyDay, WeatherCategory.PartlyCloudyNight -> weatherPartlyCloudy
        WeatherCategory.Cloudy -> weatherCloudy
        WeatherCategory.Fog -> weatherFog
        WeatherCategory.Drizzle -> weatherDrizzle
        WeatherCategory.Rain -> weatherRain
        WeatherCategory.Snow -> weatherSnow
        WeatherCategory.Storm -> weatherStorm
    }

    fun aqiRating(aqi: Int): String = when {
        aqi <= 20 -> aqiGood
        aqi <= 40 -> aqiFair
        aqi <= 60 -> aqiModerate
        aqi <= 80 -> aqiPoor
        aqi <= 100 -> aqiVeryPoor
        else -> aqiExtremelyPoor
    }

    fun formatAqiLabel(aqi: Int): String = "AQI $aqi ${aqiRating(aqi)}"

    fun weatherAlertSeverityLabel(severity: WeatherAlertSeverity): String = when (severity) {
        WeatherAlertSeverity.Moderate -> weatherAlertModerate
        WeatherAlertSeverity.Severe -> weatherAlertSevere
        WeatherAlertSeverity.Extreme -> weatherAlertExtreme
    }

    fun weatherAlertTitle(kind: WeatherAlertKind, severity: WeatherAlertSeverity): String = when (kind) {
        WeatherAlertKind.Heat -> when (severity) {
            WeatherAlertSeverity.Moderate -> weatherAlertHeatModerate
            WeatherAlertSeverity.Severe -> weatherAlertHeatSevere
            WeatherAlertSeverity.Extreme -> weatherAlertHeatExtreme
        }
        WeatherAlertKind.Rain -> when (severity) {
            WeatherAlertSeverity.Moderate -> weatherAlertRainModerate
            WeatherAlertSeverity.Severe -> weatherAlertRainSevere
            WeatherAlertSeverity.Extreme -> weatherAlertRainExtreme
        }
        WeatherAlertKind.Storm -> when (severity) {
            WeatherAlertSeverity.Moderate -> weatherAlertStormModerate
            WeatherAlertSeverity.Severe -> weatherAlertStormSevere
            WeatherAlertSeverity.Extreme -> weatherAlertStormExtreme
        }
        WeatherAlertKind.Wind -> when (severity) {
            WeatherAlertSeverity.Moderate -> weatherAlertWindModerate
            WeatherAlertSeverity.Severe -> weatherAlertWindSevere
            WeatherAlertSeverity.Extreme -> weatherAlertWindExtreme
        }
        WeatherAlertKind.Cold -> when (severity) {
            WeatherAlertSeverity.Moderate -> weatherAlertColdModerate
            WeatherAlertSeverity.Severe -> weatherAlertColdSevere
            WeatherAlertSeverity.Extreme -> weatherAlertColdExtreme
        }
        WeatherAlertKind.Snow -> when (severity) {
            WeatherAlertSeverity.Moderate -> weatherAlertSnowModerate
            WeatherAlertSeverity.Severe -> weatherAlertSnowSevere
            WeatherAlertSeverity.Extreme -> weatherAlertSnowExtreme
        }
        WeatherAlertKind.Aqi -> when (severity) {
            WeatherAlertSeverity.Moderate -> weatherAlertAqiModerate
            WeatherAlertSeverity.Severe -> weatherAlertAqiSevere
            WeatherAlertSeverity.Extreme -> weatherAlertAqiExtreme
        }
    }

    fun formatDisplayDate(isoDate: String): String {
        val p = GeoMath.parseIsoDate(isoDate) ?: return isoDate
        val dow = GeoMath.dayOfWeekMonday0(p.first, p.second, p.third)
        val wd = weekdayAbbrev.getOrElse(dow) { "" }
        val mo = monthShort.getOrElse(p.second - 1) { "" }
        return if (this === Strings.IT) {
            "$wd ${p.third} $mo ${p.first}"
        } else {
            "$wd, $mo ${p.third}, ${p.first}"
        }
    }
}

object Strings {
    fun forLocale(locale: AppLocale): AppStrings = when (locale) {
        AppLocale.En -> EN
        AppLocale.It -> IT
    }

    val EN: AppStrings = EnStrings
    val IT: AppStrings = ItStrings

    private object EnStrings : AppStrings() {
        override val appTitle = "Bologna Wi-Fi Map"
        override val openDataAlt = "Open Data Bologna"
        override val themeLabel = "Appearance"
        override val themeDesc = "Choose light, dark, or match your system preference"
        override val themeSystem = "Auto"
        override val themeLight = "Light"
        override val themeDark = "Dark"
        override val openDataTitle = "What is Open Data?"
        override val openDataIntro = "Open Data is public information published freely by institutions under open licenses, so anyone can access, analyze, verify, and build services on top of it without restrictions."
        override val openDataBolognaDetail = "Every metric on this map comes directly from Comune di Bologna's public Wi-Fi Open Data, already anonymized and aggregated by zone before publication. Measurements span 81 city areas since 2021 and sync daily, though they are not live: upstream datasets are published with a 2 to 4 day delay."
        override val openDataDatasetsTitle = "Comune di Bologna Open Data"
        override val datasetCrowdingTitle = "Crowding (Affollamento)"
        override val datasetCrowding = "Average simultaneous presence measured inside each Wi-Fi area every hour."
        override val datasetAttendanceTitle = "Attendance (Affluenza)"
        override val datasetAttendance = "Total hourly footfall passing through each public coverage zone."
        override val datasetMovementsTitle = "Movements Matrix (Matrice Spostamenti)"
        override val datasetMovements = "Hourly trips and median travel times recorded between pairs of zones."
        override val externalWeatherTitle = "Additional Weather Source"
        override val datasetWeatherTitle = "Historical Weather & Air Quality (Open-Meteo)"
        override val datasetWeather = "Hourly Bologna temperature, rainfall, sky conditions, and European AQI from Open-Meteo's independent ERA5 and CAMS archives (CC BY 4.0)."
        override val visitOpenMeteo = "Visit Open-Meteo"
        override val visitPortal = "Visit Open Data Bologna"
        override val guideTitle = "Bologna Wi-Fi Map Guide"
        override val tabGuide = "Guide"
        override val tabAbout = "About"
        override val guideSubtitle = "Explore how crowds gather and move across 81 Bologna public Wi-Fi zones, hour by hour since 2021 (published with a 2 to 4 day delay)."
        override val viewsTitle = "Map Views"
        override val areasDesc = "All 81 Wi-Fi coverage zones across Bologna. Tap any polygon to inspect its daily and yearly activity."
        override val crowdingDesc = "Simultaneous density per zone. Brighter orange and a warm glow highlight the busiest spots."
        override val attendanceDesc = "Hourly footfall passing through each zone, accented by expanding ripple rings."
        override val passengersDesc = "Hourly trips between zones. Darker zones are filling up, while lighter zones are emptying out."
        override val mediansDesc = "Median travel time between zones. Tap a route to view street distance and estimated travel speed."
        override val controlsTitle = "Controls & Tips"
        override val tipTimeMachineTitle = "TimeMachine & Timelapse"
        override val tipTimeMachine = "Drag or fling the bottom bar, tap left or right to step, switch between Day and Year, or press Play."
        override val tipPacketsTitle = "Street Arteries & Flows"
        override val tipPackets = "Switch between real street arteries, hybrid routes, or curved arcs in Settings. Packet density and pace reflect volume and speed."
        override val tipInteractTitle = "3D Skyline & Charts"
        override val tipInteract = "Tap 3D for the living skyline, rotate freely with two fingers or tap the compass, and tap any area or route to scrub interactive charts."
        override val aboutTitle = "About & Credits"
        override val aboutStory = "Originally created in 2025 as my BSc thesis in Computer Science & Software Engineering, and modernized into a source-available, self-hosted urban digital twin to help people better understand the pulse, rhythms, and mobility of their own city."
        override val statZonesValue = "81"
        override val statZonesLabel = "Wi-Fi zones"
        override val statArchiveValue = "2021+"
        override val statArchiveLabel = "Hourly archive"
        override val statSyncValue = "Daily"
        override val statSyncLabel = "Auto updates"
        override val archTitle = "Under the Hood"
        override val archMapsTitle = "Interactive 3D Maps"
        override val archMapsDesc = "MapLibre Native powered by self-hosted PMTiles vectors, 3D terrain relief, and 20 cm/px Emilia-Romagna aerial imagery."
        override val archStackTitle = "Native Multiplatform Stack"
        override val archStackDesc = "Shared Kotlin Multiplatform core with native Jetpack Compose on Android, SwiftUI on iOS, and Cloudflare Workers edge storage."
        override val archPrivacyTitle = "Privacy-first"
        override val archPrivacyDesc = "Zero ads, zero analytics, and zero tracking. All Wi-Fi metrics arrive already anonymized from Bologna Open Data, and cached days stay strictly on your device."
        override val sourceCode = "Source code"
        override val followGithub = "Follow me on GitHub"
        override val attributionsLabel = "Map & Data Attributions"
        override val copyrightLine = "v2.0 · © 2025–2026 Francesco Valentini · All Rights Reserved"
        override val gotIt = "Got it"
        override val viewAreas = "Areas"
        override val viewCrowding = "Crowding"
        override val viewAttendance = "Attendance"
        override val viewMovements = "Passengers"
        override val viewMovementsTitle = "Movements"
        override val viewMedians = "Medians"
        override val mapStyleTitle = "Map style"
        override val layerStreets = "Streets"
        override val layerSatellite = "Satellite"
        override val layerTerrain = "Terrain"
        override val resetNorth = "Reset North"
        override val tmDay = "Day"
        override val tmYear = "Year"
        override val tmLatest = "Latest"
        override val tmPlay = "Play timelapse"
        override val tmPause = "Pause timelapse"
        override val settingsTitle = "Map settings"
        override val languageLabel = "Language"
        override val languageDesc = "Defaults to your device language"
        override val use24HourTimeLabel = "24-hour time"
        override val use24HourTimeDesc = "Show 24-hour times (14:00) instead of 12-hour format (2 PM)"
        override val showFeelsLikeTildeLabel = "Mark feels-like temperature"
        override val showFeelsLikeTildeDesc = "Prefix feels-like temperature with ~ on weather badges (e.g. ~39°C)"
        override val dataModeLabel = "Data transitions"
        override val dataModeDesc = "Interpolate smoothly minute-by-minute between hours or show raw hourly values"
        override val rawHourly = "Raw hourly"
        override val interpolated = "Interpolated"
        override val timeScrubLabel = "Time scrubbing"
        override val timeScrubDesc = "Scroll every minute (e.g. 17:50) when interpolated, or snap to discrete hours"
        override val continuous = "Continuous"
        override val discreteHours = "Discrete hours"
        override val movementStyleLabel = "Movement paths"
        override val movementStyleDesc = "Aggregate flows onto real Bologna streets, show street path on click, or use classic arcs"
        override val modeArteries = "Streets"
        override val modeHybrid = "Hybrid"
        override val modeArcs = "Arcs"
        override val fullStreetWidthLabel = "Full street width"
        override val fullStreetWidthDesc = "Scale street paths to match real street widths when legible"
        override val placeLabelsLabel = "Place labels"
        override val placeLabelsDesc = "Show restaurants, shops, landmarks, and icons on the map"
        override val corridorFlow = "corridor flow"
        override val unnamedStreet = "Pedestrian corridor"
        override val skyline3dLabel = "3D Living Skyline"
        override val skyline3dDesc = "Extrude Wi-Fi zones vertically based on activity across all 4 data views"
        override val ambientLabel = "Ambient animations"
        override val ambientDesc = "Crowding glow, attendance ripples, and directional movement packets"
        override val timelapseSpeedLabel = "Timelapse speed"
        override val aboutLinkDesc = "Story, source code & map attributions"
        override val pickerDateTab = "Date"
        override val pickerTimeTab = "Time"
        override val pickerCalendarTab = "Calendar"
        override val pickerMomentsTab = "Moments"
        override val pickerMomentsSubtitle = "Iconic days from Bologna's 2021-2026 archive"
        override val pickerMomentUnavailable = "Not loaded yet"
        override val pickerMomentBackfillHint = "Older moments unlock automatically as historical backfill completes."
        override val pickerLatest = "Latest"
        override val pickerNow = "Now"
        override val pickerDone = "Done"
        override val pickerHour = "Hour"
        override val pickerMinutes = "Minutes"
        override val pickerDialMode = "Switch to clock dial"
        override val pickerKeyboardMode = "Switch to keyboard input"
        override val pickerMinutesLocked = "Minutes fixed to :00 in hourly mode"
        override val pickerChooseYearMonth = "Choose year & month"
        override val pickerNight = "Night"
        override val pickerMorning = "Morning"
        override val pickerAfternoon = "Afternoon"
        override val pickerEvening = "Evening"
        override val weekdayShort = listOf("M", "T", "W", "T", "F", "S", "S")
        override val weekdayAbbrev = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        override val monthNames = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December",
        )
        override val monthShort = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        override val hourlyProfile = "Daily profile"
        override val yearlyProfile = "Yearly daily peak"
        override val yearlyFlow = "Yearly daily flow"
        override val chartDay = "Day"
        override val chartYear = "Year"
        override val yearlyMax = "Daily max"
        override val tapHourHint = "Tap chart to scrub time"
        override val tapDateHint = "Tap chart to jump to date"
        override val crowding = "Crowding"
        override val attendance = "Attendance"
        override val passengers = "Passengers"
        override val medianTime = "Median time"
        override val peak = "Peak"
        override val average = "Avg"
        override val dailyTotal = "Daily total"
        override val noData = "No data"
        override val topConnectionsAt = "Active connections at"
        override val noConnections = "No recorded movements for this hour"
        override val netFlow = "Net flow"
        override val filling = "Filling"
        override val emptying = "Emptying"
        override val balanced = "Balanced"
        override val inflow = "In"
        override val outflow = "Out"
        override val streetDistance = "Street distance"
        override val directDistance = "Direct distance"
        override val avgSpeed = "Est. speed"
        override val fromBadge = "FROM"
        override val toBadge = "TO"
        override val totalTrips = "Total flow"
        override val hourlyFlow = "Daily zone flow"
        override val swapDirection = "Swap direction"
        override val typicalWeekdayTemplate = "Typical {day}"
        override val noDataTemplate = "No {metric} data for this date"
        override val notPublishedTemplate = "{metric} data not published yet"
        override val jumpToLatest = "Jump to latest"
        override val fetchErrorTemplate = "Couldn't load data. Check your connection."
        override val retry = "Retry"
        override val fetchingData = "Loading map data…"
        override val chartLoading = "Loading yearly chart…"
        override val legalTitle = "Legal & Credits"
        override val privacyTab = "Privacy"
        override val termsTab = "Terms & License"
        override val thanksTab = "Thank You"
        override val privacyTitle = "Privacy Policy"
        override val privacyUpdated = "Last updated: December 2026"
        override val privacyZeroTitle = "Zero tracking, zero ads"
        override val privacyZeroBody = "Bologna Wi-Fi Map does not use user accounts, advertising SDKs, or third-party analytics. No personal profile or usage history is ever collected or sold."
        override val privacyLocalTitle = "On-device storage only"
        override val privacyLocalBody = "Your preferences (theme, language, animation settings) and previously visited dates and charts are cached locally on your device purely for faster loads. This data never leaves your device."
        override val privacyEdgeTitle = "Network & hosting infrastructure"
        override val privacyEdgeBody = "The API and self-hosted map tiles are delivered through Cloudflare. Standard HTTP request metadata (such as IP address and request headers) is transiently processed by Cloudflare solely for routing, DDoS mitigation, and security."
        override val privacyDataTitle = "Public Wi-Fi data anonymity"
        override val privacyDataBody = "All crowding, attendance, and movement figures are sourced directly from Comune di Bologna's public Open Data portal and are already anonymized and aggregated at zone level prior to publication."
        override val termsTitle = "Terms & Copyright License"
        override val termsLicenseTitle = "Copyright & Source-Available License"
        override val termsLicenseBody = "© 2025–2026 Francesco Valentini. All Rights Reserved. The repository is publicly visible on GitHub as source-available code for inspection, transparency, and portfolio review only. Copying, redistributing, hosting, or creating derivative works without prior written permission is not permitted."
        override val termsDisclaimerTitle = "Informational use & disclaimer"
        override val termsDisclaimerBody = "This is an independent civic and educational project and is not affiliated with or endorsed by Comune di Bologna. Data is provided 'as is' as published upstream (typically with a 2–4 day delay) and may include sensor gaps or rounding. Do not rely on it for safety-critical or commercial decisions."
        override val termsThirdPartyTitle = "Third-party licenses"
        override val termsThirdPartyBody = "Public datasets (Comune di Bologna Open Data, AGEA Regione Emilia-Romagna, Open-Meteo CC BY 4.0) and open-source libraries (MapLibre Native, Protomaps, OpenStreetMap, Mapterhorn, Kotlin, Ktor) remain governed by their respective open licenses."
        override val termsContactTitle = "Contact & Bug Reports"
        override val termsContactBody = "Have feedback, noticed a bug, or want to get in touch regarding licensing? Open an issue directly on GitHub."
        override val openGithubIssues = "Open GitHub Issues"
        override val thanksTitle = "Thank You & Acknowledgements"
        override val thanksIntro = "Bologna Wi-Fi Map wouldn't exist without open public data and the extraordinary open-source mapping communities."
        override val thanksOpenDataTitle = "Public Open Data"
        override val thanksOpenDataBody = "Thank you to Comune di Bologna's Open Data team for maintaining public, machine-readable urban Wi-Fi datasets since 2021, to Open-Meteo for open historical weather reanalysis, and to Regione Emilia-Romagna Geoportale & AGEA for high-resolution 20 cm/px aerial orthophotos."
        override val thanksMapsTitle = "Open Mapping Community"
        override val thanksMapsBody = "Deep gratitude to OpenStreetMap contributors around the world, Protomaps for the PMTiles specification and vector basemaps, Mapterhorn for open terrain elevation tiles, and MapLibre Native for GPU-accelerated open cartography."
        override val thanksEcosystemTitle = "Open-Source Tools"
        override val thanksEcosystemBody = "Built on the shoulders of Kotlin Multiplatform, Jetpack Compose, SwiftUI, Ktor, Hono, and the broader open-source ecosystem."
        override val close = "Close"
        override val weatherClear = "Clear sky"
        override val weatherPartlyCloudy = "Partly cloudy"
        override val weatherCloudy = "Overcast"
        override val weatherFog = "Fog"
        override val weatherDrizzle = "Drizzle"
        override val weatherRain = "Rain"
        override val weatherSnow = "Snow"
        override val weatherStorm = "Thunderstorm"
        override val aqiGood = "Good"
        override val aqiFair = "Fair"
        override val aqiModerate = "Moderate"
        override val aqiPoor = "Poor"
        override val aqiVeryPoor = "Very poor"
        override val aqiExtremelyPoor = "Extremely poor"
        override val weatherModalTitle = "Weather & Air Quality"
        override val weatherHourlyTitle = "Hourly weather"
        override val weatherAqiTitle = "European Air Quality Index"
        override val weatherAqiScaleLabel = "EEA scale"
        override val weatherMinMax = "Day range"
        override val weatherPrecipitation = "Precipitation"
        override val weatherHumidity = "Humidity"
        override val weatherWind = "Wind"
        override val weatherActualTemp = "Actual"
        override val weatherFeelsLike = "Feels like"
        override val weatherSwitchTempMode = "Switch between actual and feels-like temperature"
        override val weatherDayTotal = "Day total"
        override val weatherNoRain = "Dry"
        override val weatherTapHourHint = "Tap any hour to inspect"
        override val weatherAttribution = "Weather & air quality by Open-Meteo.com"
        override val weatherAlertModerate = "Moderate"
        override val weatherAlertSevere = "Severe"
        override val weatherAlertExtreme = "Extreme"
        override val weatherAlertHeatModerate = "Heat advisory"
        override val weatherAlertHeatSevere = "Heatwave"
        override val weatherAlertHeatExtreme = "Extreme heat"
        override val weatherAlertRainModerate = "Heavy rain"
        override val weatherAlertRainSevere = "Severe rainfall"
        override val weatherAlertRainExtreme = "Extreme rainfall"
        override val weatherAlertStormModerate = "Thunderstorm"
        override val weatherAlertStormSevere = "Severe storm"
        override val weatherAlertStormExtreme = "Extreme storm"
        override val weatherAlertWindModerate = "Strong wind"
        override val weatherAlertWindSevere = "Severe wind"
        override val weatherAlertWindExtreme = "Extreme wind"
        override val weatherAlertColdModerate = "Freeze advisory"
        override val weatherAlertColdSevere = "Severe freeze"
        override val weatherAlertColdExtreme = "Extreme cold"
        override val weatherAlertSnowModerate = "Snowfall"
        override val weatherAlertSnowSevere = "Heavy snow"
        override val weatherAlertSnowExtreme = "Extreme snow"
        override val weatherAlertAqiModerate = "Poor air quality"
        override val weatherAlertAqiSevere = "Very poor air quality"
        override val weatherAlertAqiExtreme = "Hazardous air quality"
        override val shareButton = "Share"
        override val shareMapTooltip = "Share current map view"
        override val shareDetailsTooltip = "Share link"
        override val shareModalTitle = "Share view"
        override val shareLinkLabel = "Share link"
        override val shareCopyLinkLabel = "Copy link"
        override val shareImageLabel = "Share snapshot"
        override val shareRendering = "Preparing snapshot..."
        override val shareShowPlaceLabels = "Show place labels"
        override val shareCopied = "Link copied to clipboard"
        override val shareTimelapseTitle = "Timelapse video"
        override val shareTimelapseFullDay = "Full day"
        override val shareTimelapseInterval = "Interval"
        override val shareTimelapseFrom = "From"
        override val shareTimelapseTo = "To"
        override val shareExportTimelapse = "Export timelapse"
        override val shareShareTimelapse = "Share timelapse"
        override val shareRecordingTimelapse = "Recording timelapse..."
        override val shareEncodingTimelapse = "Finalizing video..."
        override val shareTimelapseCancel = "Cancel"
        override val shareTimelapseSaved = "Timelapse video saved"
        override val shareTimelapseFailed = "Could not export timelapse"
        override val shareTimelapseAreasHint = "Switch to Crowding, Attendance, Movements, or Medians to export a timelapse."
        override val searchOpenTooltip = "Search zones"
        override val searchTitle = "Explore Bologna"
        override val searchPlaceholder = "Search 81 Wi-Fi zones..."
        override val searchBusiestZonesAt = "Busiest zones at"
        override val searchBusiestRoutesAt = "Busiest routes at"
        override val searchSlowestRoutesAt = "Longest travel times at"
        override val searchAllZones = "All Wi-Fi zones"
        override val searchMatchingZones = "Matching zones"
        override val searchNoMatches = "No Wi-Fi zones match your search."
        override val searchNoActivityHint = "No activity recorded for this time. Browse all 81 zones below."
        override val searchClear = "Clear search"
    }

    private object ItStrings : AppStrings() {
        override val appTitle = "Bologna Wi-Fi Map"
        override val openDataAlt = "Open Data Bologna"
        override val themeLabel = "Aspetto"
        override val themeDesc = "Scegli chiaro, scuro o segui il tema di sistema"
        override val themeSystem = "Auto"
        override val themeLight = "Chiaro"
        override val themeDark = "Scuro"
        override val openDataTitle = "Cosa sono gli Open Data?"
        override val openDataIntro = "Gli Open Data sono dati pubblici rilasciati liberamente dalle istituzioni con licenze aperte, così che chiunque possa consultarli, analizzarli, verificarli e costruirci servizi senza restrizioni."
        override val openDataBolognaDetail = "Ogni metrica su questa mappa proviene direttamente dagli Open Data del Wi-Fi pubblico del Comune di Bologna, già anonimizzati e aggregati per zona prima della pubblicazione. I dati coprono 81 aree cittadine dal 2021 e vengono sincronizzati ogni giorno, ma non sono in tempo reale: vengono pubblicati alla fonte con 2–4 giorni di ritardo."
        override val openDataDatasetsTitle = "Open Data Comune di Bologna"
        override val datasetCrowdingTitle = "Affollamento"
        override val datasetCrowding = "Presenza media simultanea rilevata ogni ora all'interno di ciascuna area Wi-Fi."
        override val datasetAttendanceTitle = "Affluenza"
        override val datasetAttendance = "Passaggi orari complessivi registrati in ogni zona di copertura pubblica."
        override val datasetMovementsTitle = "Matrice Spostamenti"
        override val datasetMovements = "Transiti orari e tempi mediani di percorrenza registrati tra coppie di zone."
        override val externalWeatherTitle = "Fonte Meteo Aggiuntiva"
        override val datasetWeatherTitle = "Meteo Storico e Qualità dell'Aria (Open-Meteo)"
        override val datasetWeather = "Temperatura oraria, precipitazioni, condizioni meteo e indice europeo AQI su Bologna dagli archivi indipendenti ERA5 e CAMS di Open-Meteo (CC BY 4.0)."
        override val visitOpenMeteo = "Visita Open-Meteo"
        override val visitPortal = "Visita Open Data Bologna"
        override val guideTitle = "Guida a Bologna Wi-Fi Map"
        override val tabGuide = "Guida"
        override val tabAbout = "Info"
        override val guideSubtitle = "Esplora come le persone si radunano e si spostano tra le 81 aree del Wi-Fi pubblico di Bologna, ora per ora dal 2021 (pubblicati con 2–4 giorni di ritardo)."
        override val viewsTitle = "Viste della mappa"
        override val areasDesc = "Tutte le 81 aree di copertura Wi-Fi di Bologna. Tocca un poligono per aprire i profili giornalieri e annuali."
        override val crowdingDesc = "Densità simultanea per zona. Arancione più intenso e un bagliore caldo evidenziano i punti più affollati."
        override val attendanceDesc = "Passaggi orari in ogni area, accompagnati da anelli concentrici in espansione."
        override val passengersDesc = "Spostamenti orari tra aree. Le zone più scure si stanno riempiendo, mentre quelle più chiare si stanno svuotando."
        override val mediansDesc = "Tempo mediano di percorrenza tra zone. Tocca un percorso per vedere distanza su strada e velocità stimata."
        override val controlsTitle = "Controlli e suggerimenti"
        override val tipTimeMachineTitle = "TimeMachine e Timelapse"
        override val tipTimeMachine = "Trascina la barra in basso, tocca sinistra o destra per avanzare, passa tra Giorno e Anno o premi Play."
        override val tipPacketsTitle = "Arterie stradali e flussi"
        override val tipPackets = "Scegli tra strade reali, modalità ibrida o archi curvi nelle Impostazioni. Densità e ritmo dei pacchetti riflettono volume e velocità."
        override val tipInteractTitle = "Skyline 3D e Grafici"
        override val tipInteract = "Attiva il 3D per lo skyline animato, ruota liberamente con due dita o tocca la bussola e tocca un'area o un percorso per esplorare i grafici."
        override val aboutTitle = "Info e Crediti"
        override val aboutStory = "Nato nel 2025 come mia tesi di laurea triennale in Informatica e Ingegneria del Software, poi modernizzato in un gemello digitale urbano a codice pubblico e self-hosted, pensato per permettere alle persone di conoscere meglio i ritmi, i flussi e la mobilità della propria città."
        override val statZonesValue = "81"
        override val statZonesLabel = "Aree Wi-Fi"
        override val statArchiveValue = "2021+"
        override val statArchiveLabel = "Archivio orario"
        override val statSyncValue = "Ogni giorno"
        override val statSyncLabel = "Sync automatico"
        override val archTitle = "Sotto il cofano"
        override val archMapsTitle = "Mappe 3D interattive"
        override val archMapsDesc = "MapLibre Native con tile vettoriali PMTiles self-hosted, rilievo 3D e ortofoto Emilia-Romagna a 20 cm/px."
        override val archStackTitle = "Architettura Multiplatform"
        override val archStackDesc = "Core condiviso in Kotlin Multiplatform con Jetpack Compose su Android, SwiftUI su iOS e storage Edge Cloudflare."
        override val archPrivacyTitle = "Privacy al primo posto"
        override val archPrivacyDesc = "Zero pubblicità, zero tracciamento e zero account. I dati Wi-Fi arrivano già anonimizzati da Open Data Bologna, e la cache resta solo sul tuo dispositivo."
        override val sourceCode = "Codice sorgente"
        override val followGithub = "Seguimi su GitHub"
        override val attributionsLabel = "Attribuzioni Mappa e Dati"
        override val copyrightLine = "v2.0 · © 2025–2026 Francesco Valentini · Tutti i diritti riservati"
        override val gotIt = "Capito"
        override val viewAreas = "Aree"
        override val viewCrowding = "Affollamento"
        override val viewAttendance = "Affluenza"
        override val viewMovements = "Spostamenti"
        override val viewMovementsTitle = "Spostamenti"
        override val viewMedians = "Mediane"
        override val mapStyleTitle = "Stile mappa"
        override val layerStreets = "Strade"
        override val layerSatellite = "Satellite"
        override val layerTerrain = "Rilievo"
        override val resetNorth = "Allinea a Nord"
        override val tmDay = "Giorno"
        override val tmYear = "Anno"
        override val tmLatest = "Recenti"
        override val tmPlay = "Avvia timelapse"
        override val tmPause = "Metti in pausa"
        override val settingsTitle = "Impostazioni mappa"
        override val languageLabel = "Lingua"
        override val languageDesc = "Segue automaticamente la lingua del dispositivo"
        override val use24HourTimeLabel = "Formato 24 ore"
        override val use24HourTimeDesc = "Mostra l'orario a 24 ore (14:00) invece del formato a 12 ore (2 PM)"
        override val showFeelsLikeTildeLabel = "Indica temperatura percepita"
        override val showFeelsLikeTildeDesc = "Mostra ~ davanti alla temperatura percepita nei badge meteo (es. ~39°C)"
        override val dataModeLabel = "Transizioni dati"
        override val dataModeDesc = "Interpola fluidamente minuto per minuto oppure mostra i valori orari grezzi"
        override val rawHourly = "Orari grezzi"
        override val interpolated = "Interpolati"
        override val timeScrubLabel = "Scorrimento orario"
        override val timeScrubDesc = "Scorri ogni minuto (es. 17:50) con interpolazione, oppure resta su ore discrete"
        override val continuous = "Continuo"
        override val discreteHours = "Ore discrete"
        override val movementStyleLabel = "Tracciati spostamenti"
        override val movementStyleDesc = "Aggrega i flussi sulle vere strade di Bologna, mostra il percorso su strada al tocco o usa gli archi classici"
        override val modeArteries = "Strade"
        override val modeHybrid = "Ibrido"
        override val modeArcs = "Archi"
        override val fullStreetWidthLabel = "Larghezza reale strade"
        override val fullStreetWidthDesc = "Scala i percorsi alla larghezza reale della strada quando leggibile"
        override val placeLabelsLabel = "Etichette luoghi"
        override val placeLabelsDesc = "Mostra ristoranti, negozi, luoghi di interesse e icone sulla mappa"
        override val corridorFlow = "flusso su strada"
        override val unnamedStreet = "Percorso pedonale"
        override val skyline3dLabel = "Skyline 3D animato"
        override val skyline3dDesc = "Estrude verticalmente le aree Wi-Fi in base all'attività in tutte e 4 le viste"
        override val ambientLabel = "Animazioni ambientali"
        override val ambientDesc = "Bagliore affollamento, onde di affluenza e pacchetti sugli spostamenti"
        override val timelapseSpeedLabel = "Velocità timelapse"
        override val aboutLinkDesc = "Storia, codice sorgente e attribuzioni"
        override val pickerDateTab = "Data"
        override val pickerTimeTab = "Ora"
        override val pickerCalendarTab = "Calendario"
        override val pickerMomentsTab = "Momenti"
        override val pickerMomentsSubtitle = "Giornate iconiche dall'archivio di Bologna 2021-2026"
        override val pickerMomentUnavailable = "Non ancora caricato"
        override val pickerMomentBackfillHint = "I momenti meno recenti si sbloccano automaticamente al termine del caricamento storico."
        override val pickerLatest = "Ultimi dati"
        override val pickerNow = "Ora attuale"
        override val pickerDone = "Fatto"
        override val pickerHour = "Ora"
        override val pickerMinutes = "Minuti"
        override val pickerDialMode = "Passa all'orologio"
        override val pickerKeyboardMode = "Inserimento manuale"
        override val pickerMinutesLocked = "Minuti fissi su :00 in modalità oraria"
        override val pickerChooseYearMonth = "Scegli anno e mese"
        override val pickerNight = "Notte"
        override val pickerMorning = "Mattina"
        override val pickerAfternoon = "Pomeriggio"
        override val pickerEvening = "Sera"
        override val weekdayShort = listOf("L", "M", "M", "G", "V", "S", "D")
        override val weekdayAbbrev = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
        override val monthNames = listOf(
            "Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno",
            "Luglio", "Agosto", "Settembre", "Ottobre", "Novembre", "Dicembre",
        )
        override val monthShort = listOf("Gen", "Feb", "Mar", "Apr", "Mag", "Giu", "Lug", "Ago", "Set", "Ott", "Nov", "Dic")
        override val hourlyProfile = "Profilo giornaliero"
        override val yearlyProfile = "Picco giornaliero annuo"
        override val yearlyFlow = "Flusso giornaliero annuo"
        override val chartDay = "Giorno"
        override val chartYear = "Anno"
        override val yearlyMax = "Max giorno"
        override val tapHourHint = "Tocca il grafico per cambiare orario"
        override val tapDateHint = "Tocca il grafico per cambiare giorno"
        override val crowding = "Affollamento"
        override val attendance = "Affluenza"
        override val passengers = "Passaggi"
        override val medianTime = "Tempo mediano"
        override val peak = "Picco"
        override val average = "Media"
        override val dailyTotal = "Totale giorno"
        override val noData = "Nessun dato"
        override val topConnectionsAt = "Connessioni attive alle"
        override val noConnections = "Nessuno spostamento registrato in quest'ora"
        override val netFlow = "Flusso netto"
        override val filling = "In aumento"
        override val emptying = "In calo"
        override val balanced = "Bilanciato"
        override val inflow = "Entrata"
        override val outflow = "Uscita"
        override val streetDistance = "Su strada"
        override val directDistance = "In linea d'aria"
        override val avgSpeed = "Velocità stim."
        override val fromBadge = "DA"
        override val toBadge = "A"
        override val totalTrips = "Flusso totale"
        override val hourlyFlow = "Flusso giornaliero"
        override val swapDirection = "Inverti direzione"
        override val typicalWeekdayTemplate = "{day} tipico"
        override val noDataTemplate = "Nessun dato di {metric} per questa data"
        override val notPublishedTemplate = "Dati di {metric} non ancora pubblicati"
        override val jumpToLatest = "Vai agli ultimi"
        override val fetchErrorTemplate = "Impossibile caricare i dati. Controlla la rete."
        override val retry = "Riprova"
        override val fetchingData = "Caricamento dati mappa…"
        override val chartLoading = "Caricamento grafico annuale…"
        override val legalTitle = "Note legali e Crediti"
        override val privacyTab = "Privacy"
        override val termsTab = "Termini e Licenza"
        override val thanksTab = "Ringraziamenti"
        override val privacyTitle = "Informativa sulla Privacy"
        override val privacyUpdated = "Ultimo aggiornamento: dicembre 2026"
        override val privacyZeroTitle = "Zero tracciamento, zero pubblicità"
        override val privacyZeroBody = "Bologna Wi-Fi Map non utilizza account utente, SDK pubblicitari né analytics di terze parti. Nessun profilo personale o cronologia viene raccolto o venduto."
        override val privacyLocalTitle = "Solo memoria locale sul dispositivo"
        override val privacyLocalBody = "Le tue preferenze (tema, lingua, animazioni), i giorni visitati e i grafici restano salvati solo sul tuo dispositivo per velocizzare il caricamento. Questi dati non lasciano mai il tuo dispositivo."
        override val privacyEdgeTitle = "Rete e infrastruttura di hosting"
        override val privacyEdgeBody = "Le API e le tile della mappa self-hosted sono distribuite tramite Cloudflare. I normali metadati di rete HTTP (come indirizzo IP e header) sono elaborati temporaneamente da Cloudflare esclusivamente per instradamento, protezione DDoS e sicurezza."
        override val privacyDataTitle = "Anonimato dei dati Wi-Fi pubblici"
        override val privacyDataBody = "Tutti i valori di affollamento, affluenza e spostamenti provengono direttamente dal portale Open Data del Comune di Bologna e sono già anonimizzati e aggregati per zona prima della pubblicazione."
        override val termsTitle = "Termini e Licenza d'uso"
        override val termsLicenseTitle = "Copyright e licenza Source-Available"
        override val termsLicenseBody = "© 2025–2026 Francesco Valentini. Tutti i diritti riservati. Il repository è visibile pubblicamente su GitHub (source-available) esclusivamente a scopo di consultazione, trasparenza e portfolio. Non è consentito copiare, ridistribuire, ospitare o creare opere derivate senza autorizzazione scritta."
        override val termsDisclaimerTitle = "Scopo informativo ed esclusione di responsabilità"
        override val termsDisclaimerBody = "Questo è un progetto civico ed educativo indipendente e non è affiliato né sponsorizzato dal Comune di Bologna. I dati sono forniti 'così come sono' secondo pubblicazione alla fonte (in genere con 2–4 giorni di ritardo) e possono contenere lacune o arrotondamenti. Non vanno usati per scopi critici o commerciali."
        override val termsThirdPartyTitle = "Licenze di terze parti"
        override val termsThirdPartyBody = "I dataset pubblici (Open Data Comune di Bologna, AGEA Regione Emilia-Romagna, Open-Meteo CC BY 4.0) e le librerie open-source (MapLibre Native, Protomaps, OpenStreetMap, Mapterhorn, Kotlin, Ktor) restano regolati dalle rispettive licenze aperte."
        override val termsContactTitle = "Contatti e segnalazioni"
        override val termsContactBody = "Hai suggerimenti, hai trovato un bug o vuoi richiedere informazioni sulla licenza? Apri una segnalazione direttamente su GitHub."
        override val openGithubIssues = "Apri GitHub Issues"
        override val thanksTitle = "Ringraziamenti"
        override val thanksIntro = "Bologna Wi-Fi Map non sarebbe stato possibile senza gli Open Data pubblici e le straordinarie community open-source della cartografia."
        override val thanksOpenDataTitle = "Open Data pubblici"
        override val thanksOpenDataBody = "Grazie al team Open Data del Comune di Bologna per mantenere dal 2021 dataset pubblici e leggibili sul Wi-Fi cittadino, a Open-Meteo per i dati meteo storici aperti, e al Geoportale della Regione Emilia-Romagna e AGEA per le ortofoto ad alta risoluzione a 20 cm/px."
        override val thanksMapsTitle = "Community della cartografia aperta"
        override val thanksMapsBody = "Un sentito grazie ai contributori di OpenStreetMap nel mondo, a Protomaps per lo standard PMTiles e le mappe vettoriali, a Mapterhorn per i dati altimetrici 3D e a MapLibre Native per il motore cartografico GPU aperto."
        override val thanksEcosystemTitle = "Strumenti Open-Source"
        override val thanksEcosystemBody = "Costruito sulle spalle di Kotlin Multiplatform, Jetpack Compose, SwiftUI, Ktor, Hono e dell'intero ecosistema open-source."
        override val close = "Chiudi"
        override val weatherClear = "Sereno"
        override val weatherPartlyCloudy = "Parzialmente nuvoloso"
        override val weatherCloudy = "Nuvoloso"
        override val weatherFog = "Nebbia"
        override val weatherDrizzle = "Pioggerella"
        override val weatherRain = "Pioggia"
        override val weatherSnow = "Neve"
        override val weatherStorm = "Temporale"
        override val aqiGood = "Buona"
        override val aqiFair = "Discreta"
        override val aqiModerate = "Moderata"
        override val aqiPoor = "Scarsa"
        override val aqiVeryPoor = "Molto scarsa"
        override val aqiExtremelyPoor = "Pessima"
        override val weatherModalTitle = "Meteo e Qualità dell'Aria"
        override val weatherHourlyTitle = "Meteo orario"
        override val weatherAqiTitle = "Indice Europeo Qualità dell'Aria"
        override val weatherAqiScaleLabel = "Scala EEA"
        override val weatherMinMax = "Escursione giorno"
        override val weatherPrecipitation = "Precipitazioni"
        override val weatherHumidity = "Umidità"
        override val weatherWind = "Vento"
        override val weatherActualTemp = "Reale"
        override val weatherFeelsLike = "Percepita"
        override val weatherSwitchTempMode = "Alterna tra temperatura reale e percepita"
        override val weatherDayTotal = "Totale giorno"
        override val weatherNoRain = "Asciutto"
        override val weatherTapHourHint = "Tocca un'ora per selezionarla"
        override val weatherAttribution = "Dati meteo e aria da Open-Meteo.com"
        override val weatherAlertModerate = "Moderata"
        override val weatherAlertSevere = "Forte"
        override val weatherAlertExtreme = "Estrema"
        override val weatherAlertHeatModerate = "Caldo intenso"
        override val weatherAlertHeatSevere = "Ondata di calore"
        override val weatherAlertHeatExtreme = "Caldo estremo"
        override val weatherAlertRainModerate = "Pioggia intensa"
        override val weatherAlertRainSevere = "Forte nubifragio"
        override val weatherAlertRainExtreme = "Pioggia estrema"
        override val weatherAlertStormModerate = "Temporale"
        override val weatherAlertStormSevere = "Forte temporale"
        override val weatherAlertStormExtreme = "Temporale estremo"
        override val weatherAlertWindModerate = "Vento forte"
        override val weatherAlertWindSevere = "Vento molto forte"
        override val weatherAlertWindExtreme = "Vento estremo"
        override val weatherAlertColdModerate = "Gelo"
        override val weatherAlertColdSevere = "Gelo intenso"
        override val weatherAlertColdExtreme = "Freddo estremo"
        override val weatherAlertSnowModerate = "Nevicata"
        override val weatherAlertSnowSevere = "Forte nevicata"
        override val weatherAlertSnowExtreme = "Nevicata estrema"
        override val weatherAlertAqiModerate = "Aria scarsa"
        override val weatherAlertAqiSevere = "Aria molto scarsa"
        override val weatherAlertAqiExtreme = "Aria pessima"
        override val shareButton = "Condividi"
        override val shareMapTooltip = "Condividi vista mappa"
        override val shareDetailsTooltip = "Condividi link"
        override val shareModalTitle = "Condividi vista"
        override val shareLinkLabel = "Condividi link"
        override val shareCopyLinkLabel = "Copia link"
        override val shareImageLabel = "Condividi istantanea"
        override val shareRendering = "Preparazione istantanea..."
        override val shareShowPlaceLabels = "Mostra etichette luoghi"
        override val shareCopied = "Link copiato negli appunti"
        override val shareTimelapseTitle = "Video timelapse"
        override val shareTimelapseFullDay = "Giorno intero"
        override val shareTimelapseInterval = "Intervallo"
        override val shareTimelapseFrom = "Da"
        override val shareTimelapseTo = "A"
        override val shareExportTimelapse = "Esporta timelapse"
        override val shareShareTimelapse = "Condividi timelapse"
        override val shareRecordingTimelapse = "Registrazione timelapse..."
        override val shareEncodingTimelapse = "Finalizzazione video..."
        override val shareTimelapseCancel = "Annulla"
        override val shareTimelapseSaved = "Video timelapse salvato"
        override val shareTimelapseFailed = "Impossibile esportare il timelapse"
        override val shareTimelapseAreasHint = "Passa ad Affollamento, Affluenza, Spostamenti o Mediane per esportare un timelapse."
        override val searchOpenTooltip = "Cerca zone"
        override val searchTitle = "Esplora Bologna"
        override val searchPlaceholder = "Cerca tra le 81 zone Wi-Fi..."
        override val searchBusiestZonesAt = "Zone più attive alle"
        override val searchBusiestRoutesAt = "Tratte più trafficate alle"
        override val searchSlowestRoutesAt = "Tempi di percorrenza alle"
        override val searchAllZones = "Tutte le zone Wi-Fi"
        override val searchMatchingZones = "Zone trovate"
        override val searchNoMatches = "Nessuna zona Wi-Fi corrisponde alla ricerca."
        override val searchNoActivityHint = "Nessuna attività registrata a quest'ora. Sfoglia tutte le 81 zone qui sotto."
        override val searchClear = "Cancella ricerca"
    }
}
