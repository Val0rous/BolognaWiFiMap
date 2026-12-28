package dev.valorous.bolognawifimap.android.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.model.ChartRange
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.model.YearlySlotMode
import dev.valorous.bolognawifimap.shared.state.BolognaMapStore
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Details bottom sheet with swipe-down-to-dismiss when scrolled to top and exact Web chart styles
 * (`MetricChart.vue` & `YearlyChart.vue`): dashed gridlines, smooth quadratic curves with gradient fills,
 * active dots positioned directly ON each data line, x-axis tick labels, and per-minute scrubbing.
 */
@Composable
fun DetailsBottomSheet(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
    isDesktopPanel: Boolean = false,
    onShare: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val area = state.selectedArea
    val fromArea = state.selectedFromArea
    val toArea = state.selectedToArea
    if (area == null && (fromArea == null || toArea == null)) return

    val sheetShape = if (isDesktopPanel) {
        RoundedCornerShape(28.dp)
    } else {
        RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    }
    val s = state.strings
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val halfHeightPx = minOf(screenHeightPx * 0.62f, with(density) { 500.dp.toPx() })
    val fullHeightPx = (screenHeightPx - statusBarTopPx - with(density) { 12.dp.toPx() })
        .coerceAtLeast(halfHeightPx + with(density) { 120.dp.toPx() })
    val dismissThresholdPx = with(density) { 96.dp.toPx() }
    val flingThresholdPx = with(density) { 520.dp.toPx() }

    // 2-detent mobile sheet: opens at HALF (showing map/area), swipe UP expands to FULL,
    // swipe DOWN collapses FULL -> HALF, or dismisses from HALF!
    var isExpanded by remember { mutableStateOf(false) }
    val sheetHeightPx = remember(halfHeightPx) { Animatable(halfHeightPx) }
    val dragOffsetY = remember { Animatable(0f) }

    fun applyVerticalDelta(deltaY: Float): Float {
        // deltaY < 0 = dragging UP, deltaY > 0 = dragging DOWN
        var remaining = deltaY
        var consumed = 0f

        if (remaining < 0f) {
            // Pulling UP: first cancel any dismiss offset
            if (dragOffsetY.value > 0f) {
                val nextOff = (dragOffsetY.value + remaining).coerceAtLeast(0f)
                val used = nextOff - dragOffsetY.value
                scope.launch { dragOffsetY.snapTo(nextOff) }
                remaining -= used
                consumed += used
            }
            // Then grow sheetHeightPx from HALF -> FULL before letting inner content scroll
            if (remaining < 0f && sheetHeightPx.value < fullHeightPx) {
                val nextH = (sheetHeightPx.value - remaining).coerceAtMost(fullHeightPx)
                val used = -(nextH - sheetHeightPx.value)
                scope.launch { sheetHeightPx.snapTo(nextH) }
                consumed += used
            }
        } else if (remaining > 0f) {
            // Pulling DOWN: first shrink sheetHeightPx from FULL -> HALF
            if (sheetHeightPx.value > halfHeightPx) {
                val nextH = (sheetHeightPx.value - remaining).coerceAtLeast(halfHeightPx)
                val used = sheetHeightPx.value - nextH
                scope.launch { sheetHeightPx.snapTo(nextH) }
                remaining -= used
                consumed += used
            }
            // Any leftover downward drag below HALF translates toward dismiss
            if (remaining > 0f) {
                val nextOff = (dragOffsetY.value + remaining).coerceAtLeast(0f)
                val used = nextOff - dragOffsetY.value
                scope.launch { dragOffsetY.snapTo(nextOff) }
                consumed += used
            }
        }
        return consumed
    }

    suspend fun settleSheet(velocityY: Float) {
        val h = sheetHeightPx.value
        val off = dragOffsetY.value
        val springSpec = spring<Float>(dampingRatio = 0.82f, stiffness = 420f)
        val midThreshold = (fullHeightPx - halfHeightPx) * 0.35f

        if (!isExpanded) {
            when {
                off > dismissThresholdPx || (off > 24f && velocityY > flingThresholdPx) -> {
                    onClose()
                    dragOffsetY.snapTo(0f)
                    sheetHeightPx.snapTo(halfHeightPx)
                    return
                }
                h > halfHeightPx + midThreshold || velocityY < -flingThresholdPx -> {
                    isExpanded = true
                    dragOffsetY.animateTo(0f, springSpec)
                    sheetHeightPx.animateTo(fullHeightPx, springSpec)
                }
                else -> {
                    dragOffsetY.animateTo(0f, springSpec)
                    sheetHeightPx.animateTo(halfHeightPx, springSpec)
                }
            }
        } else {
            when {
                off > dismissThresholdPx -> {
                    isExpanded = false
                    onClose()
                    dragOffsetY.snapTo(0f)
                    sheetHeightPx.snapTo(halfHeightPx)
                    return
                }
                h < fullHeightPx - midThreshold || velocityY > flingThresholdPx -> {
                    isExpanded = false
                    dragOffsetY.animateTo(0f, springSpec)
                    sheetHeightPx.animateTo(halfHeightPx, springSpec)
                }
                else -> {
                    dragOffsetY.animateTo(0f, springSpec)
                    sheetHeightPx.animateTo(fullHeightPx, springSpec)
                }
            }
        }
    }

    // Unified NestedScrollConnection:
    // - Swipe UP anywhere while not yet FULL expands the sheet FIRST before scrolling inner content
    // - Swipe DOWN once scrolled to top collapses FULL -> HALF, or dismisses HALF
    val nestedScrollConnection = remember(scrollState, halfHeightPx, fullHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y < 0f && (dragOffsetY.value > 0f || sheetHeightPx.value < fullHeightPx - 1f)) {
                    val consumed = applyVerticalDelta(available.y)
                    return Offset(0f, consumed)
                }
                if (available.y > 0f && dragOffsetY.value > 0f) {
                    val consumed = applyVerticalDelta(available.y)
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && scrollState.value == 0 && source == NestedScrollSource.UserInput) {
                    val used = applyVerticalDelta(available.y)
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val movingBetweenDetents = dragOffsetY.value > 0f ||
                    (sheetHeightPx.value > halfHeightPx + 1f && sheetHeightPx.value < fullHeightPx - 1f) ||
                    (isExpanded && scrollState.value == 0 && available.y > flingThresholdPx) ||
                    (!isExpanded && available.y < -flingThresholdPx)
                if (movingBetweenDetents) {
                    settleSheet(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Surface(
        shape = sheetShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.98f),
        shadowElevation = 16.dp,
        modifier = modifier
            .then(
                if (isDesktopPanel) {
                    Modifier
                        .width(396.dp)
                        .heightIn(max = 580.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, sheetShape)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(with(density) { sheetHeightPx.value.toDp() })
                        .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                        .nestedScroll(nestedScrollConnection)
                }
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isDesktopPanel) Modifier else Modifier.navigationBarsPadding()),
        ) {
            if (!isDesktopPanel) {
                // Grab handle + draggable top zone (swipe UP expands to FULL, swipe DOWN collapses to HALF or dismisses; tap toggles)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                val target = if (isExpanded) halfHeightPx else fullHeightPx
                                isExpanded = !isExpanded
                                sheetHeightPx.animateTo(target, spring(dampingRatio = 0.82f, stiffness = 420f))
                            }
                        }
                        .pointerInput(halfHeightPx, fullHeightPx) {
                            var lastVelocityY = 0f
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    scope.launch { settleSheet(lastVelocityY) }
                                },
                                onDragCancel = {
                                    scope.launch { settleSheet(0f) }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    lastVelocityY = dragAmount * 60f
                                    applyVerticalDelta(dragAmount)
                                },
                            )
                        }
                        .padding(top = 10.dp, bottom = 6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            } else {
                Spacer(Modifier.height(14.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            ) {
                // Header: Area name OR 2-line stacked FROM / TO
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (fromArea != null && toArea != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BadgePill(s.fromBadge, BolognaColors.FromBadge)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = fromArea.zoneName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(14.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = BolognaColors.accentFor(ViewType.Movements, isDark),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BadgePill(s.toBadge, BolognaColors.ToBadge)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = toArea.zoneName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else if (area != null) {
                            Text(
                                text = area.zoneName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (fromArea != null && toArea != null && state.hasReverseMovement) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .clickable { store.swapSelectedMovement() },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = s.swapDirection,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(onClick = onShare),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = s.shareDetailsTooltip,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(onClick = onClose),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = s.close,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Date/time on left, compact single-line Weather & AQI chip flush to the right edge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${s.formatDisplayDate(state.date)} · ${GeoMath.formatTime(state.hour, state.minute, state.use24HourTime)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    state.activeWeather?.let { weather ->
                        WeatherBadge(
                            weather = weather,
                            isDark = isDark,
                            compact = true,
                            onClick = { store.openWeatherModal() },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Metric switcher pills (Crowding & Attendance disabled when inspecting a movement arc)
                val isArc = fromArea != null && toArea != null
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    listOf(ViewType.Crowding, ViewType.Attendance, ViewType.Movements, ViewType.Medians).forEach { v ->
                        val disabled = isArc && (v == ViewType.Crowding || v == ViewType.Attendance)
                        val active = !disabled && (state.view == v || (state.view == ViewType.Areas && v == ViewType.Crowding && fromArea == null))
                        val vAccent = BolognaColors.accentFor(v, isDark)
                        Text(
                            text = s.viewName(v),
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                disabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
                                active -> Color.White
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        disabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
                                        active -> vAccent
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                )
                                .border(
                                    1.dp,
                                    when {
                                        disabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        active -> vAccent
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    },
                                    RoundedCornerShape(999.dp),
                                )
                                .then(if (!disabled) Modifier.clickable { store.setView(v) } else Modifier)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (fromArea != null && toArea != null) {
                    MovementDetailsContent(
                        store = store,
                        state = state,
                        isDark = isDark,
                        isDesktopPanel = isDesktopPanel,
                    )
                } else if (area != null) {
                    AreaDetailsContent(
                        store = store,
                        state = state,
                        areaId = area.zoneId,
                        isDark = isDark,
                        isDesktopPanel = isDesktopPanel,
                    )
                }
            }
        }
    }
}

@Composable
private fun AreaDetailsContent(
    store: BolognaMapStore,
    state: BolognaUiState,
    areaId: String,
    isDark: Boolean,
    isDesktopPanel: Boolean,
) {
    val s = state.strings
    val crowdSeries = state.crowdingByDate[state.date]?.get(areaId)
    val attSeries = state.attendanceByDate[state.date]?.get(areaId)
    val nextDate = if (state.hour == 23 && state.interpolated && state.minute > 0) GeoMath.calculateDate(state.date, 1) else null

    val crowdNow = GeoMath.sampleHourlyValue(
        crowdSeries, state.hour, state.minute, state.interpolated,
        nextDate?.let { state.crowdingByDate[it]?.get(areaId)?.firstOrNull() },
    )
    val attNow = GeoMath.sampleHourlyValue(
        attSeries, state.hour, state.minute, state.interpolated,
        nextDate?.let { state.attendanceByDate[it]?.get(areaId)?.firstOrNull() },
    )
    val netFlow = remember(state.date, state.hour, state.minute, state.interpolated, state.movementsByDate, areaId) {
        store.zoneNetFlow(areaId)
    }
    val (hourlyIn, hourlyOut) = remember(state.date, state.movementsByDate, areaId) {
        store.zoneHourlyFlow(areaId)
    }
    val travelTimeNow = remember(state.date, state.hour, state.minute, state.interpolated, state.movementsByDate, state.mediansByDate, state.streetRoutes, state.settings.movementPathMode, areaId) {
        store.zoneTravelTime(areaId)
    }
    val (hourlyInMed, hourlyOutMed) = remember(state.date, state.movementsByDate, state.mediansByDate, areaId) {
        store.zoneHourlyTravelTime(areaId)
    }

    val isPassengerFlowMode = state.view == ViewType.Movements
    val isTravelTimeMode = state.view == ViewType.Medians
    val outflowAccent = if (isDark) Color(0xFF9FA8DA) else Color(0xFF3F51B5)
    val outgoingTimeAccent = if (isDark) Color(0xFFCE93D8) else Color(0xFF9C27B0)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        when {
            isPassengerFlowMode -> {
                val inTotal = hourlyIn.sum().roundToInt()
                val inPeak = hourlyIn.maxOrNull()?.roundToInt() ?: 0
                val outTotal = hourlyOut.sum().roundToInt()
                val outPeak = hourlyOut.maxOrNull()?.roundToInt() ?: 0
                MetricCard(
                    title = s.inflow,
                    value = "${netFlow.inflow.roundToInt()}",
                    subtitle = "${s.dailyTotal} $inTotal · ${s.peak} $inPeak",
                    accent = BolognaColors.accentFor(ViewType.Movements, isDark),
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = s.outflow,
                    value = "${netFlow.outflow.roundToInt()}",
                    subtitle = "${s.dailyTotal} $outTotal · ${s.peak} $outPeak",
                    accent = outflowAccent,
                    modifier = Modifier.weight(1f),
                )
            }
            isTravelTimeMode -> {
                val inNonZero = hourlyInMed.filter { it > 0.0 }
                val inAvg = if (inNonZero.isNotEmpty()) inNonZero.average() else 0.0
                val inPeak = hourlyInMed.maxOrNull() ?: 0.0
                val outNonZero = hourlyOutMed.filter { it > 0.0 }
                val outAvg = if (outNonZero.isNotEmpty()) outNonZero.average() else 0.0
                val outPeak = hourlyOutMed.maxOrNull() ?: 0.0
                MetricCard(
                    title = s.incomingTime,
                    value = if (travelTimeNow.avgIncomingSec > 0.0) GeoMath.formatDurationSeconds(travelTimeNow.avgIncomingSec) else s.noData,
                    subtitle = "${s.average} ${if (inAvg > 0.0) GeoMath.formatDurationSeconds(inAvg) else s.noData} · ${s.peak} ${if (inPeak > 0.0) GeoMath.formatDurationSeconds(inPeak) else s.noData}",
                    accent = BolognaColors.accentFor(ViewType.Medians, isDark),
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = s.outgoingTime,
                    value = if (travelTimeNow.avgOutgoingSec > 0.0) GeoMath.formatDurationSeconds(travelTimeNow.avgOutgoingSec) else s.noData,
                    subtitle = "${s.average} ${if (outAvg > 0.0) GeoMath.formatDurationSeconds(outAvg) else s.noData} · ${s.peak} ${if (outPeak > 0.0) GeoMath.formatDurationSeconds(outPeak) else s.noData}",
                    accent = outgoingTimeAccent,
                    modifier = Modifier.weight(1f),
                )
            }
            else -> {
                val cPeak = crowdSeries?.maxOrNull()?.roundToInt() ?: 0
                val cNonZero = crowdSeries?.filter { it > 0.0 }.orEmpty()
                val cAvg = if (cNonZero.isNotEmpty()) cNonZero.average().roundToInt() else 0
                val aPeak = attSeries?.maxOrNull()?.roundToInt() ?: 0
                val aNonZero = attSeries?.filter { it > 0.0 }.orEmpty()
                val aAvg = if (aNonZero.isNotEmpty()) aNonZero.average().roundToInt() else 0
                MetricCard(
                    title = s.crowding,
                    value = if (crowdNow.isFinite() && crowdNow > 0) "${crowdNow.roundToInt()}" else s.noData,
                    subtitle = "${s.peak} $cPeak · ${s.average} $cAvg",
                    accent = BolognaColors.accentFor(ViewType.Crowding, isDark),
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = s.attendance,
                    value = if (attNow.isFinite() && attNow > 0) "${attNow.roundToInt()}" else s.noData,
                    subtitle = "${s.peak} $aPeak · ${s.average} $aAvg",
                    accent = BolognaColors.accentFor(ViewType.Attendance, isDark),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    if (isTravelTimeMode) {
        val avgTripText = if (travelTimeNow.avgOverallSec > 0.0) GeoMath.formatDurationSeconds(travelTimeNow.avgOverallSec) else s.noData
        val speedLabel = if (travelTimeNow.avgSpeedKmh > 0.0) {
            if (travelTimeNow.avgSpeedKmh < 10.0) {
                val tenths = (travelTimeNow.avgSpeedKmh * 10.0).roundToInt()
                "${tenths / 10}.${tenths % 10} km/h"
            } else {
                "${travelTimeNow.avgSpeedKmh.roundToInt()} km/h"
            }
        } else s.noData

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = "${s.avgTrip}: $avgTripText",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = s.avgSpeed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = speedLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = BolognaColors.onContainerFor(ViewType.Medians, isDark),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(BolognaColors.containerFor(ViewType.Medians, isDark))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    } else {
        // Net flow strip — shown on Presence & Passengers Area details
        val inInt = netFlow.inflow.roundToInt()
        val outInt = netFlow.outflow.roundToInt()
        val netInt = netFlow.net.roundToInt()
        val hasFlow = netFlow.total > 0.0
        val isFilling = hasFlow && netInt > 0
        val isEmptying = hasFlow && netInt < 0
        val flowBadgeText = when {
            !hasFlow -> "0 · ${s.noData}"
            netInt > 0 -> "+$netInt · ${s.filling}"
            netInt < 0 -> "$netInt · ${s.emptying}"
            else -> "0 · ${s.balanced}"
        }
        val flowBadgeBg = when {
            isFilling -> BolognaColors.containerFor(ViewType.Movements, isDark)
            isEmptying -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        }
        val flowBadgeFg = when {
            isFilling -> BolognaColors.onContainerFor(ViewType.Movements, isDark)
            isEmptying -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = s.netFlow,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${s.inflow} $inInt",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${s.outflow} $outInt",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = flowBadgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = flowBadgeFg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(flowBadgeBg)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    val yearlyZone = state.currentYearlyPayload?.zones?.get(areaId)
    val (yearInMed, yearOutMed) = remember(state.currentYearlyPayload, areaId, isTravelTimeMode) {
        if (isTravelTimeMode) store.zoneYearlyTravelTime(areaId) else (emptyList<Double>() to emptyList())
    }
    val primaryDay = when {
        isTravelTimeMode -> hourlyInMed
        isPassengerFlowMode -> hourlyIn
        else -> crowdSeries ?: List(24) { 0.0 }
    }
    val secondaryDay = when {
        isTravelTimeMode -> hourlyOutMed
        isPassengerFlowMode -> hourlyOut
        else -> attSeries ?: List(24) { 0.0 }
    }
    val primaryYear = when {
        isTravelTimeMode -> yearInMed
        isPassengerFlowMode -> yearlyZone?.inflow ?: emptyList()
        else -> yearlyZone?.c ?: emptyList()
    }
    val secondaryYear = when {
        isTravelTimeMode -> yearOutMed
        isPassengerFlowMode -> yearlyZone?.out ?: emptyList()
        else -> yearlyZone?.a ?: emptyList()
    }

    DualScaleChartSection(
        store = store,
        state = state,
        isDesktopPanel = isDesktopPanel,
        primaryLabel = when {
            isTravelTimeMode -> s.incomingTime
            isPassengerFlowMode -> s.inflow
            else -> s.crowding
        },
        secondaryLabel = when {
            isTravelTimeMode -> s.outgoingTime
            isPassengerFlowMode -> s.outflow
            else -> s.attendance
        },
        primaryColor = when {
            isTravelTimeMode -> BolognaColors.accentFor(ViewType.Medians, isDark)
            isPassengerFlowMode -> BolognaColors.accentFor(ViewType.Movements, isDark)
            else -> BolognaColors.accentFor(ViewType.Crowding, isDark)
        },
        secondaryColor = when {
            isTravelTimeMode -> outgoingTimeAccent
            isPassengerFlowMode -> outflowAccent
            else -> BolognaColors.accentFor(ViewType.Attendance, isDark)
        },
        primaryAsBarsInDay = false,
        independentScales = false,
        primaryFormatAsDuration = isTravelTimeMode,
        secondaryFormatAsDuration = isTravelTimeMode,
        titleDayOverride = when {
            isTravelTimeMode -> s.hourlyTravelTime
            isPassengerFlowMode -> s.hourlyFlow
            else -> null
        },
        titleYearOverride = when {
            isTravelTimeMode -> s.yearlyTravelTime
            isPassengerFlowMode -> s.yearlyFlow
            else -> null
        },
        dayPrimary = primaryDay,
        daySecondary = secondaryDay,
        yearPrimary = primaryYear,
        yearSecondary = secondaryYear,
    )

    val connections = remember(state.view, state.date, state.hour, state.minute, state.interpolated, state.movementsByDate, state.mediansByDate, areaId) {
        store.topConnectionsForZone(areaId)
    }
    Spacer(Modifier.height(12.dp))
    Text(
        text = "${s.topConnectionsAt} ${GeoMath.formatTime(state.hour, state.minute, state.use24HourTime)}",
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))
    if (connections.isEmpty()) {
        Text(text = s.noConnections, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            connections.forEach { conn ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .clickable { store.selectMovement(conn.fromId, conn.toId) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (conn.isOutgoing) "→" else "←",
                            fontWeight = FontWeight.Bold,
                            color = if (conn.isOutgoing) BolognaColors.ToBadge else BolognaColors.FromBadge,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = conn.zoneName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = buildString {
                            if (isTravelTimeMode) {
                                if (conn.medianSeconds > 0) {
                                    append(GeoMath.formatDurationSeconds(conn.medianSeconds.toDouble()))
                                }
                                if (conn.passengers > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append("${conn.passengers}")
                                }
                            } else {
                                append("${conn.passengers}")
                                if (conn.medianSeconds > 0) {
                                    append(" · ${GeoMath.formatDurationSeconds(conn.medianSeconds.toDouble())}")
                                }
                            }
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BolognaColors.accentFor(
                            if (isTravelTimeMode) ViewType.Medians else ViewType.Movements,
                            isDark,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun MovementDetailsContent(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
    isDesktopPanel: Boolean,
) {
    val s = state.strings
    val mov = state.selectedMovement ?: return
    val nextDate = if (state.hour == 23 && state.interpolated && state.minute > 0) GeoMath.calculateDate(state.date, 1) else null

    val passSeries = state.movementsByDate[state.date]?.get(mov.fromId)?.get(mov.toId)
    val medSeries = state.mediansByDate[state.date]?.get(mov.fromId)?.get(mov.toId)

    val passNow = GeoMath.sampleHourlyValue(
        passSeries, state.hour, state.minute, state.interpolated,
        nextDate?.let { state.movementsByDate[it]?.get(mov.fromId)?.get(mov.toId)?.firstOrNull() },
    )
    val medNow = GeoMath.sampleHourlyMedian(
        medSeries, state.hour, state.minute, state.interpolated,
        nextDate?.let { state.mediansByDate[it]?.get(mov.fromId)?.get(mov.toId)?.firstOrNull() },
    )

    val dist = store.selectedMovementDistance()
    val speedLabel = (if (dist != null && medNow.isFinite() && medNow > 0.0) {
        GeoMath.formatSpeedKmh(dist.meters, medNow)
    } else null) ?: s.noData

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        MetricCard(
            title = s.passengers,
            value = if (passNow.isFinite() && passNow > 0) "${passNow.roundToInt()}" else s.noData,
            subtitle = "${s.dailyTotal} ${passSeries?.sum()?.roundToInt() ?: 0} · ${s.peak} ${passSeries?.maxOrNull()?.roundToInt() ?: 0}",
            accent = BolognaColors.accentFor(ViewType.Movements, isDark),
            modifier = Modifier.weight(1f),
        )
        val positiveMeds = medSeries?.filter { it > 0.0 }.orEmpty()
        val avgMed = if (positiveMeds.isNotEmpty()) positiveMeds.average() else 0.0
        MetricCard(
            title = s.medianTime,
            value = if (medNow.isFinite() && medNow > 0) GeoMath.formatDurationSeconds(medNow) else s.noData,
            subtitle = if (avgMed > 0.0) "${s.average} ${GeoMath.formatDurationSeconds(avgMed)}" else s.noData,
            accent = BolognaColors.accentFor(ViewType.Medians, isDark),
            modifier = Modifier.weight(1f),
        )
    }

    if (dist != null) {
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = "${if (dist.isStreet) s.streetDistance else s.directDistance}: ${GeoMath.formatDistanceMeters(dist.meters)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = s.avgSpeed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = speedLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = BolognaColors.onContainerFor(ViewType.Movements, isDark),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(BolognaColors.containerFor(ViewType.Movements, isDark))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    val pairSeries = state.currentYearlyPayload?.pairs?.get("${mov.fromId}|${mov.toId}")
    // Matching Web: Movements Day uses Bars (Passengers) + Smooth Line (Median time) on independent scales!
    DualScaleChartSection(
        store = store,
        state = state,
        isDesktopPanel = isDesktopPanel,
        primaryLabel = s.passengers,
        secondaryLabel = s.medianTime,
        primaryColor = BolognaColors.accentFor(ViewType.Movements, isDark),
        secondaryColor = BolognaColors.accentFor(ViewType.Medians, isDark),
        primaryAsBarsInDay = false,
        independentScales = true,
        secondaryFormatAsDuration = true,
        dayPrimary = passSeries ?: List(24) { 0.0 },
        daySecondary = medSeries ?: List(24) { 0.0 },
        yearPrimary = pairSeries?.p ?: emptyList(),
        yearSecondary = pairSeries?.m ?: emptyList(),
    )
}

/**
 * Pixel-faithful port of Web's `MetricChart.vue` (Day) and `YearlyChart.vue` (Year):
 * - Dashed horizontal gridlines (0%, 50%, 100%)
 * - Smooth quadratic curves with vertical gradient fills (28% -> 2%) and rounded bars (Movement Day)
 * - Subtle vertical cursor hairline (`onSurface` 45% alpha)
 * - Active dots positioned DIRECTLY ON each line at its exact interpolated Y value!
 * - X-axis tick labels (`00 04 08 12 16 20 23` / `Jan Mar May Jul Sep Nov`)
 */
@Composable
private fun DualScaleChartSection(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDesktopPanel: Boolean,
    primaryLabel: String,
    secondaryLabel: String,
    primaryColor: Color,
    secondaryColor: Color,
    primaryAsBarsInDay: Boolean,
    independentScales: Boolean,
    primaryFormatAsDuration: Boolean = false,
    secondaryFormatAsDuration: Boolean = false,
    titleDayOverride: String? = null,
    titleYearOverride: String? = null,
    dayPrimary: List<Double>,
    daySecondary: List<Double>,
    yearPrimary: List<Double>,
    yearSecondary: List<Double>,
) {
    val s = state.strings
    val isYear = state.chartRange == ChartRange.Year
    val primary = if (isYear) yearPrimary else dayPrimary
    val secondary = if (isYear) yearSecondary else daySecondary

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val baselineColor = MaterialTheme.colorScheme.onSurface
    val cursorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val dotStrokeColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val weekdayBaseline = if (!isYear) state.activeWeekdayBaseline() else null

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Text(
                text = if (isYear) (titleYearOverride ?: s.yearlyProfile) else (titleDayOverride ?: s.hourlyProfile),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (isYear) s.tapDateHint else s.tapHourHint,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Day | Year segmented switch
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                .padding(3.dp),
        ) {
            listOf(ChartRange.Day to s.chartDay, ChartRange.Year to s.chartYear).forEach { (range, lbl) ->
                val active = state.chartRange == range
                Text(
                    text = lbl,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) primaryColor else Color.Transparent)
                        .clickable { store.setChartRange(range) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }

    if (isYear) {
        Spacer(Modifier.height(6.dp))
        // Compact Yearly slot switch: `Daily max` | active discrete hour `HH:00`
        // Tapping the hour pill selects fixed-hour mode first; tapping it again opens the hour-only TimePicker.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                .padding(3.dp),
        ) {
            val isMaxActive = state.yearlySlotMode == YearlySlotMode.Max
            Text(
                text = s.yearlyMax,
                fontSize = 11.sp,
                fontWeight = if (isMaxActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isMaxActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isMaxActive) primaryColor else Color.Transparent)
                    .clickable { store.setYearlySlotMode(YearlySlotMode.Max) }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )

            val isHourActive = state.yearlySlotMode == YearlySlotMode.Hour
            Text(
                text = GeoMath.formatHourClock(state.hour, state.use24HourTime),
                fontSize = 11.sp,
                fontWeight = if (isHourActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isHourActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isHourActive) primaryColor else Color.Transparent)
                    .clickable {
                        if (isHourActive) {
                            store.openHourOnlyPicker()
                        } else {
                            store.setYearlySlotMode(YearlySlotMode.Hour)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }

    Spacer(Modifier.height(8.dp))

    if (isYear && state.isLoadingYearly) {
        LinearProgressIndicator(
            color = primaryColor,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
        )
        Spacer(Modifier.height(6.dp))
    }

    val dates = state.currentYearlyPayload?.dates.orEmpty()
    val year = state.currentYear
    val yearStartMs = remember(year) { GeoMath.dateHourToEpochMs("$year-01-01", 0, 0) }
    val yearEndMs = remember(year) { GeoMath.dateHourToEpochMs("$year-12-31", 0, 0) }
    val yearSpanMs = (yearEndMs - yearStartMs).coerceAtLeast(1L)

    val activeYearIdx = remember(dates, state.date) {
        if (dates.isEmpty()) -1
        else {
            val exact = dates.indexOf(state.date)
            if (exact >= 0) exact
            else {
                val targetMs = GeoMath.dateHourToEpochMs(state.date, 0, 0)
                dates.indices.minByOrNull { abs(GeoMath.dateHourToEpochMs(dates[it], 0, 0) - targetMs) } ?: 0
            }
        }
    }

    fun handleChartTouch(xFraction: Float) {
        val f = xFraction.coerceIn(0f, 1f)
        if (isYear) {
            if (dates.isNotEmpty()) {
                val targetMs = yearStartMs + (f * yearSpanMs).toLong()
                val nearest = dates.minByOrNull { abs(GeoMath.dateHourToEpochMs(it, 0, 0) - targetMs) }
                if (nearest != null) {
                    store.setDateTime(nearest, state.hour, state.minute)
                }
            }
        } else if (state.isContinuousTime) {
            val totalMin = (f * 1440f).roundToInt().coerceIn(0, 1439)
            store.setDateTime(state.date, totalMin / 60, totalMin % 60)
        } else {
            val h = (f * 24f).toInt().coerceIn(0, 23)
            store.setDateTime(state.date, h, 0)
        }
    }

    val padLDp = 32.dp
    val padRDp = if (independentScales) 32.dp else 12.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .pointerInput(isYear, dates, state.date, state.isContinuousTime, independentScales) {
                detectTapGestures { offset ->
                    val padL = padLDp.toPx()
                    val padR = padRDp.toPx()
                    val plotW = (size.width - padL - padR).coerceAtLeast(1f)
                    handleChartTouch((offset.x - padL) / plotW)
                }
            }
            .pointerInput(isYear, dates, state.date, state.isContinuousTime, independentScales) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val padL = padLDp.toPx()
                    val padR = padRDp.toPx()
                    val plotW = (size.width - padL - padR).coerceAtLeast(1f)
                    handleChartTouch((change.position.x - padL) / plotW)
                }
            },
    ) {
        val baselineMax = maxOf(
            weekdayBaseline?.values?.maxOrNull() ?: 0.0,
            weekdayBaseline?.scaleFloor ?: 0.0,
        )
        val sharedMax = maxOf(
            primary.maxOrNull() ?: 0.0,
            secondary.maxOrNull() ?: 0.0,
            baselineMax,
        ).coerceAtLeast(1.0)
        val maxP = if (independentScales) {
            maxOf(
                primary.maxOrNull() ?: 0.0,
                if (weekdayBaseline != null && !weekdayBaseline.scaleWithSecondary) baselineMax else 0.0,
            ).coerceAtLeast(1.0)
        } else sharedMax
        val maxS = if (independentScales) {
            maxOf(
                secondary.maxOrNull() ?: 0.0,
                if (weekdayBaseline != null && weekdayBaseline.scaleWithSecondary) baselineMax else 0.0,
            ).coerceAtLeast(1.0)
        } else sharedMax

        Canvas(modifier = Modifier.fillMaxSize()) {
            val padL = padLDp.toPx()
            val padR = padRDp.toPx()
            val padT = 14.dp.toPx()
            val padB = 24.dp.toPx()
            val plotW = (size.width - padL - padR).coerceAtLeast(1f)
            val plotH = (size.height - padT - padB).coerceAtLeast(1f)

            // 1. Subtle dashed horizontal guide lines (0%, 50%, 100%) matching Web
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()), 0f)
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = padT + plotH * frac
                drawLine(
                    color = gridColor,
                    start = Offset(padL, y),
                    end = Offset(padL + plotW, y),
                    strokeWidth = 0.8.dp.toPx(),
                    pathEffect = dashEffect,
                )
            }

            // 1b. Compact vertical Y-axis ticks (top + mid only, omitting 0)
            val yLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.RIGHT
                textSize = 8.5.sp.toPx()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = axisLabelColor.copy(alpha = 0.78f).toArgb()
            }
            val yTextOffset = (yLeftPaint.descent() + yLeftPaint.ascent()) / 2f
            val hasPrimaryData = primary.any { it > 0.0 } || secondary.any { it > 0.0 } || baselineMax > 0.0
            if (hasPrimaryData) {
                val topLbl = GeoMath.formatChartAxisValue(maxP, isDuration = primaryFormatAsDuration)
                val midLbl = GeoMath.formatChartAxisValue(maxP / 2.0, isDuration = primaryFormatAsDuration)
                if (topLbl.isNotEmpty()) {
                    drawContext.canvas.nativeCanvas.drawText(topLbl, padL - 5.dp.toPx(), padT - yTextOffset, yLeftPaint)
                }
                if (midLbl.isNotEmpty() && midLbl != topLbl) {
                    drawContext.canvas.nativeCanvas.drawText(midLbl, padL - 5.dp.toPx(), padT + plotH * 0.5f - yTextOffset, yLeftPaint)
                }
            }
            if (independentScales && (secondary.any { it > 0.0 } || (weekdayBaseline?.scaleWithSecondary == true && baselineMax > 0.0))) {
                val yRightPaint = Paint(yLeftPaint).apply { textAlign = Paint.Align.LEFT }
                val topLbl = GeoMath.formatChartAxisValue(maxS, isDuration = secondaryFormatAsDuration)
                val midLbl = GeoMath.formatChartAxisValue(maxS / 2.0, isDuration = secondaryFormatAsDuration)
                if (topLbl.isNotEmpty()) {
                    drawContext.canvas.nativeCanvas.drawText(topLbl, padL + plotW + 5.dp.toPx(), padT - yTextOffset, yRightPaint)
                }
                if (midLbl.isNotEmpty() && midLbl != topLbl) {
                    drawContext.canvas.nativeCanvas.drawText(midLbl, padL + plotW + 5.dp.toPx(), padT + plotH * 0.5f - yTextOffset, yRightPaint)
                }
            }

            fun yFor(value: Double, maxVal: Double): Float =
                padT + plotH - ((value.coerceAtLeast(0.0) / maxVal) * plotH).toFloat()

            fun drawSmoothSeries(pts: List<Offset>, color: Color, fillTopAlpha: Float, strokeDp: Float) {
                if (pts.size < 2) return
                val linePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) {
                        val c = pts[i]
                        val n = pts[i + 1]
                        quadraticTo(c.x, c.y, (c.x + n.x) / 2f, (c.y + n.y) / 2f)
                    }
                    lineTo(pts.last().x, pts.last().y)
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(pts.last().x, padT + plotH)
                    lineTo(pts.first().x, padT + plotH)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = fillTopAlpha), color.copy(alpha = 0.02f)),
                        startY = padT,
                        endY = padT + plotH,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = color,
                    style = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            fun drawLineDot(cx: Float, cy: Float, color: Color) {
                drawCircle(color = dotStrokeColor, radius = 6.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = color, radius = 4.2.dp.toPx(), center = Offset(cx, cy))
            }

            val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = 9.sp.toPx()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = axisLabelColor.toArgb()
            }

            if (!isYear) {
                // DAY MODE (matching MetricChart.vue: 00:00 -> 24:00, hourly buckets centered at hr + 0.5)
                fun xForHour(h: Float): Float = padL + (h / 24f) * plotW

                // Typical weekday discrete 24-hour background histogram (Google Maps style, centered between hour marks)
                if (weekdayBaseline != null && weekdayBaseline.values.size == 24) {
                    val baseMax = if (independentScales) {
                        if (weekdayBaseline.scaleWithSecondary) maxS else maxP
                    } else sharedMax
                    val barW = maxOf(5.dp.toPx(), plotW / 24f - 2.6.dp.toPx())
                    for (hr in 0 until 24) {
                        val v = weekdayBaseline.values[hr]
                        if (v <= 0.0) continue
                        val barH = ((v / baseMax) * plotH).toFloat().coerceAtLeast(1.5f)
                        val x = xForHour(hr + 0.5f) - barW / 2f
                        drawRoundRect(
                            color = baselineColor.copy(alpha = if (hr == state.hour) 0.28f else 0.14f),
                            topLeft = Offset(x, padT + plotH - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                        )
                    }
                }

                // Primary: smooth line (or bars if explicitly requested)
                if (primary.isNotEmpty()) {
                    if (primaryAsBarsInDay) {
                        val barW = maxOf(4.dp.toPx(), plotW / 24f - 3.dp.toPx())
                        for (hr in 0 until minOf(24, primary.size)) {
                            val barH = ((primary[hr].coerceAtLeast(0.0) / maxP) * plotH).toFloat()
                            val x = xForHour(hr + 0.5f) - barW / 2f
                            drawRoundRect(
                                color = primaryColor.copy(alpha = if (hr == state.hour) 0.95f else 0.42f),
                                topLeft = Offset(x, padT + plotH - barH),
                                size = Size(barW, barH.coerceAtLeast(1.5f)),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            )
                        }
                    } else {
                        val count = minOf(24, primary.size)
                        val pts = buildList {
                            add(Offset(xForHour(0f), yFor(primary[0], maxP)))
                            for (hr in 0 until count) {
                                add(Offset(xForHour(hr + 0.5f), yFor(primary[hr], maxP)))
                            }
                            if (count >= 24) {
                                add(Offset(xForHour(24f), yFor(primary[23], maxP)))
                            }
                        }
                        drawSmoothSeries(pts, primaryColor, fillTopAlpha = 0.28f, strokeDp = 2.2f)
                    }
                }

                // Secondary smooth line
                if (secondary.size >= 2) {
                    val count = minOf(24, secondary.size)
                    val pts = buildList {
                        add(Offset(xForHour(0f), yFor(secondary[0], maxS)))
                        for (hr in 0 until count) {
                            add(Offset(xForHour(hr + 0.5f), yFor(secondary[hr], maxS)))
                        }
                        if (count >= 24) {
                            add(Offset(xForHour(24f), yFor(secondary[23], maxS)))
                        }
                    }
                    drawSmoothSeries(pts, secondaryColor, fillTopAlpha = 0.28f, strokeDp = 2.2f)
                }

                fun sampleCentered(values: List<Double>, xHour: Float): Double {
                    if (values.isEmpty()) return 0.0
                    val u = (xHour - 0.5f).coerceIn(0f, (values.size - 1).toFloat())
                    val i0 = u.toInt().coerceIn(0, values.lastIndex)
                    val i1 = minOf(values.lastIndex, i0 + 1)
                    val frac = (u - i0).toDouble()
                    return values[i0] + (values[i1] - values[i0]) * frac
                }

                // Vertical cursor hairline (centered at :30 in discrete mode, smooth clock in continuous mode)
                val cursorHour = if (state.isContinuousTime) {
                    (state.hour + state.minute / 60f).coerceIn(0f, 24f)
                } else {
                    state.hour.coerceIn(0, 23) + 0.5f
                }
                val cursorX = xForHour(cursorHour)
                drawLine(
                    color = cursorColor,
                    start = Offset(cursorX, padT - 2.dp.toPx()),
                    end = Offset(cursorX, padT + plotH),
                    strokeWidth = 1.25.dp.toPx(),
                )

                // Active dots positioned DIRECTLY ON each :30-centered line series!
                if (!primaryAsBarsInDay && primary.isNotEmpty()) {
                    drawLineDot(cursorX, yFor(sampleCentered(primary, cursorHour), maxP), primaryColor)
                }
                if (secondary.isNotEmpty()) {
                    drawLineDot(cursorX, yFor(sampleCentered(secondary, cursorHour), maxS), secondaryColor)
                }

                // X-axis hour ticks: 00 02 .. 22 (24h) or 12A 3A 6A 9A 12P 3P 6P 9P (12h)
                val labelY = size.height - 6.dp.toPx()
                val xTicks = if (state.use24HourTime) {
                    listOf(0, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22)
                } else {
                    listOf(0, 3, 6, 9, 12, 15, 18, 21)
                }
                xTicks.forEach { hr ->
                    drawContext.canvas.nativeCanvas.drawText(
                        GeoMath.formatHourTick(hr, state.use24HourTime),
                        xForHour(hr.toFloat()),
                        labelY,
                        axisPaint,
                    )
                }
            } else {
                // YEAR MODE (matching YearlyChart.vue)
                fun xForIso(iso: String): Float {
                    val ms = GeoMath.dateHourToEpochMs(iso, 0, 0)
                    val frac = ((ms - yearStartMs).toFloat() / yearSpanMs.toFloat()).coerceIn(0f, 1f)
                    return padL + frac * plotW
                }

                val xs = dates.map { xForIso(it) }
                // Subtle sky-blue rain ticks along baseline for notable rain days (>= 5mm)
                val dailyPrecip = state.yearlyDailyPrecipTotals(dates)
                if (dailyPrecip.isNotEmpty()) {
                    val rainBaseY = padT + plotH
                    val count = minOf(xs.size, dailyPrecip.size)
                    for (i in 0 until count) {
                        val mm = dailyPrecip[i]
                        if (mm < 5.0) continue
                        val intensity = ((mm - 5.0) / 25.0).coerceIn(0.0, 1.0).toFloat()
                        val tickH = (2.5f + intensity * 4.5f).dp.toPx()
                        drawLine(
                            color = Color(0xFF38BDF8).copy(alpha = 0.45f + intensity * 0.40f),
                            start = Offset(xs[i], rainBaseY - tickH),
                            end = Offset(xs[i], rainBaseY),
                            strokeWidth = 1.35.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                if (xs.size >= 2) {
                    if (primary.size >= 2) {
                        val pts = (0 until minOf(xs.size, primary.size)).map { i -> Offset(xs[i], yFor(primary[i], maxP)) }
                        drawLinearSeries(pts, primaryColor, padT, plotH)
                    }
                    if (secondary.size >= 2) {
                        val pts = (0 until minOf(xs.size, secondary.size)).map { i -> Offset(xs[i], yFor(secondary[i], maxS)) }
                        drawLinearSeries(pts, secondaryColor, padT, plotH)
                    }
                }

                val activeX = if (activeYearIdx in xs.indices) xs[activeYearIdx] else xForIso(state.date)
                drawLine(
                    color = cursorColor,
                    start = Offset(activeX, padT - 2.dp.toPx()),
                    end = Offset(activeX, padT + plotH),
                    strokeWidth = 1.25.dp.toPx(),
                )

                // Active day dots DIRECTLY ON each yearly line!
                if (activeYearIdx >= 0) {
                    if (activeYearIdx < primary.size) {
                        drawLineDot(activeX, yFor(primary[activeYearIdx], maxP), primaryColor)
                    }
                    if (activeYearIdx < secondary.size) {
                        drawLineDot(activeX, yFor(secondary[activeYearIdx], maxS), secondaryColor)
                    }
                }

                // Month tick labels (Jan Mar May Jul Sep Nov)
                val labelY = size.height - 6.dp.toPx()
                listOf(0, 2, 4, 6, 8, 10).forEach { mo ->
                    val iso = GeoMath.formatIsoDate(year, mo + 1, 1)
                    val lbl = s.monthShort.getOrElse(mo) { "" }
                    drawContext.canvas.nativeCanvas.drawText(lbl, xForIso(iso), labelY, axisPaint)
                }
            }
        }
    }

    Spacer(Modifier.height(6.dp))
    val activePrimaryText = if (isYear && activeYearIdx in primary.indices) {
        val v = primary[activeYearIdx]
        if (primaryFormatAsDuration) {
            if (v > 0.0) GeoMath.formatDurationSeconds(v) else s.noData
        } else {
            v.roundToInt().toString()
        }
    } else null
    val activeSecondaryText = if (isYear && activeYearIdx in secondary.indices) {
        val v = secondary[activeYearIdx]
        if (secondaryFormatAsDuration) {
            if (v > 0.0) GeoMath.formatDurationSeconds(v) else s.noData
        } else {
            v.roundToInt().toString()
        }
    } else null
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp),
    ) {
        if (weekdayBaseline != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 7.dp, height = 9.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(baselineColor.copy(alpha = 0.26f)),
                )
                Text(
                    text = weekdayBaseline.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        LegendDot(primaryLabel, primaryColor, activePrimaryText)
        LegendDot(secondaryLabel, secondaryColor, activeSecondaryText)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLinearSeries(
    pts: List<Offset>,
    color: Color,
    padT: Float,
    plotH: Float,
) {
    if (pts.size < 2) return
    val linePath = Path().apply {
        moveTo(pts.first().x, pts.first().y)
        pts.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val areaPath = Path().apply {
        addPath(linePath)
        lineTo(pts.last().x, padT + plotH)
        lineTo(pts.first().x, padT + plotH)
        close()
    }
    drawPath(
        path = areaPath,
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0.02f)),
            startY = padT,
            endY = padT + plotH,
        ),
    )
    drawPath(
        path = linePath,
        color = color,
        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BadgePill(text: String, bg: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(44.dp)
            .height(21.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg),
    ) {
        Text(
            text = text,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
            color = Color.White,
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color, valueText: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Text(text = label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!valueText.isNullOrEmpty()) {
            Text(text = valueText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
