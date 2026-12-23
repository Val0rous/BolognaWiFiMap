package dev.valorous.bolognawifimap.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valorous.bolognawifimap.android.R
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.model.MapStyleType
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact port of Web's right control rail (`Layers.vue` + `pickers.scss`):
 * 1. Layers FAB (42dp circle) + 28dp rounded Layer Picker with real Light/Dark 64dp thumbnails
 * 2. Zoom `+` / `−` vertical pill (42dp x 84dp)
 * 3. 3D Living Skyline FAB (42dp circle)
 * 4. Google Maps-style auto-hiding Compass FAB (42dp circle)
 */
@Composable
fun LayerControlsRail(
    state: BolognaUiState,
    isDark: Boolean,
    isDesktopLayout: Boolean,
    bearing: Double,
    onToggleLayerPicker: () -> Unit,
    onCloseLayerPicker: () -> Unit,
    onSelectMapStyle: (MapStyleType) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggle3d: () -> Unit,
    onShare: () -> Unit = {},
    onResetNorth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = BolognaColors.accentFor(state.view, isDark)
    val isRotated = abs(((bearing % 360.0) + 540.0) % 360.0 - 180.0) > 1.5

    var showCompass by remember { mutableStateOf(false) }
    LaunchedEffect(isRotated) {
        if (isRotated) {
            showCompass = true
        } else if (showCompass) {
            delay(2200)
            showCompass = false
        }
    }

    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        // Expandable Map Style picker card (exact 28dp dock shape + 64dp real thumbnails)
        AnimatedVisibility(
            visible = state.showLayerPicker,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f),
        ) {
            val cardShape = RoundedCornerShape(28.dp)
            Surface(
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .width(274.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.strings.mapStyleTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable(onClick = onCloseLayerPicker),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = state.strings.close,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        LayerThumbnailTile(
                            label = state.strings.layerStreets,
                            drawableRes = if (isDark) R.drawable.streets_dark_96 else R.drawable.streets_96,
                            selected = state.mapStyle == MapStyleType.Default,
                            accent = accent,
                            onClick = { onSelectMapStyle(MapStyleType.Default) },
                        )
                        LayerThumbnailTile(
                            label = state.strings.layerSatellite,
                            drawableRes = if (isDark) R.drawable.satellite_dark_96 else R.drawable.satellite_96,
                            selected = state.mapStyle == MapStyleType.Satellite,
                            accent = accent,
                            onClick = { onSelectMapStyle(MapStyleType.Satellite) },
                        )
                        LayerThumbnailTile(
                            label = state.strings.layerTerrain,
                            drawableRes = if (isDark) R.drawable.terrain_dark_96 else R.drawable.terrain_96,
                            selected = state.mapStyle == MapStyleType.Terrain,
                            accent = accent,
                            onClick = { onSelectMapStyle(MapStyleType.Terrain) },
                        )
                    }
                }
            }
        }

        // Right vertical control rail: Layers -> Zoom (+/-) -> 3D -> Auto-hiding Compass
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RailFab(
                active = state.showLayerPicker,
                accent = accent,
                onClick = onToggleLayerPicker,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = state.strings.mapStyleTitle,
                    tint = if (state.showLayerPicker) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Zoom +/- pill matching Web MapLibre zoom control
            val zoomPillShape = RoundedCornerShape(999.dp)
            Surface(
                shape = zoomPillShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .width(42.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, zoomPillShape),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clickable(onClick = onZoomIn),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Zoom in",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clickable(onClick = onZoomOut),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Zoom out",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // 2D / 3D Living Skyline toggle (blends seamlessly with adjacent rail FABs)
            RailFab(
                active = false,
                accent = accent,
                onClick = onToggle3d,
            ) {
                Icon(
                    painter = painterResource(id = if (state.settings.is3d) R.drawable.ic_3d_2 else R.drawable.ic_2d_2),
                    contentDescription = state.strings.skyline3dLabel,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }

            // Mobile-only Share FAB directly below 3D (tablets/desktop show Share in the TopBar)
            if (!isDesktopLayout) {
                RailFab(
                    active = false,
                    accent = accent,
                    onClick = onShare,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = state.strings.shareMapTooltip,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            // Auto-hiding Google Maps-style Compass (mobile only; tablets get draggable DesktopCompass)
            AnimatedVisibility(
                visible = !isDesktopLayout && showCompass,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                RailFab(
                    active = false,
                    accent = accent,
                    onClick = onResetNorth,
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(24.dp)
                            .rotate((-bearing).toFloat()),
                    ) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val north = Path().apply {
                            moveTo(cx, 2f)
                            lineTo(cx - 5.dp.toPx(), cy)
                            lineTo(cx + 5.dp.toPx(), cy)
                            close()
                        }
                        val south = Path().apply {
                            moveTo(cx, size.height - 2f)
                            lineTo(cx - 5.dp.toPx(), cy)
                            lineTo(cx + 5.dp.toPx(), cy)
                            close()
                        }
                        drawPath(north, color = Color(0xFFE53935))
                        drawPath(south, color = Color(0xFF94A3B8))
                    }
                }
            }
        }
    }
}

