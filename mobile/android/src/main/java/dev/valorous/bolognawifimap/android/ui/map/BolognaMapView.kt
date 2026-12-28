package dev.valorous.bolognawifimap.android.ui.map

import android.graphics.Bitmap
import android.graphics.PointF
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.state.AreaPreviewRecap
import dev.valorous.bolognawifimap.shared.state.BolognaMapStore
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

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
    snapshotRequestToken: Int = 0,
    snapshotShowPlaceLabels: Boolean = state.settings.showPlaceLabels,
    captureController: dev.valorous.bolognawifimap.android.ui.components.AndroidMapCaptureController? = null,
    onSnapshotCaptured: (Bitmap) -> Unit = {},
    onBearingChanged: (Double) -> Unit,
    onCameraIdle: (Double, Double, Double, Double, Boolean) -> Unit = { _, _, _, _, _ -> },
    onUserCameraGesture: () -> Unit = {},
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
    var lastAppliedPoiVisible by remember { mutableStateOf(state.settings.showPlaceLabels) }
    var savedCameraBeforeSelection by remember { mutableStateOf<CameraPosition?>(null) }

    // Screen positions for FROM / TO polygon-centered pins
    var fromPinPos by remember { mutableStateOf<PointF?>(null) }
    var toPinPos by remember { mutableStateOf<PointF?>(null) }

    // Long-press area preview tooltip (matching Web hover recap card)
    var longPressPreview by remember { mutableStateOf<Pair<AreaPreviewRecap, PointF>?>(null) }
    LaunchedEffect(longPressPreview) {
        if (longPressPreview != null) {
            delay(3800)
            longPressPreview = null
        }
    }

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
            val poisVisible = latestState.settings.showPlaceLabels
            style.getLayer("pois")?.setProperties(
                PropertyFactory.visibility(if (poisVisible) Property.VISIBLE else Property.NONE)
            )
            lastAppliedPoiVisible = poisVisible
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

    // 1-frame GPU toggle for Protomaps POI labels/icons (no style reload)
    LaunchedEffect(mapRef, styleReady, state.settings.showPlaceLabels) {
        val map = mapRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val visible = state.settings.showPlaceLabels
        map.style?.getLayer("pois")?.setProperties(
            PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE)
        )
        lastAppliedPoiVisible = visible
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

    // Keep captureController attached to the live MapLibreMap for deterministic MP4 timelapse capture
    DisposableEffect(captureController, mapRef) {
        val m = mapRef
        if (captureController != null && m != null) {
            captureController.attach(m, lastAppliedPoiVisible)
        }
        onDispose {
            captureController?.detach()
        }
    }

    // On-demand pure-map GL snapshot capture (no UI chrome), supporting temporary POI label override
    LaunchedEffect(snapshotRequestToken) {
        if (snapshotRequestToken == 0) return@LaunchedEffect
        val map = mapRef ?: return@LaunchedEffect
        val targetVisible = snapshotShowPlaceLabels
        val style = map.style
        if (style != null && targetVisible != lastAppliedPoiVisible) {
            style.getLayer("pois")?.setProperties(
                PropertyFactory.visibility(if (targetVisible) Property.VISIBLE else Property.NONE)
            )
            lastAppliedPoiVisible = targetVisible
            delay(if (targetVisible) 360L else 60L)
        }
        map.snapshot { bitmap ->
            val restoreVisible = latestState.settings.showPlaceLabels
            if (lastAppliedPoiVisible != restoreVisible) {
                map.style?.getLayer("pois")?.setProperties(
                    PropertyFactory.visibility(if (restoreVisible) Property.VISIBLE else Property.NONE)
                )
                lastAppliedPoiVisible = restoreVisible
            }
            onSnapshotCaptured(bitmap)
        }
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

    // Jump camera smoothly when a warm incoming deep link specifies coordinates/bearing
    LaunchedEffect(state.cameraJumpToken) {
        if (state.cameraJumpToken == 0) return@LaunchedEffect
        val map = mapRef ?: return@LaunchedEffect
        val cam = state.deepLinkCamera ?: return@LaunchedEffect
        savedCameraBeforeSelection = null
        val targetPos = CameraPosition.Builder()
            .target(LatLng(cam.lat, cam.lon))
            .zoom(cam.zoom)
            .bearing(state.deepLinkBearing)
            .tilt(if (state.settings.is3d) 48.0 else 0.0)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(targetPos), 550)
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
                            MapDataBuilder.buildPacketsFrameGeoJson(
                                arcs = s.activeArcs,
                                elapsedSeconds = elapsed,
                                fullStreetWidth = s.settings.fullStreetWidth,
                            )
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
                    val initCam = latestState.initialCamera
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(initCam.lat, initCam.lon))
                        .zoom(initCam.zoom)
                        .bearing(latestState.deepLinkBearing)
                        .tilt(if (latestState.settings.is3d) 48.0 else 0.0)
                        .build()

                    map.addOnCameraMoveStartedListener { reason ->
                        longPressPreview = null
                        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                            onUserCameraGesture()
                        }
                    }

                    map.addOnCameraMoveListener {
                        onBearingChanged(map.cameraPosition.bearing)
                        refreshEndpointPins(map, latestState)
                    }

                    map.addOnCameraIdleListener {
                        val pos = map.cameraPosition
                        val target = pos.target
                        if (target != null) {
                            val shouldPersist = !latestState.hasSelection && savedCameraBeforeSelection == null
                            onCameraIdle(target.latitude, target.longitude, pos.zoom, pos.bearing, shouldPersist)
                        }
                    }

                    fun findAreaAtScreenPoint(screenPt: PointF, st: BolognaUiState): String? {
                        val dp = mapView.resources.displayMetrics.density
                        if (st.settings.is3d && map.cameraPosition.tilt > 0.5) {
                            val extrudedZoneId = findExtrudedAreaAtPoint(
                                tapX = screenPt.x.toDouble(),
                                tapY = screenPt.y.toDouble(),
                                viewW = mapView.width.toDouble(),
                                viewH = mapView.height.toDouble(),
                                map = map,
                                state = st,
                            )
                            if (!extrudedZoneId.isNullOrEmpty()) return extrudedZoneId
                        }

                        val areaFeatures = map.queryRenderedFeatures(
                            screenPt,
                            MapStyleBuilder.LAYER_AREAS_EXTRUSION,
                            MapStyleBuilder.LAYER_AREAS_FILL,
                        )
                        val exactId = areaFeatures.firstOrNull()?.getStringProperty("zone_id")
                        if (!exactId.isNullOrEmpty()) return exactId

                        val areaPad = 10f * dp
                        val areaBox = android.graphics.RectF(
                            screenPt.x - areaPad, screenPt.y - areaPad,
                            screenPt.x + areaPad, screenPt.y + areaPad,
                        )
                        val nearby = map.queryRenderedFeatures(
                            areaBox,
                            MapStyleBuilder.LAYER_AREAS_EXTRUSION,
                            MapStyleBuilder.LAYER_AREAS_FILL,
                        )
                        if (nearby.isNotEmpty()) {
                            val areaById = st.areas.associateBy { it.zoneId }
                            var bestId: String? = null
                            var bestDistSq = Double.POSITIVE_INFINITY
                            for (feat in nearby) {
                                val id = feat.getStringProperty("zone_id") ?: continue
                                val a = areaById[id] ?: continue
                                val p = map.projection.toScreenLocation(LatLng(a.latitude, a.longitude))
                                val dx = (p.x - screenPt.x).toDouble()
                                val dy = (p.y - screenPt.y).toDouble()
                                val d2 = dx * dx + dy * dy
                                if (d2 < bestDistSq) {
                                    bestDistSq = d2
                                    bestId = id
                                }
                            }
                            if (bestId != null) return bestId
                        }
                        return null
                    }

                    map.addOnMapLongClickListener { latLng ->
                        val screenPt = map.projection.toScreenLocation(latLng)
                        val st = latestState
                        val dp = mapView.resources.displayMetrics.density

                        // 1. Check movement arcs / street corridors first (matching Web hover)
                        if (st.view == ViewType.Areas || st.view == ViewType.Movements || st.view == ViewType.Medians) {
                            val movPad = 16f * dp
                            val hitBox = android.graphics.RectF(
                                screenPt.x - movPad, screenPt.y - movPad,
                                screenPt.x + movPad, screenPt.y + movPad,
                            )
                            val movFeatures = map.queryRenderedFeatures(
                                hitBox,
                                MapStyleBuilder.LAYER_MOVEMENTS_SELECTED_LINE,
                                MapStyleBuilder.LAYER_MOVEMENTS_LINE,
                            )
                            val mov = movFeatures.firstOrNull()
                            if (mov != null) {
                                val fromId = mov.getStringProperty("from_id").orEmpty()
                                val toId = mov.getStringProperty("to_id").orEmpty()
                                if (fromId.isNotEmpty() && toId.isNotEmpty()) {
                                    val isCorridor = mov.getBooleanProperty("is_corridor") == true
                                    val recap = if (isCorridor) {
                                        BolognaMapStore.buildCorridorPreview(
                                            state = st,
                                            streetName = mov.getStringProperty("street_name").orEmpty(),
                                            fromId = fromId,
                                            toId = toId,
                                            value = mov.getNumberProperty("value")?.toDouble() ?: 0.0,
                                            medianSec = mov.getNumberProperty("median_sec")?.toDouble() ?: 0.0,
                                            speedKmh = mov.getNumberProperty("speed_kmh")?.toDouble() ?: 0.0,
                                        )
                                    } else {
                                        BolognaMapStore.buildMovementPreview(st, fromId, toId)
                                    }
                                    if (recap != null) {
                                        mapView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        longPressPreview = recap to screenPt
                                        return@addOnMapLongClickListener true
                                    }
                                }
                            }
                        }

                        // 2. Fallback to areas (including 3D elevated polygons)
                        val zoneId = findAreaAtScreenPoint(screenPt, st)
                        if (!zoneId.isNullOrEmpty()) {
                            val recap = BolognaMapStore.buildAreaPreview(st, zoneId)
                            if (recap != null) {
                                mapView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                longPressPreview = recap to screenPt
                                return@addOnMapLongClickListener true
                            }
                        }
                        longPressPreview = null
                        false
                    }

                    map.addOnMapClickListener { latLng ->
                        longPressPreview = null
                        val screenPt = map.projection.toScreenLocation(latLng)
                        val dp = mapView.resources.displayMetrics.density
                        // 1. Check movement lines first (14dp hit tolerance)
                        val movPad = 14f * dp
                        val hitBox = android.graphics.RectF(
                            screenPt.x - movPad, screenPt.y - movPad,
                            screenPt.x + movPad, screenPt.y + movPad,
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

                        // 2-4. 3D fill-extrusion volume -> exact footprint -> small-area proximity halo
                        val zoneId = findAreaAtScreenPoint(screenPt, latestState)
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

        // Long-press brief area preview recap (matching Web's `.map-hover-tooltip`)
        longPressPreview?.let { (recap, pt) ->
            val accent = recap.accentHex?.let { hex ->
                runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
            } ?: BolognaColors.accentFor(state.view, isDark)
            val viewW = mapView.width.toFloat().coerceAtLeast(1f)
            val topMarginPx = with(density) { 108.dp.toPx() }
            val flipBelow = pt.y < topMarginPx
            val yOffsetPx = if (flipBelow) with(density) { 26.dp.toPx() } else with(density) { -68.dp.toPx() }
            val halfCardPx = with(density) { 110.dp.toPx() }
            val clampedX = pt.x.coerceIn(halfCardPx, (viewW - halfCardPx).coerceAtLeast(halfCardPx))
            val shape = RoundedCornerShape(14.dp)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (clampedX - halfCardPx).roundToInt(),
                            (pt.y + yOffsetPx).roundToInt(),
                        )
                    }
                    .widthIn(min = 120.dp, max = 240.dp)
                    .shadow(8.dp, shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f), shape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accent, CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = recap.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (recap.badge.isNotEmpty() || recap.detail.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (recap.badge.isNotEmpty()) {
                                Text(
                                    text = recap.badge,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                            if (recap.badge.isNotEmpty() && recap.detail.isNotEmpty()) {
                                Spacer(Modifier.width(5.dp))
                            }
                            if (recap.detail.isNotEmpty()) {
                                Text(
                                    text = recap.detail,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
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

private var cachedHeightsGeoJson: String = ""
private var cachedHeightsMap: Map<String, Double> = emptyMap()

private fun parseExtrusionHeights(areasGeoJson: String): Map<String, Double> {
    if (areasGeoJson === cachedHeightsGeoJson && cachedHeightsMap.isNotEmpty()) {
        return cachedHeightsMap
    }
    val out = HashMap<String, Double>(96)
    try {
        val root = JSONObject(areasGeoJson)
        val features = root.optJSONArray("features") ?: return emptyMap()
        for (i in 0 until features.length()) {
            val props = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
            val id = props.optString("zone_id")
            val h = props.optDouble("extrusionHeight", 0.0)
            if (id.isNotEmpty() && h.isFinite() && h > 0.0) {
                out[id] = h
            }
        }
    } catch (_: Throwable) {
        return emptyMap()
    }
    cachedHeightsGeoJson = areasGeoJson
    cachedHeightsMap = out
    return out
}

/**
 * Exact 3D perspective prism hit-testing for MapLibre Native `fill-extrusion` polygons.
 * Tests the projected roof, every side wall quad, and base footprint, returning the frontmost
 * (smallest camera depth) elevated zone containing `(tapX, tapY)`.
 */
private fun findExtrudedAreaAtPoint(
    tapX: Double,
    tapY: Double,
    viewW: Double,
    viewH: Double,
    map: MapLibreMap,
    state: BolognaUiState,
): String? {
    if (viewW <= 1.0 || viewH <= 1.0 || state.areas.isEmpty()) return null
    val cam = map.cameraPosition
    val target = cam.target ?: return null
    val pitchDeg = cam.tilt
    if (pitchDeg <= 0.5) return null

    val heights = parseExtrusionHeights(state.areasGeoJson)
    if (heights.isEmpty()) return null

    // Empirical horizontal scale calibration at camera center (exact across zoom, bearing, density)
    val bearingRad = cam.bearing * PI / 180.0
    val stepM = 100.0
    val dLat = (-stepM * sin(bearingRad)) / 111320.0
    val dLon = (stepM * cos(bearingRad)) / (111320.0 * cos(target.latitude * PI / 180.0))
    val p0 = map.projection.toScreenLocation(target)
    val p1 = map.projection.toScreenLocation(LatLng(target.latitude + dLat, target.longitude + dLon))
    val distPx = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble())
    if (distPx <= 0.001) return null
    val metersPerPx = stepM / distPx

    val cx = viewW * 0.5
    val cy = viewH * 0.5
    val focalD = 1.5 * viewH // MapLibre Native default vertical FOV (~36.87 deg, tan(fov/2) = 1/3)
    val phi = pitchDeg * PI / 180.0
    val sinPhi = sin(phi)
    val cosPhi = cos(phi)

    var bestZoneId: String? = null
    var bestDepth = Double.POSITIVE_INFINITY

    for (area in state.areas) {
        val hMeters = heights[area.zoneId] ?: 0.0
        val coords = area.coordinates
        if (hMeters <= 0.5 || coords.size < 3) continue
        val hPx = hMeters / metersPerPx
        val n = coords.size

        val baseX = DoubleArray(n)
        val baseY = DoubleArray(n)
        val topX = DoubleArray(n)
        val topY = DoubleArray(n)
        val zBase = DoubleArray(n)
        val zTop = DoubleArray(n)

        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        var validCount = 0

        for (i in 0 until n) {
            val pt = coords[i]
            if (pt.size < 2) continue
            val sp = map.projection.toScreenLocation(LatLng(pt[0], pt[1]))
            val bx = sp.x.toDouble()
            val by = sp.y.toDouble()
            val px = bx - cx
            val py = by - cy
            val denom = (cosPhi + (py / focalD) * sinPhi).coerceAtLeast(0.08)
            val zb = (focalD * cosPhi) / denom
            val xCam = (px / focalD) * zb
            val yCam = (py / focalD) * zb
            val zt = (zb - hPx * cosPhi).coerceAtLeast(focalD * 0.08)
            val yTopCam = yCam - hPx * sinPhi
            val tx = cx + focalD * (xCam / zt)
            val ty = cy + focalD * (yTopCam / zt)

            baseX[validCount] = bx
            baseY[validCount] = by
            topX[validCount] = tx
            topY[validCount] = ty
            zBase[validCount] = zb
            zTop[validCount] = zt
            validCount++

            if (bx < minX) minX = bx
            if (bx > maxX) maxX = bx
            if (by < minY) minY = by
            if (by > maxY) maxY = by
            if (tx < minX) minX = tx
            if (tx > maxX) maxX = tx
            if (ty < minY) minY = ty
            if (ty > maxY) maxY = ty
        }

        if (validCount < 3) continue
        if (tapX < minX - 4.0 || tapX > maxX + 4.0 || tapY < minY - 4.0 || tapY > maxY + 4.0) continue

        // Roof polygon hit
        if (pointInPolygon2D(tapX, tapY, topX, topY, validCount)) {
            var sumZ = 0.0
            for (i in 0 until validCount) sumZ += zTop[i]
            val depth = sumZ / validCount
            if (depth < bestDepth) {
                bestDepth = depth
                bestZoneId = area.zoneId
            }
        }

        // Side wall quads hit
        val qx = DoubleArray(4)
        val qy = DoubleArray(4)
        for (i in 0 until validCount) {
            val j = (i + 1) % validCount
            qx[0] = baseX[i]; qy[0] = baseY[i]
            qx[1] = baseX[j]; qy[1] = baseY[j]
            qx[2] = topX[j]; qy[2] = topY[j]
            qx[3] = topX[i]; qy[3] = topY[i]
            if (pointInPolygon2D(tapX, tapY, qx, qy, 4)) {
                val depth = 0.25 * (zBase[i] + zBase[j] + zTop[i] + zTop[j])
                if (depth < bestDepth) {
                    bestDepth = depth
                    bestZoneId = area.zoneId
                }
            }
        }

        // Base footprint hit
        if (pointInPolygon2D(tapX, tapY, baseX, baseY, validCount)) {
            var sumZ = 0.0
            for (i in 0 until validCount) sumZ += zBase[i]
            val depth = sumZ / validCount
            if (depth < bestDepth) {
                bestDepth = depth
                bestZoneId = area.zoneId
            }
        }
    }

    return bestZoneId
}

private fun pointInPolygon2D(
    x: Double,
    y: Double,
    polyX: DoubleArray,
    polyY: DoubleArray,
    n: Int,
): Boolean {
    var inside = false
    var j = n - 1
    for (i in 0 until n) {
        val xi = polyX[i]
        val yi = polyY[i]
        val xj = polyX[j]
        val yj = polyY[j]
        val intersects = ((yi > y) != (yj > y)) &&
            (x < (xj - xi) * (y - yi) / ((yj - yi) + 1e-12) + xi)
        if (intersects) inside = !inside
        j = i
    }
    return inside
}
