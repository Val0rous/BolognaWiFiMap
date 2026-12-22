package dev.valorous.bolognawifimap.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dehaze
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Floating snackbar matching Web `.dock-snackbar` with tinted squircle view icon
        AnimatedVisibility(
            visible = state.snackbar != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            state.snackbar?.let { snack ->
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
                val iconVector = if (isError) {
                    Icons.Rounded.WarningAmber
                } else {
                    when (state.view) {
                        ViewType.Crowding -> Icons.Rounded.Groups
                        ViewType.Attendance -> Icons.Rounded.BarChart
                        ViewType.Movements -> Icons.AutoMirrored.Rounded.DirectionsWalk
                        ViewType.Medians -> Icons.Rounded.Percent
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

        // Compact Google Maps-style Weather & AQI chip perched above the left corner of the dock
        state.activeWeather?.let { weather ->
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .padding(start = 4.dp, bottom = 6.dp),
            ) {
                WeatherBadge(
                    weather = weather,
                    isDark = isDark,
                    onClick = onOpenWeather,
                )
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

internal fun weatherIconVector(category: WeatherCategory): ImageVector = when (category) {
    WeatherCategory.ClearDay -> Icons.Rounded.WbSunny
    WeatherCategory.ClearNight -> Icons.Rounded.DarkMode
    WeatherCategory.PartlyCloudyDay -> Icons.Rounded.FilterDrama
    WeatherCategory.PartlyCloudyNight -> Icons.Rounded.NightsStay
    WeatherCategory.Cloudy -> Icons.Rounded.Cloud
    WeatherCategory.Fog -> Icons.Rounded.Dehaze
    WeatherCategory.Drizzle -> Icons.Rounded.Grain
    WeatherCategory.Rain -> Icons.Rounded.WaterDrop
    WeatherCategory.Snow -> Icons.Rounded.AcUnit
    WeatherCategory.Storm -> Icons.Rounded.Thunderstorm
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
    val leadSize = if (compact) 13.dp else 15.dp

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
                        Icon(
                            imageVector = weatherIconVector(weather.category),
                            contentDescription = weather.conditionLabel,
                            tint = weatherIconColor(weather.category, isDark),
                            modifier = Modifier.size(leadSize),
                        )
                    }
                    Text(
                        text = weather.tempLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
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
                            text = weather.aqi.toString(),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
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
                    end = 10.dp,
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
                        Icon(
                            imageVector = weatherIconVector(weather.category),
                            contentDescription = weather.conditionLabel,
                            tint = weatherIconColor(weather.category, isDark),
                            modifier = Modifier.size(leadSize),
                        )
                    }
                    Text(
                        text = weather.tempLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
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
                            modifier = Modifier.size(leadSize),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(aqiColor),
                            )
                        }
                        Text(
                            text = weather.aqi.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