@Composable
private fun RailFab(
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (active) accent else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(42.dp)
            .border(
                width = 1.dp,
                color = if (active) accent else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun LayerThumbnailTile(
    label: String,
    drawableRes: Int,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .then(
                    if (selected) {
                        Modifier
                            .border(3.dp, accent, RoundedCornerShape(20.dp))
                            .padding(4.dp)
                    } else {
                        Modifier.padding(2.dp)
                    }
                ),
        ) {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Google Earth-style draggable 78dp Desktop Compass for Android tablets & foldables (bottom-right).
 * Drag circularly to rotate map bearing; tap to smoothly reset North.
 */
@Composable
fun DesktopCompass(
    bearing: Double,
    onSetBearing: (Double) -> Unit,
    onResetNorth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f)
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = CircleShape,
        color = surfaceColor,
        shadowElevation = 8.dp,
        modifier = modifier
            .size(78.dp)
            .border(1.dp, borderColor, CircleShape)
            .pointerInput(Unit) {
                detectTapGestures { onResetNorth() }
            }
            .pointerInput(bearing) {
                var startAngle: Double? = null
                var startBearing = bearing
                detectDragGestures(
                    onDragStart = { offset ->
                        val cx = size.width / 2.0
                        val cy = size.height / 2.0
                        startAngle = atan2(offset.y - cy, offset.x - cx) * 180.0 / PI
                        startBearing = bearing
                    },
                    onDragEnd = { startAngle = null },
                    onDragCancel = { startAngle = null },
                    onDrag = { change, _ ->
                        change.consume()
                        val cx = size.width / 2.0
                        val cy = size.height / 2.0
                        val ang = atan2(change.position.y - cy, change.position.x - cx) * 180.0 / PI
                        val base = startAngle ?: ang
                        val delta = ang - base
                        val next = ((startBearing - delta) % 360.0 + 360.0) % 360.0
                        onSetBearing(next)
                    },
                )
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(
                modifier = Modifier
                    .size(64.dp)
                    .rotate((-bearing).toFloat()),
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.width / 2f - 2.dp.toPx()
                for (i in 0 until 12) {
                    val rad = (i * 30.0) * PI / 180.0
                    val len = if (i % 3 == 0) 6.dp.toPx() else 3.5.dp.toPx()
                    val x1 = cx + (outerR * sin(rad)).toFloat()
                    val y1 = cy - (outerR * cos(rad)).toFloat()
                    val x2 = cx + ((outerR - len) * sin(rad)).toFloat()
                    val y2 = cy - ((outerR - len) * cos(rad)).toFloat()
                    drawLine(
                        color = tickColor.copy(alpha = if (i % 3 == 0) 0.55f else 0.25f),
                        start = Offset(x1, y1),
                        end = Offset(x2, y2),
                        strokeWidth = if (i % 3 == 0) 1.5.dp.toPx() else 1.dp.toPx(),
                    )
                }
                val north = Path().apply {
                    moveTo(cx, cy - 16.dp.toPx())
                    lineTo(cx - 5.5.dp.toPx(), cy)
                    lineTo(cx + 5.5.dp.toPx(), cy)
                    close()
                }
                val south = Path().apply {
                    moveTo(cx, cy + 16.dp.toPx())
                    lineTo(cx - 5.5.dp.toPx(), cy)
                    lineTo(cx + 5.5.dp.toPx(), cy)
                    close()
                }
                drawPath(north, color = Color(0xFFE53935))
                drawPath(south, color = tickColor.copy(alpha = 0.45f))
            }
        }
    }
}
