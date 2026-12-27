package dev.valorous.bolognawifimap.android.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.valorous.bolognawifimap.android.ui.components.AndroidMapCaptureController
import dev.valorous.bolognawifimap.android.ui.components.BottomDock
import dev.valorous.bolognawifimap.android.ui.components.DateTimePickerModal
import dev.valorous.bolognawifimap.android.ui.components.DesktopCompass
import dev.valorous.bolognawifimap.android.ui.components.DetailsBottomSheet
import dev.valorous.bolognawifimap.android.ui.components.GuideAboutModal
import dev.valorous.bolognawifimap.android.ui.components.LayerControlsRail
import dev.valorous.bolognawifimap.android.ui.components.LegalModal
import dev.valorous.bolognawifimap.android.ui.components.OpenDataModal
import dev.valorous.bolognawifimap.android.ui.components.SettingsModal
import dev.valorous.bolognawifimap.android.ui.components.ShareModal
import dev.valorous.bolognawifimap.android.ui.components.TimelapseRecordingHud
import dev.valorous.bolognawifimap.android.ui.components.TopBar
import dev.valorous.bolognawifimap.android.ui.components.WeatherModal
import dev.valorous.bolognawifimap.android.ui.components.ZoneSearchModal
import dev.valorous.bolognawifimap.android.ui.components.exportAndroidTimelapse
import dev.valorous.bolognawifimap.android.ui.components.renderEnhancedSnapshot
import dev.valorous.bolognawifimap.android.ui.map.BolognaMapView
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.math.SnapshotMeta
import dev.valorous.bolognawifimap.shared.model.TimelapseRangeMode
import dev.valorous.bolognawifimap.shared.state.BolognaMapStore
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BolognaWiFiMapApp(
    store: BolognaMapStore,
    state: BolognaUiState,
    isDark: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val captureController = remember { AndroidMapCaptureController() }
    var mapBearing by remember { mutableDoubleStateOf(0.0) }
    var resetNorthToken by remember { mutableIntStateOf(0) }
    var requestedBearing by remember { mutableStateOf<Double?>(null) }
    var requestedBearingToken by remember { mutableIntStateOf(0) }
    var zoomInToken by remember { mutableIntStateOf(0) }
    var zoomOutToken by remember { mutableIntStateOf(0) }
    var snapshotRequestToken by remember { mutableIntStateOf(0) }
    var shareShowPlaceLabels by remember { mutableStateOf(state.settings.showPlaceLabels) }
    var shareSnapshotMeta by remember { mutableStateOf<SnapshotMeta?>(null) }
    var shareSnapshotBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRenderingSnapshot by remember { mutableStateOf(false) }
    var isExportingTimelapse by remember { mutableStateOf(false) }
    var timelapseFinalizing by remember { mutableStateOf(false) }
    var timelapseProgress by remember { mutableFloatStateOf(0f) }
    var timelapseClockLabel by remember { mutableStateOf("") }
    var timelapseJob by remember { mutableStateOf<Job?>(null) }

    fun shareCurrentState() {
        if (isExportingTimelapse) return
        shareSnapshotMeta = store.buildSnapshotMeta()
        shareShowPlaceLabels = state.settings.showPlaceLabels
        shareSnapshotBitmap = null
        isRenderingSnapshot = true
        store.openShareModal()
        snapshotRequestToken += 1
    }

    fun startTimelapseExport(mode: TimelapseRangeMode, startHour: Int, endHour: Int) {
        if (isExportingTimelapse) return
        store.closeShareModal()
        shareSnapshotBitmap = null
        isRenderingSnapshot = false
        isExportingTimelapse = true
        timelapseFinalizing = false
        timelapseProgress = 0f
        timelapseClockLabel = GeoMath.formatTimeAmPm(startHour, 0, state.use24HourTime)
        timelapseJob = scope.launch {
            try {
                exportAndroidTimelapse(
                    context = context,
                    store = store,
                    captureController = captureController,
                    mode = mode,
                    startHour = startHour,
                    endHour = endHour,
                    showPlaceLabels = shareShowPlaceLabels,
                    onProgress = { p, clock, finalizing ->
                        timelapseProgress = p
                        timelapseClockLabel = clock
                        timelapseFinalizing = finalizing
                    },
                )
            } finally {
                isExportingTimelapse = false
                timelapseFinalizing = false
                timelapseJob = null
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isDesktopLayout = maxWidth >= 768.dp

        // Full-bleed edge-to-edge native MapLibre canvas
        BolognaMapView(
            state = state,
            isDark = isDark,
            isDesktopLayout = isDesktopLayout,
            resetNorthToken = resetNorthToken,
            requestedBearing = requestedBearing,
            requestedBearingToken = requestedBearingToken,
            zoomInToken = zoomInToken,
            zoomOutToken = zoomOutToken,
            snapshotRequestToken = snapshotRequestToken,
            snapshotShowPlaceLabels = shareShowPlaceLabels,
            captureController = captureController,
            onSnapshotCaptured = { rawBmp ->
                val activeMeta = shareSnapshotMeta ?: store.buildSnapshotMeta()
                val activeView = state.view
                scope.launch {
                    val composed = withContext(Dispatchers.Default) {
                        runCatching { renderEnhancedSnapshot(rawBmp, activeMeta, activeView) }.getOrNull()
                    }
                    shareSnapshotBitmap = composed
                    isRenderingSnapshot = false
                }
            },
            onBearingChanged = { mapBearing = it },
            onCameraIdle = { lat, lon, zoom, bearing, persist ->
                store.updateLiveCamera(lat, lon, zoom, bearing, persist)
            },
            onUserCameraGesture = { store.onUserCameraGesture() },
            onSelectArea = { store.selectArea(it) },
            onSelectMovement = { from, to -> store.selectMovement(from, to) },
        )

        // Fixed full-width TopBar (56dp tall, 28dp corners, 560dp max on tablets)
        TopBar(
            state = state,
            isDark = isDark,
            isDesktopLayout = isDesktopLayout,
            onOpenGuide = { store.openGuide() },
            onOpenSearch = { store.openZoneSearch() },
            onShare = { shareCurrentState() },
            onOpenSettings = { store.openSettings() },
            onOpenOpenData = { store.openOpenData() },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Floating right control rail: Layers -> Zoom (+/-) -> 3D -> Mobile Share -> Mobile Compass
        LayerControlsRail(
            state = state,
            isDark = isDark,
            isDesktopLayout = isDesktopLayout,
            bearing = mapBearing,
            onToggleLayerPicker = { store.toggleLayerPicker() },
            onCloseLayerPicker = { store.closeLayerPicker() },
            onSelectMapStyle = { store.setMapStyle(it) },
            onZoomIn = { zoomInToken += 1 },
            onZoomOut = { zoomOutToken += 1 },
            onToggle3d = { store.toggle3d() },
            onShare = { shareCurrentState() },
            onResetNorth = { resetNorthToken += 1 },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 74.dp, end = if (isDesktopLayout) 16.dp else 12.dp),
        )

        // Floating M3E Bottom Dock (Snackbar + Helios V-Notched TimeMachine + Navbar)
        BottomDock(
            state = state,
            isDark = isDark,
            onSelectView = { store.setView(it) },
            onOpenDateTimePicker = { tab -> store.openDateTimePicker(tab) },
            onCommitDateTime = { d, h, m -> store.setDateTime(d, h, m) },
            onResetLatest = { store.resetToLatestNow() },
            onTogglePlay = { store.togglePlay() },
            onToggleChartRange = { store.setChartRange(it) },
            onRetry = { store.retryLoad() },
            onOpenWeather = { store.openWeatherModal() },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Tablet / Foldable Desktop layout: draggable Google Earth-style 3D compass bottom-right
        if (isDesktopLayout) {
            DesktopCompass(
                bearing = mapBearing,
                onSetBearing = { next ->
                    mapBearing = next
                    requestedBearing = next
                    requestedBearingToken += 1
                },
                onResetNorth = { resetNorthToken += 1 },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 22.dp),
            )
        }

        // Details Panel: Left floating card on tablets/foldables, Bottom Sheet on phones
        if (isDesktopLayout) {
            AnimatedVisibility(
                visible = state.hasSelection,
                enter = slideInHorizontally { -it } + fadeIn(),
                exit = slideOutHorizontally { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(top = 78.dp, start = 16.dp, bottom = 16.dp),
            ) {
                DetailsBottomSheet(
                    store = store,
                    state = state,
                    isDark = isDark,
                    isDesktopPanel = true,
                    onShare = { shareCurrentState() },
                    onClose = { store.clearSelection(restoreCamera = true) },
                )
            }
        } else {
            AnimatedVisibility(
                visible = state.hasSelection,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                DetailsBottomSheet(
                    store = store,
                    state = state,
                    isDark = isDark,
                    isDesktopPanel = false,
                    onShare = { shareCurrentState() },
                    onClose = { store.clearSelection(restoreCamera = true) },
                )
            }
        }

        // Modals
        if (state.showDateTimePicker) {
            DateTimePickerModal(store = store, state = state, isDark = isDark)
        }
        if (state.showSettings) {
            SettingsModal(store = store, state = state, isDark = isDark)
        }
        if (state.showGuide) {
            GuideAboutModal(store = store, state = state, isDark = isDark)
        }
        if (state.showOpenData) {
            OpenDataModal(store = store, state = state, isDark = isDark)
        }
        if (state.showZoneSearch) {
            ZoneSearchModal(store = store, state = state, isDark = isDark)
        }
        if (state.showWeatherModal) {
            WeatherModal(store = store, state = state, isDark = isDark)
        }
        if (state.showShareModal) {
            ShareModal(
                state = state,
                meta = shareSnapshotMeta ?: store.buildSnapshotMeta(),
                snapshotBitmap = shareSnapshotBitmap,
                isRendering = isRenderingSnapshot,
                showPlaceLabels = shareShowPlaceLabels,
                onTogglePlaceLabels = { next ->
                    shareShowPlaceLabels = next
                    isRenderingSnapshot = true
                    snapshotRequestToken += 1
                },
                onStartTimelapse = { mode, startH, endH ->
                    startTimelapseExport(mode, startH, endH)
                },
                isDark = isDark,
                onDismiss = {
                    store.closeShareModal()
                    shareSnapshotBitmap = null
                    isRenderingSnapshot = false
                },
            )
        }
        if (isExportingTimelapse) {
            TimelapseRecordingHud(
                label = if (timelapseFinalizing) state.strings.shareEncodingTimelapse else state.strings.shareRecordingTimelapse,
                clockLabel = timelapseClockLabel,
                cancelLabel = state.strings.shareTimelapseCancel,
                progress = timelapseProgress,
                accent = BolognaColors.accentFor(state.view, isDark),
                onCancel = { timelapseJob?.cancel() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 14.dp, start = 14.dp, end = 14.dp),
            )
        }
        if (state.showLegal) {
            LegalModal(store = store, state = state, isDark = isDark)
        }
    }
}
