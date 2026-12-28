package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.ActiveMovementArc
import dev.valorous.bolognawifimap.shared.model.ActiveZonePulse
import dev.valorous.bolognawifimap.shared.model.Area
import dev.valorous.bolognawifimap.shared.model.AttendanceMap
import dev.valorous.bolognawifimap.shared.model.CrowdingMap
import dev.valorous.bolognawifimap.shared.model.LonLat
import dev.valorous.bolognawifimap.shared.model.MediansMap
import dev.valorous.bolognawifimap.shared.model.MovementPathMode
import dev.valorous.bolognawifimap.shared.model.MovementsMap
import dev.valorous.bolognawifimap.shared.model.SelectedMovement
import dev.valorous.bolognawifimap.shared.model.StreetRoutesBundle
import dev.valorous.bolognawifimap.shared.model.ViewType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class AreasMapBuildResult(
    val geoJson: String,
    val pulses: List<ActiveZonePulse>,
)

data class MovementsMapBuildResult(
    val geoJson: String,
    val arcs: List<ActiveMovementArc>,
)

/**
 * Shared GeoJSON builder for Android MapLibre AND iOS MapLibre!
 * Produces identical FeatureCollections for areas, street arteries/hybrid/arcs,
 * and 60fps ambient glow/ripples/journey packets.
 */
object MapDataBuilder {

    const val EMPTY_FEATURE_COLLECTION = """{"type":"FeatureCollection","features":[]}"""

