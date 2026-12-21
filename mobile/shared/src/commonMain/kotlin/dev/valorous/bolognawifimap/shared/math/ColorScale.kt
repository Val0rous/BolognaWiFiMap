package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.ViewType
import kotlin.math.abs
import kotlin.math.floor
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
 * signature 5-view Material color scale (Blue, Orange, Red, DeepPurple, Purple).
 */
object ColorScale {
    const val BLUE_600 = "#1E88E5"
    const val GRAY_500 = "#9E9E9E"

    private val orangeShades = listOf(
        "#FFF3E0", "#FFE0B2", "#FFCC80", "#FFB74D", "#FFA726",
        "#FF9800", "#FB8C00", "#F57C00", "#EF6C00", "#E65100",
    )
    private val redShades = listOf(
        "#FFEBEE", "#FFCDD2", "#EF9A9A", "#E57373", "#EF5350",
        "#F44336", "#E53935", "#D32F2F", "#C62828", "#B71C1C",
    )
    private val deepPurpleShades = listOf(
        "#EDE7F6", "#D1C4E9", "#B39DDB", "#9575CD", "#7E57C2",
        "#673AB7", "#5E35B1", "#512DA8", "#4527A0", "#311B92",
    )
    private val purpleShades = listOf(
        "#F3E5F5", "#E1BEE7", "#CE93D8", "#BA68C8", "#AB47BC",
        "#9C27B0", "#8E24AA", "#7B1FA2", "#6A1B9A", "#4A148C",
    )

    private val orangeLines = listOf("#FFD180", "#FFAB40", "#FF9100", "#FF6D00")
    private val redLines = listOf("#FF8A80", "#FF5252", "#FF1744", "#D50000")
    private val deepPurpleLines = listOf("#B388FF", "#7C4DFF", "#651FFF", "#6200EA")
    private val purpleLines = listOf("#EA80FC", "#E040FB", "#D500F9", "#AA00FF")

    private fun shadesFor(view: ViewType): List<String> = when (view) {
        ViewType.Crowding -> orangeShades
        ViewType.Attendance -> redShades
        ViewType.Movements -> deepPurpleShades
        ViewType.Medians -> purpleShades
        ViewType.Areas -> listOf(BLUE_600)
    }

    private fun lineShadesFor(view: ViewType): List<String> = when (view) {
        ViewType.Crowding -> orangeLines
        ViewType.Attendance -> redLines
        ViewType.Movements -> deepPurpleLines
        ViewType.Medians -> purpleLines
        ViewType.Areas -> listOf(BLUE_600)
    }

    private fun shadeFor(view: ViewType, value: Double, isPolyline: Boolean): String {
        if (view == ViewType.Areas) return BLUE_600
        if (!value.isFinite() || value <= 0.0) return GRAY_500

        val maxValue = MaxValues.forView(view)
        val shades = shadesFor(view)
        if (value >= maxValue) return shades.last()

        val pseudoLog = sqrt(value / maxValue)
        return if (isPolyline) {
            val lines = lineShadesFor(view)
            val idx = min(lines.lastIndex, floor(pseudoLog * lines.size).toInt())
            lines[idx]
        } else {
            val idx = min(shades.lastIndex, floor(pseudoLog * shades.size).toInt())
            shades[idx]
        }
    }

    private fun weightFor(view: ViewType, value: Double): Double {
        if (view == ViewType.Areas || !value.isFinite() || value <= 0.0) return 1.5
        val maxValue = MaxValues.forView(view)
        val normalized = min(1.0, value / maxValue)
        val pseudoLog = sqrt(normalized)
        return (floor(pseudoLog * 4.0) + 1.0) * 1.5
    }

    fun optionsFor(view: ViewType, value: Double, isPolyline: Boolean = false): MapStyleOptions {
        val shade = shadeFor(view, value, isPolyline)
        return if (isPolyline) {
            MapStyleOptions(
                color = shade,
                fillColor = shade,
                fillOpacity = 1.0,
                weight = weightFor(view, value),
            )
        } else {
            MapStyleOptions(
                color = shade,
                fillColor = shade,
                fillOpacity = 0.5,
                weight = 1.5,
            )
        }
    }

    fun movementNetFlowOptions(
        view: ViewType,
        netFlow: Double,
        totalFlow: Double,
        maxAbsNetFlow: Double,
    ): MapStyleOptions {
        if (totalFlow <= 0.0) {
            return MapStyleOptions(
                color = GRAY_500,
                fillColor = GRAY_500,
                fillOpacity = 0.3,
                weight = 1.2,
            )
        }

        val shades = shadesFor(view)
        val scale = maxOf(maxAbsNetFlow, 20.0)
        val signedScore = sign(netFlow) * sqrt(min(1.0, abs(netFlow) / scale))
        val normalized = (signedScore + 1.0) / 2.0
        val index = (normalized * shades.lastIndex).roundToInt().coerceIn(0, shades.lastIndex)
        val strokeIndex = maxOf(3, index).coerceIn(0, shades.lastIndex)

        return MapStyleOptions(
            color = shades[strokeIndex],
            fillColor = shades[index],
            fillOpacity = 0.56,
            weight = 1.5,
        )
    }
}
