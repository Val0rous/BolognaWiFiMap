package dev.valorous.bolognawifimap.android.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.BiasAlignment
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.model.AppLocale
import dev.valorous.bolognawifimap.shared.model.ChartRange
import dev.valorous.bolognawifimap.shared.model.PickerTab
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val MS_PER_HOUR = 3_600_000L
private const val MS_PER_DAY = 86_400_000L

/**
 * Exact Helios V-notched scrolling TimeMachine matching `src/frontend/components/TimeMachine.vue`:
 * - Centered V-notch rounded-rect (20dp corners, 8dp top & bottom notches, 58dp height)
 * - Current epoch ALWAYS centered under the V-notch; dragging scrolls time smoothly with momentum fling
 * - Tap left/right of center dead-zone to step ±1 hour (Day) / ±1 day (Year)
 * - Circadian gradient + smooth 24h activity wave + outlined 2h/midnight labels (Day) & yearly peaks (Year)
 * - Header: uppercase accent Date | centered tabular Time | morphing pulsing Live dot <-> Reset + Play + fixed-width Day/Year pill
 */
@Composable
fun TimeMachine(
    state: BolognaUiState,
    isDark: Boolean,
    onOpenDateTimePicker: (PickerTab) -> Unit,
    onCommitDateTime: (String, Int, Int) -> Unit,
    onResetLatest: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleChartRange: (ChartRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = BolognaColors.accentFor(state.view, isDark)
    val latestState by rememberUpdatedState(state)
    val scope = rememberCoroutineScope()

    val minEpochMs = remember(state.minDate) { GeoMath.dateHourToEpochMs(state.minDate, 0, 0) }
    val maxEpochMs = remember(state.maxDate, state.isContinuousTime) {
        GeoMath.dateHourToEpochMs(state.maxDate, 23, if (state.isContinuousTime) 59 else 0)
    }

    var visualEpochMs by remember {
        mutableLongStateOf(GeoMath.dateHourToEpochMs(state.date, state.hour, state.minute))
    }
    var isDragging by remember { mutableStateOf(false) }
    var flingJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(state.date, state.hour, state.minute) {
        if (!isDragging && flingJob == null) {
            visualEpochMs = GeoMath.dateHourToEpochMs(state.date, state.hour, state.minute)
        }
    }

    fun clampEpoch(ms: Long): Long = ms.coerceIn(minEpochMs, maxEpochMs)

    fun commitEpoch(epochMs: Long, snapToDay: Boolean) {
        val clamped = clampEpoch(epochMs)
        visualEpochMs = clamped
        val s = latestState
        val next = when {
            snapToDay -> {
                val dayStart = (clamped.toDouble() / MS_PER_DAY).roundToLong() * MS_PER_DAY
                val snapped = clampEpoch(dayStart + s.hour * MS_PER_HOUR + s.minute * 60_000L)
                GeoMath.epochMsToDateHour(snapped)
            }
            s.isContinuousTime -> {
                val roundedMin = (clamped.toDouble() / 60_000.0).roundToLong() * 60_000L
                GeoMath.epochMsToDateHour(clampEpoch(roundedMin))
            }
            else -> {
                val roundedHr = (clamped.toDouble() / MS_PER_HOUR).roundToLong() * MS_PER_HOUR
                val snapped = GeoMath.epochMsToDateHour(clampEpoch(roundedHr))
                snapped.copy(minute = 0)
            }
        }
        if (next.date != s.date || next.hour != s.hour || next.minute != s.minute) {
            onCommitDateTime(next.date, next.hour, next.minute)
        }
    }

    // Uppercase compact weekday + date matching Web (`MON DEC 21 2026` / `LUN 21 DIC 2026`)
    val formattedDate = remember(state.date, state.effectiveLocale) {
        val parsed = GeoMath.parseIsoDate(state.date)
        if (parsed != null) {
            val (y, m, d) = parsed
            val dow = GeoMath.dayOfWeekMonday0(y, m, d)
            val wdNames = if (state.effectiveLocale == AppLocale.It) {
                listOf("LUN", "MAR", "MER", "GIO", "VEN", "SAB", "DOM")
            } else {
                listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
            }
            val mShort = state.strings.monthShort.getOrElse(m - 1) { "" }.uppercase()
            if (state.effectiveLocale == AppLocale.It) {
                "${wdNames[dow]} $d $mShort $y"
            } else {
                "${wdNames[dow]} $mShort $d $y"
            }
        } else state.date
    }

    val formattedTime = GeoMath.formatTime(state.hour, state.minute, state.use24HourTime)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
    ) {
        // Header row (42dp height): Date | Centered Time | Morphing Live Dot <-> Reset + Play + Fixed-width Day/Year
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 10.dp),
        ) {
            // Left: Date button
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = formattedDate,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenDateTimePicker(PickerTab.Date) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }

            // Center: Bold tabular Time button
            Text(
                text = formattedTime,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onOpenDateTimePicker(PickerTab.Time) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )

            // Right: Morphing Live dot (left-aligned right beside time) <-> Reset button (right-aligned) + Play + fixed-width Day/Year
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                val slotBias by animateFloatAsState(
                    targetValue = if (state.isAtLatest) -1f else 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                    label = "live_reset_bias",
                )
                Box(
                    contentAlignment = BiasAlignment(horizontalBias = slotBias, verticalBias = 0f),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .padding(start = 2.dp, end = 2.dp),
                ) {
                    AnimatedContent(
                        targetState = state.isAtLatest,
                        contentAlignment = Alignment.Center,
                        transitionSpec = {
                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.45f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f)))
                                .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.45f))
                                .using(SizeTransform(clip = false))
                        },
                        label = "live_reset_morph",
                    ) { atLatest ->
                        if (atLatest) {
                            PulsingLiveDot(color = accent)
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .border(1.dp, accent.copy(alpha = 0.45f), CircleShape)
                                    .clickable {
                                        flingJob?.cancel()
                                        flingJob = null
                                        onResetLatest()
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = state.strings.tmLatest,
                                    tint = accent,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }

                // Play / Pause circle (28dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isPlaying) accent else MaterialTheme.colorScheme.secondaryContainer
                        )
                        .border(
                            1.dp,
                            if (state.isPlaying) accent else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        )
                        .clickable(onClick = onTogglePlay),
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) state.strings.tmPause else state.strings.tmPlay,
                        tint = if (state.isPlaying) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Fixed-width Day / Year pill (62dp x 28dp)
                val nextRange = if (state.chartRange == ChartRange.Day) ChartRange.Year else ChartRange.Day
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(62.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                        .clickable {
                            flingJob?.cancel()
                            flingJob = null
                            onToggleChartRange(nextRange)
                        },
                ) {
                    Text(
                        text = if (state.chartRange == ChartRange.Day) state.strings.tmDay else state.strings.tmYear,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                }
            }
        }

        // Signature V-notched Helios scrolling canvas (58dp height)
        val borderColor = if (isDark) Color(0x59B6BECE) else Color(0x59465266)
        var canvasWidthPx by remember { mutableFloatStateOf(1f) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = 2.dp)
                .height(58.dp)
                .pointerInput(state.chartRange, minEpochMs, maxEpochMs) {
                    detectTapGestures { offset ->
                        flingJob?.cancel()
                        flingJob = null
                        val center = size.width / 2f
                        val deadZone = 16.dp.toPx()
                        if (abs(offset.x - center) <= deadZone) return@detectTapGestures
                        val dir = if (offset.x < center) -1L else 1L
                        val stepMs = if (latestState.chartRange == ChartRange.Day) MS_PER_HOUR else MS_PER_DAY
                        val snapped = (visualEpochMs.toDouble() / stepMs).roundToLong() * stepMs
                        commitEpoch(snapped + dir * stepMs, latestState.chartRange == ChartRange.Year)
                    }
                }
                .pointerInput(state.chartRange, minEpochMs, maxEpochMs) {
                    val tracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            flingJob?.cancel()
                            flingJob = null
                            isDragging = true
                            tracker.resetTracking()
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            canvasWidthPx = w
                            val mpp = if (latestState.chartRange == ChartRange.Day) {
                                MS_PER_DAY.toDouble() / w
                            } else {
                                (365.0 * MS_PER_DAY) / w
                            }
                            val deltaMs = (-dragAmount * mpp).roundToLong()
                            commitEpoch(visualEpochMs + deltaMs, latestState.chartRange == ChartRange.Year)
                        },
                        onDragEnd = {
                            isDragging = false
                            val velocityPxPerSec = tracker.calculateVelocity().x
                            var velocityPxPerMs = velocityPxPerSec / 1000.0
                            if (abs(velocityPxPerMs) < 0.08) return@detectHorizontalDragGestures

                            val w = canvasWidthPx.coerceAtLeast(1f)
                            val mpp = if (latestState.chartRange == ChartRange.Day) {
                                MS_PER_DAY.toDouble() / w
                            } else {
                                (365.0 * MS_PER_DAY) / w
                            }
                            flingJob = scope.launch {
                                var prevNanos = 0L
                                while (abs(velocityPxPerMs) >= 0.03) {
                                    withFrameNanos { frameNanos ->
                                        if (prevNanos != 0L) {
                                            val dtMs = ((frameNanos - prevNanos) / 1_000_000.0).coerceAtMost(32.0)
                                            val dx = velocityPxPerMs * dtMs
                                            val nextMs = visualEpochMs + (-dx * mpp).roundToLong()
                                            val clamped = clampEpoch(nextMs)
                                            commitEpoch(clamped, latestState.chartRange == ChartRange.Year)
                                            if (clamped != nextMs) {
                                                velocityPxPerMs = 0.0
                                            } else {
                                                velocityPxPerMs *= 0.992.pow(dtMs)
                                            }
                                        }
                                        prevNanos = frameNanos
                                    }
                                }
                                flingJob = null
                            }
                        },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                canvasWidthPx = w
                val strokePx = 1.dp.toPx()
                val center = w / 2f
                val isYear = state.chartRange == ChartRange.Year
                val mpp = if (isYear) (365.0 * MS_PER_DAY) / w else MS_PER_DAY.toDouble() / w
                val halfWidthMs = (center * mpp).toLong()
                val currentMs = visualEpochMs
                val startMs = currentMs - halfWidthMs
                val endMs = currentMs + halfWidthMs

                val notchedPath = buildNotchedPath(w, h, strokePx, cornerRadius = 20.dp.toPx(), triH = 8.dp.toPx())

                val textStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    textAlign = Paint.Align.CENTER
                    color = if (isDark) android.graphics.Color.argb(217, 10, 12, 18) else android.graphics.Color.argb(184, 22, 28, 42)
                }
                val textFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    textAlign = Paint.Align.CENTER
                    color = android.graphics.Color.rgb(245, 247, 252)
                }

                fun drawOutlinedLabel(text: String, x: Float, y: Float, bold: Boolean, spSize: Float) {
                    val px = spSize.sp.toPx()
                    val tf = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    textStrokePaint.textSize = px
                    textStrokePaint.typeface = tf
                    textStrokePaint.strokeWidth = if (spSize < 10f) 2.5.dp.toPx() else 3.dp.toPx()
                    textFillPaint.textSize = px
                    textFillPaint.typeface = tf
                    val baseline = y - (textFillPaint.descent() + textFillPaint.ascent()) / 2f
                    drawContext.canvas.nativeCanvas.drawText(text, x, baseline, textStrokePaint)
                    drawContext.canvas.nativeCanvas.drawText(text, x, baseline, textFillPaint)
                }

                clipPath(notchedPath) {
                    if (!isYear) {
                        // 1A. Circadian gradient anchored to absolute 15-minute marks
                        val stepMs = 15 * 60_000L
                        val anchorStart = floor(startMs.toDouble() / stepMs).toLong() * stepMs
                        val stops = ArrayList<Pair<Float, Color>>()
                        var tMs = anchorStart
                        while (tMs <= endMs + stepMs) {
                            val frac = ((tMs - startMs).toDouble() / (halfWidthMs * 2.0)).toFloat().coerceIn(0f, 1f)
                            val dhm = GeoMath.epochMsToDateHour(tMs)
                            val hourFloat = dhm.hour + dhm.minute / 60.0
                            stops.add(frac to circadianColorForHour(hourFloat, isDark))
                            tMs += stepMs
                        }
                        if (stops.size >= 2) {
                            drawRect(
                                brush = Brush.horizontalGradient(colorStops = stops.toTypedArray()),
                                size = size,
                            )
                        }

                        // 1A-bis. Subtle discrete 24-hour typical-weekday background histogram (excluding Areas)
                        val baseline = state.timeMachineWeekdayBaseline
                        if (state.view != ViewType.Areas && baseline.size == 7) {
                            val barW = maxOf(3.dp.toPx(), (MS_PER_HOUR / mpp).toFloat() * 0.66f)
                            val halfBarW = barW / 2f
                            val maxBarR = minOf(2.5.dp.toPx(), barW * 0.45f)
                            val barColor = if (isDark) {
                                Color.White.copy(alpha = 0.14f)
                            } else {
                                Color(0xFF121C30).copy(alpha = 0.14f)
                            }
                            var barMs = floor(startMs.toDouble() / MS_PER_HOUR).toLong() * MS_PER_HOUR - MS_PER_HOUR
                            while (barMs <= endMs + MS_PER_HOUR) {
                                val days = floor(barMs.toDouble() / MS_PER_DAY).toLong()
                                val dow = (((days + 3L) % 7L + 7L) % 7L).toInt()
                                val hr = ((barMs - days * MS_PER_DAY) / MS_PER_HOUR).toInt().coerceIn(0, 23)
                                val rawVal = baseline[dow].getOrNull(hr) ?: 0.0
                                if (rawVal > 0.005) {
                                    val v = rawVal.coerceIn(0.0, 1.0).toFloat()
                                    val cx = center + ((barMs + MS_PER_HOUR / 2L - currentMs) / mpp).toFloat()
                                    val barTop = h - 4.dp.toPx() - v * (h - 20.dp.toPx())
                                    val barR = minOf(maxBarR, maxOf(0f, (h - barTop) * 0.6f))
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(cx - halfBarW, barTop),
                                        size = Size(barW, h - barTop + barR),
                                        cornerRadius = CornerRadius(barR, barR),
                                    )
                                }
                                barMs += MS_PER_HOUR
                            }
                        }

                        // 1B. Continuous multi-day activity wave strictly from cached days (split cleanly across uncached gaps)
                        val hourlyPts = state.hourlyActivityPoints
                        if (hourlyPts.size > 1 && state.view != ViewType.Areas) {
                            val visible = hourlyPts.filter {
                                it.epochMs >= startMs - 2 * MS_PER_HOUR && it.epochMs <= endMs + 2 * MS_PER_HOUR
                            }
                            if (visible.size > 1) {
                                val segments = ArrayList<List<Offset>>()
                                var curSeg = ArrayList<Offset>()
                                var prevEpoch = Long.MIN_VALUE
                                for (pt in visible) {
                                    if (curSeg.isNotEmpty() && pt.epochMs - prevEpoch > 5_400_000L) {
                                        if (curSeg.size > 1) segments.add(curSeg)
                                        curSeg = ArrayList()
                                    }
                                    val x = center + ((pt.epochMs + MS_PER_HOUR / 2L - currentMs) / mpp).toFloat()
                                    val v = pt.value.coerceIn(0.0, 1.0).toFloat()
                                    val y = h - 4.dp.toPx() - v * (h - 20.dp.toPx())
                                    curSeg.add(Offset(x, y))
                                    prevEpoch = pt.epochMs
                                }
                                if (curSeg.size > 1) segments.add(curSeg)

                                val fillBrush = Brush.verticalGradient(
                                    colors = listOf(accent.copy(alpha = 0.47f), accent.copy(alpha = 0.08f)),
                                    startY = 10.dp.toPx(),
                                    endY = h,
                                )
                                for (pts in segments) {
                                    val fillPath = Path().apply {
                                        moveTo(pts.first().x, h)
                                        lineTo(pts.first().x, pts.first().y)
                                        for (i in 0 until pts.lastIndex) {
                                            val c = pts[i]
                                            val n = pts[i + 1]
                                            quadraticTo(c.x, c.y, (c.x + n.x) / 2f, (c.y + n.y) / 2f)
                                        }
                                        lineTo(pts.last().x, pts.last().y)
                                        lineTo(pts.last().x, h)
                                        close()
                                    }
                                    val strokePath = Path().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        for (i in 0 until pts.lastIndex) {
                                            val c = pts[i]
                                            val n = pts[i + 1]
                                            quadraticTo(c.x, c.y, (c.x + n.x) / 2f, (c.y + n.y) / 2f)
                                        }
                                        lineTo(pts.last().x, pts.last().y)
                                    }
                                    drawPath(path = fillPath, brush = fillBrush)
                                    drawPath(
                                        path = strokePath,
                                        color = accent,
                                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                                    )
                                }
                            }
                        }

                        // 1C. Hourly ticks + 2-hour outlined labels + midnight date marker
                        val majorLen = 8.dp.toPx()
                        var tickMs = floor(startMs.toDouble() / MS_PER_HOUR).toLong() * MS_PER_HOUR
                        while (tickMs <= endMs) {
                            val x = center + ((tickMs - currentMs) / mpp).toFloat()
                            val dhm = GeoMath.epochMsToDateHour(tickMs)
                            val isMidnight = dhm.hour == 0
                            val tickColor = if (isMidnight) accent else borderColor
                            val tickW = if (isMidnight) 1.6.dp.toPx() else 1.dp.toPx()

                            drawLine(tickColor, Offset(x, strokePx), Offset(x, strokePx + majorLen + if (isMidnight) 2.dp.toPx() else 0f), tickW)
                            drawLine(tickColor, Offset(x, h - strokePx), Offset(x, h - strokePx - if (isMidnight) 4.dp.toPx() else majorLen), tickW)

                            val labelStep = if (state.use24HourTime) 2 else 3
                            val labelSp = if (state.use24HourTime) 11f else 10f
                            if (dhm.hour % labelStep == 0) {
                                if (isMidnight) {
                                    val p = GeoMath.parseIsoDate(dhm.date)
                                    val mShort = p?.let { state.strings.monthShort.getOrElse(it.second - 1) { "" }.uppercase() } ?: ""
                                    val dayLabel = if (p != null) "$mShort ${p.third}" else ""
                                    drawOutlinedLabel(GeoMath.formatHourAmPm(0, state.use24HourTime), x, h / 2f, bold = true, spSize = labelSp)
                                    drawOutlinedLabel(dayLabel, x, h - 13.dp.toPx(), bold = false, spSize = 8.5f)
                                } else {
                                    drawOutlinedLabel(GeoMath.formatHourAmPm(dhm.hour, state.use24HourTime), x, h / 2f, bold = false, spSize = labelSp)
                                }
                            }
                            tickMs += MS_PER_HOUR
                        }
                    } else {
                        // Year mode background
                        drawRect(color = if (isDark) Color(0xFF181D29) else Color(0xFF8B9AB8), size = size)

                        val yearlyPts = state.yearlyActivityPoints
                        if (yearlyPts.size > 1 && state.view != ViewType.Areas) {
                            val visible = yearlyPts.filter {
                                it.epochMs >= startMs - 7 * MS_PER_DAY && it.epochMs <= endMs + 7 * MS_PER_DAY
                            }
                            if (visible.size > 1) {
                                // Split into contiguous data segments (break on gaps > 4 days so uncached years/outages stay blank)
                                val segments = ArrayList<List<Offset>>()
                                var curSeg = ArrayList<Offset>()
                                var prevEpoch = Long.MIN_VALUE
                                for (pt in visible) {
                                    if (curSeg.isNotEmpty() && pt.epochMs - prevEpoch > 4 * MS_PER_DAY) {
                                        if (curSeg.size > 1) segments.add(curSeg)
                                        curSeg = ArrayList()
                                    }
                                    val x = center + ((pt.epochMs - currentMs) / mpp).toFloat()
                                    val y = h - 10.dp.toPx() - pt.value.toFloat().coerceIn(0f, 1f) * (h - 24.dp.toPx())
                                    curSeg.add(Offset(x, y))
                                    prevEpoch = pt.epochMs
                                }
                                if (curSeg.size > 1) segments.add(curSeg)

                                val fillBrush = Brush.verticalGradient(
                                    colors = listOf(accent.copy(alpha = 0.47f), accent.copy(alpha = 0.08f)),
                                    startY = 10.dp.toPx(),
                                    endY = h,
                                )
                                for (pts in segments) {
                                    val fillPath = Path().apply {
                                        moveTo(pts.first().x, h)
                                        pts.forEach { lineTo(it.x, it.y) }
                                        lineTo(pts.last().x, h)
                                        close()
                                    }
                                    val linePath = Path().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                                    }
                                    drawPath(path = fillPath, brush = fillBrush)
                                    drawPath(path = linePath, color = accent, style = Stroke(width = 1.75.dp.toPx()))
                                }
                            }
                        }

                        // Monthly ticks + JAN + Year markers
                        val startDhm = GeoMath.epochMsToDateHour(startMs)
                        val startParsed = GeoMath.parseIsoDate(startDhm.date)
                        var y = startParsed?.first ?: state.currentYear
                        var m = startParsed?.second ?: 1
                        val majorLen = 8.dp.toPx()
                        while (true) {
                            val tickMs = GeoMath.dateHourToEpochMs(GeoMath.formatIsoDate(y, m, 1), 0, 0)
                            if (tickMs > endMs) break
                            if (tickMs >= startMs - 32 * MS_PER_DAY) {
                                val x = center + ((tickMs - currentMs) / mpp).toFloat()
                                val isJan = m == 1
                                val tickColor = if (isJan) accent else borderColor
                                val tickW = if (isJan) 1.6.dp.toPx() else 1.dp.toPx()
                                drawLine(tickColor, Offset(x, strokePx), Offset(x, strokePx + majorLen), tickW)
                                drawLine(tickColor, Offset(x, h - strokePx), Offset(x, h - strokePx - if (isJan) 4.dp.toPx() else majorLen), tickW)

                                val monthLbl = state.strings.monthShort.getOrElse(m - 1) { "" }.uppercase()
                                drawOutlinedLabel(monthLbl, x, h / 2f, bold = isJan, spSize = 11f)
                                if (isJan) {
                                    drawOutlinedLabel(y.toString(), x, h - 13.dp.toPx(), bold = true, spSize = 9f)
                                }
                            }
                            m += 1
                            if (m > 12) { m = 1; y += 1 }
                        }
                    }

                    // Shade out-of-bounds regions (< minDate / > maxDate)
                    val minX = center + ((minEpochMs - currentMs) / mpp).toFloat()
                    val maxX = center + ((maxEpochMs - currentMs) / mpp).toFloat()
                    val oobColor = if (isDark) Color(0x8C080A0E) else Color(0x5919202E)
                    if (minX > 0f) {
                        drawRect(oobColor, Offset.Zero, Size(minX.coerceAtMost(w), h))
                    }
                    if (maxX < w) {
                        val sx = maxX.coerceAtLeast(0f)
                        drawRect(oobColor, Offset(sx, 0f), Size(w - sx, h))
                    }

                    // Subtle center crosshair
                    drawLine(
                        color = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.45f),
                        start = Offset(center, 9.dp.toPx()),
                        end = Offset(center, h - 9.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Stroke continuous V-notched border
                drawPath(
                    path = notchedPath,
                    color = borderColor,
                    style = Stroke(width = strokePx),
                )
            }
        }
    }
}

