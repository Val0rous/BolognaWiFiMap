package dev.valorous.bolognawifimap.android.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import dev.valorous.bolognawifimap.shared.model.PickerTab
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import dev.valorous.bolognawifimap.android.R
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.model.AppLocale
import dev.valorous.bolognawifimap.shared.model.DataDisplayMode
import dev.valorous.bolognawifimap.shared.model.GuideTab
import dev.valorous.bolognawifimap.shared.model.LegalTab
import dev.valorous.bolognawifimap.shared.model.MovementPathMode
import dev.valorous.bolognawifimap.shared.model.ThemeMode
import dev.valorous.bolognawifimap.shared.model.TimeScrubMode
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.platform.PlatformContext
import dev.valorous.bolognawifimap.shared.state.BolognaMapStore
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlin.math.roundToInt

/**
 * Web-faithful M3E bottom-sheet modal frame (28dp top corners, top grab handle, sticky footer).
 */
@Composable
private fun M3eSheetDialog(
    onDismiss: () -> Unit,
    fixedSheetHeight: Boolean = false,
    header: @Composable () -> Unit,
    subHeader: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val scrollState = rememberScrollState()
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val dismissThresholdPx = with(density) { 96.dp.toPx() }
        val flingThresholdPx = with(density) { 650.dp.toPx() }
        val dragOffsetY = remember { Animatable(0f) }

        val nestedScrollConnection = remember(scrollState) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < 0f && dragOffsetY.value > 0f) {
                        val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                        val consumed = next - dragOffsetY.value
                        scope.launch { dragOffsetY.snapTo(next) }
                        return Offset(0f, consumed)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y > 0f && scrollState.value == 0 && source == NestedScrollSource.UserInput) {
                        val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                        scope.launch { dragOffsetY.snapTo(next) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragOffsetY.value > 0f) {
                        if (dragOffsetY.value > dismissThresholdPx || available.y > flingThresholdPx) {
                            onDismiss()
                            dragOffsetY.snapTo(0f)
                        } else {
                            dragOffsetY.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                        }
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x700A0E16))
                .clickable(onClick = onDismiss),
        ) {
            val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (fixedSheetHeight) {
                            Modifier.fillMaxHeight(0.86f).heightIn(max = 670.dp)
                        } else {
                            Modifier.heightIn(max = 670.dp)
                        }
                    )
                    .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                    .nestedScroll(nestedScrollConnection)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable(enabled = false, onClick = {}),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                ) {
                    // Draggable top grab handle
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        scope.launch {
                                            if (dragOffsetY.value > dismissThresholdPx) {
                                                onDismiss()
                                                dragOffsetY.snapTo(0f)
                                            } else {
                                                dragOffsetY.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch { dragOffsetY.animateTo(0f, spring()) }
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        scope.launch {
                                            dragOffsetY.snapTo((dragOffsetY.value + dragAmount).coerceAtLeast(0f))
                                        }
                                    },
                                )
                            }
                            .padding(top = 10.dp, bottom = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }

                    // Header row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            header()
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(onClick = onDismiss),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    subHeader?.invoke()

                    // Scrollable body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (fixedSheetHeight) Modifier.weight(1f) else Modifier.weight(1f, fill = false))
                            .verticalScroll(scrollState)
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                    ) {
                        body()
                    }

                    // Sticky footer CTA
                    footer?.let {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 18.dp, top = 10.dp),
                        ) {
                            it()
                        }
                    }
                }
            }
        }
    }
}

/**
 * Enclosed 20dp M3E card matching Web's `.guide-card` / `.datasets-card`.
 */
