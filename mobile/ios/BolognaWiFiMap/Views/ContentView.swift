import SwiftUI
import BolognaShared

struct ContentView: View {
    @Environment(\.colorScheme) private var systemScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    let bridge: StoreBridge

    @State private var bearing: Double = 0
    @State private var resetNorthToken: Int = 0
    @State private var zoomInToken: Int = 0
    @State private var zoomOutToken: Int = 0
    @State private var requestedBearing: Double? = nil
    @State private var requestedBearingToken: Int = 0
    @State private var snapshotRequestToken: Int = 0
    @State private var shareShowPlaceLabels: Bool = true
    @State private var shareSnapshotMeta: SnapshotMeta? = nil
    @State private var shareSnapshotImage: UIImage? = nil
    @State private var isRenderingSnapshot: Bool = false
    @State private var captureController = IosMapCaptureController()
    @State private var isExportingTimelapse: Bool = false
    @State private var timelapseFinalizing: Bool = false
    @State private var timelapseProgress: Double = 0
    @State private var timelapseClockLabel: String = ""
    @State private var timelapseTask: Task<Void, Never>? = nil
    @State private var exportedTimelapseUrl: IdentifiableShareUrl? = nil

    private var isDark: Bool {
        switch bridge.state.settings.theme {
        case .light: return false
        case .dark: return true
        default: return systemScheme == .dark
        }
    }

    /// True on macOS (Designed for iPad / Apple Silicon) and iPad regular-width windows -> uses Web Desktop layout!
    private var isDesktopLayout: Bool {
        ProcessInfo.processInfo.isiOSAppOnMac || horizontalSizeClass == .regular
    }

    private func openShareSheet() {
        guard !isExportingTimelapse else { return }
        shareSnapshotMeta = bridge.store.buildSnapshotMeta()
        shareShowPlaceLabels = bridge.state.settings.showPlaceLabels
        shareSnapshotImage = nil
        isRenderingSnapshot = true
        bridge.store.openShareModal()
        snapshotRequestToken += 1
    }

    private func startTimelapseExport(mode: TimelapseRangeMode, startHour: Int, endHour: Int) {
        guard !isExportingTimelapse else { return }
        let store = bridge.store
        let currentState = bridge.state
        let usePois = shareShowPlaceLabels

        store.closeShareModal()
        shareSnapshotImage = nil
        isRenderingSnapshot = false
        isExportingTimelapse = true
        timelapseFinalizing = false
        timelapseProgress = 0
        timelapseClockLabel = GeoMath.shared.formatTimeAmPm(
            hour: Int32(startHour),
            minute: 0,
            use24Hour: currentState.use24HourTime
        )

        timelapseTask = Task { @MainActor in
            let url = await exportIosTimelapse(
                store: store,
                state: currentState,
                captureController: captureController,
                mode: mode,
                startHour: startHour,
                endHour: endHour,
                showPlaceLabels: usePois,
                onProgress: { p, clock, finalizing in
                    timelapseProgress = p
                    timelapseClockLabel = clock
                    timelapseFinalizing = finalizing
                }
            )
            isExportingTimelapse = false
            timelapseFinalizing = false
            timelapseTask = nil
            if let url {
                exportedTimelapseUrl = IdentifiableShareUrl(url: url)
            }
        }
    }