    fun buildAreasGeoJson(
        areas: List<Area>,
        view: ViewType,
        date: String,
        hour: Int,
        minute: Int,
        interpolated: Boolean,
        crowdingByDate: Map<String, CrowdingMap>,
        attendanceByDate: Map<String, AttendanceMap>,
        movementsByDate: Map<String, MovementsMap>,
        mediansByDate: Map<String, MediansMap>,
        selectedAreaId: String?,
        selectedMovement: SelectedMovement?,
    ): AreasMapBuildResult {
        val nextDate = if (hour == 23 && interpolated && minute > 0) GeoMath.calculateDate(date, 1) else null

        val zoneInflow = HashMap<String, Double>()
        val zoneOutflow = HashMap<String, Double>()

        if (view == ViewType.Movements) {
            val dailyPass = movementsByDate[date]
            val nextDayPass = nextDate?.let { movementsByDate[it] }
            if (dailyPass != null) {
                for ((fromId, destinations) in dailyPass) {
                    for ((toId, series) in destinations) {
                        if (fromId == toId) continue
                        val nextH0 = nextDayPass?.get(fromId)?.get(toId)?.firstOrNull()
                        val pass = GeoMath.sampleHourlyValue(series, hour, minute, interpolated, nextH0)
                        if (!pass.isFinite() || pass <= 0.0) continue
                        zoneOutflow[fromId] = (zoneOutflow[fromId] ?: 0.0) + pass
                        zoneInflow[toId] = (zoneInflow[toId] ?: 0.0) + pass
                    }
                }
            }
        }

        val zoneMedWeightedSum = HashMap<String, Double>()
        val zoneMedWeight = HashMap<String, Double>()

        if (view == ViewType.Medians) {
            val dailyMed = mediansByDate[date]
            val dailyPass = movementsByDate[date]
            val nextDayMed = nextDate?.let { mediansByDate[it] }
            val nextDayPass = nextDate?.let { movementsByDate[it] }
            if (dailyMed != null) {
                for ((fromId, destinations) in dailyMed) {
                    for ((toId, series) in destinations) {
                        if (fromId == toId) continue
                        val med = GeoMath.sampleHourlyMedian(
                            series = series,
                            hour = hour,
                            minute = minute,
                            interpolated = interpolated,
                            nextDayHour0 = nextDayMed?.get(fromId)?.get(toId)?.firstOrNull(),
                        )
                        if (!med.isFinite() || med <= 0.0) continue
                        val pass = GeoMath.sampleHourlyValue(
                            series = dailyPass?.get(fromId)?.get(toId),
                            hour = hour,
                            minute = minute,
                            interpolated = interpolated,
                            nextDayHour0 = nextDayPass?.get(fromId)?.get(toId)?.firstOrNull(),
                        )
                        val w = if (pass.isFinite() && pass > 0.0) pass else 1.0
                        zoneMedWeightedSum[fromId] = (zoneMedWeightedSum[fromId] ?: 0.0) + med * w
                        zoneMedWeight[fromId] = (zoneMedWeight[fromId] ?: 0.0) + w
                        zoneMedWeightedSum[toId] = (zoneMedWeightedSum[toId] ?: 0.0) + med * w
                        zoneMedWeight[toId] = (zoneMedWeight[toId] ?: 0.0) + w
                    }
                }
            }
        }

        val cosBolognaLat = cos(44.4949 * PI / 180.0)
        fun computeZoneRadiusMeters(area: Area): Double {
            if (area.coordinates.isEmpty()) return 44.0
            var sum = 0.0
            var count = 0
            for (pt in area.coordinates) {
                if (pt.size < 2) continue
                val dy = (pt[0] - area.latitude) * 111_320.0
                val dx = (pt[1] - area.longitude) * 111_320.0 * cosBolognaLat
                sum += hypot(dx, dy)
                count++
            }
            val mean = if (count > 0) sum / count else 44.0
            return mean.coerceIn(22.0, 320.0)
        }

        val pulses = ArrayList<ActiveZonePulse>()
        val features = buildJsonArray {
            for (area in areas) {
                var value = Double.NaN
                var intensity = 0.0
                var extrusionHeight = 20.0
                var opts = ColorScale.optionsFor(view, Double.NaN, false)

                when (view) {
                    ViewType.Crowding -> {
                        val nextH0 = nextDate?.let { crowdingByDate[it]?.get(area.zoneId)?.firstOrNull() }
                        value = GeoMath.sampleHourlyValue(
                            crowdingByDate[date]?.get(area.zoneId),
                            hour,
                            minute,
                            interpolated,
                            nextH0,
                        )
                        opts = ColorScale.optionsFor(view, value, false)
                        if (value.isFinite() && value > 0.0) {
                            intensity = min(1.0, sqrt(value / MaxValues.CROWDING_AREA_REF))
                            extrusionHeight = ColorScale.computeExtrusionHeight(value, MaxValues.CROWDING_AREA_REF)
                            if (intensity > 0.2) {
                                pulses.add(
                                    ActiveZonePulse(
                                        zoneId = area.zoneId,
                                        coord = LonLat(area.longitude, area.latitude),
                                        color = opts.fillColor,
                                        intensity = intensity,
                                        radiusMeters = computeZoneRadiusMeters(area),
                                    )
                                )
                            }
                        } else {
                            extrusionHeight = 6.0
                        }
                    }

                    ViewType.Attendance -> {
                        val nextH0 = nextDate?.let { attendanceByDate[it]?.get(area.zoneId)?.firstOrNull() }
                        value = GeoMath.sampleHourlyValue(
                            attendanceByDate[date]?.get(area.zoneId),
                            hour,
                            minute,
                            interpolated,
                            nextH0,
                        )
                        opts = ColorScale.optionsFor(view, value, false)
                        if (value.isFinite() && value > 0.0) {
                            intensity = min(1.0, sqrt(value / MaxValues.ATTENDANCE_AREA_REF))
                            extrusionHeight = ColorScale.computeExtrusionHeight(value, MaxValues.ATTENDANCE_AREA_REF)
                            if (intensity > 0.2) {
                                pulses.add(
                                    ActiveZonePulse(
                                        zoneId = area.zoneId,
                                        coord = LonLat(area.longitude, area.latitude),
                                        color = opts.fillColor,
                                        intensity = intensity,
                                        radiusMeters = computeZoneRadiusMeters(area),
                                    )
                                )
                            }
                        } else {
                            extrusionHeight = 6.0
                        }
                    }

                    ViewType.Movements -> {
                        val inf = zoneInflow[area.zoneId] ?: 0.0
                        val outf = zoneOutflow[area.zoneId] ?: 0.0
                        val netFlow = inf - outf
                        val totalFlow = inf + outf
                        value = if (totalFlow > 0.0) netFlow else Double.NaN
                        opts = ColorScale.movementNetFlowOptions(view, netFlow, totalFlow)
                        if (totalFlow > 0.0) {
                            intensity = min(1.0, sqrt(totalFlow / MaxValues.ZONE_TOTAL_FLOW_REF))
                            extrusionHeight = ColorScale.computeExtrusionHeight(totalFlow, MaxValues.ZONE_TOTAL_FLOW_REF)
                        } else {
                            extrusionHeight = 6.0
                        }
                    }

                    ViewType.Medians -> {
                        val wSum = zoneMedWeight[area.zoneId] ?: 0.0
                        val avgMed = if (wSum > 0.0) (zoneMedWeightedSum[area.zoneId] ?: 0.0) / wSum else Double.NaN
                        value = avgMed
                        opts = ColorScale.optionsFor(view, avgMed, false)
                        if (avgMed.isFinite() && avgMed > 0.0) {
                            intensity = min(1.0, sqrt(avgMed / MaxValues.ZONE_AVG_MEDIAN_REF))
                            extrusionHeight = ColorScale.computeExtrusionHeight(avgMed, MaxValues.ZONE_AVG_MEDIAN_REF)
                        } else {
                            extrusionHeight = 6.0
                        }
                    }

                    ViewType.Areas -> {
                        val cVal = GeoMath.sampleHourlyValue(
                            crowdingByDate[date]?.get(area.zoneId),
                            hour,
                            minute,
                            interpolated,
                            nextDate?.let { crowdingByDate[it]?.get(area.zoneId)?.firstOrNull() },
                        )
                        val aVal = GeoMath.sampleHourlyValue(
                            attendanceByDate[date]?.get(area.zoneId),
                            hour,
                            minute,
                            interpolated,
                            nextDate?.let { attendanceByDate[it]?.get(area.zoneId)?.firstOrNull() },
                        )
                        val cRatio = if (cVal.isFinite() && cVal > 0.0) cVal / MaxValues.CROWDING_AREA_REF else 0.0
                        val aRatio = if (aVal.isFinite() && aVal > 0.0) aVal / MaxValues.ATTENDANCE_AREA_REF else 0.0
                        val presenceRatio = if (cRatio > 0.0 || aRatio > 0.0) (cRatio + aRatio) / 2.0 else Double.NaN
                        value = presenceRatio
                        opts = ColorScale.overviewAreaOptions(cVal, aVal)
                        if (presenceRatio.isFinite() && presenceRatio > 0.0) {
                            intensity = min(1.0, sqrt(presenceRatio))
                            extrusionHeight = ColorScale.computeExtrusionHeight(presenceRatio, 1.0)
                        } else {
                            extrusionHeight = 6.0
                        }
                    }
                }

                val endpointRole = when {
                    selectedMovement?.fromId == area.zoneId -> "from"
                    selectedMovement?.toId == area.zoneId -> "to"
                    else -> ""
                }
                val isSelected = selectedAreaId == area.zoneId || endpointRole.isNotEmpty()

                val ring = buildRing(area.coordinates)
                if (ring.isEmpty()) continue

                add(
                    buildJsonObject {
                        put("type", "Feature")
                        put("id", area.zoneId)
                        put("properties", buildJsonObject {
                            put("zone_id", area.zoneId)
                            put("zone_name", area.zoneName)
                            put("fillColor", opts.fillColor)
                            put("strokeColor", opts.color)
                            put("fillOpacity", opts.fillOpacity)
                            put("value", if (value.isFinite()) value else -1.0)
                            put("intensity", intensity)
                            put("extrusionHeight", extrusionHeight)
                            put("selected", isSelected)
                            put("endpointRole", endpointRole)
                        })
                        put("geometry", buildJsonObject {
                            put("type", "Polygon")
                            put("coordinates", buildJsonArray { add(ring) })
                        })
                    }
                )
            }
        }

        val root = buildJsonObject {
            put("type", "FeatureCollection")
            put("features", features)
        }
        return AreasMapBuildResult(geoJson = root.toString(), pulses = pulses)
    }

