package dev.valorous.bolognawifimap.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valorous.bolognawifimap.android.R
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.model.ActiveWeatherSample
import dev.valorous.bolognawifimap.shared.model.ChartRange
import dev.valorous.bolognawifimap.shared.model.PickerTab
import dev.valorous.bolognawifimap.shared.model.SnackbarAction
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.model.WeatherCategory
import dev.valorous.bolognawifimap.shared.state.BolognaUiState

/**
 * Exact port of Web's `BottomDock.vue`:
 * - Floating pill snackbar with 8dp colored leading dot + surfaceContainerHigh pill action
 * - Seamless 28dp dock combining TimeMachine and Navbar directly with zero horizontal divider
 */
@Composable
fun BottomDock(
    state: BolognaUiState,
    isDark: Boolean,
    onSelectView: (ViewType) -> Unit,
    onOpenDateTimePicker: (PickerTab) -> Unit,
    onCommitDateTime: (String, Int, Int) -> Unit,
    onResetLatest: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleChartRange: (ChartRange) -> Unit,
    onRetry: () -> Unit,
    onOpenWeather: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = BolognaColors.accentFor(state.view, isDark)
    val dockShape = RoundedCornerShape(28.dp)
    var lastSnack by remember { mutableStateOf(state.snackbar) }
    if (state.snackbar != null) {
        lastSnack = state.snackbar
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Compact Google Maps-style Weather & AQI chip perched above the snackbar/dock
        state.activeWeather?.let { weather ->
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .zIndex(2f)
                    .padding(start = 4.dp, bottom = 8.dp),
            ) {
                WeatherBadge(
                    weather = weather,
                    isDark = isDark,
                    onClick = onOpenWeather,
                )
            }
        }

        // Floating snackbar between Weather chip and TimeMachine: slides up on appear, slides down on dismiss
        AnimatedVisibility(
            visible = state.snackbar != null,
            enter = fadeIn(tween(200)) +
                expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                ) +
                slideInVertically(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                ) { it / 2 },
            exit = fadeOut(tween(180)) +
                shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 460f),
                ) +
                slideOutVertically(
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 460f),
                ) { it / 2 },
            modifier = Modifier.zIndex(1f),
        ) {
            lastSnack?.let { snack ->
                val pillShape = RoundedCornerShape(999.dp)
                val isError = snack.actionType == SnackbarAction.Retry
                val iconBg = if (isError) {
                    if (isDark) Color(0xFF5C4100) else Color(0xFFFEF3C7)
                } else {
                    BolognaColors.containerFor(state.view, isDark)
                }
                val iconFg = if (isError) {
                    if (isDark) Color(0xFFFDE68A) else Color(0xFFB45309)
                } else {
                    BolognaColors.onContainerFor(state.view, isDark)
                }
                val footprintsIcon = ImageVector.vectorResource(R.drawable.ic_footprints)
                val iconVector = if (isError) {
                    Icons.Rounded.WarningAmber
                } else {
                    when (state.view) {
                        ViewType.Crowding -> Icons.Rounded.Groups
                        ViewType.Attendance -> footprintsIcon
                        ViewType.Movements -> Icons.AutoMirrored.Rounded.DirectionsWalk
                        ViewType.Medians -> Icons.Rounded.Timer
                        ViewType.Areas -> Icons.Rounded.Map
                    }
                }
                Surface(
                    shape = pillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .padding(bottom = 8.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, pillShape),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(start = 9.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(iconBg),
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = null,
                                tint = iconFg,
                                modifier = Modifier.size(16.dp),
                            )
                            if (!isError) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val pad = size.width * 0.21f
                                    val start = Offset(pad, pad)
                                    val end = Offset(size.width - pad, size.height - pad)
                                    drawLine(
                                        color = iconBg,
                                        start = start,
                                        end = end,
                                        strokeWidth = 3.6.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                    drawLine(
                                        color = iconFg,
                                        start = start,
                                        end = end,
                                        strokeWidth = 1.9.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                        }
                        Text(
                            text = snack.message,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 16.sp,
                                letterSpacing = (-0.1).sp,
                                fontWeight = FontWeight.Medium,
                                lineBreak = LineBreak.Heading,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        snack.actionLabel?.let { label ->
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(pillShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        when (snack.actionType) {
                                            SnackbarAction.JumpToLatest -> onResetLatest()
                                            SnackbarAction.Retry -> onRetry()
                                            SnackbarAction.None -> Unit
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // Main M3E floating dock (seamless TimeMachine + Navbar, no horizontal divider)
        Surface(
            shape = dockShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .zIndex(2f)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, dockShape),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TimeMachine(
                    state = state,
                    isDark = isDark,
                    onOpenDateTimePicker = onOpenDateTimePicker,
                    onCommitDateTime = onCommitDateTime,
                    onResetLatest = onResetLatest,
                    onTogglePlay = onTogglePlay,
                    onToggleChartRange = onToggleChartRange,
                )
                Navbar(
                    activeView = state.view,
                    strings = state.strings,
                    isDark = isDark,
                    onSelectView = onSelectView,
                )
            }
        }
    }
}

private fun circleSvgPath(cx: Float, cy: Float, r: Float): String =
    "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0 Z"

private fun buildWebWeatherIcon(category: WeatherCategory, isDark: Boolean): ImageVector {
    val tone = weatherIconColor(category, isDark)
    val amber = SolidColor(Color(0xFFF59E0B))
    val nightMoon = SolidColor(Color(0xFF818CF8))
    val toneBrush = SolidColor(tone)
    val builder = ImageVector.Builder(
        name = "Weather_${category.name}_${if (isDark) "dark" else "light"}",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )

    fun fillPath(d: String, brush: SolidColor = toneBrush, alpha: Float = 1f) {
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = brush,
            fillAlpha = alpha,
        )
    }

    fun strokePath(d: String, width: Float, brush: SolidColor = toneBrush) {
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            stroke = brush,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
        )
    }

    when (category) {
        WeatherCategory.ClearDay -> {
            fillPath(circleSvgPath(12f, 12f, 4f))
            strokePath("M12 2.5v2.2M12 19.3v2.2M4.7 4.7l1.6 1.6M17.7 17.7l1.6 1.6M2.5 12h2.2M19.3 12h2.2M4.7 19.3l1.6-1.6M17.7 6.3l1.6-1.6", 2f)
        }
        WeatherCategory.ClearNight -> {
            fillPath("M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10Z")
        }
        WeatherCategory.PartlyCloudyDay -> {
            fillPath(circleSvgPath(9.5f, 9f, 3.2f), amber)
            strokePath("M9.5 3.2v1.4M5 5l1 1M4 9h1.4M13.5 5l-1 1", 1.6f, amber)
            fillPath("M8.5 18.5h8.2a3.3 3.3 0 0 0 .3-6.6 4.5 4.5 0 0 0-8.6-1 3.4 3.4 0 0 0 .1 7.6Z")
        }
        WeatherCategory.PartlyCloudyNight -> {
            fillPath("M13 5.2a4.3 4.3 0 0 1-4.8 4.8 4.3 4.3 0 1 0 4.8-4.8Z", nightMoon)
            fillPath("M8.5 18.5h8.2a3.3 3.3 0 0 0 .3-6.6 4.5 4.5 0 0 0-8.6-1 3.4 3.4 0 0 0 .1 7.6Z")
        }
        WeatherCategory.Fog -> {
            strokePath("M4 9h16M3 13h14M6 17h15", 2f)
        }
        WeatherCategory.Drizzle -> {
            fillPath("M7 14.5h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14.5Z", alpha = 0.88f)
            strokePath("M9 17.5l-.6 1.5M12.5 17.5l-.6 1.5M16 17.5l-.6 1.5", 1.9f)
        }
        WeatherCategory.Rain -> {
            fillPath("M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z", alpha = 0.88f)
            strokePath("M8.5 16.5l-1 3.2M12.3 16.5l-1 3.2M16.1 16.5l-1 3.2", 2f)
        }
        WeatherCategory.Snow -> {
            fillPath("M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z", alpha = 0.86f)
            fillPath(circleSvgPath(8.8f, 17.8f, 1.3f))
            fillPath(circleSvgPath(12.4f, 19.2f, 1.3f))
            fillPath(circleSvgPath(15.8f, 17.8f, 1.3f))
        }
        WeatherCategory.Storm -> {
            fillPath("M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z", alpha = 0.88f)
            fillPath("M13 14.2 10.2 18h2.4l-1 3.2 4-4.6h-2.3l.9-2.4Z", amber)
        }
        else -> {
            fillPath("M6.8 18h10.4a3.8 3.8 0 0 0 .5-7.6A5.4 5.4 0 0 0 7.2 9.1 4 4 0 0 0 6.8 18Z")
        }
    }
    return builder.build()
}

@Composable
internal fun WeatherIcon(
    category: WeatherCategory,
    isDark: Boolean,
    size: Dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val vec = remember(category, isDark) { buildWebWeatherIcon(category, isDark) }
    Icon(
        imageVector = vec,
        contentDescription = contentDescription,
        tint = Color.Unspecified,
        modifier = modifier.size(size),
    )
}

internal fun weatherIconColor(category: WeatherCategory, isDark: Boolean): Color = when (category) {
    WeatherCategory.ClearDay -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    WeatherCategory.ClearNight, WeatherCategory.PartlyCloudyNight ->
        if (isDark) Color(0xFFA5B4FC) else Color(0xFF4F46E5)
    WeatherCategory.Drizzle, WeatherCategory.Rain ->
        if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    WeatherCategory.Snow -> if (isDark) Color(0xFFBAE6FD) else Color(0xFF0EA5E9)
    WeatherCategory.Storm -> if (isDark) Color(0xFFA5B4FC) else Color(0xFF6366F1)
    else -> if (isDark) Color(0xFFCBD5E1) else Color(0xFF64748B)
}

@Composable
fun WeatherBadge(
    weather: ActiveWeatherSample,
    isDark: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val hasAqi = weather.aqi >= 0 && weather.aqiColorHex != 0L
    val aqiColor = if (hasAqi) Color(0xFF000000L or weather.aqiColorHex) else Color.Transparent
    val chipShape = if (hasAqi && !compact) {
        RoundedCornerShape(14.dp)
    } else {
        RoundedCornerShape(999.dp)
    }
    val leadSize = if (compact) 13.dp else 14.dp
    val tempStyle = TextStyle(
        fontSize = if (compact) 11.sp else 12.sp,
        lineHeight = if (compact) 12.sp else 13.sp,
        fontWeight = FontWeight.Bold,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val aqiStyle = TextStyle(
        fontSize = if (compact) 10.5.sp else 11.sp,
        lineHeight = if (compact) 11.sp else 12.sp,
        fontWeight = FontWeight.SemiBold,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )

    Surface(
        shape = chipShape,
        color = if (compact) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f)
        },
        shadowElevation = if (compact) 0.dp else 6.dp,
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, chipShape)
            .clip(chipShape)
            .clickable(onClick = onClick),
    ) {
        if (compact) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 8.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(leadSize),
                    ) {
                        WeatherIcon(
                            category = weather.category,
                            isDark = isDark,
                            size = leadSize,
                            contentDescription = weather.conditionLabel,
                        )
                    }
                    Text(
                        text = weather.tempLabel,
                        style = tempStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                if (hasAqi) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(aqiColor),
                        )
                        Text(
                            text = "AQI ${weather.aqi}",
                            style = aqiStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(
                    start = 8.dp,
                    end = 9.dp,
                    top = if (hasAqi) 5.dp else 6.dp,
                    bottom = if (hasAqi) 5.dp else 6.dp,
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(leadSize),
                    ) {
                        WeatherIcon(
                            category = weather.category,
                            isDark = isDark,
                            size = leadSize,
                            contentDescription = weather.conditionLabel,
                        )
                    }
                    Text(
                        text = weather.tempLabel,
                        style = tempStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                if (hasAqi) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(leadSize)
                                .height(11.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(aqiColor),
                            )
                        }
                        Text(
                            text = "AQI ${weather.aqi}",
                            style = aqiStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