    var body: some View {
        let state = bridge.state
        let store = bridge.store
        let accent = ViewTheme.accent(for: state.view, dark: isDark)

        ZStack {
            // Full-bleed edge-to-edge native MapLibre surface (Metal GPU)
            BolognaMapView(
                state: state,
                isDark: isDark,
                isDesktopLayout: isDesktopLayout,
                resetNorthToken: resetNorthToken,
                zoomInToken: zoomInToken,
                zoomOutToken: zoomOutToken,
                requestedBearing: requestedBearing,
                requestedBearingToken: requestedBearingToken,
                snapshotRequestToken: snapshotRequestToken,
                snapshotShowPlaceLabels: shareShowPlaceLabels,
                captureController: captureController,
                onSnapshotCaptured: { rawImage in
                    let activeMeta = shareSnapshotMeta ?? store.buildSnapshotMeta()
                    let activeView = state.view
                    DispatchQueue.global(qos: .userInitiated).async {
                        let composed = renderEnhancedSnapshot(base: rawImage, meta: activeMeta, view: activeView)
                        DispatchQueue.main.async {
                            shareSnapshotImage = composed
                            isRenderingSnapshot = false
                        }
                    }
                },
                onBearingChanged: { bearing = $0 },
                onCameraIdle: { lat, lon, zoom, dir, persist in
                    store.updateLiveCamera(lat: lat, lon: lon, zoom: zoom, bearing: dir, persist: persist)
                },
                onUserCameraGesture: { store.onUserCameraGesture() },
                onSelectArea: { store.selectArea(zoneId: $0) },
                onSelectMovement: { from, to in store.selectMovement(fromId: from, toId: to) }
            )
            .ignoresSafeArea()

            // Top bar + right floating control rail + bottom dock
            VStack {
                TopBarView(
                    state: state,
                    isDark: isDark,
                    isDesktopLayout: isDesktopLayout,
                    onOpenGuide: { store.openGuide(tab: .guide) },
                    onOpenSearch: { store.openZoneSearch() },
                    onShare: { openShareSheet() },
                    onOpenSettings: { store.openSettings() },
                    onOpenOpenData: { store.openOpenData() }
                )
                .padding(.top, isDesktopLayout ? 14 : 6)

                HStack {
                    Spacer()
                    LayerControlsView(
                        state: state,
                        isDark: isDark,
                        isDesktopLayout: isDesktopLayout,
                        bearing: bearing,
                        onToggleLayerPicker: { store.toggleLayerPicker() },
                        onCloseLayerPicker: { store.closeLayerPicker() },
                        onSelectMapStyle: { store.setMapStyle(style: $0) },
                        onZoomIn: { zoomInToken += 1 },
                        onZoomOut: { zoomOutToken += 1 },
                        onToggle3d: { store.toggle3d() },
                        onShare: { openShareSheet() },
                        onResetNorth: { resetNorthToken += 1 }
                    )
                }
                .padding(.top, 8)
                .padding(.trailing, isDesktopLayout ? 18 : 12)

                Spacer()

                BottomDockView(
                    state: state,
                    isDark: isDark,
                    isDesktopLayout: isDesktopLayout,
                    onSelectView: { store.setView(view: $0) },
                    onOpenDateTimePicker: { tab in store.openDateTimePicker(initialTab: tab) },
                    onCommitDateTime: { d, h, m in store.setDateTime(date: d, hour: h, minute: m) },
                    onResetLatest: { store.resetToLatestNow() },
                    onTogglePlay: { store.togglePlay() },
                    onToggleChartRange: { store.setChartRange(range: $0) },
                    onRetry: { store.retryLoad() },
                    onOpenWeather: { store.openWeatherModal() }
                )
                .frame(maxWidth: isDesktopLayout ? 620 : .infinity)
                .padding(.bottom, isDesktopLayout ? 12 : 0)
            }

            // Desktop / macOS / iPad: Google Earth-style draggable 3D compass in bottom-right corner
            if isDesktopLayout {
                VStack {
                    Spacer()
                    HStack {
                        Spacer()
                        DesktopCompassView(
                            bearing: bearing,
                            isDark: isDark,
                            accent: accent,
                            onSetBearing: { newBearing in
                                bearing = newBearing
                                requestedBearing = newBearing
                                requestedBearingToken += 1
                            },
                            onResetNorth: { resetNorthToken += 1 }
                        )
                    }
                    .padding(.trailing, 20)
                    .padding(.bottom, 22)
                }
            }

            // Details View: Left floating Liquid Glass card on macOS/iPad desktop; Bottom Sheet on iPhone!
            if state.hasSelection {
                if isDesktopLayout {
                    HStack {
                        VStack {
                            DetailsSheetView(
                                store: store,
                                state: state,
                                isDark: isDark,
                                isDesktopPanel: true,
                                onShare: { openShareSheet() },
                                onClose: { store.clearSelection(restoreCamera: true) }
                            )
                            Spacer()
                        }
                        Spacer()
                    }
                    .padding(.top, 78)
                    .padding(.leading, 18)
                    .padding(.bottom, 16)
                    .transition(.move(edge: .leading).combined(with: .opacity))
                } else {
                    GeometryReader { geo in
                        let halfH = min(geo.size.height * 0.62, 500)
                        let fullH = max(halfH + 120, geo.size.height - geo.safeAreaInsets.top - 12)
                        VStack {
                            Spacer()
                            DetailsSheetView(
                                store: store,
                                state: state,
                                isDark: isDark,
                                isDesktopPanel: false,
                                mobileHalfHeight: halfH,
                                mobileFullHeight: fullH,
                                onShare: { openShareSheet() },
                                onClose: { store.clearSelection(restoreCamera: true) }
                            )
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                    .ignoresSafeArea(edges: .bottom)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }

            // Floating timelapse recording progress pill
            if isExportingTimelapse {
                VStack {
                    TimelapseRecordingHud(
                        label: timelapseFinalizing ? state.strings.shareEncodingTimelapse : state.strings.shareRecordingTimelapse,
                        clockLabel: timelapseClockLabel,
                        cancelLabel: state.strings.shareTimelapseCancel,
                        progress: timelapseProgress,
                        accent: accent,
                        onCancel: {
                            timelapseTask?.cancel()
                            timelapseTask = nil
                        }
                    )
                    .padding(.top, isDesktopLayout ? 18 : 12)
                    .padding(.horizontal, 14)
                    Spacer()
                }
                .transition(.move(edge: .top).combined(with: .opacity))
            }
        }
        .animation(.spring(response: 0.32, dampingFraction: 0.86), value: state.hasSelection)
        .sheet(isPresented: Binding(get: { state.showDateTimePicker }, set: { if !$0 { store.closeDateTimePicker() } })) {
            DateTimePickerSheet(store: store, state: state, isDark: isDark)
                .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: Binding(get: { state.showSettings }, set: { if !$0 { store.closeSettings() } })) {
            SettingsSheet(store: store, state: state, isDark: isDark)
                .presentationDetents([.large])
        }
        .sheet(isPresented: Binding(get: { state.showGuide }, set: { if !$0 { store.closeGuide() } })) {
            GuideAboutSheet(store: store, state: state, isDark: isDark)
                .presentationDetents([.large])
        }
        .sheet(isPresented: Binding(get: { state.showOpenData }, set: { if !$0 { store.closeOpenData() } })) {
            OpenDataSheet(store: store, state: state, isDark: isDark)
                .presentationDetents([.large])
        }
        .sheet(isPresented: Binding(get: { state.showZoneSearch }, set: { if !$0 { store.closeZoneSearch() } })) {
            ZoneSearchSheet(store: store, state: state, isDark: isDark)
                .presentationDetents([.large])
        }
        .sheet(isPresented: Binding(get: { state.showWeatherModal }, set: { if !$0 { store.closeWeatherModal() } })) {
            WeatherModalSheet(store: store, state: state, isDark: isDark, isDesktopLayout: isDesktopLayout)
        }
        .sheet(isPresented: Binding(
            get: { state.showShareModal },
            set: {
                if !$0 {
                    store.closeShareModal()
                    shareSnapshotImage = nil
                    isRenderingSnapshot = false
                }
            }
        )) {
            ShareModalSheet(
                state: state,
                meta: shareSnapshotMeta ?? store.buildSnapshotMeta(),
                snapshotImage: shareSnapshotImage,
                isRendering: isRenderingSnapshot,
                showPlaceLabels: shareShowPlaceLabels,
                onTogglePlaceLabels: { next in
                    shareShowPlaceLabels = next
                    isRenderingSnapshot = true
                    snapshotRequestToken += 1
                },
                onStartTimelapse: { mode, startH, endH in
                    startTimelapseExport(mode: mode, startHour: startH, endHour: endH)
                },
                isDark: isDark,
                isDesktopLayout: isDesktopLayout,
                onDismiss: {
                    store.closeShareModal()
                    shareSnapshotImage = nil
                    isRenderingSnapshot = false
                }
            )
        }
        .sheet(isPresented: Binding(get: { state.showLegal }, set: { if !$0 { store.closeLegal() } })) {
            LegalSheet(store: store, state: state, isDark: isDark)
                .presentationDetents([.large])
        }
        .sheet(item: $exportedTimelapseUrl) { item in
            ActivityShareSheet(items: [item.url])
                .ignoresSafeArea()
        }
    }
}
