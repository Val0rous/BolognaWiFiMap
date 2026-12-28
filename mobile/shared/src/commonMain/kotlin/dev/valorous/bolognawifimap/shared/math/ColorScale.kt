package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.ViewType
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln1p
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

data class MapStyleOptions(
    val color: String,
    val fillColor: String,
    val fillOpacity: Double,
    val weight: Double,
)

/**
 * Exact port of `mapOptionsFactory.ts` & `colors.ts` preserving Bologna Wi-Fi Map's
 * signature 5-view Material color scale with continuous smooth shading across every stop.
 */
object ColorScale {
    const val BLUE_600 = "#1E88E5"
    const val GRAY_500 = "#9E9E9E"

    private val orangeShades = intArrayOf(
        0xFFF3E0, 0xFFE0B2, 0xFFCC80, 0xFFB74D, 0xFFA726,
        0xFF9800, 0xFB8C00, 0xF57C00, 0xEF6C00, 0xE65100,
    )
    private val redShades = intArrayOf(
        0xFFEBEE, 0xFFCDD2, 0xEF9A9A, 0xE57373, 0xEF5350,
        0xF44336, 0xE53935, 0xD32F2F, 0xC62828, 0xB71C1C,
    )
    private val deepPurpleShades = intArrayOf(
        0xEDE7F6, 0xD1C4E9, 0xB39DDB, 0x9575CD, 0x7E57C2,
        0x673AB7, 0x5E35B1, 0x512DA8, 0x4527A0, 0x311B92,
    )
    private val pinkShades = intArrayOf(
        0xFCE4EC, 0xF8BBD0, 0xF48FB1, 0xF06292, 0xEC407A,
        0xE91E63, 0xD81B60, 0xC2185B, 0xAD1457, 0x880E4F,
    )

    private val overviewLines = intArrayOf(0x651FFF, 0x7C4DFF, 0xE040FB, 0xF50057)

    private val orangeLines = intArrayOf(0xFFD180, 0xFFAB40, 0xFF9100, 0xFF6D00)
    private val redLines = intArrayOf(0xFF8A80, 0xFF5252, 0xFF1744, 0xD50000)
    private val deepPurpleLines = intArrayOf(0xB388FF, 0x7C4DFF, 0x651FFF, 0x6200EA)
    private val pinkLines = intArrayOf(0xFF80AB, 0xFF4081, 0xF50057, 0xC51162)
    private val blueSingle = intArrayOf(0x1E88E5)

    private fun shadesFor(view: ViewType): IntArray = when (view) {
        ViewType.Crowding -> orangeShades
        ViewType.Attendance -> redShades
        ViewType.Movements -> deepPurpleShades
        ViewType.Medians -> pinkShades
        ViewType.Areas -> blueSingle
    }

    private fun lineShadesFor(view: ViewType): IntArray = when (view) {
        ViewType.Crowding -> orangeLines
        ViewType.Attendance -> redLines
        ViewType.Movements -> deepPurpleLines
        ViewType.Medians -> pinkLines
        ViewType.Areas -> blueSingle
    }

    private fun hexByte(v: Double): String =
        v.roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0').uppercase()

    private fun interpolateRampRgb(stops: IntArray, t: Double): Triple<Double, Double, Double> {
        if (stops.isEmpty()) return Triple(158.0, 158.0, 158.0)
        if (stops.size == 1) {
            val c = stops[0]
            return Triple(
                ((c shr 16) and 0xFF).toDouble(),
                ((c shr 8) and 0xFF).toDouble(),
                (c and 0xFF).toDouble(),
            )
        }
        val clamped = t.coerceIn(0.0, 1.0)
        val scaled = clamped * (stops.size - 1)
        val i0 = floor(scaled).toInt().coerceIn(0, stops.lastIndex)
        val i1 = min(stops.lastIndex, i0 + 1)
        val frac = scaled - i0
        val c0 = stops[i0]
        val c1 = stops[i1]
        val r0 = (c0 shr 16) and 0xFF
        val g0 = (c0 shr 8) and 0xFF
        val b0 = c0 and 0xFF
        val r1 = (c1 shr 16) and 0xFF
        val g1 = (c1 shr 8) and 0xFF
        val b1 = c1 and 0xFF
        return Triple(
            r0 + (r1 - r0) * frac,
            g0 + (g1 - g0) * frac,
            b0 + (b1 - b0) * frac,
        )
    }

    private fun rgbToHex(rgb: Triple<Double, Double, Double>): String =
        "#${hexByte(rgb.first)}${hexByte(rgb.second)}${hexByte(rgb.third)}"

