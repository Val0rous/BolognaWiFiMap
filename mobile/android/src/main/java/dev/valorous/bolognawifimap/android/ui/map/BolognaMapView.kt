package dev.valorous.bolognawifimap.android.ui.map

import android.graphics.PointF
import android.view.Choreographer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.math.MapDataBuilder
import dev.valorous.bolognawifimap.shared.math.MapStyleBuilder
import dev.valorous.bolognawifimap.shared.model.Area
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.roundToInt

/**
 * Native MapLibre Android 13.8 map surface with:
 * - Self-hosted PMTiles (Streets, Terrain DEM + 3D relief, 20 cm/px Emilia-Romagna Satellite)
 * - 60fps Choreographer ambient & directional packet loop
 * - Bearing-preserving zoom-in on selection + previous camera restore on close
 * - Polygon-centered FROM/TO pins with non-overlapping smart pills
 */
@Composable
fun BolognaMapView(
    state: BolognaUiState,
    isDark: Boolean,
    isDesktopLayout: Boolean,
    resetNorthToken: Int,
    requestedBearing: Double?,
    requestedBearingToken: Int,
    zoomInToken: Int,
    zoomOutToken: Int,
    onBearingChanged: (Double) -> Unit,
    onSelectArea: (String) -> Unit,
    onSelectMovement: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    val latestState by rememberUpdatedState(state)
    val mapView = remember { MapView(context).apply { onCreate(null) } }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var savedCameraBeforeSelection by remember { mutableStateOf<CameraPosition?>(null) }

    // Screen positions for FROM / TO polygon-centered pins
    var fromPinPos by remember { mutableStateOf<PointF?>(null) }
    var toPinPos by remember { mutableStateOf<PointF?>(null) }

    fun refreshEndpointPins(map: MapLibreMap, s: BolognaUiState) {
        val fromArea = s.selectedFromArea
        val toArea = s.selectedToArea
        if (fromArea != null && toArea != null) {
            fromPinPos = map.projection.toScreenLocation(LatLng(fromArea.latitude, fromArea.longitude))
            toPinPos = map.projection.toScreenLocation(LatLng(toArea.latitude, toArea.longitude))
        } else {
            fromPinPos = null
            toPinPos = null
        }
    }

    // Lifecycle forwarding for MapView
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Style reload when MapStyle, Theme, or 3D toggle changes
    val styleJson = remember(state.mapStyle, isDark, state.settings.is3d) {
        MapStyleBuilder.buildStyleJson(state.mapStyle, isDark, state.settings.is3d)
    }

    LaunchedEffect(mapRef, styleJson) {
        val map = mapRef ?: return@LaunchedEffect
        styleReady = false
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            styleReady = true
            style.getSourceAs<GeoJsonSource>(MapStyleBuilder.AREAS_SOURCE)
                ?.setGeoJson(latestState.areasGeoJson)
            style.getSourceAs<GeoJsonSource>(MapStyleBuilder.MOVEMENTS_SOURCE)
                ?.setGeoJson(latestState.movementsGeoJson)
            refreshEndpointPins(map, latestState)
        }
        // Smooth pitch transition on 2D <-> 3D toggle
        val targetPitch = if (state.settings.is3d) 52.0 else 0.0
        val cam = CameraPosition.Builder(map.cameraPosition).tilt(targetPitch).build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(cam), 500)
    }

    // Push GeoJSON updates whenever areas/movements change
    LaunchedEffect(mapRef, styleReady, state.areasGeoJson, state.movementsGeoJson) {
        val map = mapRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        map.style?.let { style ->
            style.getSourceAs<GeoJsonSource>(MapStyleBuilder.AREAS_SOURCE)?.setGeoJson(state.areasGeoJson)
            style.getSourceAs<GeoJsonSource>(MapStyleBuilder.MOVEMENTS_SOURCE)?.setGeoJson(state.movementsGeoJson)
        }
        refreshEndpointPins(map, state)
    }

    // Reset North from compass tap
    LaunchedEffect(resetNorthToken) {
        if (resetNorthToken == 0) return@LaunchedEffect
        val map = mapRef ?: return@LaunchedEffect
        val cam = CameraPosition.Builder(map.cameraPosition).bearing(0.0).build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(cam), 450)
    }

    // Direct bearing rotation from tablet DesktopCompass drag
    LaunchedEffect(requestedBearingToken) {
        if (requestedBearingToken == 0) return@LaunchedEffect
        val bearing = requestedBearing ?: return@LaunchedEffect
        val map = mapRef ?: return@LaunchedEffect
        val cam = CameraPosition.Builder(map.cameraPosition).bearing(bearing).build()
        map.moveCamera(CameraUpdateFactory.newCameraPosition(cam))
    }

    // Zoom + / - rail buttons
    LaunchedEffect(zoomInToken) {
        if (zoomInToken == 0) return@LaunchedEffect
        mapRef?.animateCamera(CameraUpdateFactory.zoomIn(), 260)
    }
    LaunchedEffect(zoomOutToken) {
        if (zoomOutToken == 0) return@LaunchedEffect
        mapRef?.animateCamera(CameraUpdateFactory.zoomOut(), 260)
    }

    // Zoom into selected Area or Movement (preserving current map rotation!)
    LaunchedEffect(state.selectedAreaId, state.selectedMovement) {
        val map = mapRef ?: return@LaunchedEffect
        val area = state.selectedArea
        val fromArea = state.selectedFromArea
        val toArea = state.selectedToArea

        if (area != null || (fromArea != null && toArea != null)) {
            if (savedCameraBeforeSelection == null) {
                savedCameraBeforeSelection = map.cameraPosition
            }
            val currentBearing = map.cameraPosition.bearing
            val currentTilt = map.cameraPosition.tilt
            val bottomSheetPadPx = with(density) { (if (isDesktopLayout) 168.dp else 280.dp).roundToPx() }
            val topPadPx = with(density) { (if (isDesktopLayout) 100.dp else 88.dp).roundToPx() }
            val sidePadPx = with(density) { (if (isDesktopLayout) 80.dp else 48.dp).roundToPx() }

            if (area != null) {
                val boundsBuilder = LatLngBounds.Builder()
                area.coordinates.forEach { pt ->
                    if (pt.size >= 2) boundsBuilder.include(LatLng(pt[0], pt[1]))
                }
                boundsBuilder.include(LatLng(area.latitude, area.longitude))
                val cam = map.getCameraForLatLngBounds(
                    boundsBuilder.build(),
                    intArrayOf(sidePadPx, topPadPx, sidePadPx, bottomSheetPadPx),
                )
                if (cam != null) {
                    val preserved = CameraPosition.Builder(cam)
                        .zoom(cam.zoom.coerceAtMost(15.6))
                        .bearing(currentBearing)
                        .tilt(currentTilt)
                        .build()
                    map.animateCamera(CameraUpdateFactory.newCameraPosition(preserved), 550)
                }
            } else if (fromArea != null && toArea != null) {
                val boundsBuilder = LatLngBounds.Builder()
                    .include(LatLng(fromArea.latitude, fromArea.longitude))
                    .include(LatLng(toArea.latitude, toArea.longitude))
                val cam = map.getCameraForLatLngBounds(
                    boundsBuilder.build(),
                    intArrayOf(sidePadPx, topPadPx, sidePadPx, bottomSheetPadPx),
                )
                if (cam != null) {
                    val preserved = CameraPosition.Builder(cam)
                        .zoom(cam.zoom.coerceAtMost(15.4))
                        .bearing(currentBearing)
                        .tilt(currentTilt)
                        .build()
                    map.animateCamera(CameraUpdateFactory.newCameraPosition(preserved), 550)
                }
            }
            refreshEndpointPins(map, state)
        }
    }

    // Restore previous camera when user taps X in details sheet
    LaunchedEffect(state.cameraRestoreToken) {
        if (state.cameraRestoreToken == 0) return@LaunchedEffect
        val map = mapRef ?: return@LaunchedEffect
        val prev = savedCameraBeforeSelection ?: return@LaunchedEffect
        savedCameraBeforeSelection = null
        map.animateCamera(CameraUpdateFactory.newCameraPosition(prev), 500)
    }

    // 60fps Choreographer animation loop for Crowding glow, Attendance ripples, and Movement packets
    DisposableEffect(mapRef, styleReady, state.settings.ambientAnimations) {
        val map = mapRef
        if (map == null || !styleReady || !state.settings.ambientAnimations) {
            map?.style?.let { st ->
                st.getSourceAs<GeoJsonSource>(MapStyleBuilder.AMBIENT_SOURCE)
                    ?.setGeoJson(MapDataBuilder.EMPTY_FEATURE_COLLECTION)
                st.getSourceAs<GeoJsonSource>(MapStyleBuilder.PACKETS_SOURCE)
                    ?.setGeoJson(MapDataBuilder.EMPTY_FEATURE_COLLECTION)
            }
            return@DisposableEffect onDispose {}
        }

        val startNanos = System.nanoTime()
        var lastUpdateNanos = 0L
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                // Throttle GeoJSON push to ~30fps on mobile for silky-smooth rendering + great battery
                if (frameTimeNanos - lastUpdateNanos >= 33_000_000L) {
                    lastUpdateNanos = frameTimeNanos
                    val elapsed = (frameTimeNanos - startNanos) / 1_000_000_000.0
                    val s = latestState
                    map.style?.let { st ->
                        st.getSourceAs<GeoJsonSource>(MapStyleBuilder.AMBIENT_SOURCE)?.setGeoJson(
                            MapDataBuilder.buildAmbientFrameGeoJson(s.activePulses, s.view, elapsed)
                        )
                        st.getSourceAs<GeoJsonSource>(MapStyleBuilder.PACKETS_SOURCE)?.setGeoJson(
                            MapDataBuilder.buildPacketsFrameGeoJson(s.activeArcs, elapsed)
                        )
                    }
                }
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        Choreographer.getInstance().postFrameCallback(callback)
        onDispose {
            Choreographer.getInstance().removeFrameCallback(callback)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.getMapAsync { map ->
                    mapRef = map
                    map.uiSettings.apply {
                        isRotateGesturesEnabled = true
                        isTiltGesturesEnabled = true
                        isCompassEnabled = false // We render our custom Google Maps-style compass
                        isLogoEnabled = false
                        isAttributionEnabled = false // Attributions live inside Guide -> About
                    }
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(GeoMath.BOLOGNA_LAT, GeoMath.BOLOGNA_LON))
                        .zoom(GeoMath.DEFAULT_ZOOM)
                        .build()

                    map.addOnCameraMoveListener {
                        onBearingChanged(map.cameraPosition.bearing)
                        refreshEndpointPins(map, latestState)
                    }

                    map.addOnMapClickListener { latLng ->
                        val screenPt = map.projection.toScreenLocation(latLng)
                        // Check movement lines first (14px hit tolerance)
                        val hitBox = android.graphics.RectF(
                            screenPt.x - 14f, screenPt.y - 14f,
                            screenPt.x + 14f, screenPt.y + 14f,
                        )
                        val movFeatures = map.queryRenderedFeatures(
                            hitBox,
                            MapStyleBuilder.LAYER_MOVEMENTS_SELECTED_LINE,
                            MapStyleBuilder.LAYER_MOVEMENTS_LINE,
                        )
                        val mov = movFeatures.firstOrNull()
                        if (mov != null) {
                            val fromId = mov.getStringProperty("from_id")
                            val toId = mov.getStringProperty("to_id")
                            if (!fromId.isNullOrEmpty() && !toId.isNullOrEmpty()) {
                                onSelectMovement(fromId, toId)
                                return@addOnMapClickListener true
                            }
                        }

                        val areaFeatures = map.queryRenderedFeatures(
                            screenPt,
                            MapStyleBuilder.LAYER_AREAS_EXTRUSION,
                            MapStyleBuilder.LAYER_AREAS_FILL,
                        )
                        val zoneId = areaFeatures.firstOrNull()?.getStringProperty("zone_id")
                        if (!zoneId.isNullOrEmpty()) {
                            onSelectArea(zoneId)
                            return@addOnMapClickListener true
                        }
                        false
                    }
                }
                mapView
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Centered FROM / TO pins with smart non-overlapping pill labels
        val fromArea = state.selectedFromArea
        val toArea = state.selectedToArea
        val fPos = fromPinPos
        val tPos = toPinPos
        if (fromArea != null && toArea != null && fPos != null && tPos != null) {
            val fromAbove = fPos.y <= tPos.y
            EndpointPinOverlay(
                point = fPos,
                badge = state.strings.fromBadge,
                badgeColor = BolognaColors.FromBadge,
                zoneName = fromArea.zoneName,
                placeAbove = fromAbove,
            )
            EndpointPinOverlay(
                point = tPos,
                badge = state.strings.toBadge,
                badgeColor = BolognaColors.ToBadge,
                zoneName = toArea.zoneName,
                placeAbove = !fromAbove,
            )
        }
    }
}

@Composable
private fun EndpointPinOverlay(
    point: PointF,
    badge: String,
    badgeColor: Color,
    zoneName: String,
    placeAbove: Boolean,
) {
    val dotOffset = with(LocalDensity.current) { 7.dp.roundToPx() }
    val pillYOffset = with(LocalDensity.current) { if (placeAbove) (-36).dp.roundToPx() else 14.dp.roundToPx() }

    // Exact centered polygon centroid dot
    Box(
        modifier = Modifier
            .offset { IntOffset(point.x.roundToInt() - dotOffset, point.y.roundToInt() - dotOffset) }
            .size(14.dp)
            .shadow(4.dp, CircleShape)
            .background(badgeColor, CircleShape)
            .border(2.5.dp, Color.White, CircleShape)
    )

    // Smart non-overlapping floating label pill
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .offset { IntOffset((point.x - 64f).roundToInt(), point.y.roundToInt() + pillYOffset) }
            .shadow(6.dp, RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f), RoundedCornerShape(999.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(44.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(badgeColor)
                .padding(vertical = 2.dp),
        ) {
            Text(
                text = badge,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = zoneName,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