    private fun buildRing(coords: List<List<Double>>): JsonArray {
        val pts = coords.filter { it.size >= 2 }.map { LonLat(it[1], it[0]) }
        if (pts.size < 3) return JsonArray(emptyList())
        return buildJsonArray {
            for (p in pts) {
                add(buildJsonArray {
                    add(JsonPrimitive(p.lon))
                    add(JsonPrimitive(p.lat))
                })
            }
            val first = pts.first()
            val last = pts.last()
            if (first.lon != last.lon || first.lat != last.lat) {
                add(buildJsonArray {
                    add(JsonPrimitive(first.lon))
                    add(JsonPrimitive(first.lat))
                })
            }
        }
    }

    private data class MovementFeatureDraft(
        val arcKey: String,
        val fromId: String,
        val toId: String,
        val fromName: String,
        val toName: String,
        val streetName: String,
        val isCorridor: Boolean,
        val color: String,
        val weight: Double,
        val streetWidthMeters: Double = 0.0,
        val value: Double,
        val medianSec: Double = 0.0,
        val speedKmh: Double = 0.0,
        val selected: Boolean,
        val dimmed: Boolean,
        val coords: List<LonLat>,
    ) {
        fun sortScore(): Double = when {
            selected -> 3.0
            dimmed -> 0.0
            else -> 1.0 + weight * 0.01
        }
    }

    private val WIDE_PLACE_PREFIXES = listOf(
        "piazza", "piazzale", "largo", "rotonda", "tangenziale",
        "autostrada", "raccordo", "svincolo", "parcheggio", "stazione",
    )
    private val NARROW_LANE_PREFIXES = listOf(
        "vicolo", "galleria", "passaggio", "corte", "chiasso",
        "voltone", "sottopass", "scal", "sentiero", "percorso",
    )
    private val BOULEVARD_PREFIXES = listOf(
        "viale", "corso", "circonvallazione", "strada maggiore",
    )

    /**
     * Estimate real-world street width (meters) for full-width street path rendering.
     * Returns 0.0 (falls back to standard compact line width) when:
     *  - the O-D endpoints are very close (< 130 m) so a wide path would swallow them, or
     *  - the corridor crosses a wide plaza/ring highway where full width would blot out the map.
     */
    fun estimateStreetWidthMeters(
        streetName: String,
        routeDistMeters: Double,
        isCorridor: Boolean,
    ): Double {
        if (routeDistMeters > 0.0 && routeDistMeters < 130.0) return 0.0
        val name = streetName.trim().lowercase()
        if (name.isNotEmpty() && WIDE_PLACE_PREFIXES.any { name == it || name.startsWith("$it ") }) {
            return 0.0
        }
        var meters = when {
            name.isNotEmpty() && NARROW_LANE_PREFIXES.any { name == it || name.startsWith("$it ") || name.startsWith(it) } -> 4.6
            name.isNotEmpty() && BOULEVARD_PREFIXES.any { name == it || name.startsWith("$it ") } -> 9.5
            name.isEmpty() -> if (isCorridor) 5.8 else 7.5
            else -> 7.5
        }
        if (routeDistMeters > 0.0) {
            val distScale = ((routeDistMeters - 110.0) / 170.0).coerceIn(0.45, 1.0)
            meters = minOf(meters * distScale, routeDistMeters * 0.045)
            if (meters < 4.0) return 0.0
        }
        return (meters * 10.0).roundToInt() / 10.0
    }

    private data class CorridorBucket(
        var passengers: Double = 0.0,
        var weightedMedianSum: Double = 0.0,
        var medianWeight: Double = 0.0,
        var weightedSpeedSum: Double = 0.0,
        var speedWeight: Double = 0.0,
        var topFromId: String = "",
        var topToId: String = "",
        var topFromName: String = "",
        var topToName: String = "",
        var topDistMeters: Double = 0.0,
        var topScore: Double = -1.0,
    )

    private data class SelectedEntry(
        val fromId: String,
        val toId: String,
        val fromArea: Area,
        val toArea: Area,
        val value: Double,
        val passengers: Double,
        val medianSeconds: Double,
    )