@Composable
private fun M3eCard(
    heading: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (!heading.isNullOrEmpty()) {
            Text(
                text = heading.uppercase(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        content()
    }
}

/**
 * Vertically-centered 34x34 leading icon list row (12dp radius, matching Web Guide/OpenData/About).
 */
@Composable
private fun CenteredIconRow(
    icon: ImageVector,
    tint: Color,
    container: Color,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(container),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(text = description, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun <T> SegmentedPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    accent: Color,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
            .padding(4.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) accent else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(value) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
            ) {
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

// --- 1. Date & Time Picker Modal (Exact Web `DateTimePickerModal.vue` Parity!) ---

@Composable
fun DateTimePickerModal(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val s = state.strings
    val accent = BolognaColors.accentFor(state.view, isDark)
    val parsed = GeoMath.parseIsoDate(state.date) ?: Triple(2026, 1, 1)
    val minParsed = GeoMath.parseIsoDate(state.minDate) ?: Triple(2021, 1, 1)
    val maxParsed = GeoMath.parseIsoDate(state.maxDate) ?: Triple(2026, 12, 31)

    var activeTab by remember(state.pickerInitialTab) {
        mutableIntStateOf(if (state.pickerInitialTab == PickerTab.Time) 1 else 0)
    }
    var viewYear by remember { mutableIntStateOf(parsed.first) }
    var viewMonth by remember { mutableIntStateOf(parsed.second) }
    var showYearMonthGrid by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf(state.date) }
    var pickedHour by remember { mutableIntStateOf(state.hour) }
    var pickedMinute by remember { mutableIntStateOf(state.minute) }

    val canGoPrev = viewYear > minParsed.first || (viewYear == minParsed.first && viewMonth > minParsed.second)
    val canGoNext = viewYear < maxParsed.first || (viewYear == maxParsed.first && viewMonth < maxParsed.second)

    fun isMonthDisabled(yr: Int, mo: Int): Boolean {
        val firstIso = GeoMath.formatIsoDate(yr, mo, 1)
        val lastIso = GeoMath.formatIsoDate(yr, mo, GeoMath.daysInMonth(yr, mo))
        return lastIso < state.minDate || firstIso > state.maxDate
    }

    M3eSheetDialog(
        onDismiss = { store.closeDateTimePicker() },
        header = {
            Text(
                text = "${s.pickerDateTab} & ${s.pickerTimeTab}",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        subHeader = {
            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                SegmentedPillRow(
                    options = listOf(0 to s.pickerDateTab, 1 to s.pickerTimeTab),
                    selected = activeTab,
                    accent = accent,
                    onSelect = { activeTab = it; showYearMonthGrid = false },
                )
            }
        },
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val latest = store.latestDateForActiveView()
                        val (h, m) = PlatformContext.currentLocalHourMinute()
                        pickedDate = latest
                        pickedHour = h
                        pickedMinute = if (state.isContinuousTime) m else 0
                        showYearMonthGrid = false
                        GeoMath.parseIsoDate(latest)?.let { (y, mo, _) ->
                            viewYear = y
                            viewMonth = mo
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Text(if (activeTab == 0) s.pickerLatest else s.pickerNow, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        store.setDateTime(pickedDate, pickedHour, pickedMinute)
                        store.closeDateTimePicker()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Text(s.pickerDone, fontWeight = FontWeight.Bold)
                }
            }
        },
    ) {
        if (activeTab == 0) {
            // Month & Year header with tappable quick Year/Month jump trigger
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    enabled = canGoPrev && !showYearMonthGrid,
                    onClick = {
                        if (viewMonth == 1) { viewMonth = 12; viewYear -= 1 } else viewMonth -= 1
                    },
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = if (canGoPrev && !showYearMonthGrid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                        .clickable { showYearMonthGrid = !showYearMonthGrid }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "${s.monthNames.getOrElse(viewMonth - 1) { "" }} $viewYear",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = s.pickerChooseYearMonth,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }

                IconButton(
                    enabled = canGoNext && !showYearMonthGrid,
                    onClick = {
                        if (viewMonth == 12) { viewMonth = 1; viewYear += 1 } else viewMonth += 1
                    },
                ) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = if (canGoNext && !showYearMonthGrid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (showYearMonthGrid) {
                // Quick Year pills + 12-Month grid
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    for (yr in maxParsed.first downTo minParsed.first) {
                        val active = yr == viewYear
                        Text(
                            text = "$yr",
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, if (active) accent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                                .clickable { viewYear = yr }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until 4) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            for (col in 0 until 3) {
                                val mo = row * 3 + col + 1
                                val disabled = isMonthDisabled(viewYear, mo)
                                val active = mo == viewMonth
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            when {
                                                active -> accent
                                                disabled -> Color.Transparent
                                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (active) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (disabled) 0.35f else 1f),
                                            RoundedCornerShape(14.dp),
                                        )
                                        .clickable(enabled = !disabled) {
                                            viewMonth = mo
                                            showYearMonthGrid = false
                                        }
                                        .padding(vertical = 11.dp),
                                ) {
                                    Text(
                                        text = s.monthShort.getOrElse(mo - 1) { "" },
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = when {
                                            active -> Color.White
                                            disabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Weekday header row
                Row(modifier = Modifier.fillMaxWidth()) {
                    s.weekdayShort.forEach { wd ->
                        Text(
                            text = wd,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))

                // Fixed 6-row (42-cell) calendar grid with leading/trailing days + disabled out-of-range + 1:1 circular selection
                val firstDow = GeoMath.dayOfWeekMonday0(viewYear, viewMonth, 1)
                val totalDays = GeoMath.daysInMonth(viewYear, viewMonth)
                val prevMonthYear = if (viewMonth == 1) viewYear - 1 else viewYear
                val prevMonthNum = if (viewMonth == 1) 12 else viewMonth - 1
                val prevMonthDays = GeoMath.daysInMonth(prevMonthYear, prevMonthNum)
                val nextMonthYear = if (viewMonth == 12) viewYear + 1 else viewYear
                val nextMonthNum = if (viewMonth == 12) 1 else viewMonth + 1

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0 until 6) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (c in 0 until 7) {
                                val idx = r * 7 + c
                                val dayOffset = idx - firstDow + 1
                                val (cy, cm, cd, inMonth) = when {
                                    dayOffset < 1 -> Quad(prevMonthYear, prevMonthNum, prevMonthDays + dayOffset, false)
                                    dayOffset > totalDays -> Quad(nextMonthYear, nextMonthNum, dayOffset - totalDays, false)
                                    else -> Quad(viewYear, viewMonth, dayOffset, true)
                                }
                                val iso = GeoMath.formatIsoDate(cy, cm, cd)
                                val disabled = iso < state.minDate || iso > state.maxDate
                                val selected = iso == pickedDate
                                val isLatest = iso == state.latestDate

                                Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(if (selected) accent else Color.Transparent)
                                            .then(
                                                if (!selected && isLatest) Modifier.border(1.5.dp, accent, CircleShape)
                                                else Modifier
                                            )
                                            .clickable(enabled = !disabled) {
                                                pickedDate = iso
                                                viewYear = cy
                                                viewMonth = cm
                                            },
                                    ) {
                                        Text(
                                            text = "$cd",
                                            fontSize = 13.sp,
                                            fontWeight = if (selected || isLatest) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                selected -> Color.White
                                                disabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
                                                !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Time Tab: Night / Morning / Afternoon / Evening bands + quick :00/:15/:30/:45 chips + slider
            Text(
                text = GeoMath.formatTime(pickedHour, pickedMinute),
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            val bands = listOf(
                s.pickerNight to (0..5),
                s.pickerMorning to (6..11),
                s.pickerAfternoon to (12..17),
                s.pickerEvening to (18..23),
            )
            bands.forEach { (bandLabel, hours) ->
                Text(
                    text = bandLabel.uppercase(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    hours.forEach { h ->
                        val selected = h == pickedHour
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    1.dp,
                                    if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable { pickedHour = h }
                                .padding(vertical = 9.dp),
                        ) {
                            Text(
                                text = GeoMath.pad2(h),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            if (state.isContinuousTime) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${s.pickerMinutes}: :${GeoMath.pad2(pickedMinute)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 15, 30, 45).forEach { qMin ->
                            val active = pickedMinute == qMin
                            Text(
                                text = ":${GeoMath.pad2(qMin)}",
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(1.dp, if (active) accent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                                    .clickable { pickedMinute = qMin }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Slider(
                    value = pickedMinute.toFloat(),
                    onValueChange = { pickedMinute = it.roundToInt().coerceIn(0, 59) },
                    valueRange = 0f..59f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                )
            }
        }
    }
}

private data class Quad(val y: Int, val m: Int, val d: Int, val inMonth: Boolean)

// --- 2. Settings Modal (Exact Web `SettingsModal.vue` 20dp Squircle Cards & Order!) ---

@Composable
fun SettingsModal(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val s = state.strings
    val accent = BolognaColors.accentFor(state.view, isDark)
    val cfg = state.settings
    val isInterp = cfg.dataMode == DataDisplayMode.Interpolated

    M3eSheetDialog(
        onDismiss = { store.closeSettings() },
        header = {
            Text(
                text = s.settingsTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 1. Language
            SettingCard(s.languageLabel, s.languageDesc) {
                SegmentedPillRow(
                    options = listOf(AppLocale.En to "English", AppLocale.It to "Italiano"),
                    selected = state.effectiveLocale,
                    accent = accent,
                    onSelect = { store.setLocale(it) },
                )
            }

            // 2. Appearance
            SettingCard(s.themeLabel, s.themeDesc) {
                SegmentedPillRow(
                    options = listOf(
                        ThemeMode.System to s.themeSystem,
                        ThemeMode.Light to s.themeLight,
                        ThemeMode.Dark to s.themeDark,
                    ),
                    selected = cfg.theme,
                    accent = accent,
                    onSelect = { store.setTheme(it) },
                )
            }

            // 3. Data transitions
            SettingCard(s.dataModeLabel, s.dataModeDesc) {
                SegmentedPillRow(
                    options = listOf(
                        DataDisplayMode.Raw to s.rawHourly,
                        DataDisplayMode.Interpolated to s.interpolated,
                    ),
                    selected = cfg.dataMode,
                    accent = accent,
                    onSelect = { store.setDataMode(it) },
                )
            }

            // 4. Time scrubbing (always visible, muted & disabled when Raw — exact Web parity!)
            SettingCard(s.timeScrubLabel, s.timeScrubDesc, muted = !isInterp) {
                SegmentedPillRow(
                    options = listOf(
                        TimeScrubMode.Continuous to s.continuous,
                        TimeScrubMode.Discrete to s.discreteHours,
                    ),
                    selected = if (isInterp) cfg.timeScrubMode else TimeScrubMode.Discrete,
                    accent = accent,
                    enabled = isInterp,
                    onSelect = { store.setTimeScrubMode(it) },
                )
            }

            // 5. Movement paths
            SettingCard(s.movementStyleLabel, s.movementStyleDesc) {
                SegmentedPillRow(
                    options = listOf(
                        MovementPathMode.Arteries to s.modeArteries,
                        MovementPathMode.Hybrid to s.modeHybrid,
                        MovementPathMode.Arcs to s.modeArcs,
                    ),
                    selected = cfg.movementPathMode,
                    accent = accent,
                    onSelect = { store.setMovementPathMode(it) },
                )
            }

            // 6. Ambient animations toggle card
            M3eCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(s.ambientLabel, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(s.ambientDesc, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = cfg.ambientAnimations, onCheckedChange = { store.setAmbientAnimations(it) })
                }
            }

            // 7. Timelapse speed (0.5× / 1× / 2× matching Web)
            SettingCard(s.timelapseSpeedLabel, null) {
                SegmentedPillRow(
                    options = listOf(0.5 to "0.5×", 1.0 to "1×", 2.0 to "2×"),
                    selected = cfg.timelapseSpeed.coerceAtMost(2.0),
                    accent = accent,
                    onSelect = { store.setTimelapseSpeed(it) },
                )
            }

            // 8. About & Credits shortcut card
            val cardShape = RoundedCornerShape(20.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                    .clickable { store.openGuide(GuideTab.About) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.aboutTitle, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(s.aboutLinkDesc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingCard(
    title: String,
    desc: String?,
    muted: Boolean = false,
    content: @Composable () -> Unit,
) {
    M3eCard(modifier = Modifier.alpha(if (muted) 0.48f else 1f)) {
        Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        if (!desc.isNullOrEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(desc, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

// --- 3. Segmented Guide | About Modal (Exact Web `GuideModal.vue` Parity!) ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuideAboutModal(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val s = state.strings
    val context = LocalContext.current
    val accent = BolognaColors.accentFor(state.view, isDark)
    val accentContainer = BolognaColors.containerFor(state.view, isDark)
    val accentOnContainer = BolognaColors.onContainerFor(state.view, isDark)

    M3eSheetDialog(
        onDismiss = { store.closeGuide() },
        fixedSheetHeight = true,
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(accent = accent, isDark = isDark, size = 28.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = s.appTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
        subHeader = {
            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                SegmentedPillRow(
                    options = listOf(GuideTab.Guide to s.tabGuide, GuideTab.About to s.tabAbout),
                    selected = state.guideTab,
                    accent = accent,
                    onSelect = { store.setGuideTab(it) },
                )
            }
        },
        footer = {
            Button(
                onClick = { store.closeGuide() },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Text(s.gotIt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        },
    ) {
        if (state.guideTab == GuideTab.Guide) {
            Text(s.guideSubtitle, fontSize = 13.5.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))

            M3eCard(heading = s.viewsTitle) {
                CenteredIconRow(Icons.Rounded.Map, BolognaColors.onContainerFor(ViewType.Areas, isDark), BolognaColors.containerFor(ViewType.Areas, isDark), s.viewAreas, s.areasDesc)
                CenteredIconRow(Icons.Rounded.Groups, BolognaColors.onContainerFor(ViewType.Crowding, isDark), BolognaColors.containerFor(ViewType.Crowding, isDark), s.viewCrowding, s.crowdingDesc)
                CenteredIconRow(Icons.Rounded.BarChart, BolognaColors.onContainerFor(ViewType.Attendance, isDark), BolognaColors.containerFor(ViewType.Attendance, isDark), s.viewAttendance, s.attendanceDesc)
                CenteredIconRow(Icons.AutoMirrored.Rounded.DirectionsWalk, BolognaColors.onContainerFor(ViewType.Movements, isDark), BolognaColors.containerFor(ViewType.Movements, isDark), s.viewMovements, s.passengersDesc)
                CenteredIconRow(Icons.Rounded.Percent, BolognaColors.onContainerFor(ViewType.Medians, isDark), BolognaColors.containerFor(ViewType.Medians, isDark), s.viewMedians, s.mediansDesc)
            }

            Spacer(Modifier.height(12.dp))

            M3eCard(heading = s.controlsTitle) {
                CenteredIconRow(Icons.Rounded.Schedule, accentOnContainer, accentContainer, s.tipTimeMachineTitle, s.tipTimeMachine)
                CenteredIconRow(Icons.Rounded.Route, accentOnContainer, accentContainer, s.tipPacketsTitle, s.tipPackets)
                // BarChart icon matching Web's "3D Skyline & Charts" item
                CenteredIconRow(Icons.Rounded.BarChart, accentOnContainer, accentContainer, s.tipInteractTitle, s.tipInteract)
            }
        } else {
            // 1. 3-stat strip
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatChip(s.statZonesValue, s.statZonesLabel, accent, Modifier.weight(1f))
                StatChip(s.statArchiveValue, s.statArchiveLabel, accent, Modifier.weight(1f))
                StatChip(s.statSyncValue, s.statSyncLabel, accent, Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))

            // 2. About & Credits card
            M3eCard(heading = s.aboutTitle) {
                Text(s.aboutStory, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Val0rous/BolognaWiFiMap")))
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(s.sourceCode, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Val0rous")))
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(s.followGithub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 3. Under the Hood card
            M3eCard(heading = s.archTitle) {
                CenteredIconRow(Icons.Rounded.Map, accentOnContainer, accentContainer, s.archMapsTitle, s.archMapsDesc)
                CenteredIconRow(Icons.Rounded.Layers, accentOnContainer, accentContainer, s.archStackTitle, s.archStackDesc)
                CenteredIconRow(Icons.Rounded.Security, accentOnContainer, accentContainer, s.archPrivacyTitle, s.archPrivacyDesc)
            }

            Spacer(Modifier.height(12.dp))

            // 4. Map & Data Attributions card (matching Web's attrib-card)
            M3eCard(heading = s.attributionsLabel) {
                val attributions = listOf(
                    "Protomaps" to "https://protomaps.com",
                    "© OpenStreetMap" to "https://www.openstreetmap.org/copyright",
                    "© Mapterhorn" to "https://mapterhorn.com/attribution",
                    "AGEA 2023 © Regione Emilia-Romagna" to "https://geoportale.regione.emilia-romagna.it",
                    "Open Data Bologna" to "https://opendata.comune.bologna.it",
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    attributions.forEach { (label, url) ->
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                                .clickable {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 5. Legal chips + v2.0 copyright line
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                listOf(
                    LegalTab.Privacy to s.privacyTab,
                    LegalTab.Terms to s.termsTab,
                    LegalTab.Thanks to s.thanksTab,
                ).forEach { (tab, lbl) ->
                    Text(
                        text = lbl,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentContainer.copy(alpha = 0.55f))
                            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .clickable { store.openLegal(tab) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = s.copyrightLine,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StatChip(value: String, label: String, accent: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(vertical = 10.dp, horizontal = 6.dp),
    ) {
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = accent)
        Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// --- 4. Open Data Modal (Exact Web `OpenDataModal.vue` Parity!) ---

@Composable
fun OpenDataModal(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val s = state.strings
    val context = LocalContext.current
    val accent = BolognaColors.accentFor(state.view, isDark)

    M3eSheetDialog(
        onDismiss = { store.closeOpenData() },
        header = {
            Image(
                painter = painterResource(id = if (isDark) R.drawable.opendata_bw else R.drawable.opendata),
                contentDescription = s.openDataAlt,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(30.dp)
                    .aspectRatio(239f / 62f),
            )
        },
        footer = {
            Button(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://opendata.comune.bologna.it")))
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Text(s.visitPortal, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        },
    ) {
        Text(s.openDataTitle, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(10.dp))
        Text(s.openDataIntro, fontSize = 13.5.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(s.openDataBolognaDetail, fontSize = 13.5.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))

        M3eCard(heading = s.openDataDatasetsTitle) {
            CenteredIconRow(Icons.Rounded.Groups, BolognaColors.onContainerFor(ViewType.Crowding, isDark), BolognaColors.containerFor(ViewType.Crowding, isDark), s.datasetCrowdingTitle, s.datasetCrowding)
            CenteredIconRow(Icons.Rounded.BarChart, BolognaColors.onContainerFor(ViewType.Attendance, isDark), BolognaColors.containerFor(ViewType.Attendance, isDark), s.datasetAttendanceTitle, s.datasetAttendance)
            CenteredIconRow(Icons.AutoMirrored.Rounded.DirectionsWalk, BolognaColors.onContainerFor(ViewType.Movements, isDark), BolognaColors.containerFor(ViewType.Movements, isDark), s.datasetMovementsTitle, s.datasetMovements)
        }
    }
}

// --- 5. Legal & Credits Modal ---

@Composable
fun LegalModal(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val s = state.strings
    val context = LocalContext.current
    val accent = BolognaColors.accentFor(state.view, isDark)

    M3eSheetDialog(
        onDismiss = { store.closeLegal() },
        fixedSheetHeight = true,
        header = {
            Text(s.legalTitle, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        },
        subHeader = {
            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                SegmentedPillRow(
                    options = listOf(
                        LegalTab.Privacy to s.privacyTab,
                        LegalTab.Terms to s.termsTab,
                        LegalTab.Thanks to s.thanksTab,
                    ),
                    selected = state.legalTab,
                    accent = accent,
                    onSelect = { store.setLegalTab(it) },
                )
            }
        },
        footer = {
            Button(
                onClick = { store.closeLegal() },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Text(s.close, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        },
    ) {
        when (state.legalTab) {
            LegalTab.Privacy -> {
                Text(s.privacyUpdated, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LegalSection(s.privacyZeroTitle, s.privacyZeroBody)
                LegalSection(s.privacyLocalTitle, s.privacyLocalBody)
                LegalSection(s.privacyEdgeTitle, s.privacyEdgeBody)
                LegalSection(s.privacyDataTitle, s.privacyDataBody)
            }
            LegalTab.Terms -> {
                LegalSection(s.termsLicenseTitle, s.termsLicenseBody)
                LegalSection(s.termsDisclaimerTitle, s.termsDisclaimerBody)
                LegalSection(s.termsThirdPartyTitle, s.termsThirdPartyBody)
                LegalSection(s.termsContactTitle, s.termsContactBody)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Val0rous/BolognaWiFiMap/issues")))
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                ) {
                    Text(s.openGithubIssues)
                }
            }
            LegalTab.Thanks -> {
                Text(s.thanksIntro, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LegalSection(s.thanksOpenDataTitle, s.thanksOpenDataBody)
                LegalSection(s.thanksMapsTitle, s.thanksMapsBody)
                LegalSection(s.thanksEcosystemTitle, s.thanksEcosystemBody)
            }
        }
    }
}

@Composable
private fun LegalSection(title: String, body: String) {
    M3eCard(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(3.dp))
        Text(body, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