    private fun interpolateRamp(stops: IntArray, t: Double): String {
        if (stops.isEmpty()) return GRAY_500
        return rgbToHex(interpolateRampRgb(stops, t))
    }

    private fun blendRgb(
        a: Triple<Double, Double, Double>,
        b: Triple<Double, Double, Double>,
        mix: Double,
    ): String {
        val m = mix.coerceIn(0.0, 1.0)
        return rgbToHex(
            Triple(
                a.first + (b.first - a.first) * m,
                a.second + (b.second - a.second) * m,
                a.third + (b.third - a.third) * m,
            )
        )
    }

    private fun weightFor(view: ViewType, value: Double): Double {
        if (view == ViewType.Areas || !value.isFinite() || value <= 0.0) return 1.5
        val maxValue = MaxValues.forView(view)
        val normalized = min(1.0, value / maxValue)
        val pseudoLog = sqrt(normalized)
        return 1.5 + pseudoLog * 4.5
    }

    /**
     * Soft-extended 3D skyline height in meters:
     * - No activity (`<= 0`): 6 m plinth
     * - Normal range (`0..ref`): 14 m .. 354 m via sqrt curve
     * - Extreme mega-events (`> ref`): gentle logarithmic extension up to ~429 m
     */
    fun computeExtrusionHeight(value: Double, ref: Double): Double {
        if (!value.isFinite() || value <= 0.0 || !ref.isFinite() || ref <= 0.0) return 6.0
        val ratio = value / ref
        val heightT = if (ratio <= 1.0) {
            sqrt(ratio)
        } else {
            1.0 + 0.22 * min(1.0, ln1p(ratio - 1.0))
        }
        return 14.0 + heightT * 340.0
    }

    fun optionsFor(view: ViewType, value: Double, isPolyline: Boolean = false): MapStyleOptions {
        if (view == ViewType.Areas) {
            return MapStyleOptions(
                color = GRAY_500,
                fillColor = GRAY_500,
                fillOpacity = if (isPolyline) 1.0 else 0.3,
                weight = if (isPolyline) 1.5 else 1.2,
            )
        }
        if (!value.isFinite() || value <= 0.0) {
            return MapStyleOptions(
                color = GRAY_500,
                fillColor = GRAY_500,
                fillOpacity = if (isPolyline) 1.0 else 0.3,
                weight = if (isPolyline) 1.5 else 1.2,
            )
        }

        if (isPolyline) {
            val maxValue = MaxValues.forView(view)
            val pseudoLog = sqrt(min(1.0, value / maxValue))
            val shade = interpolateRamp(lineShadesFor(view), pseudoLog)
            return MapStyleOptions(
                color = shade,
                fillColor = shade,
                fillOpacity = 1.0,
                weight = weightFor(view, value),
            )
        }

        val areaRef = MaxValues.areaRefFor(view)
        val pseudoLog = sqrt(min(1.0, value / areaRef))
        val ramp = shadesFor(view)
        val fillShade = interpolateRamp(ramp, pseudoLog)
        val strokeShade = interpolateRamp(ramp, maxOf(0.25, pseudoLog))
        return MapStyleOptions(
            color = strokeShade,
            fillColor = fillShade,
            fillOpacity = 0.36 + 0.28 * pseudoLog,
            weight = 1.5,
        )
    }

    /**
     * Generates polygon styling for Movements & Medians views based on fixed-ceiling signed net flow:
     * - No movement activity (`totalFlow <= 0`) -> muted Gray500
     * - Emptying out (`netFlow < 0`) -> lighter continuous shades (50..300)
     * - Balanced (`netFlow ≈ 0`) -> mid shades (400..500)
     * - Filling up (`netFlow > 0`) -> darker continuous shades (600..900)
     * Opacity scales with total zone flow (`inflow + outflow`) so quiet areas stay subtle while busy hubs stand out.
     */
    fun movementNetFlowOptions(
        view: ViewType,
        netFlow: Double,
        totalFlow: Double,
    ): MapStyleOptions {
        if (!totalFlow.isFinite() || totalFlow <= 0.0) {
            return MapStyleOptions(
                color = GRAY_500,
                fillColor = GRAY_500,
                fillOpacity = 0.3,
                weight = 1.2,
            )
        }

        val ramp = shadesFor(view)
        val signedScore = sign(netFlow) * sqrt(min(1.0, abs(netFlow) / MaxValues.ZONE_ABS_NET_FLOW_REF))
        val normalized = (signedScore + 1.0) / 2.0
        val fillShade = interpolateRamp(ramp, normalized)
        val strokeShade = interpolateRamp(ramp, maxOf(3.0 / 9.0, normalized))
        val activityIntensity = min(1.0, sqrt(totalFlow / MaxValues.ZONE_TOTAL_FLOW_REF))

        return MapStyleOptions(
            color = strokeShade,
            fillColor = fillShade,
            fillOpacity = 0.36 + 0.28 * activityIntensity,
            weight = 1.5,
        )
    }