@Composable
private fun PulsingLiveDot(color: Color) {
    val inf = rememberInfiniteTransition(label = "live_dot")
    val pulseScale by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_scale",
    )
    val pulseAlpha by inf.animateFloat(
        initialValue = 0.85f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_alpha",
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(18.dp)) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .scale(pulseScale)
                .background(color.copy(alpha = pulseAlpha * 0.35f), CircleShape)
                .border(1.5.dp, color.copy(alpha = pulseAlpha), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
    }
}

private fun buildNotchedPath(
    w: Float,
    h: Float,
    strokePx: Float,
    cornerRadius: Float,
    triH: Float,
): Path {
    val half = strokePx / 2f
    val center = w / 2f
    val r = (cornerRadius - half).coerceAtLeast(0f)
    val triHalf = minOf(triH * 2f, (w / 2f - half - r).coerceAtLeast(0f))
    return Path().apply {
        moveTo(half + r, half)
        lineTo(center - triHalf, half)
        lineTo(center, half + triH)
        lineTo(center + triHalf, half)
        lineTo(w - half - r, half)
        arcTo(Rect(w - half - 2 * r, half, w - half, half + 2 * r), -90f, 90f, false)
        lineTo(w - half, h - half - r)
        arcTo(Rect(w - half - 2 * r, h - half - 2 * r, w - half, h - half), 0f, 90f, false)
        lineTo(center + triHalf, h - half)
        lineTo(center, h - half - triH)
        lineTo(center - triHalf, h - half)
        lineTo(half + r, h - half)
        arcTo(Rect(half, h - half - 2 * r, half + 2 * r, h - half), 90f, 90f, false)
        lineTo(half, half + r)
        arcTo(Rect(half, half, half + 2 * r, half + 2 * r), 180f, 90f, false)
        close()
    }
}

private fun circadianColorForHour(hourFloat: Double, dark: Boolean): Color {
    val h = ((hourFloat % 24.0) + 24.0) % 24.0
    val dayFactor = (1.0 - cos(((h - 1.0) / 24.0) * PI * 2.0)) / 2.0
    val dawnPeak = exp(-((h - 6.5) / 2.2).pow(2))
    val duskPeak = exp(-((h - 19.0) / 2.4).pow(2))
    val twilight = maxOf(dawnPeak, duskPeak)

    return if (dark) {
        val r = (24 + dayFactor * 36 + twilight * 28).roundToInt().coerceIn(0, 255)
        val g = (28 + dayFactor * 44 + twilight * 14).roundToInt().coerceIn(0, 255)
        val b = (44 + dayFactor * 54 - twilight * 6).roundToInt().coerceIn(0, 255)
        Color(r, g, b)
    } else {
        val r = (140 + dayFactor * 96 + twilight * 16).roundToInt().coerceIn(0, 255)
        val g = (152 + dayFactor * 88 + twilight * 6).roundToInt().coerceIn(0, 255)
        val b = (186 + dayFactor * 60 - twilight * 18).roundToInt().coerceIn(0, 255)
        Color(r, g, b)
    }
}
