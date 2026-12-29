package dev.valorous.bolognawifimap.android.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SevereCold
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.SwitchDefaults
import dev.valorous.bolognawifimap.shared.model.PickerTab
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import dev.valorous.bolognawifimap.shared.model.MomentCategory
import dev.valorous.bolognawifimap.shared.model.MovementPathMode
import dev.valorous.bolognawifimap.shared.model.NotableMoments
import dev.valorous.bolognawifimap.shared.model.ThemeMode
import dev.valorous.bolognawifimap.shared.model.TimeScrubMode
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.model.WeatherAlertKind
import dev.valorous.bolognawifimap.shared.model.WeatherAlertSeverity
import dev.valorous.bolognawifimap.shared.platform.PlatformContext
import dev.valorous.bolognawifimap.shared.state.BolognaMapStore
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Web-faithful M3E bottom-sheet modal frame (28dp top corners, top grab handle, sticky footer).
 */
@Composable
internal fun M3eSheetDialog(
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

        BoxWithConstraints(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x700A0E16))
                .clickable(onClick = onDismiss),
        ) {
            val isDesktop = maxWidth >= 640.dp
            val shape = if (isDesktop) {
                RoundedCornerShape(28.dp)
            } else {
                RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            }
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .align(if (isDesktop) Alignment.Center else Alignment.BottomCenter)
                    .then(
                        if (isDesktop) {
                            Modifier
                                .padding(24.dp)
                                .widthIn(max = 460.dp)
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                    .then(
                        when {
                            fixedSheetHeight && isDesktop -> Modifier.fillMaxHeight(0.86f).heightIn(max = 670.dp)
                            fixedSheetHeight -> Modifier.fillMaxHeight(0.92f)
                            isDesktop -> Modifier.heightIn(max = 670.dp)
                            else -> Modifier.heightIn(max = maxHeight * 0.94f)
                        }
                    )
                    .then(
                        if (isDesktop) {
                            Modifier
                        } else {
                            Modifier
                                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                                .nestedScroll(nestedScrollConnection)
                        }
                    )
                    .clickable(enabled = false, onClick = {}),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isDesktop) Modifier.padding(top = 8.dp, bottom = 18.dp) else Modifier.navigationBarsPadding().padding(bottom = 16.dp)),
                ) {
                    // Draggable top grab handle (mobile bottom sheet only)
                    if (!isDesktop) {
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
    icons: Map<T, ImageVector> = emptyMap(),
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
            val fgColor = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            val icon = icons[value]
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) accent else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(value) }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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

    val hourOnly = state.pickerHourOnly
    val allowMinutes = !hourOnly && state.isContinuousTime

    var activeTab by remember(state.pickerInitialTab, hourOnly) {
        mutableIntStateOf(if (hourOnly || state.pickerInitialTab == PickerTab.Time) 1 else 0)
    }
    var dateSubTab by remember { mutableIntStateOf(0) } // 0 = Calendar, 1 = Moments
    var viewYear by remember { mutableIntStateOf(parsed.first) }
    var viewMonth by remember { mutableIntStateOf(parsed.second) }
    var showYearMonthGrid by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf(state.date) }
    var pickedHour by remember { mutableIntStateOf(state.hour) }
    var pickedMinute by remember { mutableIntStateOf(if (allowMinutes) state.minute else 0) }
    var dialFocusMinute by remember { mutableStateOf(false) }
    var keyboardMode by remember { mutableStateOf(false) }
    val use24Hour = state.use24HourTime
    fun formatHourInputDraft(h: Int): String = if (use24Hour) {
        GeoMath.pad2(h)
    } else {
        (if (h % 12 == 0) 12 else h % 12).toString()
    }
    val hourFieldState = rememberTextFieldState(initialText = formatHourInputDraft(pickedHour))
    val minuteFieldState = rememberTextFieldState(initialText = if (allowMinutes) GeoMath.pad2(pickedMinute) else "00")
    val twoDigitsInput = remember {
        InputTransformation {
            val filtered = asCharSequence().filter { it.isDigit() }.take(2).toString()
            if (filtered != asCharSequence().toString()) {
                replace(0, length, filtered)
            }
        }
    }
    LaunchedEffect(hourFieldState, use24Hour) {
        snapshotFlow { hourFieldState.text.toString() }.collect { raw ->
            val parsedHr = raw.toIntOrNull()
            if (parsedHr != null) {
                if (use24Hour && parsedHr in 0..23) {
                    pickedHour = parsedHr
                } else if (!use24Hour && parsedHr in 1..12) {
                    val base = parsedHr % 12
                    pickedHour = if (pickedHour >= 12) base + 12 else base
                }
            }
        }
    }
    LaunchedEffect(minuteFieldState, allowMinutes) {
        snapshotFlow { minuteFieldState.text.toString() }.collect { raw ->
            if (allowMinutes) {
                raw.toIntOrNull()?.takeIf { it in 0..59 }?.let { pickedMinute = it }
            }
        }
    }
    LaunchedEffect(pickedHour, use24Hour, keyboardMode) {
        val expected = formatHourInputDraft(pickedHour)
        val currentParsed = hourFieldState.text.toString().toIntOrNull()
        val matchesCurrent = if (use24Hour) {
            currentParsed == pickedHour
        } else {
            currentParsed == (if (pickedHour % 12 == 0) 12 else pickedHour % 12)
        }
        if (!keyboardMode) {
            if (hourFieldState.text.toString() != expected) {
                hourFieldState.setTextAndPlaceCursorAtEnd(expected)
            }
        } else if (!matchesCurrent) {
            hourFieldState.setTextAndPlaceCursorAtEnd(expected)
        }
    }
    LaunchedEffect(pickedMinute, allowMinutes, keyboardMode) {
        val expected = if (allowMinutes) GeoMath.pad2(pickedMinute) else "00"
        val currentParsed = minuteFieldState.text.toString().toIntOrNull()
        if (!keyboardMode) {
            if (minuteFieldState.text.toString() != expected) {
                minuteFieldState.setTextAndPlaceCursorAtEnd(expected)
            }
        } else if (currentParsed != pickedMinute) {
            minuteFieldState.setTextAndPlaceCursorAtEnd(expected)
        }
    }
    val effectiveMinute = if (allowMinutes) pickedMinute else 0
    val focusMinuteActive = dialFocusMinute && allowMinutes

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
                text = if (hourOnly) s.pickerTimeTab else "${s.pickerDateTab} & ${s.pickerTimeTab}",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        subHeader = if (hourOnly) {
            null
        } else {
            {
                Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                    SegmentedPillRow(
                        options = listOf(0 to s.pickerDateTab, 1 to s.pickerTimeTab),
                        selected = activeTab,
                        accent = accent,
                        onSelect = { activeTab = it; showYearMonthGrid = false },
                    )
                }
            }
        },
        footer = if (activeTab == 0 && dateSubTab == 1) {
            null
        } else {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (activeTab == 1) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable { keyboardMode = !keyboardMode },
                        ) {
                            Icon(
                                imageVector = if (keyboardMode) Icons.Rounded.Schedule else Icons.Rounded.Keyboard,
                                contentDescription = if (keyboardMode) s.pickerDialMode else s.pickerKeyboardMode,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val (h, m) = PlatformContext.currentLocalHourMinute()
                            pickedHour = h
                            pickedMinute = if (allowMinutes) m else 0
                            if (!hourOnly) {
                                val latest = store.latestDateForActiveView()
                                pickedDate = latest
                                showYearMonthGrid = false
                                GeoMath.parseIsoDate(latest)?.let { (y, mo, _) ->
                                    viewYear = y
                                    viewMonth = mo
                                }
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Text(if (activeTab == 0) s.pickerLatest else s.pickerNow, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            store.setDateTime(if (hourOnly) state.date else pickedDate, pickedHour, effectiveMinute)
                            store.closeDateTimePicker()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Text(s.pickerDone, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
    ) {
        if (activeTab == 0) {
            // Calendar | Notable Moments switcher inside Date tab
            SegmentedPillRow(
                options = listOf(0 to s.pickerCalendarTab, 1 to s.pickerMomentsTab),
                selected = dateSubTab,
                accent = accent,
                icons = mapOf(
                    0 to Icons.Rounded.CalendarMonth,
                    1 to Icons.Rounded.AutoAwesome,
                ),
                onSelect = { dateSubTab = it; showYearMonthGrid = false },
            )
            Spacer(Modifier.height(10.dp))

            if (dateSubTab == 1) {
                Text(
                    text = s.pickerMomentsSubtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
                val moments = NotableMoments.all
                val hasUnavailable = moments.any { !store.isMomentAvailable(it) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    moments.forEach { m ->
                        val available = store.isMomentAvailable(m)
                        val mContainer = BolognaColors.containerFor(m.view, isDark)
                        val mOnContainer = BolognaColors.onContainerFor(m.view, isDark)
                        val mIcon = when (m.category) {
                            MomentCategory.Trophy -> Icons.Rounded.EmojiEvents
                            MomentCategory.Rain -> Icons.Rounded.WaterDrop
                            MomentCategory.Sun -> Icons.Rounded.WbSunny
                            MomentCategory.Film -> Icons.Rounded.Movie
                            MomentCategory.Festive -> Icons.Rounded.Celebration
                            MomentCategory.Lockdown -> Icons.Rounded.Lock
                        }
                        val dp = GeoMath.parseIsoDate(m.date)
                        val dateText = if (dp != null) {
                            "${dp.third} ${s.monthShort.getOrElse(dp.second - 1) { "" }} ${dp.first}"
                        } else m.date
                        val hourText = GeoMath.formatHourClockAmPm(m.hour, state.use24HourTime)
                        val cardShape = RoundedCornerShape(18.dp)

                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (available) 1f else 0.45f)
                                .clip(cardShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                                .clickable(enabled = available) { store.jumpToMoment(m) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(mContainer),
                            ) {
                                Icon(
                                    imageVector = mIcon,
                                    contentDescription = null,
                                    tint = mOnContainer,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = m.title(state.effectiveLocale),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!available) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = s.pickerMomentUnavailable,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = m.summary(state.effectiveLocale),
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                ) {
                                    Text(
                                        text = "$dateText · $hourText",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = s.viewName(m.view),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = mOnContainer,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(mContainer)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (hasUnavailable) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = s.pickerMomentBackfillHint,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                }
            } else {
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
            }
        } else {
            // Material 3 Expressive 24-Hour Clock Dial + Keyboard Input Time Picker
            val containerAccent = BolognaColors.containerFor(state.view, isDark)
            val onContainerAccent = BolognaColors.onContainerFor(state.view, isDark)
            val boxShape = RoundedCornerShape(18.dp)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            ) {
                // Large M3E Hour : Minute digital selector boxes
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // Hour box
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        val hourSelected = !focusMinuteActive
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(width = 92.dp, height = 74.dp)
                                .clip(boxShape)
                                .background(if (hourSelected) containerAccent else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    width = if (hourSelected) 2.dp else 1.dp,
                                    color = if (hourSelected) accent else MaterialTheme.colorScheme.outlineVariant,
                                    shape = boxShape,
                                )
                                .clickable(enabled = !keyboardMode) { dialFocusMinute = false },
                        ) {
                            if (keyboardMode) {
                                BasicTextField(
                                    state = hourFieldState,
                                    inputTransformation = twoDigitsInput,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    cursorBrush = SolidColor(accent),
                                    textStyle = TextStyle(
                                        fontSize = 38.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hourSelected) onContainerAccent else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Text(
                                    text = formatHourInputDraft(pickedHour),
                                    fontSize = 40.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hourSelected) onContainerAccent else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        if (keyboardMode) {
                            Text(
                                text = s.pickerHour,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Colon separator
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(74.dp)
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = ":",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    // Minute box (locked to 00 when interpolation is disabled / discrete hours)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        val minSelected = focusMinuteActive
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(width = 92.dp, height = 74.dp)
                                .alpha(if (allowMinutes) 1f else 0.42f)
                                .clip(boxShape)
                                .background(
                                    when {
                                        !allowMinutes -> MaterialTheme.colorScheme.surfaceContainer
                                        minSelected -> containerAccent
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                )
                                .border(
                                    width = if (minSelected) 2.dp else 1.dp,
                                    color = if (minSelected) accent else MaterialTheme.colorScheme.outlineVariant,
                                    shape = boxShape,
                                )
                                .clickable(enabled = allowMinutes && !keyboardMode) {
                                    dialFocusMinute = true
                                },
                        ) {
                            if (keyboardMode && allowMinutes) {
                                BasicTextField(
                                    state = minuteFieldState,
                                    inputTransformation = twoDigitsInput,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    cursorBrush = SolidColor(accent),
                                    textStyle = TextStyle(
                                        fontSize = 38.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (minSelected) onContainerAccent else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Text(
                                    text = GeoMath.pad2(effectiveMinute),
                                    fontSize = 40.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        !allowMinutes -> MaterialTheme.colorScheme.onSurfaceVariant
                                        minSelected -> onContainerAccent
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                        if (keyboardMode) {
                            Text(
                                text = s.pickerMinutes,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (!use24Hour) {
                        val isPm = pickedHour >= 12
                        val periodShape = RoundedCornerShape(16.dp)
                        Column(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(width = 52.dp, height = 74.dp)
                                .clip(periodShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, periodShape),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(if (!isPm) containerAccent else Color.Transparent)
                                    .clickable { pickedHour = pickedHour % 12 },
                            ) {
                                Text(
                                    text = "AM",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!isPm) onContainerAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(if (isPm) containerAccent else Color.Transparent)
                                    .clickable { pickedHour = (pickedHour % 12) + 12 },
                            ) {
                                Text(
                                    text = "PM",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPm) onContainerAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (!keyboardMode) {
                    M3eClockDial(
                        hour = pickedHour,
                        minute = effectiveMinute,
                        isMinuteMode = focusMinuteActive,
                        use24Hour = use24Hour,
                        accent = accent,
                        onHourChange = { h ->
                            pickedHour = h
                            if (!allowMinutes) pickedMinute = 0
                        },
                        onMinuteChange = { m ->
                            if (allowMinutes) pickedMinute = m
                        },
                        onHourCommit = {
                            if (allowMinutes) dialFocusMinute = true
                        },
                    )
                } else {
                    // Quick +/- steppers below keyboard boxes
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StepperPillButton("−", enabled = true) { pickedHour = (pickedHour + 23) % 24 }
                            StepperPillButton("+", enabled = true) { pickedHour = (pickedHour + 1) % 24 }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StepperPillButton("−", enabled = allowMinutes) {
                                pickedMinute = (pickedMinute + 55) % 60
                            }
                            StepperPillButton("+", enabled = allowMinutes) {
                                pickedMinute = (pickedMinute + 5) % 60
                            }
                        }
                    }
                }

                if (!allowMinutes) {
                    Text(
                        text = s.pickerMinutesLocked,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperPillButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 40.dp, height = 36.dp)
            .alpha(if (enabled) 1f else 0.34f)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            text = label,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Material 3 Expressive 24-hour concentric clock dial:
 * - Outer ring: 12, 1..11
 * - Inner ring: 00, 13..23
 * - Minute mode: 00, 05..55 markers with 1-minute continuous dragging
 */
@Composable
private fun M3eClockDial(
    hour: Int,
    minute: Int,
    isMinuteMode: Boolean,
    use24Hour: Boolean,
    accent: Color,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
    onHourCommit: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dialSizeDp = 248.dp
    val dialSizePx = with(density) { dialSizeDp.toPx() }
    val centerPx = dialSizePx / 2f
    val outerRadiusDp = 93.dp
    val innerRadiusDp = 59.dp
    val outerRadiusPx = with(density) { outerRadiusDp.toPx() }
    val innerRadiusPx = with(density) { innerRadiusDp.toPx() }
    val ringSplitPx = (outerRadiusPx + innerRadiusPx) / 2f

    val faceColor = MaterialTheme.colorScheme.surfaceContainer
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val primaryTextColor = MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    val outerHours = remember { listOf(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11) }
    val innerHours = remember { listOf(0, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23) }
    val minuteMarks = remember { listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55) }

    val isInnerHour = use24Hour && (hour == 0 || hour >= 13)
    val angleRad = if (!isMinuteMode) {
        ((hour % 12) * 30.0 - 90.0) * PI / 180.0
    } else {
        (minute * 6.0 - 90.0) * PI / 180.0
    }
    val handRadiusPx = if (!isMinuteMode && isInnerHour) innerRadiusPx else outerRadiusPx
    val knobRadiusPx = with(density) { (if (!isMinuteMode && isInnerHour) 17.5.dp else 19.5.dp).toPx() }

    val currentHour by rememberUpdatedState(hour)
    val currentMinute by rememberUpdatedState(minute)
    val currentUse24Hour by rememberUpdatedState(use24Hour)
    val currentOnHourChange by rememberUpdatedState(onHourChange)
    val currentOnMinuteChange by rememberUpdatedState(onMinuteChange)
    val currentOnHourCommit by rememberUpdatedState(onHourCommit)

    fun applyPointer(pos: Offset) {
        val dx = pos.x - centerPx
        val dy = pos.y - centerPx
        val dist = hypot(dx, dy)
        var deg = atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI + 90.0
        if (deg < 0.0) deg += 360.0
        if (!isMinuteMode) {
            val step = (deg / 30.0).roundToInt() % 12
            val nextHour = if (currentUse24Hour) {
                val inner = dist < ringSplitPx
                if (inner) {
                    if (step == 0) 0 else step + 12
                } else {
                    if (step == 0) 12 else step
                }
            } else {
                if (currentHour >= 12) step + 12 else step
            }
            if (nextHour != currentHour) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnHourChange(nextHour)
            }
        } else {
            val nextMin = (deg / 6.0).roundToInt() % 60
            if (nextMin != currentMinute) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnMinuteChange(nextMin)
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(dialSizeDp)
            .pointerInput(isMinuteMode) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    applyPointer(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            change.consume()
                            if (!isMinuteMode) currentOnHourCommit()
                            break
                        }
                        change.consume()
                        applyPointer(change.position)
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = faceColor, radius = size.minDimension / 2f - 1.dp.toPx(), center = c)
            drawCircle(
                color = borderColor,
                radius = size.minDimension / 2f - 1.dp.toPx(),
                center = c,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
            )
            val tip = Offset(
                x = c.x + (cos(angleRad) * handRadiusPx).toFloat(),
                y = c.y + (sin(angleRad) * handRadiusPx).toFloat(),
            )
            drawLine(
                color = accent,
                start = c,
                end = tip,
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(color = accent, radius = 4.5.dp.toPx(), center = c)
            drawCircle(color = accent, radius = knobRadiusPx, center = tip)
            if (isMinuteMode && minute % 5 != 0) {
                drawCircle(color = Color.White, radius = 3.dp.toPx(), center = tip)
            }
        }

        if (!isMinuteMode) {
            outerHours.forEachIndexed { idx, h ->
                val rad = (idx * 30.0 - 90.0) * PI / 180.0
                val ox = (cos(rad) * outerRadiusPx).roundToInt()
                val oy = (sin(rad) * outerRadiusPx).roundToInt()
                val selected = if (use24Hour) hour == h else (if (hour % 12 == 0) 12 else hour % 12) == h
                Text(
                    text = "$h",
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) Color.White else primaryTextColor,
                    modifier = Modifier.offset { IntOffset(ox, oy) },
                )
            }
            if (use24Hour) {
                innerHours.forEachIndexed { idx, h ->
                    val rad = (idx * 30.0 - 90.0) * PI / 180.0
                    val ox = (cos(rad) * innerRadiusPx).roundToInt()
                    val oy = (sin(rad) * innerRadiusPx).roundToInt()
                    val selected = hour == h
                    Text(
                        text = GeoMath.pad2(h),
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) Color.White else secondaryTextColor,
                        modifier = Modifier.offset { IntOffset(ox, oy) },
                    )
                }
            }
        } else {
            minuteMarks.forEachIndexed { idx, m ->
                val rad = (idx * 30.0 - 90.0) * PI / 180.0
                val ox = (cos(rad) * outerRadiusPx).roundToInt()
                val oy = (sin(rad) * outerRadiusPx).roundToInt()
                val selected = minute == m
                Text(
                    text = GeoMath.pad2(m),
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) Color.White else primaryTextColor,
                    modifier = Modifier.offset { IntOffset(ox, oy) },
                )
            }
        }
    }
}

private data class Quad(val y: Int, val m: Int, val d: Int, val inMonth: Boolean)

// --- 2. Settings Modal (Grouped 20dp Squircle Sections — Exact Web `SettingsModal.vue` Parity!) ---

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
    val streetsEnabled = cfg.movementPathMode != MovementPathMode.Arcs

    M3eSheetDialog(
        onDismiss = { store.closeSettings() },
        fixedSheetHeight = true,
        header = {
            Text(
                text = s.settingsTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Section 1: General (Appearance, Language, 24-hour time)
            SettingsGroupSection(title = s.settingsSectionGeneral) {
                SettingBlockItem(s.themeLabel, s.themeDesc) {
                    SegmentedPillRow(
                        options = listOf(
                            ThemeMode.System to s.themeSystem,
                            ThemeMode.Light to s.themeLight,
                            ThemeMode.Dark to s.themeDark,
                        ),
                        selected = cfg.theme,
                        accent = accent,
                        icons = mapOf(
                            ThemeMode.System to Icons.Rounded.Contrast,
                            ThemeMode.Light to Icons.Rounded.LightMode,
                            ThemeMode.Dark to Icons.Rounded.DarkMode,
                        ),
                        onSelect = { store.setTheme(it) },
                    )
                }

                SettingGroupDivider()

                SettingBlockItem(s.languageLabel, s.languageDesc) {
                    SegmentedPillRow(
                        options = listOf(AppLocale.En to "English", AppLocale.It to "Italiano"),
                        selected = state.effectiveLocale,
                        accent = accent,
                        onSelect = { store.setLocale(it) },
                    )
                }

                SettingGroupDivider()

                SettingSwitchItem(
                    title = s.use24HourTimeLabel,
                    desc = s.use24HourTimeDesc,
                    checked = state.use24HourTime,
                    accent = accent,
                    onCheckedChange = { store.setUse24HourTime(it) },
                )
            }

            // Section 2: Map display (Movement paths, Full street width, Place labels, Ambient animations)
            SettingsGroupSection(title = s.settingsSectionMapDisplay) {
                SettingBlockItem(s.movementStyleLabel, s.movementStyleDesc) {
                    SegmentedPillRow(
                        options = listOf(
                            MovementPathMode.Arteries to s.modeArteries,
                            MovementPathMode.Hybrid to s.modeHybrid,
                            MovementPathMode.Arcs to s.modeArcs,
                        ),
                        selected = cfg.movementPathMode,
                        accent = accent,
                        icons = mapOf(
                            MovementPathMode.Arteries to Icons.Rounded.Route,
                            MovementPathMode.Hybrid to Icons.AutoMirrored.Rounded.AltRoute,
                            MovementPathMode.Arcs to Icons.Rounded.Gesture,
                        ),
                        onSelect = { store.setMovementPathMode(it) },
                    )
                }

                SettingGroupDivider()

                SettingSwitchItem(
                    title = s.fullStreetWidthLabel,
                    desc = s.fullStreetWidthDesc,
                    checked = streetsEnabled && cfg.fullStreetWidth,
                    enabled = streetsEnabled,
                    accent = accent,
                    onCheckedChange = { store.setFullStreetWidth(it) },
                )

                SettingGroupDivider()

                SettingSwitchItem(
                    title = s.placeLabelsLabel,
                    desc = s.placeLabelsDesc,
                    checked = cfg.showPlaceLabels,
                    accent = accent,
                    onCheckedChange = { store.setShowPlaceLabels(it) },
                )

                SettingGroupDivider()

                SettingSwitchItem(
                    title = s.ambientLabel,
                    desc = s.ambientDesc,
                    checked = cfg.ambientAnimations,
                    accent = accent,
                    onCheckedChange = { store.setAmbientAnimations(it) },
                )
            }

            // Section 3: Time & playback (Data transitions, Time scrubbing, Timelapse speed)
            SettingsGroupSection(title = s.settingsSectionTimePlayback) {
                SettingBlockItem(s.dataModeLabel, s.dataModeDesc) {
                    SegmentedPillRow(
                        options = listOf(
                            DataDisplayMode.Raw to s.rawHourly,
                            DataDisplayMode.Interpolated to s.interpolated,
                        ),
                        selected = cfg.dataMode,
                        accent = accent,
                        icons = mapOf(
                            DataDisplayMode.Raw to Icons.Rounded.BarChart,
                            DataDisplayMode.Interpolated to Icons.AutoMirrored.Rounded.ShowChart,
                        ),
                        onSelect = { store.setDataMode(it) },
                    )
                }

                SettingGroupDivider()

                SettingBlockItem(s.timeScrubLabel, s.timeScrubDesc, muted = !isInterp) {
                    SegmentedPillRow(
                        options = listOf(
                            TimeScrubMode.Continuous to s.continuous,
                            TimeScrubMode.Discrete to s.discreteHours,
                        ),
                        selected = if (isInterp) cfg.timeScrubMode else TimeScrubMode.Discrete,
                        accent = accent,
                        enabled = isInterp,
                        icons = mapOf(
                            TimeScrubMode.Continuous to Icons.Rounded.LinearScale,
                            TimeScrubMode.Discrete to Icons.Rounded.Schedule,
                        ),
                        onSelect = { store.setTimeScrubMode(it) },
                    )
                }

                SettingGroupDivider()

                SettingBlockItem(s.timelapseSpeedLabel, null) {
                    SegmentedPillRow(
                        options = listOf(0.5 to "0.5×", 1.0 to "1×", 2.0 to "2×"),
                        selected = cfg.timelapseSpeed.coerceAtMost(2.0),
                        accent = accent,
                        onSelect = { store.setTimelapseSpeed(it) },
                    )
                }
            }

            // About & Credits shortcut card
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
private fun SettingsGroupSection(
    title: String,
    content: @Composable () -> Unit,
) {
    val cardShape = RoundedCornerShape(20.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title.uppercase(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingGroupDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        thickness = 0.75.dp,
    )
}

@Composable
private fun SettingBlockItem(
    title: String,
    desc: String?,
    muted: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (muted) 0.48f else 1f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        if (!desc.isNullOrEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(desc, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun SettingSwitchItem(
    title: String,
    desc: String,
    checked: Boolean,
    enabled: Boolean = true,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .alpha(if (enabled) 1f else 0.54f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(desc, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent),
        )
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
    ) {
        if (state.guideTab == GuideTab.Guide) {
            Text(s.guideSubtitle, fontSize = 13.5.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))

            M3eCard(heading = s.viewsTitle) {
                val footprintsIcon = ImageVector.vectorResource(R.drawable.ic_footprints)
                CenteredIconRow(Icons.Rounded.Map, BolognaColors.onContainerFor(ViewType.Areas, isDark), BolognaColors.containerFor(ViewType.Areas, isDark), s.viewAreas, s.areasDesc)
                CenteredIconRow(Icons.Rounded.Groups, BolognaColors.onContainerFor(ViewType.Crowding, isDark), BolognaColors.containerFor(ViewType.Crowding, isDark), s.viewCrowding, s.crowdingDesc)
                CenteredIconRow(footprintsIcon, BolognaColors.onContainerFor(ViewType.Attendance, isDark), BolognaColors.containerFor(ViewType.Attendance, isDark), s.viewAttendance, s.attendanceDesc)
                CenteredIconRow(Icons.AutoMirrored.Rounded.DirectionsWalk, BolognaColors.onContainerFor(ViewType.Movements, isDark), BolognaColors.containerFor(ViewType.Movements, isDark), s.viewMovements, s.passengersDesc)
                CenteredIconRow(Icons.Rounded.Timer, BolognaColors.onContainerFor(ViewType.Medians, isDark), BolognaColors.containerFor(ViewType.Medians, isDark), s.viewMedians, s.mediansDesc)
            }

            Spacer(Modifier.height(12.dp))

            M3eCard(heading = s.controlsTitle) {
                CenteredIconRow(Icons.Rounded.Schedule, accentOnContainer, accentContainer, s.tipTimeMachineTitle, s.tipTimeMachine)
                CenteredIconRow(Icons.Rounded.Route, accentOnContainer, accentContainer, s.tipPacketsTitle, s.tipPackets)
                // BarChart icon matching Web's "3D Skyline & Charts" item
                CenteredIconRow(Icons.Rounded.BarChart, accentOnContainer, accentContainer, s.tipInteractTitle, s.tipInteract)
            }

            Spacer(Modifier.height(12.dp))

            M3eCard(heading = s.contributeTitle) {
                CenteredIconRow(Icons.Rounded.Wifi, accentOnContainer, accentContainer, s.contributeWifiTitle, s.contributeWifiDesc)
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
                CenteredIconRow(Icons.Outlined.Shield, accentOnContainer, accentContainer, s.archPrivacyTitle, s.archPrivacyDesc)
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
                    "Open-Meteo (CC BY 4.0)" to "https://open-meteo.com",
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

    M3eSheetDialog(
        onDismiss = { store.closeOpenData() },
        fixedSheetHeight = true,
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
    ) {
        Text(s.openDataTitle, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(10.dp))
        Text(s.openDataIntro, fontSize = 13.5.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(s.openDataBolognaDetail, fontSize = 13.5.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))

        M3eCard(heading = s.openDataDatasetsTitle) {
            val footprintsIcon = ImageVector.vectorResource(R.drawable.ic_footprints)
            CenteredIconRow(Icons.Rounded.Groups, BolognaColors.onContainerFor(ViewType.Crowding, isDark), BolognaColors.containerFor(ViewType.Crowding, isDark), s.datasetCrowdingTitle, s.datasetCrowding)
            CenteredIconRow(footprintsIcon, BolognaColors.onContainerFor(ViewType.Attendance, isDark), BolognaColors.containerFor(ViewType.Attendance, isDark), s.datasetAttendanceTitle, s.datasetAttendance)
            CenteredIconRow(Icons.AutoMirrored.Rounded.DirectionsWalk, BolognaColors.onContainerFor(ViewType.Movements, isDark), BolognaColors.containerFor(ViewType.Movements, isDark), s.datasetMovementsTitle, s.datasetMovements)
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .clickable {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://opendata.comune.bologna.it")))
                    }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(
                    text = s.visitPortal,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        M3eCard(heading = s.externalWeatherTitle) {
            CenteredIconRow(
                Icons.Rounded.Cloud,
                if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7),
                Color(0xFF38BDF8).copy(alpha = if (isDark) 0.20f else 0.16f),
                s.datasetWeatherTitle,
                s.datasetWeather,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .clickable {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com")))
                    }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(
                    text = s.visitOpenMeteo,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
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

// --- 6. Weather & Air Quality Modal (Google Maps-style details + 24h hourly strip + EEA AQI) ---

@Composable
fun WeatherModal(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val detail = state.activeWeatherDetail() ?: return
    val s = state.strings
    val context = LocalContext.current
    val accent = BolognaColors.accentFor(state.view, isDark)
    val accentContainer = BolognaColors.containerFor(state.view, isDark)
    val precipColor = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7)

    val formattedDate = s.formatDisplayDate(detail.date)
    val timeText = GeoMath.formatTimeAmPm(state.hour, state.minute, state.use24HourTime)
    val tightText = PlatformTextStyle(includeFontPadding = false)

    val stripScroll = rememberScrollState()
    LaunchedEffect(state.showWeatherModal) {
        // Auto-center active hour tile in the 24h horizontal strip
        val targetPx = ((state.hour - 2).coerceAtLeast(0) * 168)
        stripScroll.scrollTo(targetPx)
    }

    M3eSheetDialog(
        onDismiss = { store.closeWeatherModal() },
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = s.weatherModalTitle,
                    style = TextStyle(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, platformStyle = tightText),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Bologna · $formattedDate · $timeText",
                    style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, platformStyle = tightText),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        // Derived severe-weather alert banners (yellow/orange moderate, red severe, purple extreme)
        if (detail.alerts.isNotEmpty()) {
            val alertShape = RoundedCornerShape(18.dp)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                detail.alerts.forEach { alert ->
                    val bgBrush: Brush
                    val borderCol: Color
                    val iconBg: Color
                    val iconTint: Color
                    val titleCol: Color
                    val chipBg: Color
                    val descCol: Color
                    when (alert.severity) {
                        WeatherAlertSeverity.Extreme -> {
                            bgBrush = SolidColor(if (isDark) Color(0x3DA855F7) else Color(0xFFF3E8FF))
                            borderCol = if (isDark) Color(0x80C084FC) else Color(0x669333EA)
                            iconBg = if (isDark) Color(0xFF9333EA) else Color(0xFF7E22CE)
                            iconTint = Color.White
                            titleCol = if (isDark) Color(0xFFE9D5FF) else Color(0xFF581C87)
                            chipBg = if (isDark) Color(0x3DC084FC) else Color(0x297E22CE)
                            descCol = if (isDark) Color(0xFFD8B4FE) else Color(0xFF6B21A8)
                        }
                        WeatherAlertSeverity.Severe -> {
                            bgBrush = SolidColor(if (isDark) Color(0x38EF4444) else Color(0xFFFEE2E2))
                            borderCol = if (isDark) Color(0x7AF87171) else Color(0x61DC2626)
                            iconBg = if (isDark) Color(0xFFEF4444) else Color(0xFFDC2626)
                            iconTint = Color.White
                            titleCol = if (isDark) Color(0xFFFECACA) else Color(0xFF991B1B)
                            chipBg = if (isDark) Color(0x38F87171) else Color(0x26DC2626)
                            descCol = if (isDark) Color(0xFFFCA5A5) else Color(0xFF7F1D1D)
                        }
                        WeatherAlertSeverity.Moderate -> {
                            bgBrush = Brush.linearGradient(
                                colors = if (isDark) {
                                    listOf(Color(0x3DF59E0B), Color(0x38EA580C))
                                } else {
                                    listOf(Color(0xFFFEF3C7), Color(0xFFFFEDD5))
                                },
                            )
                            borderCol = if (isDark) Color(0x73FBBF24) else Color(0x5CD97706)
                            iconBg = if (isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
                            iconTint = if (isDark) Color(0xFF1C1917) else Color.White
                            titleCol = if (isDark) Color(0xFFFDE68A) else Color(0xFF92400E)
                            chipBg = if (isDark) Color(0x33FBBF24) else Color(0x29D97706)
                            descCol = if (isDark) Color(0xFFFCD34D) else Color(0xFF78350F)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(alertShape)
                            .background(bgBrush)
                            .border(1.dp, borderCol, alertShape)
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                    ) {
                        val alertIcon = when (alert.kind) {
                            WeatherAlertKind.Heat -> Icons.Rounded.DeviceThermostat
                            WeatherAlertKind.Rain -> Icons.Rounded.WaterDrop
                            WeatherAlertKind.Storm -> Icons.Rounded.Thunderstorm
                            WeatherAlertKind.Wind -> Icons.Rounded.Air
                            WeatherAlertKind.Cold -> Icons.Rounded.SevereCold
                            WeatherAlertKind.Snow -> Icons.Rounded.AcUnit
                            WeatherAlertKind.Aqi -> Icons.Rounded.Masks
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(iconBg),
                        ) {
                            Icon(
                                imageVector = alertIcon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = alert.title,
                                    style = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, platformStyle = tightText),
                                    color = titleCol,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = alert.severityLabel.uppercase(),
                                    style = TextStyle(fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp, platformStyle = tightText),
                                    color = titleCol,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(chipBg)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = alert.detailText,
                                style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, platformStyle = tightText),
                                color = descCol,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Hero current-hour card (exact Web WeatherModal.vue parity)
        val weatherCardShape = RoundedCornerShape(22.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(weatherCardShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, weatherCardShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                WeatherIcon(
                    category = detail.active.category,
                    isDark = isDark,
                    size = 40.dp,
                    contentDescription = detail.active.conditionLabel,
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    val complementaryTemp = detail.active.feelsLikeLabel?.let { fl ->
                        if (detail.active.isFeelsLike) {
                            "${s.weatherActualTemp} ${detail.active.actualTempLabel}"
                        } else {
                            "${s.weatherFeelsLike} $fl"
                        }
                    }
                    Text(
                        text = detail.active.tempLabel,
                        style = TextStyle(fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, platformStyle = tightText),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (complementaryTemp != null) "${detail.active.conditionLabel} · $complementaryTemp" else detail.active.conditionLabel,
                        style = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, platformStyle = tightText),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Single clickable Actual <-> Feels like pill, vertically centered on right
                if (detail.hasFeelsLike) {
                    val isFeels = state.settings.useFeelsLikeTemp
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(if (isFeels) accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                1.dp,
                                if (isFeels) accent else MaterialTheme.colorScheme.outlineVariant,
                                CircleShape,
                            )
                            .clickable { store.setUseFeelsLikeTemp(!isFeels) }
                            .padding(horizontal = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = s.weatherSwitchTempMode,
                            tint = if (isFeels) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isFeels) s.weatherFeelsLike else s.weatherActualTemp,
                            style = TextStyle(
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                platformStyle = tightText,
                            ),
                            color = if (isFeels) Color.White else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val minT = kotlin.math.round(detail.minTempC).toInt()
                val maxT = kotlin.math.round(detail.maxTempC).toInt()
                val activeP = detail.active.precipMm
                val totalP = detail.totalPrecipMm
                val activePTenths = kotlin.math.round(activeP * 10.0).toInt()
                val totalPTenths = kotlin.math.round(totalP * 10.0).toInt()
                val precipText = when {
                    activeP >= 0.2 -> "${activePTenths / 10}.${activePTenths % 10} mm · ${s.weatherDayTotal} ${totalPTenths / 10}.${totalPTenths % 10} mm"
                    totalP >= 0.2 -> "${s.weatherDayTotal} ${totalPTenths / 10}.${totalPTenths % 10} mm"
                    else -> s.weatherNoRain
                }
                val isRainy = activeP >= 0.2 || totalP >= 0.2

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = s.weatherMinMax.uppercase(),
                        style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, platformStyle = tightText),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$minT° / $maxT°C",
                        style = TextStyle(fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, platformStyle = tightText),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = s.weatherPrecipitation.uppercase(),
                        style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, platformStyle = tightText),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = precipText,
                        style = TextStyle(fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, platformStyle = tightText),
                        color = if (isRainy) precipColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (detail.active.humidity >= 0 || detail.active.windSpeedKmh >= 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (detail.active.humidity >= 0) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = s.weatherHumidity.uppercase(),
                                style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, platformStyle = tightText),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${detail.active.humidity}%",
                                style = TextStyle(fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, platformStyle = tightText),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (detail.active.windSpeedKmh >= 0) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = s.weatherWind.uppercase(),
                                style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, platformStyle = tightText),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${detail.active.windSpeedKmh} km/h",
                                style = TextStyle(fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, platformStyle = tightText),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Interactive 24-hour horizontal strip
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(weatherCardShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, weatherCardShape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = s.weatherHourlyTitle.uppercase(),
                    style = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, platformStyle = tightText),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = s.weatherTapHourHint,
                    style = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp, platformStyle = tightText),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(stripScroll),
            ) {
                detail.hours.forEach { item ->
                    val isSelected = item.hour == state.hour
                    val tileShape = RoundedCornerShape(16.dp)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .widthIn(min = 56.dp)
                            .clip(tileShape)
                            .background(if (isSelected) accentContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                1.dp,
                                if (isSelected) accent else Color.Transparent,
                                tileShape,
                            )
                            .clickable { store.setDateTime(state.date, item.hour, 0) }
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = GeoMath.formatHourClockAmPm(item.hour, state.use24HourTime),
                            style = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, platformStyle = tightText),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        WeatherIcon(
                            category = item.category,
                            isDark = isDark,
                            size = 20.dp,
                            contentDescription = item.conditionLabel,
                        )
                        Text(
                            text = item.tempLabel,
                            style = TextStyle(fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.ExtraBold, platformStyle = tightText),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = item.precipLabel ?: "—",
                            style = TextStyle(fontSize = 9.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold, platformStyle = tightText),
                            color = if (item.precipLabel != null) precipColor else Color.Transparent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // European Air Quality Index card (shown Aug 2022+)
        if (detail.hasAqi && detail.active.aqi >= 0) {
            Spacer(Modifier.height(10.dp))
            val activeAqiColor = Color(0xFF000000L or detail.active.aqiColorHex)
            val eeaColors = listOf(
                Color(0xFF22C55E),
                Color(0xFF84CC16),
                Color(0xFFF59E0B),
                Color(0xFFF97316),
                Color(0xFFEF4444),
                Color(0xFFA855F7),
            )
            val aqiPeak = maxOf(60, detail.hours.maxOfOrNull { it.aqi } ?: 60)

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(weatherCardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, weatherCardShape)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = s.weatherAqiTitle.uppercase(),
                        style = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, platformStyle = tightText),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = s.weatherAqiScaleLabel,
                        style = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp, platformStyle = tightText),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .widthIn(min = 42.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(activeAqiColor)
                            .padding(horizontal = 10.dp),
                    ) {
                        Text(
                            text = detail.active.aqi.toString(),
                            style = TextStyle(fontSize = 16.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, platformStyle = tightText),
                            color = Color.White,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = detail.aqiRatingLabel ?: "",
                            style = TextStyle(fontSize = 14.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, platformStyle = tightText),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "AQI ${detail.active.aqi} · $timeText",
                            style = TextStyle(fontSize = 12.sp, lineHeight = 14.sp, platformStyle = tightText),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 6-tier EEA color scale with live marker
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val markerFrac = (detail.active.aqi / 120f).coerceIn(0.02f, 0.98f)
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(13.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .align(Alignment.CenterStart)
                                .clip(RoundedCornerShape(999.dp)),
                        ) {
                            eeaColors.forEach { col ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(col),
                                )
                            }
                        }
                        val markerX = (maxWidth - 12.dp) * markerFrac
                        Box(
                            modifier = Modifier
                                .offset(x = markerX)
                                .size(12.dp)
                                .align(Alignment.CenterStart)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        listOf("0", "20", "40", "60", "80", "100+").forEach { lbl ->
                            Text(
                                text = lbl,
                                style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, platformStyle = tightText),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // 24-hour AQI mini bar chart
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                    ) {
                        detail.hours.forEach { item ->
                            val isSel = item.hour == state.hour
                            val hFrac = ((item.aqi.coerceAtLeast(0).toFloat() / aqiPeak.toFloat()).coerceIn(0.12f, 1f))
                            val barCol = if (item.aqiColorHex != 0L) {
                                Color(0xFF000000L or item.aqiColorHex).copy(alpha = if (isSel) 1f else 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable { store.setDateTime(state.date, item.hour, 0) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(hFrac)
                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp, bottomStart = 1.dp, bottomEnd = 1.dp))
                                        .background(barCol),
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        listOf(0, 6, 12, 18, 23).forEach { hr ->
                            Text(
                                text = GeoMath.formatHourAmPm(hr, state.use24HourTime),
                                style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, platformStyle = tightText),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .clickable {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com")))
                }
                .padding(vertical = 3.dp),
        ) {
            Text(
                text = "${s.weatherAttribution} (ERA5 & CAMS · CC BY 4.0)",
                style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, platformStyle = tightText),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

/**
 * Zone Search & Busiest Spots sheet (100% local, 0 API calls) matching Web's `ZoneSearchModal.vue`.
 */
@Composable
fun ZoneSearchModal(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val s = state.strings
    val accent = BolognaColors.accentFor(state.view, isDark)
    val accentContainer = BolognaColors.containerFor(state.view, isDark)
    val onAccentContainer = BolognaColors.onContainerFor(state.view, isDark)
    val queryState = rememberTextFieldState()
    val queryText = queryState.text.toString()
    val hasQuery = queryText.trim().isNotEmpty()
    val isRouteView = state.view == ViewType.Movements || state.view == ViewType.Medians

    val clockLabel = GeoMath.formatTimeAmPm(
        state.hour,
        if (state.interpolated) state.minute else 0,
        state.use24HourTime,
    )
    val busiestHeading = when (state.view) {
        ViewType.Movements -> "${s.searchBusiestRoutesAt} $clockLabel"
        ViewType.Medians -> "${s.searchSlowestRoutesAt} $clockLabel"
        else -> "${s.searchBusiestZonesAt} $clockLabel"
    }
    val metricBadge = when (state.view) {
        ViewType.Attendance -> s.attendance
        ViewType.Movements -> s.passengers
        ViewType.Medians -> s.medianTime
        else -> s.crowding
    }

    val busiestZones = remember(state.view, state.date, state.hour, state.minute, state.interpolated, state.areas, state.crowdingByDate, state.attendanceByDate, state.movementsByDate) {
        if (isRouteView) emptyList() else store.busiestZonesAtActiveTime(5)
    }
    val busiestRoutes = remember(state.view, state.date, state.hour, state.minute, state.interpolated, state.areas, state.movementsByDate, state.mediansByDate) {
        if (isRouteView) store.busiestRoutesAtActiveTime(5) else emptyList()
    }
    val filteredZones = remember(queryText, state.view, state.date, state.hour, state.minute, state.interpolated, state.areas, state.crowdingByDate, state.attendanceByDate, state.movementsByDate) {
        store.searchZones(queryText)
    }

    M3eSheetDialog(
        onDismiss = { store.closeZoneSearch() },
        fixedSheetHeight = true,
        header = {
            Text(
                text = s.searchTitle,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        subHeader = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 2.dp, bottom = 10.dp)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(start = 14.dp, end = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.weight(1f),
                ) {
                    if (queryText.isEmpty()) {
                        Text(
                            text = s.searchPlaceholder,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        state = queryState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (hasQuery) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable { queryState.clearText() },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = s.searchClear,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        },
    ) {
        if (!hasQuery) {
            // Section 1: Top 5 Busiest Zones or O-D Routes
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            ) {
                Text(
                    text = busiestHeading.uppercase(),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = metricBadge,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = onAccentContainer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.height(8.dp))

            val rankShape = RoundedCornerShape(16.dp)
            if (!isRouteView && busiestZones.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    busiestZones.forEachIndexed { idx, item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rankShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, rankShape)
                                .clickable { store.selectAreaFromSearch(item.zoneId) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (idx == 0) accentContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (idx == 0) onAccentContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = item.zoneName,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = item.valueLabel,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accent,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(item.ratio.toFloat().coerceIn(0.06f, 1f))
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(accent),
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (isRouteView && busiestRoutes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    busiestRoutes.forEachIndexed { idx, route ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rankShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, rankShape)
                                .clickable { store.selectMovementFromSearch(route.fromId, route.toId) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (idx == 0) accentContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (idx == 0) onAccentContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "${route.fromName} → ${route.toName}",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            text = route.primaryLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accent,
                                        )
                                        if (route.secondaryLabel.isNotEmpty()) {
                                            Text(
                                                text = route.secondaryLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(route.ratio.toFloat().coerceIn(0.08f, 1f))
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(accent),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = s.searchNoActivityHint,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rankShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, rankShape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }

            Spacer(Modifier.height(16.dp))
        }

        // Section 2: All 81 Zones or Filtered Search Results
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        ) {
            Text(
                text = (if (hasQuery) s.searchMatchingZones else s.searchAllZones).uppercase(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${filteredZones.size}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))

        val listShape = RoundedCornerShape(20.dp)
        if (filteredZones.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(listShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, listShape),
            ) {
                filteredZones.forEachIndexed { idx, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { store.selectAreaFromSearch(item.zoneId) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                    ) {
                        Text(
                            text = item.zoneName,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (item.valueLabel.isNotEmpty()) {
                                Text(
                                    text = item.valueLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (idx < filteredZones.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            thickness = 0.75.dp,
                        )
                    }
                }
            }
        } else {
            Text(
                text = s.searchNoMatches,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}