    fun buildMovementsGeoJson(
        areas: List<Area>,
        view: ViewType,
        date: String,
        hour: Int,
        minute: Int,
        interpolated: Boolean,
        movementsByDate: Map<String, MovementsMap>,
        mediansByDate: Map<String, MediansMap>,
        selectedMovement: SelectedMovement?,
        pathMode: MovementPathMode,
        fullStreetWidth: Boolean = false,
        streetRoutes: StreetRoutesBundle?,
        router: StreetRouter,
    ): MovementsMapBuildResult {
        if (view != ViewType.Areas && view != ViewType.Movements && view != ViewType.Medians) {
            return MovementsMapBuildResult(EMPTY_FEATURE_COLLECTION, emptyList())
        }
        val dailyMap = if (view == ViewType.Medians) mediansByDate[date] else movementsByDate[date]
        if (dailyMap == null) {
            return MovementsMapBuildResult(EMPTY_FEATURE_COLLECTION, emptyList())
        }

        val nextDate = if (hour == 23 && interpolated && minute > 0) GeoMath.calculateDate(date, 1) else null
        val nextDailyMap = nextDate?.let {
            if (view == ViewType.Medians) mediansByDate[it] else movementsByDate[it]
        }

        val areaById = areas.associateBy { it.zoneId }
        val drafts = ArrayList<MovementFeatureDraft>()
        val arcs = ArrayList<ActiveMovementArc>()
        val hasSelection = selectedMovement != null
        val effectiveMode = if (streetRoutes != null) pathMode else MovementPathMode.Arcs

        if (effectiveMode == MovementPathMode.Arteries && streetRoutes != null) {
            val buckets = HashMap<Int, CorridorBucket>()
            val packetCandidates = ArrayList<ActiveMovementArc>()
            var selectedEntry: SelectedEntry? = null

            for ((fromId, destinations) in dailyMap) {
                val fromArea = areaById[fromId] ?: continue
                for ((toId, hourly) in destinations) {
                    if (fromId == toId) continue
                    val toArea = areaById[toId] ?: continue

                    val nextH0 = nextDailyMap?.get(fromId)?.get(toId)?.firstOrNull()
                    val value = GeoMath.sampleHourlyValue(
                        series = hourly,
                        hour = hour,
                        minute = minute,
                        interpolated = interpolated,
                        nextDayHour0 = nextH0,
                        treatZeroAsMissing = view == ViewType.Medians,
                    )
                    val isSelected = selectedMovement?.fromId == fromId && selectedMovement.toId == toId
                    if ((!value.isFinite() || value <= 0.5) && !isSelected) continue

                    val rawPass = GeoMath.sampleHourlyValue(
                        movementsByDate[date]?.get(fromId)?.get(toId),
                        hour,
                        minute,
                        interpolated,
                        nextDate?.let { movementsByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
                    )
                    val rawMed = GeoMath.sampleHourlyMedian(
                        mediansByDate[date]?.get(fromId)?.get(toId),
                        hour,
                        minute,
                        interpolated,
                        nextDate?.let { mediansByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
                    )
                    val passengers = when {
                        rawPass.isFinite() && rawPass > 0.0 -> rawPass
                        value.isFinite() && value > 0.0 -> value
                        else -> 0.0
                    }
                    val medianSeconds = if (rawMed.isFinite() && rawMed > 0.0) rawMed else 0.0

                    if (isSelected) {
                        selectedEntry = SelectedEntry(
                            fromId = fromId,
                            toId = toId,
                            fromArea = fromArea,
                            toArea = toArea,
                            value = if (value.isFinite() && value > 0.0) value else 0.0,
                            passengers = passengers,
                            medianSeconds = medianSeconds,
                        )
                    }

                    if (!value.isFinite() || value <= 0.5) continue
                    val route = router.getStreetRoute(fromId, toId, streetRoutes) ?: continue
                    val routeSpeedKmh = if (route.distMeters > 0.0 && medianSeconds > 0.0) {
                        (route.distMeters / medianSeconds) * 3.6
                    } else 0.0

                    for (signed in route.signedSegs) {
                        val segIdx = abs(signed) - 1
                        val b = buckets.getOrPut(segIdx) { CorridorBucket() }
                        b.passengers += passengers
                        if (medianSeconds > 0.0) {
                            val w = maxOf(1.0, passengers)
                            b.weightedMedianSum += medianSeconds * w
                            b.medianWeight += w
                            if (routeSpeedKmh > 0.0) {
                                b.weightedSpeedSum += routeSpeedKmh * w
                                b.speedWeight += w
                            }
                        }
                        val score = if (view == ViewType.Medians) medianSeconds else passengers
                        if (score > b.topScore) {
                            b.topScore = score
                            b.topFromId = fromId
                            b.topToId = toId
                            b.topFromName = fromArea.zoneName
                            b.topToName = toArea.zoneName
                            b.topDistMeters = route.distMeters
                        }
                    }

                    if (!hasSelection) {
                        val poly = router.getStreetRoutePolyline(fromId, toId, streetRoutes)
                        if (poly != null) {
                            val opts = when (view) {
                                ViewType.Areas -> ColorScale.overviewPathOptions(passengers, routeSpeedKmh)
                                ViewType.Medians -> ColorScale.travelTimePathOptions(routeSpeedKmh)
                                else -> ColorScale.optionsFor(view, value, isPolyline = true)
                            }
                            packetCandidates.add(
                                ActiveMovementArc(
                                    arcKey = "$fromId::$toId",
                                    from = LonLat(fromArea.longitude, fromArea.latitude),
                                    to = LonLat(toArea.longitude, toArea.latitude),
                                    polyline = poly,
                                    color = opts.color,
                                    weight = opts.weight,
                                    passengers = passengers,
                                    medianSeconds = medianSeconds,
                                    distanceMeters = poly.distMeters,
                                    selected = false,
                                    dimmed = false,
                                )
                            )
                        }
                    }
                }
            }

            if (selectedMovement != null && selectedEntry == null) {
                val fromArea = areaById[selectedMovement.fromId]
                val toArea = areaById[selectedMovement.toId]
                if (fromArea != null && toArea != null) {
                    selectedEntry = SelectedEntry(
                        fromId = selectedMovement.fromId,
                        toId = selectedMovement.toId,
                        fromArea = fromArea,
                        toArea = toArea,
                        value = 0.0,
                        passengers = 0.0,
                        medianSeconds = 0.0,
                    )
                }
            }

            var peakCorridorPass = MaxValues.MOVEMENTS * 1.4
            for (b in buckets.values) {
                if (b.passengers > peakCorridorPass) peakCorridorPass = b.passengers
            }

            for ((segIdx, b) in buckets) {
                val seg = streetRoutes.segments.getOrNull(segIdx) ?: continue
                if (seg.c.size < 2) continue
                val avgMed = if (b.medianWeight > 0.0) b.weightedMedianSum / b.medianWeight else 0.0
                val avgSpeedKmh = if (b.speedWeight > 0.0) b.weightedSpeedSum / b.speedWeight else 0.0
                val metricVal = if (view == ViewType.Medians) avgMed else b.passengers
                if (metricVal <= 0.5) continue

                val scaledVal = if (view == ViewType.Medians) {
                    avgMed
                } else {
                    (b.passengers / peakCorridorPass) * MaxValues.MOVEMENTS
                }
                val opts = when (view) {
                    ViewType.Areas -> ColorScale.overviewPathOptions(scaledVal, avgSpeedKmh)
                    ViewType.Medians -> ColorScale.travelTimePathOptions(avgSpeedKmh)
                    else -> ColorScale.optionsFor(view, scaledVal, isPolyline = true)
                }
                val segCoords = seg.c.filter { it.size >= 2 }.map { LonLat(it[0], it[1]) }
                if (segCoords.size < 2) continue

                drafts.add(
                    MovementFeatureDraft(
                        arcKey = "seg:$segIdx",
                        fromId = b.topFromId,
                        toId = b.topToId,
                        fromName = b.topFromName,
                        toName = b.topToName,
                        streetName = seg.n,
                        isCorridor = true,
                        color = opts.color,
                        weight = min(7.5, maxOf(2.2, opts.weight * 1.05)),
                        streetWidthMeters = if (fullStreetWidth) {
                            estimateStreetWidthMeters(seg.n, b.topDistMeters, isCorridor = true)
                        } else 0.0,
                        value = metricVal.roundToInt().toDouble(),
                        medianSec = avgMed.roundToInt().toDouble(),
                        speedKmh = (avgSpeedKmh * 10.0).roundToInt() / 10.0,
                        selected = false,
                        dimmed = hasSelection,
                        coords = segCoords,
                    )
                )
            }

            if (selectedEntry != null) {
                val se = selectedEntry
                val fromCoord = LonLat(se.fromArea.longitude, se.fromArea.latitude)
                val toCoord = LonLat(se.toArea.longitude, se.toArea.latitude)
                val polyline = StreetRouter.anchorPolylineToCentroids(
                    router.getStreetRoutePolyline(se.fromId, se.toId, streetRoutes),
                    fromCoord,
                    toCoord,
                )
                val selDistMeters = polyline?.distMeters ?: GeoMath.haversineDistanceMeters(
                    se.fromArea.latitude, se.fromArea.longitude,
                    se.toArea.latitude, se.toArea.longitude,
                )
                val selSpeedKmh = if (selDistMeters > 0.0 && se.medianSeconds > 0.0) {
                    (selDistMeters / se.medianSeconds) * 3.6
                } else 0.0
                val opts = when (view) {
                    ViewType.Areas -> ColorScale.overviewPathOptions(if (se.passengers > 0.0) se.passengers else 1.0, selSpeedKmh)
                    ViewType.Medians -> ColorScale.travelTimePathOptions(selSpeedKmh)
                    else -> ColorScale.optionsFor(view, if (se.value > 0.0) se.value else 1.0, isPolyline = true)
                }
                val arcKey = "${se.fromId}::${se.toId}"

                drafts.add(
                    MovementFeatureDraft(
                        arcKey = arcKey,
                        fromId = se.fromId,
                        toId = se.toId,
                        fromName = se.fromArea.zoneName,
                        toName = se.toArea.zoneName,
                        streetName = "",
                        isCorridor = false,
                        color = opts.color,
                        weight = maxOf(3.6, opts.weight),
                        streetWidthMeters = if (fullStreetWidth && polyline != null) {
                            estimateStreetWidthMeters("", polyline.distMeters, isCorridor = false)
                        } else 0.0,
                        value = se.value,
                        medianSec = se.medianSeconds.roundToInt().toDouble(),
                        speedKmh = (selSpeedKmh * 10.0).roundToInt() / 10.0,
                        selected = true,
                        dimmed = false,
                        coords = polyline?.coords ?: StreetRouter.buildCurvedLine(fromCoord, toCoord),
                    )
                )

                if (se.passengers > 0.0 || se.value > 0.0) {
                    arcs.add(
                        ActiveMovementArc(
                            arcKey = arcKey,
                            from = fromCoord,
                            to = toCoord,
                            polyline = polyline,
                            color = opts.color,
                            weight = maxOf(3.6, opts.weight),
                            passengers = if (se.passengers > 0.0) se.passengers else se.value,
                            medianSeconds = se.medianSeconds,
                            distanceMeters = polyline?.distMeters ?: GeoMath.haversineDistanceMeters(
                                se.fromArea.latitude, se.fromArea.longitude,
                                se.toArea.latitude, se.toArea.longitude,
                            ),
                            selected = true,
                            dimmed = false,
                        )
                    )
                }
            } else {
                if (view == ViewType.Medians) {
                    val activePool = packetCandidates.filter { it.passengers >= 5.0 }
                    val pool = if (activePool.size >= 12) activePool else packetCandidates
                    arcs.addAll(pool.sortedByDescending { it.medianSeconds }.take(32))
                } else {
                    packetCandidates.sortByDescending { it.passengers }
                    arcs.addAll(packetCandidates.take(32))
                }
            }

            return MovementsMapBuildResult(serializeMovements(drafts), arcs)
        }

        // Hybrid & Classic Arcs modes
        var renderedSelected = false
        for ((fromId, destinations) in dailyMap) {
            val fromArea = areaById[fromId] ?: continue
            for ((toId, hourly) in destinations) {
                if (fromId == toId) continue
                val toArea = areaById[toId] ?: continue

                val nextH0 = nextDailyMap?.get(fromId)?.get(toId)?.firstOrNull()
                val value = GeoMath.sampleHourlyValue(
                    hourly,
                    hour,
                    minute,
                    interpolated,
                    nextH0,
                    treatZeroAsMissing = view == ViewType.Medians,
                )
                val isSelected = selectedMovement?.fromId == fromId && selectedMovement.toId == toId
                if ((!value.isFinite() || value <= 0.5) && !isSelected) continue
                if (isSelected) renderedSelected = true

                val arcKey = "$fromId::$toId"
                val safeVal = if (value.isFinite() && value > 0.0) value else 1.0
                val isDimmed = hasSelection && !isSelected
                val fromCoord = LonLat(fromArea.longitude, fromArea.latitude)
                val toCoord = LonLat(toArea.longitude, toArea.latitude)

                val passengers = GeoMath.sampleHourlyValue(
                    movementsByDate[date]?.get(fromId)?.get(toId),
                    hour,
                    minute,
                    interpolated,
                    nextDate?.let { movementsByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
                )
                val medianSeconds = GeoMath.sampleHourlyMedian(
                    mediansByDate[date]?.get(fromId)?.get(toId),
                    hour,
                    minute,
                    interpolated,
                    nextDate?.let { mediansByDate[it]?.get(fromId)?.get(toId)?.firstOrNull() },
                )
                val useStreet = effectiveMode == MovementPathMode.Hybrid && isSelected && streetRoutes != null
                val polyline = if (useStreet) {
                    StreetRouter.anchorPolylineToCentroids(
                        router.getStreetRoutePolyline(fromId, toId, streetRoutes),
                        fromCoord,
                        toCoord,
                    )
                } else null

                val distMeters = polyline?.distMeters
                    ?: streetRoutes?.let { router.getStreetRoute(fromId, toId, it)?.distMeters }
                    ?: GeoMath.haversineDistanceMeters(
                        fromArea.latitude, fromArea.longitude, toArea.latitude, toArea.longitude,
                    )
                val safeMedSec = if (medianSeconds.isFinite() && medianSeconds > 0.0) medianSeconds else 0.0
                val speedKmh = if (distMeters > 0.0 && safeMedSec > 0.0) (distMeters / safeMedSec) * 3.6 else 0.0
                val opts = when (view) {
                    ViewType.Areas -> ColorScale.overviewPathOptions(
                        if (passengers.isFinite() && passengers > 0.0) passengers else safeVal,
                        speedKmh,
                    )
                    ViewType.Medians -> ColorScale.travelTimePathOptions(speedKmh)
                    else -> ColorScale.optionsFor(view, safeVal, isPolyline = true)
                }

                drafts.add(
                    MovementFeatureDraft(
                        arcKey = arcKey,
                        fromId = fromId,
                        toId = toId,
                        fromName = fromArea.zoneName,
                        toName = toArea.zoneName,
                        streetName = "",
                        isCorridor = false,
                        color = opts.color,
                        weight = if (isSelected) maxOf(3.4, opts.weight) else opts.weight,
                        streetWidthMeters = if (fullStreetWidth && polyline != null) {
                            estimateStreetWidthMeters("", polyline.distMeters, isCorridor = false)
                        } else 0.0,
                        value = if (value.isFinite()) value else 0.0,
                        medianSec = if (safeMedSec > 0.0) safeMedSec.roundToInt().toDouble() else 0.0,
                        speedKmh = (speedKmh * 10.0).roundToInt() / 10.0,
                        selected = isSelected,
                        dimmed = isDimmed,
                        coords = polyline?.coords ?: StreetRouter.buildCurvedLine(fromCoord, toCoord),
                    )
                )

                if (value.isFinite() && value > 0.5) {
                    arcs.add(
                        ActiveMovementArc(
                            arcKey = arcKey,
                            from = fromCoord,
                            to = toCoord,
                            polyline = polyline,
                            color = opts.color,
                            weight = opts.weight,
                            passengers = if (passengers.isFinite()) passengers else value,
                            medianSeconds = if (medianSeconds.isFinite()) medianSeconds else 0.0,
                            distanceMeters = distMeters,
                            selected = isSelected,
                            dimmed = isDimmed,
                        )
                    )
                }
            }
        }

        if (effectiveMode == MovementPathMode.Hybrid && selectedMovement != null && !renderedSelected && streetRoutes != null) {
            val fromArea = areaById[selectedMovement.fromId]
            val toArea = areaById[selectedMovement.toId]
            if (fromArea != null && toArea != null) {
                val fromCoord = LonLat(fromArea.longitude, fromArea.latitude)
                val toCoord = LonLat(toArea.longitude, toArea.latitude)
                val polyline = StreetRouter.anchorPolylineToCentroids(
                    router.getStreetRoutePolyline(selectedMovement.fromId, selectedMovement.toId, streetRoutes),
                    fromCoord,
                    toCoord,
                )
                val opts = when (view) {
                    ViewType.Areas -> ColorScale.overviewPathOptions(1.0, 0.0)
                    ViewType.Medians -> ColorScale.travelTimePathOptions(0.0)
                    else -> ColorScale.optionsFor(view, 1.0, isPolyline = true)
                }
                drafts.add(
                    MovementFeatureDraft(
                        arcKey = "${selectedMovement.fromId}::${selectedMovement.toId}",
                        fromId = selectedMovement.fromId,
                        toId = selectedMovement.toId,
                        fromName = fromArea.zoneName,
                        toName = toArea.zoneName,
                        streetName = "",
                        isCorridor = false,
                        color = opts.color,
                        weight = 3.4,
                        streetWidthMeters = if (fullStreetWidth && polyline != null) {
                            estimateStreetWidthMeters("", polyline.distMeters, isCorridor = false)
                        } else 0.0,
                        value = 0.0,
                        selected = true,
                        dimmed = false,
                        coords = polyline?.coords ?: StreetRouter.buildCurvedLine(fromCoord, toCoord),
                    )
                )
            }
        }

        return MovementsMapBuildResult(serializeMovements(drafts), arcs)
    }

    private fun serializeMovements(drafts: MutableList<MovementFeatureDraft>): String {
        drafts.sortBy { it.sortScore() }
        val features = buildJsonArray {
            for (d in drafts) {
                add(
                    buildJsonObject {
                        put("type", "Feature")
                        put("properties", buildJsonObject {
                            put("arc_key", d.arcKey)
                            put("from_id", d.fromId)
                            put("to_id", d.toId)
                            put("from_name", d.fromName)
                            put("to_name", d.toName)
                            put("street_name", d.streetName)
                            put("is_corridor", d.isCorridor)
                            put("color", d.color)
                            put("weight", d.weight)
                            put("street_width_m", d.streetWidthMeters)
                            put("value", d.value)
                            put("median_sec", d.medianSec)
                            put("speed_kmh", d.speedKmh)
                            put("selected", d.selected)
                            put("dimmed", d.dimmed)
                        })
                        put("geometry", buildJsonObject {
                            put("type", "LineString")
                            put("coordinates", buildJsonArray {
                                for (pt in d.coords) {
                                    add(buildJsonArray {
                                        add(JsonPrimitive(pt.lon))
                                        add(JsonPrimitive(pt.lat))
                                    })
                                }
                            })
                        })
                    }
                )
            }
        }
        return buildJsonObject {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    /**
     * Estimate real-world packet radius (meters) for proportional zoom scaling across both
     * street and arc modes. Falls back to 0.0 (compact pixel radius) when endpoints are very
     * close (< 130 m) so tight hops remain crisp and readable.
     */
    fun estimatePacketRadiusMeters(
        distanceMeters: Double,
        selected: Boolean,
        weight: Double,
        fullStreetWidth: Boolean,
    ): Double {
        if (distanceMeters > 0.0 && distanceMeters < 130.0) return 0.0
        var meters = if (selected) 3.1 else (2.0 + min(0.95, weight * 0.14))
        if (fullStreetWidth) meters *= 1.24
        if (distanceMeters > 0.0) {
            val distScale = ((distanceMeters - 110.0) / 170.0).coerceIn(0.45, 1.0)
            meters = minOf(meters * distScale, distanceMeters * 0.015)
            if (meters < 1.3) return 0.0
        }
        return (meters * 10.0).roundToInt() / 10.0
    }

    /**
     * Build a single animation frame's GeoJSON for directional movement packets (shared by Android & iOS 60fps loops).
     */
    fun buildPacketsFrameGeoJson(
        arcs: List<ActiveMovementArc>,
        elapsedSeconds: Double,
        fullStreetWidth: Boolean = false,
    ): String {
        if (arcs.isEmpty()) return EMPTY_FEATURE_COLLECTION
        val features = buildJsonArray {
            for ((idx, arc) in arcs.withIndex()) {
                if (arc.dimmed) continue
                val seed = (arc.arcKey.hashCode() and 0x7FFFFFFF) % 1000 / 1000.0
                val count = when {
                    arc.selected -> 3
                    arc.passengers >= 40.0 -> 2
                    else -> 1
                }
                // Pace reflects real travel speed when medianSeconds > 0
                val speed = if (arc.medianSeconds > 0.0 && arc.distanceMeters > 0.0) {
                    val kmh = (arc.distanceMeters / arc.medianSeconds) * 3.6
                    (0.14 + (kmh / 30.0) * 0.24).coerceIn(0.12, 0.55)
                } else {
                    (0.18 + min(0.24, sqrt(arc.passengers / 120.0) * 0.2)).coerceIn(0.16, 0.42)
                }
                val radius = if (arc.selected) 3.4 else (1.9 + min(1.3, arc.weight * 0.22))
                val packetRadiusM = estimatePacketRadiusMeters(
                    distanceMeters = arc.distanceMeters,
                    selected = arc.selected,
                    weight = arc.weight,
                    fullStreetWidth = fullStreetWidth,
                )

                for (p in 0 until count) {
                    val phase = (elapsedSeconds * speed + seed + p.toDouble() / count + idx * 0.017) % 1.0
                    val pt = if (arc.polyline != null) {
                        StreetRouter.evaluatePolyline(arc.polyline, phase)
                    } else {
                        StreetRouter.evaluateQuadraticArc(arc.from, arc.to, phase)
                    }
                    add(
                        buildJsonObject {
                            put("type", "Feature")
                            put("properties", buildJsonObject {
                                put("color", arc.color)
                                put("radius", radius)
                                put("packet_radius_m", packetRadiusM)
                                put("opacity", if (arc.selected) 0.96 else 0.84)
                            })
                            put("geometry", buildJsonObject {
                                put("type", "Point")
                                put("coordinates", buildJsonArray {
                                    add(JsonPrimitive(pt.lon))
                                    add(JsonPrimitive(pt.lat))
                                })
                            })
                        }
                    )
                }
            }
        }
        return buildJsonObject {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    /**
     * Build a single animation frame's GeoJSON for Crowding glow or Attendance ripples,
     * emitting both compact city-view pixel `radius` and real-world `radius_m` (meters)
     * matching Web's exact breathing & 1-2 ring ripple curves.
     */
    fun buildAmbientFrameGeoJson(
        pulses: List<ActiveZonePulse>,
        view: ViewType,
        elapsedSeconds: Double,
    ): String {
        if (pulses.isEmpty()) return EMPTY_FEATURE_COLLECTION
        if (view != ViewType.Crowding && view != ViewType.Attendance) return EMPTY_FEATURE_COLLECTION

        val features = buildJsonArray {
            for ((idx, pulse) in pulses.withIndex()) {
                val offset = ((pulse.zoneId.hashCode() and 0x7FFFFFFF) % 1000) / 1000.0 + idx * 0.03
                if (view == ViewType.Crowding) {
                    val periodSec = 3.6 - pulse.intensity * 1.8
                    val phase = ((elapsedSeconds / periodSec) + offset) % 1.0
                    val breathe = (sin(phase * 2.0 * PI) + 1.0) / 2.0
                    val radius = 7.0 + pulse.intensity * 12.0 + breathe * (2.5 + pulse.intensity * 4.5)
                    val radiusM = pulse.radiusMeters *
                        (1.15 + 0.45 * pulse.intensity + breathe * (0.22 + 0.18 * pulse.intensity))
                    val opacity = ((0.12 + pulse.intensity * 0.22) * (0.55 + 0.45 * breathe)).coerceIn(0.05, 0.55)
                    add(
                        buildJsonObject {
                            put("type", "Feature")
                            put("properties", buildJsonObject {
                                put("kind", "glow")
                                put("color", pulse.color)
                                put("radius", radius)
                                put("radius_m", (radiusM * 10.0).roundToInt() / 10.0)
                                put("opacity", opacity)
                            })
                            put("geometry", buildJsonObject {
                                put("type", "Point")
                                put("coordinates", buildJsonArray {
                                    add(JsonPrimitive(pulse.coord.lon))
                                    add(JsonPrimitive(pulse.coord.lat))
                                })
                            })
                        }
                    )
                } else {
                    // Attendance: 1-2 smooth expanding concentric ripple rings radiating outward from zone centroids
                    val periodSec = 3.4 - pulse.intensity * 1.4
                    val ringCount = if (pulse.intensity > 0.55) 2 else 1
                    val basePhase = ((elapsedSeconds / periodSec) + offset) % 1.0
                    val minRadiusM = pulse.radiusMeters * 0.22
                    val maxRadiusM = pulse.radiusMeters * (1.15 + 0.55 * pulse.intensity)
                    val maxPx = 8.0 + pulse.intensity * 16.0

                    for (r in 0 until ringCount) {
                        val p = (basePhase + r.toDouble() / ringCount) % 1.0
                        val eased = 1.0 - (1.0 - p) * (1.0 - p)
                        val radius = 2.5 + eased * maxPx
                        val radiusM = minRadiusM + eased * (maxRadiusM - minRadiusM)
                        val fade = sin(p * PI) * (1.0 - p * 0.6)
                        val opacity = max(0.0, fade * (0.28 + pulse.intensity * 0.48))
                        add(
                            buildJsonObject {
                                put("type", "Feature")
                                put("properties", buildJsonObject {
                                    put("kind", "ripple")
                                    put("color", pulse.color)
                                    put("radius", radius)
                                    put("radius_m", (radiusM * 10.0).roundToInt() / 10.0)
                                    put("opacity", opacity)
                                })
                                put("geometry", buildJsonObject {
                                    put("type", "Point")
                                    put("coordinates", buildJsonArray {
                                        add(JsonPrimitive(pulse.coord.lon))
                                        add(JsonPrimitive(pulse.coord.lat))
                                    })
                                })
                            }
                        )
                    }
                }
            }
        }
        return buildJsonObject {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }
}