    /**
     * Normalize estimated urban travel speed (`km/h`) across Bologna's real O-D distribution
     * (`p05 ≈ 1.5 km/h` slow stroll/congestion -> `p50 ≈ 6.7 km/h` -> `p95 ≈ 20+ km/h` fast transit)
     * onto a smooth `0..1` score (0 = slow or missing, 1 = fast).
     */
    fun normalizeSpeedKmh(speedKmh: Double): Double {
        if (!speedKmh.isFinite() || speedKmh <= 0.0) return 0.0
        val clamped = ((speedKmh - 1.5) / 18.5).coerceIn(0.0, 1.0)
        return sqrt(clamped)
    }

    /**
     * Generates Crowding (Orange) -> Attendance (Red) polygon styling for Overview (`ViewType.Areas`):
     * - Brightness, 2D opacity, and 3D height reflect total normalized presence `(c/1800 + a/1200) / 2`
     * - Hue compares normalized Crowding vs. normalized Attendance (`attShare = aNorm / (cNorm + aNorm)`):
     *   - Crowding stronger (`attShare <= 0.45`): pure Crowding Yellow/Orange (`Orange 50..900`)
     *   - Neck-and-neck (`attShare ≈ 0.50`): warm Orange-Coral blend
     *   - Attendance stronger (`attShare >= 0.58`): progressively shifts to pure Attendance Red (`Red 50..900`)
     */
    fun overviewAreaOptions(crowding: Double, attendance: Double): MapStyleOptions {
        val cNorm = if (crowding.isFinite() && crowding > 0.0) crowding / MaxValues.CROWDING_AREA_REF else 0.0
        val aNorm = if (attendance.isFinite() && attendance > 0.0) attendance / MaxValues.ATTENDANCE_AREA_REF else 0.0
        val totalNorm = cNorm + aNorm
        if (totalNorm <= 0.0) {
            return MapStyleOptions(
                color = GRAY_500,
                fillColor = GRAY_500,
                fillOpacity = 0.3,
                weight = 1.2,
            )
        }

        val presenceRatio = totalNorm / 2.0
        val pseudoLog = sqrt(min(1.0, presenceRatio))
        val strokeT = maxOf(0.25, pseudoLog)
        val attShare = aNorm / totalNorm
        val mix = ((attShare - 0.45) / 0.13).coerceIn(0.0, 1.0)

        val fillShade = blendRgb(
            interpolateRampRgb(orangeShades, pseudoLog),
            interpolateRampRgb(redShades, pseudoLog),
            mix,
        )
        val strokeShade = blendRgb(
            interpolateRampRgb(orangeShades, strokeT),
            interpolateRampRgb(redShades, strokeT),
            mix,
        )

        return MapStyleOptions(
            color = strokeShade,
            fillColor = fillShade,
            fillOpacity = 0.36 + 0.28 * pseudoLog,
            weight = 1.5,
        )
    }

    /**
     * Generates multivariate O-D path styling for Overview (`ViewType.Areas`):
     * - Width (`weight`) reflects passenger trip volume
     * - Color reflects estimated speed (`km/h`) along Movements Violet (slow/missing) -> Travel-time Pink (fast)
     */
    fun overviewPathOptions(passengers: Double, speedKmh: Double): MapStyleOptions {
        val weight = weightFor(ViewType.Movements, passengers)
        val colorT = normalizeSpeedKmh(speedKmh)
        val shade = interpolateRamp(overviewLines, colorT)
        return MapStyleOptions(
            color = shade,
            fillColor = shade,
            fillOpacity = 1.0,
            weight = weight,
        )
    }

    /**
     * Generates estimated-speed O-D path styling for Travel time (`ViewType.Medians`):
     * - Anchored to estimated speed (`km/h`), shifting along Pink A100 (slow/missing) -> Pink A700 (fast)
     * - Weight scales smoothly with speed so fast corridors stand out crisply
     */
    fun travelTimePathOptions(speedKmh: Double): MapStyleOptions {
        val hasSpeed = speedKmh.isFinite() && speedKmh > 0.0
        val speedT = if (hasSpeed) normalizeSpeedKmh(speedKmh) else 0.0
        val shade = interpolateRamp(pinkLines, speedT)
        return MapStyleOptions(
            color = shade,
            fillColor = shade,
            fillOpacity = 1.0,
            weight = if (hasSpeed) 1.8 + speedT * 4.2 else 1.5,
        )
    }
}
