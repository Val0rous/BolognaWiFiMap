import SwiftUI
import BolognaShared

/// Details panel / bottom sheet with swipe-down-to-dismiss on mobile (when scrolled to top)
/// and exact Web chart styles (`MetricChart.vue` & `YearlyChart.vue`): dashed gridlines, smooth
/// quadratic curves with vertical gradient fills, active dots directly ON each line, x-axis ticks,
/// and per-minute scrubbing.
struct DetailsSheetView: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool
    let isDesktopPanel: Bool
    var mobileHalfHeight: CGFloat = 480
    var mobileFullHeight: CGFloat = 760
    let onShare: () -> Void
    let onClose: () -> Void

    @State private var isExpanded: Bool = false
    @State private var liveDragDelta: CGFloat = 0 // < 0 dragging UP, > 0 dragging DOWN
    @State private var scrollAtTop: Bool = true

    private var currentMobileHeight: CGFloat {
        let base = isExpanded ? mobileFullHeight : mobileHalfHeight
        let raw = base - liveDragDelta
        return min(mobileFullHeight, max(mobileHalfHeight, raw))
    }

    private var currentDismissOffset: CGFloat {
        let base = isExpanded ? mobileFullHeight : mobileHalfHeight
        let raw = base - liveDragDelta
        return raw < mobileHalfHeight ? (mobileHalfHeight - raw) : 0
    }

    private var primaryText: Color {
        isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820)
    }

    private var secondaryText: Color {
        isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656)
    }

    private var cardBg: Color {
        isDark ? Color.white.opacity(0.095) : Color.black.opacity(0.055)
    }

    private var cardBorder: Color {
        isDark ? Color.white.opacity(0.16) : Color.black.opacity(0.12)
    }

    private var sheetBacking: Color {
        isDark ? Color(hex: 0x0E121A, alpha: 0.78) : Color(hex: 0xFFFFFF, alpha: 0.84)
    }

    var body: some View {
        let s = state.strings
        let fromArea = state.selectedFromArea
        let toArea = state.selectedToArea
        let area = state.selectedArea

        VStack(spacing: 0) {
            if !isDesktopPanel {
                // Draggable top grab handle (swipe UP expands to FULL, swipe DOWN collapses to HALF or dismisses; tap toggles)
                HStack {
                    Spacer()
                    Capsule()
                        .fill(Color.secondary.opacity(0.35))
                        .frame(width: 38, height: 4)
                    Spacer()
                }
                .padding(.top, 10)
                .padding(.bottom, 8)
                .contentShape(Rectangle())
                .onTapGesture {
                    withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                        isExpanded.toggle()
                    }
                }
                .gesture(sheetDetentDragGesture)
            } else {
                Spacer().frame(height: 14)
            }

            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    // Invisible top sentinel to detect when inner scroll is at y == 0
                    GeometryReader { geo in
                        Color.clear.preference(
                            key: SheetTopOffsetKey.self,
                            value: geo.frame(in: .named("detailsScroll")).minY
                        )
                    }
                    .frame(height: 0)

                    // Header: Area name or 2-line stacked FROM / TO
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 4) {
                            if let fromArea, let toArea {
                                HStack(spacing: 8) {
                                    badgePill(s.fromBadge, color: ViewTheme.fromBadge)
                                    Text(fromArea.zoneName)
                                        .font(.system(size: 15, weight: .bold))
                                        .foregroundStyle(primaryText)
                                        .lineLimit(1)
                                }
                                Image(systemName: "arrow.down")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundStyle(ViewTheme.accent(for: .movements, dark: isDark))
                                    .frame(width: 44, height: 12)
                                HStack(spacing: 8) {
                                    badgePill(s.toBadge, color: ViewTheme.toBadge)
                                    Text(toArea.zoneName)
                                        .font(.system(size: 15, weight: .bold))
                                        .foregroundStyle(primaryText)
                                        .lineLimit(1)
                                }
                            } else if let area {
                                Text(area.zoneName)
                                    .font(.system(size: 18, weight: .bold))
                                    .foregroundStyle(primaryText)
                                    .lineLimit(2)
                            }
                        }

                        Spacer()

                        if fromArea != nil && toArea != nil && state.hasReverseMovement {
                            Button { store.swapSelectedMovement() } label: {
                                Image(systemName: "arrow.left.arrow.right")
                                    .font(.system(size: 14, weight: .semibold))
                                    .frame(width: 34, height: 34)
                                    .background(.thinMaterial, in: Circle())
                                    .overlay(Circle().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }

                        Button(action: onShare) {
                            Image(systemName: "square.and.arrow.up")
                                .font(.system(size: 13.5, weight: .semibold))
                                .foregroundStyle(.primary)
                                .frame(width: 34, height: 34)
                                .background(.thinMaterial, in: Circle())
                                .overlay(Circle().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(s.shareDetailsTooltip)

                        Button(action: onClose) {
                            Image(systemName: "xmark")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(.primary)
                                .frame(width: 34, height: 34)
                                .background(.thinMaterial, in: Circle())
                                .overlay(Circle().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }

                    // Date/time on left, compact single-line Weather & AQI chip flush to right edge
                    HStack(alignment: .center, spacing: 8) {
                        Text("\(s.formatDisplayDate(isoDate: state.date)) · \(GeoMath.shared.formatTime(hour: state.hour, minute: state.minute, use24Hour: state.use24HourTime))")
                            .font(.system(size: 12.5, weight: .medium))
                            .foregroundStyle(secondaryText)
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                        Spacer(minLength: 4)
                        if let weather = state.activeWeather {
                            WeatherBadgeView(
                                weather: weather,
                                isDark: isDark,
                                compact: true,
                                onTap: { store.openWeatherModal() }
                            )
                        }
                    }

                    // Mode switcher pills (Crowding & Attendance disabled when inspecting a movement arc)
                    let isArc = fromArea != nil && toArea != nil
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach([ViewType.crowding, .attendance, .movements, .medians], id: \.name) { v in
                                let disabled = isArc && (v == .crowding || v == .attendance)
                                let active = !disabled && (state.view == v || (state.view == .areas && v == .crowding && fromArea == nil))
                                let vAccent = ViewTheme.accent(for: v, dark: isDark)
                                Button {
                                    if !disabled {
                                        store.setView(view: v)
                                    }
                                } label: {
                                    Text(s.viewName(view: v))
                                        .font(.system(size: 11.5, weight: active ? .bold : .semibold))
                                        .foregroundStyle(active ? .white : secondaryText)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 6)
                                        .background(active ? AnyShapeStyle(vAccent) : AnyShapeStyle(cardBg), in: Capsule())
                                        .overlay(Capsule().strokeBorder(active ? vAccent : cardBorder, lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                                .disabled(disabled)
                                .opacity(disabled ? 0.36 : 1.0)
                            }
                        }
                    }

                    if fromArea != nil && toArea != nil {
                        movementBody
                    } else if let area {
                        areaBody(areaId: area.zoneId)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 18)
            }
            .coordinateSpace(name: "detailsScroll")
            .scrollDisabled(!isDesktopPanel && !isExpanded)
            .onPreferenceChange(SheetTopOffsetKey.self) { minY in
                scrollAtTop = minY >= -2
            }
            .simultaneousGesture(
                (!isDesktopPanel && (!isExpanded || scrollAtTop)) ? sheetDetentDragGesture : nil
            )
        }
        .frame(
            maxWidth: isDesktopPanel ? 396 : .infinity,
            minHeight: isDesktopPanel ? nil : currentMobileHeight,
            maxHeight: isDesktopPanel ? 580 : currentMobileHeight
        )
        .background {
            let shape = isDesktopPanel
                ? AnyShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
                : AnyShape(UnevenRoundedRectangle(topLeadingRadius: 28, topTrailingRadius: 28))
            ZStack {
                shape.fill(.regularMaterial)
                shape.fill(sheetBacking)
            }
        }
        .overlay(
            isDesktopPanel
                ? AnyView(
                    RoundedRectangle(cornerRadius: 28, style: .continuous)
                        .strokeBorder(.white.opacity(isDark ? 0.14 : 0.45), lineWidth: 1)
                )
                : AnyView(
                    UnevenRoundedRectangle(topLeadingRadius: 28, topTrailingRadius: 28)
                        .strokeBorder(.white.opacity(isDark ? 0.14 : 0.45), lineWidth: 1)
                )
        )
        .shadow(color: .black.opacity(isDark ? 0.45 : 0.18), radius: 22, y: isDesktopPanel ? 8 : -6)
        .offset(y: isDesktopPanel ? 0 : currentDismissOffset)
    }

    private var sheetDetentDragGesture: some Gesture {
        DragGesture(minimumDistance: 12)
            .onChanged { val in
                guard !isDesktopPanel else { return }
                let dy = val.translation.height
                let dx = val.translation.width
                guard abs(dy) > abs(dx) else { return }
                if isExpanded && dy < 0 {
                    // Already at FULL: let ScrollView handle upward scrolling
                    return
                }
                liveDragDelta = dy
            }
            .onEnded { val in
                guard !isDesktopPanel else { return }
                let dy = liveDragDelta
                let predictedDy = val.predictedEndTranslation.height
                let dismissOff = currentDismissOffset

                if !isExpanded {
                    if dismissOff > 92 || predictedDy > 200 {
                        liveDragDelta = 0
                        onClose()
                        return
                    }
                    withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                        if dy < -56 || predictedDy < -140 {
                            isExpanded = true
                        }
                        liveDragDelta = 0
                    }
                } else {
                    if dismissOff > 96 {
                        liveDragDelta = 0
                        isExpanded = false
                        onClose()
                        return
                    }
                    withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                        if dy > 56 || predictedDy > 140 {
                            isExpanded = false
                        }
                        liveDragDelta = 0
                    }
                }
            }
    }

    @ViewBuilder
    private func areaBody(areaId: String) -> some View {
        let s = state.strings
        let isPassengerFlowMode = state.view == .movements
        let isTravelTimeMode = state.view == .medians
        let outflowAccent = Color(hex: isDark ? 0x9FA8DA : 0x3F51B5)
        let outgoingTimeAccent = Color(hex: isDark ? 0xCE93D8 : 0x9C27B0)

        let crowdSeries = (state.crowdingByDate[state.date]?[areaId] as? [KotlinDouble])?.map { $0.doubleValue }
        let attSeries = (state.attendanceByDate[state.date]?[areaId] as? [KotlinDouble])?.map { $0.doubleValue }

        let crowdNow = GeoMath.shared.sampleHourlyValue(
            series: state.crowdingByDate[state.date]?[areaId],
            hour: state.hour, minute: state.minute, interpolated: state.interpolated,
            nextDayHour0: nil, treatZeroAsMissing: false
        )
        let attNow = GeoMath.shared.sampleHourlyValue(
            series: state.attendanceByDate[state.date]?[areaId],
            hour: state.hour, minute: state.minute, interpolated: state.interpolated,
            nextDayHour0: nil, treatZeroAsMissing: false
        )
        let netFlow = store.zoneNetFlow(zoneId: areaId)
        let hourlyFlowPair = store.zoneHourlyFlow(zoneId: areaId)
        let hourlyIn = (hourlyFlowPair.first as? [KotlinDouble])?.map { $0.doubleValue } ?? Array(repeating: 0, count: 24)
        let hourlyOut = (hourlyFlowPair.second as? [KotlinDouble])?.map { $0.doubleValue } ?? Array(repeating: 0, count: 24)

        let travelTimeNow = store.zoneTravelTime(zoneId: areaId)
        let hourlyMedPair = store.zoneHourlyTravelTime(zoneId: areaId)
        let hourlyInMed = (hourlyMedPair.first as? [KotlinDouble])?.map { $0.doubleValue } ?? Array(repeating: 0, count: 24)
        let hourlyOutMed = (hourlyMedPair.second as? [KotlinDouble])?.map { $0.doubleValue } ?? Array(repeating: 0, count: 24)

        HStack(spacing: 8) {
            if isPassengerFlowMode {
                let inTotal = Int(round(hourlyIn.reduce(0, +)))
                let inPeak = Int(round(hourlyIn.max() ?? 0))
                let outTotal = Int(round(hourlyOut.reduce(0, +)))
                let outPeak = Int(round(hourlyOut.max() ?? 0))
                metricCard(
                    title: s.inflow,
                    value: "\(Int(round(netFlow.inflow)))",
                    subtitle: "\(s.dailyTotal) \(inTotal) · \(s.peak) \(inPeak)",
                    accent: ViewTheme.accent(for: .movements, dark: isDark)
                )
                metricCard(
                    title: s.outflow,
                    value: "\(Int(round(netFlow.outflow)))",
                    subtitle: "\(s.dailyTotal) \(outTotal) · \(s.peak) \(outPeak)",
                    accent: outflowAccent
                )
            } else if isTravelTimeMode {
                let inPos = hourlyInMed.filter { $0 > 0 }
                let inAvg = inPos.isEmpty ? 0 : inPos.reduce(0, +) / Double(inPos.count)
                let inPeak = hourlyInMed.max() ?? 0
                let outPos = hourlyOutMed.filter { $0 > 0 }
                let outAvg = outPos.isEmpty ? 0 : outPos.reduce(0, +) / Double(outPos.count)
                let outPeak = hourlyOutMed.max() ?? 0
                metricCard(
                    title: s.incomingTime,
                    value: travelTimeNow.avgIncomingSec > 0
                        ? GeoMath.shared.formatDurationSeconds(seconds: travelTimeNow.avgIncomingSec)
                        : s.noData,
                    subtitle: "\(s.average) \(inAvg > 0 ? GeoMath.shared.formatDurationSeconds(seconds: inAvg) : s.noData) · \(s.peak) \(inPeak > 0 ? GeoMath.shared.formatDurationSeconds(seconds: inPeak) : s.noData)",
                    accent: ViewTheme.accent(for: .medians, dark: isDark)
                )
                metricCard(
                    title: s.outgoingTime,
                    value: travelTimeNow.avgOutgoingSec > 0
                        ? GeoMath.shared.formatDurationSeconds(seconds: travelTimeNow.avgOutgoingSec)
                        : s.noData,
                    subtitle: "\(s.average) \(outAvg > 0 ? GeoMath.shared.formatDurationSeconds(seconds: outAvg) : s.noData) · \(s.peak) \(outPeak > 0 ? GeoMath.shared.formatDurationSeconds(seconds: outPeak) : s.noData)",
                    accent: outgoingTimeAccent
                )
            } else {
                let cPeak = Int(round(crowdSeries?.max() ?? 0))
                let cPos = (crowdSeries ?? []).filter { $0 > 0 }
                let cAvg = cPos.isEmpty ? 0 : Int(round(cPos.reduce(0, +) / Double(cPos.count)))
                let aPeak = Int(round(attSeries?.max() ?? 0))
                let aPos = (attSeries ?? []).filter { $0 > 0 }
                let aAvg = aPos.isEmpty ? 0 : Int(round(aPos.reduce(0, +) / Double(aPos.count)))
                metricCard(
                    title: s.crowding,
                    value: (crowdNow.isFinite && crowdNow > 0) ? "\(Int(round(crowdNow)))" : s.noData,
                    subtitle: "\(s.peak) \(cPeak) · \(s.average) \(cAvg)",
                    accent: ViewTheme.accent(for: .crowding, dark: isDark)
                )
                metricCard(
                    title: s.attendance,
                    value: (attNow.isFinite && attNow > 0) ? "\(Int(round(attNow)))" : s.noData,
                    subtitle: "\(s.peak) \(aPeak) · \(s.average) \(aAvg)",
                    accent: ViewTheme.accent(for: .attendance, dark: isDark)
                )
            }
        }

        if isTravelTimeMode {
            let avgTripText = travelTimeNow.avgOverallSec > 0
                ? GeoMath.shared.formatDurationSeconds(seconds: travelTimeNow.avgOverallSec)
                : s.noData
            let speedLabel: String = {
                let spd = travelTimeNow.avgSpeedKmh
                guard spd.isFinite && spd > 0 else { return s.noData }
                if spd < 10.0 {
                    let tenths = Int(round(spd * 10.0))
                    return "\(tenths / 10).\(tenths % 10) km/h"
                }
                return "\(Int(round(spd))) km/h"
            }()

            HStack(spacing: 8) {
                Text("\(s.avgTrip): \(avgTripText)")
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundStyle(primaryText)
                    .lineLimit(1)
                Spacer()
                HStack(spacing: 8) {
                    Text(s.avgSpeed)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(secondaryText)
                    Text(speedLabel)
                        .font(.system(size: 11.5, weight: .bold))
                        .monospacedDigit()
                        .foregroundStyle(ViewTheme.onContainer(for: .medians, dark: isDark))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(ViewTheme.container(for: .medians, dark: isDark), in: Capsule())
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(cardBg, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(cardBorder, lineWidth: 1))
        } else {
            // Net flow strip — shown on Presence & Passengers Area details
            let inInt = Int(round(netFlow.inflow))
            let outInt = Int(round(netFlow.outflow))
            let netInt = Int(round(netFlow.net))
            let hasFlow = netFlow.total > 0
            let isFilling = hasFlow && netInt > 0
            let isEmptying = hasFlow && netInt < 0
            let flowBadgeText: String = {
                if !hasFlow { return "0 · \(s.noData)" }
                if netInt > 0 { return "+\(netInt) · \(s.filling)" }
                if netInt < 0 { return "\(netInt) · \(s.emptying)" }
                return "0 · \(s.balanced)"
            }()
            let flowBadgeBg: Color = isFilling
                ? ViewTheme.container(for: .movements, dark: isDark)
                : (isDark ? Color.white.opacity(0.12) : Color.black.opacity(0.08))
            let flowBadgeFg: Color = isFilling
                ? ViewTheme.onContainer(for: .movements, dark: isDark)
                : (isEmptying ? primaryText : secondaryText)

            HStack(spacing: 8) {
                Text(s.netFlow)
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundStyle(primaryText)
                    .lineLimit(1)
                Spacer()
                HStack(spacing: 8) {
                    Text("\(s.inflow) \(inInt)")
                        .font(.system(size: 12, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(secondaryText)
                    Text("\(s.outflow) \(outInt)")
                        .font(.system(size: 12, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(secondaryText)
                    Text(flowBadgeText)
                        .font(.system(size: 11.5, weight: .bold))
                        .monospacedDigit()
                        .foregroundStyle(flowBadgeFg)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(flowBadgeBg, in: Capsule())
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(cardBg, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(cardBorder, lineWidth: 1))
        }

        let yearlyZone = state.currentYearlyPayload?.zones[areaId]
        let yearlyMedPair = isTravelTimeMode ? store.zoneYearlyTravelTime(zoneId: areaId) : nil
        let yearInMed = (yearlyMedPair?.first as? [KotlinDouble])?.map { $0.doubleValue } ?? []
        let yearOutMed = (yearlyMedPair?.second as? [KotlinDouble])?.map { $0.doubleValue } ?? []

        let dayPrimary = isTravelTimeMode ? hourlyInMed : (isPassengerFlowMode ? hourlyIn : (crowdSeries ?? Array(repeating: 0, count: 24)))
        let daySecondary = isTravelTimeMode ? hourlyOutMed : (isPassengerFlowMode ? hourlyOut : (attSeries ?? Array(repeating: 0, count: 24)))
        let yearPrimary: [Double] = isTravelTimeMode
            ? yearInMed
            : (isPassengerFlowMode ? (yearlyZone?.inflow.map { $0.doubleValue } ?? []) : (yearlyZone?.c.map { $0.doubleValue } ?? []))
        let yearSecondary: [Double] = isTravelTimeMode
            ? yearOutMed
            : (isPassengerFlowMode ? (yearlyZone?.out.map { $0.doubleValue } ?? []) : (yearlyZone?.a.map { $0.doubleValue } ?? []))

        dualChartSection(
            primaryLabel: isTravelTimeMode ? s.incomingTime : (isPassengerFlowMode ? s.inflow : s.crowding),
            secondaryLabel: isTravelTimeMode ? s.outgoingTime : (isPassengerFlowMode ? s.outflow : s.attendance),
            primaryColor: isTravelTimeMode ? ViewTheme.accent(for: .medians, dark: isDark) : (isPassengerFlowMode ? ViewTheme.accent(for: .movements, dark: isDark) : ViewTheme.accent(for: .crowding, dark: isDark)),
            secondaryColor: isTravelTimeMode ? outgoingTimeAccent : (isPassengerFlowMode ? outflowAccent : ViewTheme.accent(for: .attendance, dark: isDark)),
            primaryAsBarsInDay: false,
            independentScales: false,
            primaryFormatAsDuration: isTravelTimeMode,
            secondaryFormatAsDuration: isTravelTimeMode,
            dayTitle: isTravelTimeMode ? s.hourlyTravelTime : (isPassengerFlowMode ? s.hourlyFlow : nil),
            yearTitle: isTravelTimeMode ? s.yearlyTravelTime : (isPassengerFlowMode ? s.yearlyFlow : nil),
            dayPrimary: dayPrimary,
            daySecondary: daySecondary,
            yearPrimary: yearPrimary,
            yearSecondary: yearSecondary
        )

        let connections = store.topConnectionsForZone(zoneId: areaId, limit: 8)
        Text("\(s.topConnectionsAt) \(GeoMath.shared.formatTime(hour: state.hour, minute: state.minute, use24Hour: state.use24HourTime))")
            .font(.system(size: 12.5, weight: .bold))
            .foregroundStyle(secondaryText)

        if connections.isEmpty {
            Text(s.noConnections).font(.system(size: 12.5, weight: .medium)).foregroundStyle(secondaryText)
        } else {
            VStack(spacing: 6) {
                ForEach(connections, id: \.zoneName) { conn in
                    Button {
                        store.selectMovement(fromId: conn.fromId, toId: conn.toId)
                    } label: {
                        HStack {
                            Text(conn.isOutgoing ? "→" : "←")
                                .fontWeight(.bold)
                                .foregroundStyle(conn.isOutgoing ? ViewTheme.toBadge : ViewTheme.fromBadge)
                            Text(conn.zoneName)
                                .font(.system(size: 13.5, weight: .semibold))
                                .foregroundStyle(primaryText)
                                .lineLimit(1)
                            Spacer()
                            let connText: String = {
                                if isTravelTimeMode {
                                    let dur = conn.medianSeconds > 0 ? GeoMath.shared.formatDurationSeconds(seconds: Double(conn.medianSeconds)) : ""
                                    if !dur.isEmpty && conn.passengers > 0 { return "\(dur) · \(conn.passengers)" }
                                    return !dur.isEmpty ? dur : "\(conn.passengers)"
                                }
                                return conn.medianSeconds > 0
                                    ? "\(conn.passengers) · \(GeoMath.shared.formatDurationSeconds(seconds: Double(conn.medianSeconds)))"
                                    : "\(conn.passengers)"
                            }()
                            Text(connText)
                                .font(.system(size: 12.5, weight: .bold))
                                .foregroundStyle(ViewTheme.accent(for: isTravelTimeMode ? .medians : .movements, dark: isDark))
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .background(cardBg, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(cardBorder, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    @ViewBuilder
    private var movementBody: some View {
        let s = state.strings
        if let mov = state.selectedMovement {
            let passSeriesRaw = state.movementsByDate[state.date]?[mov.fromId]?[mov.toId]
            let medSeriesRaw = state.mediansByDate[state.date]?[mov.fromId]?[mov.toId]
            let passSeries = passSeriesRaw?.map { $0.doubleValue } ?? Array(repeating: 0, count: 24)
            let medSeries = medSeriesRaw?.map { $0.doubleValue } ?? Array(repeating: 0, count: 24)

            let passNow = GeoMath.shared.sampleHourlyValue(
                series: passSeriesRaw, hour: state.hour, minute: state.minute,
                interpolated: state.interpolated, nextDayHour0: nil, treatZeroAsMissing: false
            )
            let medNow = GeoMath.shared.sampleHourlyMedian(
                series: medSeriesRaw, hour: state.hour, minute: state.minute,
                interpolated: state.interpolated, nextDayHour0: nil
            )

            HStack(spacing: 8) {
                metricCard(
                    title: s.passengers,
                    value: (passNow.isFinite && passNow > 0) ? "\(Int(round(passNow)))" : s.noData,
                    subtitle: "\(s.dailyTotal) \(Int(round(passSeries.reduce(0, +)))) · \(s.peak) \(Int(round(passSeries.max() ?? 0)))",
                    accent: ViewTheme.accent(for: .movements, dark: isDark)
                )
                let posMeds = medSeries.filter { $0 > 0 }
                let avgMed = posMeds.isEmpty ? 0 : posMeds.reduce(0, +) / Double(posMeds.count)
                metricCard(
                    title: s.medianTime,
                    value: (medNow.isFinite && medNow > 0) ? GeoMath.shared.formatDurationSeconds(seconds: medNow) : s.noData,
                    subtitle: avgMed > 0 ? "\(s.average) \(GeoMath.shared.formatDurationSeconds(seconds: avgMed))" : s.noData,
                    accent: ViewTheme.accent(for: .medians, dark: isDark)
                )
            }

            if let dist = store.selectedMovementDistance() {
                let speedLabel: String = {
                    if medNow.isFinite && medNow > 0,
                       let spd = GeoMath.shared.formatSpeedKmh(distanceMeters: dist.meters, seconds: medNow) {
                        return spd
                    }
                    return s.noData
                }()
                HStack(spacing: 8) {
                    Text("\(dist.isStreet ? s.streetDistance : s.directDistance): \(GeoMath.shared.formatDistanceMeters(meters: dist.meters))")
                        .font(.system(size: 12.5, weight: .bold))
                        .foregroundStyle(primaryText)
                        .lineLimit(1)
                    Spacer()
                    HStack(spacing: 8) {
                        Text(s.avgSpeed)
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(secondaryText)
                        Text(speedLabel)
                            .font(.system(size: 11.5, weight: .bold))
                            .monospacedDigit()
                            .foregroundStyle(ViewTheme.onContainer(for: .movements, dark: isDark))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(ViewTheme.container(for: .movements, dark: isDark), in: Capsule())
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(cardBg, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(cardBorder, lineWidth: 1))
            }

            let pair = state.currentYearlyPayload?.pairs?["\(mov.fromId)|\(mov.toId)"]
            dualChartSection(
                primaryLabel: s.passengers,
                secondaryLabel: s.medianTime,
                primaryColor: ViewTheme.accent(for: .movements, dark: isDark),
                secondaryColor: ViewTheme.accent(for: .medians, dark: isDark),
                primaryAsBarsInDay: false,
                independentScales: true,
                secondaryFormatAsDuration: true,
                dayPrimary: passSeries,
                daySecondary: medSeries,
                yearPrimary: pair?.p.map { $0.doubleValue } ?? [],
                yearSecondary: pair?.m.map { $0.doubleValue } ?? []
            )
        }
    }

    @ViewBuilder
    private func dualChartSection(
        primaryLabel: String,
        secondaryLabel: String,
        primaryColor: Color,
        secondaryColor: Color,
        primaryAsBarsInDay: Bool,
        independentScales: Bool,
        primaryFormatAsDuration: Bool = false,
        secondaryFormatAsDuration: Bool = false,
        dayTitle: String? = nil,
        yearTitle: String? = nil,
        dayPrimary: [Double],
        daySecondary: [Double],
        yearPrimary: [Double],
        yearSecondary: [Double]
    ) -> some View {
        let s = state.strings
        let isYear = state.chartRange == .year
        let primary = isYear ? yearPrimary : dayPrimary
        let secondary = isYear ? yearSecondary : daySecondary
        let weekdayBaseline = isYear ? nil : state.activeWeekdayBaseline()
        let baselineValues: [Double] = weekdayBaseline?.values.map { $0.doubleValue } ?? []
        let baselineMax = max(baselineValues.max() ?? 0, weekdayBaseline?.scaleFloor ?? 0)
        let dates = state.currentYearlyPayload?.dates ?? []
        let year = Int(state.currentYear)
        let yearStartMs = Double(GeoMath.shared.dateHourToEpochMs(dateStr: "\(year)-01-01", hour: 0, minute: 0))
        let yearEndMs = Double(GeoMath.shared.dateHourToEpochMs(dateStr: "\(year)-12-31", hour: 0, minute: 0))
        let yearSpanMs = max(1.0, yearEndMs - yearStartMs)

        let activeYearIdx: Int = {
            guard !dates.isEmpty else { return -1 }
            if let exact = dates.firstIndex(of: state.date) { return exact }
            let targetMs = Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.date, hour: 0, minute: 0))
            return dates.indices.min(by: {
                abs(Double(GeoMath.shared.dateHourToEpochMs(dateStr: dates[$0], hour: 0, minute: 0)) - targetMs) <
                abs(Double(GeoMath.shared.dateHourToEpochMs(dateStr: dates[$1], hour: 0, minute: 0)) - targetMs)
            }) ?? 0
        }()

        VStack(alignment: .leading, spacing: 8) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(isYear ? (yearTitle ?? s.yearlyProfile) : (dayTitle ?? s.hourlyProfile))
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundStyle(primaryText)
                    Text(isYear ? s.tapDateHint : s.tapHourHint)
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundStyle(secondaryText)
                }
                Spacer()
                HStack(spacing: 2) {
                    ForEach([ChartRange.day, .year], id: \.name) { range in
                        let active = state.chartRange == range
                        Button {
                            store.setChartRange(range: range)
                        } label: {
                            Text(range == .day ? s.chartDay : s.chartYear)
                                .font(.system(size: 11.5, weight: active ? .bold : .semibold))
                                .foregroundStyle(active ? .white : secondaryText)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 5)
                                .background(active ? primaryColor : .clear, in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(3)
                .background(cardBg, in: Capsule())
                .overlay(Capsule().strokeBorder(cardBorder, lineWidth: 1))
            }

            if isYear {
                // Compact Yearly slot switch: `Daily max` | active discrete hour `HH:00`
                // Tapping the hour pill selects fixed-hour mode first; tapping it again opens the hour-only TimePicker.
                HStack(spacing: 4) {
                    let isMaxActive = state.yearlySlotMode == .max
                    Button {
                        store.setYearlySlotMode(mode: .max)
                    } label: {
                        Text(s.yearlyMax)
                            .font(.system(size: 11.5, weight: isMaxActive ? .bold : .semibold))
                            .foregroundStyle(isMaxActive ? .white : secondaryText)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 4)
                            .background(isMaxActive ? primaryColor : .clear, in: Capsule())
                    }
                    .buttonStyle(.plain)

                    let isHourActive = state.yearlySlotMode == .hour
                    Button {
                        if isHourActive {
                            store.openHourOnlyPicker()
                        } else {
                            store.setYearlySlotMode(mode: .hour)
                        }
                    } label: {
                        Text(GeoMath.shared.formatHourClock(hour: state.hour, use24Hour: state.use24HourTime))
                            .font(.system(size: 11.5, weight: isHourActive ? .bold : .semibold))
                            .monospacedDigit()
                            .foregroundStyle(isHourActive ? .white : secondaryText)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 4)
                            .background(isHourActive ? primaryColor : .clear, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
                .padding(3)
                .background(cardBg, in: Capsule())
                .overlay(Capsule().strokeBorder(cardBorder, lineWidth: 1))
            }

            if isYear && state.isLoadingYearly {
                ProgressView().progressViewStyle(.linear).tint(primaryColor)
            }

            GeometryReader { geo in
                let padL: CGFloat = 32
                let padR: CGFloat = independentScales ? 32 : 12
                let padT: CGFloat = 14
                let padB: CGFloat = 24
                let plotW = max(1, geo.size.width - padL - padR)
                let sharedMax = max(primary.max() ?? 0, secondary.max() ?? 0, baselineMax, 1)
                let maxP = independentScales
                    ? max(primary.max() ?? 0, (weekdayBaseline != nil && !(weekdayBaseline?.scaleWithSecondary ?? false)) ? baselineMax : 0, 1)
                    : sharedMax
                let maxS = independentScales
                    ? max(secondary.max() ?? 0, (weekdayBaseline?.scaleWithSecondary ?? false) ? baselineMax : 0, 1)
                    : sharedMax

                Canvas { ctx, size in
                    let pW = max(1, size.width - padL - padR)
                    let pH = max(1, size.height - padT - padB)

                    // 1. Subtle dashed horizontal gridlines (0%, 50%, 100%)
                    for frac in [0.0, 0.5, 1.0] {
                        let y = padT + pH * CGFloat(frac)
                        var g = Path()
                        g.move(to: CGPoint(x: padL, y: y))
                        g.addLine(to: CGPoint(x: padL + pW, y: y))
                        ctx.stroke(g, with: .color(Color.primary.opacity(0.14)), style: StrokeStyle(lineWidth: 0.8, dash: [2, 3]))
                    }

                    // 1b. Compact vertical Y-axis ticks (top + mid only, omitting 0)
                    let hasPrimary = primary.contains(where: { $0 > 0 }) || secondary.contains(where: { $0 > 0 }) || baselineMax > 0
                    if hasPrimary {
                        let topLbl = GeoMath.shared.formatChartAxisValue(value: maxP, isDuration: primaryFormatAsDuration)
                        let midLbl = GeoMath.shared.formatChartAxisValue(value: maxP / 2.0, isDuration: primaryFormatAsDuration)
                        if !topLbl.isEmpty {
                            ctx.draw(
                                Text(topLbl).font(.system(size: 8.5, weight: .semibold)).foregroundStyle(secondaryText.opacity(0.8)),
                                at: CGPoint(x: padL - 5, y: padT),
                                anchor: .trailing
                            )
                        }
                        if !midLbl.isEmpty && midLbl != topLbl {
                            ctx.draw(
                                Text(midLbl).font(.system(size: 8.5, weight: .semibold)).foregroundStyle(secondaryText.opacity(0.8)),
                                at: CGPoint(x: padL - 5, y: padT + pH * 0.5),
                                anchor: .trailing
                            )
                        }
                    }
                    if independentScales && (secondary.contains(where: { $0 > 0 }) || ((weekdayBaseline?.scaleWithSecondary ?? false) && baselineMax > 0)) {
                        let topLbl = GeoMath.shared.formatChartAxisValue(value: maxS, isDuration: secondaryFormatAsDuration)
                        let midLbl = GeoMath.shared.formatChartAxisValue(value: maxS / 2.0, isDuration: secondaryFormatAsDuration)
                        if !topLbl.isEmpty {
                            ctx.draw(
                                Text(topLbl).font(.system(size: 8.5, weight: .semibold)).foregroundStyle(secondaryText.opacity(0.8)),
                                at: CGPoint(x: padL + pW + 5, y: padT),
                                anchor: .leading
                            )
                        }
                        if !midLbl.isEmpty && midLbl != topLbl {
                            ctx.draw(
                                Text(midLbl).font(.system(size: 8.5, weight: .semibold)).foregroundStyle(secondaryText.opacity(0.8)),
                                at: CGPoint(x: padL + pW + 5, y: padT + pH * 0.5),
                                anchor: .leading
                            )
                        }
                    }

                    func yFor(_ val: Double, maxVal: Double) -> CGFloat {
                        padT + pH - CGFloat(max(0, val) / maxVal) * pH
                    }

                    func drawSmooth(_ pts: [CGPoint], color: Color, fillTop: Double, width: CGFloat) {
                        guard pts.count >= 2 else { return }
                        var line = Path()
                        line.move(to: pts[0])
                        for i in 0..<(pts.count - 1) {
                            let c = pts[i], n = pts[i + 1]
                            line.addQuadCurve(to: CGPoint(x: (c.x + n.x) / 2, y: (c.y + n.y) / 2), control: c)
                        }
                        line.addLine(to: pts.last!)
                        var area = line
                        area.addLine(to: CGPoint(x: pts.last!.x, y: padT + pH))
                        area.addLine(to: CGPoint(x: pts[0].x, y: padT + pH))
                        area.closeSubpath()

                        ctx.fill(
                            area,
                            with: .linearGradient(
                                Gradient(colors: [color.opacity(fillTop), color.opacity(0.02)]),
                                startPoint: CGPoint(x: 0, y: padT),
                                endPoint: CGPoint(x: 0, y: padT + pH)
                            )
                        )
                        ctx.stroke(line, with: .color(color), style: StrokeStyle(lineWidth: width, lineCap: .round, lineJoin: .round))
                    }

                    func drawDot(x: CGFloat, y: CGFloat, color: Color) {
                        let outer = CGRect(x: x - 6, y: y - 6, width: 12, height: 12)
                        let inner = CGRect(x: x - 4.2, y: y - 4.2, width: 8.4, height: 8.4)
                        ctx.fill(Path(ellipseIn: outer), with: .color(isDark ? Color(hex: 0x0C0E13) : .white))
                        ctx.fill(Path(ellipseIn: inner), with: .color(color))
                    }

                    if !isYear {
                        func xForHour(_ h: CGFloat) -> CGFloat { padL + (h / 24.0) * pW }

                        // Typical weekday discrete 24-hour background histogram (centered between hour marks)
                        if baselineValues.count == 24 {
                            let baseMax = independentScales
                                ? ((weekdayBaseline?.scaleWithSecondary ?? false) ? maxS : maxP)
                                : sharedMax
                            let barW = max(5, pW / 24.0 - 2.6)
                            for hr in 0..<24 {
                                let v = baselineValues[hr]
                                guard v > 0 else { continue }
                                let barH = max(1.5, CGFloat(v / baseMax) * pH)
                                let x = xForHour(CGFloat(hr) + 0.5) - barW / 2
                                let rect = CGRect(x: x, y: padT + pH - barH, width: barW, height: barH)
                                ctx.fill(
                                    Path(roundedRect: rect, cornerRadius: 2.5),
                                    with: .color(Color.primary.opacity(hr == Int(state.hour) ? 0.28 : 0.14))
                                )
                            }
                        }

                        if !primary.isEmpty {
                            if primaryAsBarsInDay {
                                let barW = max(4, pW / 24.0 - 3)
                                for hr in 0..<min(24, primary.count) {
                                    let barH = CGFloat(max(0, primary[hr]) / maxP) * pH
                                    let x = xForHour(CGFloat(hr) + 0.5) - barW / 2
                                    let rect = CGRect(x: x, y: padT + pH - barH, width: barW, height: max(1.5, barH))
                                    ctx.fill(
                                        Path(roundedRect: rect, cornerRadius: 3),
                                        with: .color(primaryColor.opacity(hr == Int(state.hour) ? 0.95 : 0.42))
                                    )
                                }
                            } else {
                                var pts = [CGPoint(x: xForHour(0), y: yFor(primary[0], maxVal: maxP))]
                                pts.append(contentsOf: (0..<min(24, primary.count)).map { CGPoint(x: xForHour(CGFloat($0) + 0.5), y: yFor(primary[$0], maxVal: maxP)) })
                                if primary.count >= 24 {
                                    pts.append(CGPoint(x: xForHour(24), y: yFor(primary[23], maxVal: maxP)))
                                }
                                drawSmooth(pts, color: primaryColor, fillTop: 0.28, width: 2.2)
                            }
                        }

                        if secondary.count >= 2 {
                            var pts = [CGPoint(x: xForHour(0), y: yFor(secondary[0], maxVal: maxS))]
                            pts.append(contentsOf: (0..<min(24, secondary.count)).map { CGPoint(x: xForHour(CGFloat($0) + 0.5), y: yFor(secondary[$0], maxVal: maxS)) })
                            if secondary.count >= 24 {
                                pts.append(CGPoint(x: xForHour(24), y: yFor(secondary[23], maxVal: maxS)))
                            }
                            drawSmooth(pts, color: secondaryColor, fillTop: 0.28, width: 2.2)
                        }

                        func sampleCentered(_ values: [Double], xHour: CGFloat) -> Double {
                            guard !values.isEmpty else { return 0 }
                            let u = min(max(Double(xHour) - 0.5, 0.0), Double(values.count - 1))
                            let i0 = min(max(Int(floor(u)), 0), values.count - 1)
                            let i1 = min(values.count - 1, i0 + 1)
                            let frac = u - Double(i0)
                            return values[i0] + (values[i1] - values[i0]) * frac
                        }

                        // Vertical cursor hairline (centered at :30 in discrete mode, smooth clock in continuous mode)
                        let cursorH: CGFloat = state.isContinuousTime
                            ? min(24.0, CGFloat(state.hour) + CGFloat(state.minute) / 60.0)
                            : CGFloat(min(max(Int(state.hour), 0), 23)) + 0.5
                        let cx = xForHour(cursorH)
                        var cur = Path()
                        cur.move(to: CGPoint(x: cx, y: padT - 2))
                        cur.addLine(to: CGPoint(x: cx, y: padT + pH))
                        ctx.stroke(cur, with: .color(Color.primary.opacity(0.45)), lineWidth: 1.25)

                        // Active dots directly ON each :30-centered line!
                        if !primaryAsBarsInDay && !primary.isEmpty {
                            drawDot(x: cx, y: yFor(sampleCentered(primary, xHour: cursorH), maxVal: maxP), color: primaryColor)
                        }
                        if !secondary.isEmpty {
                            drawDot(x: cx, y: yFor(sampleCentered(secondary, xHour: cursorH), maxVal: maxS), color: secondaryColor)
                        }

                        // X-axis labels: 00 02 .. 22 (24h) or 12A 3A 6A 9A 12P 3P 6P 9P (12h)
                        let xTicks = state.use24HourTime
                            ? [0, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22]
                            : [0, 3, 6, 9, 12, 15, 18, 21]
                        for hr in xTicks {
                            let lbl = Text(GeoMath.shared.formatHourTick(hour: Int32(hr), use24Hour: state.use24HourTime)).font(.system(size: 9, weight: .bold)).foregroundStyle(secondaryText)
                            ctx.draw(lbl, at: CGPoint(x: xForHour(CGFloat(hr)), y: size.height - 9))
                        }
                    } else {
                        func xForIso(_ iso: String) -> CGFloat {
                            let ms = Double(GeoMath.shared.dateHourToEpochMs(dateStr: iso, hour: 0, minute: 0))
                            let frac = min(max((ms - yearStartMs) / yearSpanMs, 0), 1)
                            return padL + CGFloat(frac) * pW
                        }

                        let xs = dates.map { xForIso($0) }
                        let dailyPrecip = state.yearlyDailyPrecipTotals(dates: dates).map { $0.doubleValue }
                        if !dailyPrecip.isEmpty {
                            let rainBaseY = padT + pH
                            let count = min(xs.count, dailyPrecip.count)
                            for i in 0..<count {
                                let mm = dailyPrecip[i]
                                if mm < 5.0 { continue }
                                let intensity = min(max((mm - 5.0) / 25.0, 0), 1)
                                let tickH = CGFloat(2.5 + intensity * 4.5)
                                var rp = Path()
                                rp.move(to: CGPoint(x: xs[i], y: rainBaseY - tickH))
                                rp.addLine(to: CGPoint(x: xs[i], y: rainBaseY))
                                ctx.stroke(
                                    rp,
                                    with: .color(Color(hex: 0x38BDF8).opacity(0.45 + intensity * 0.40)),
                                    style: StrokeStyle(lineWidth: 1.35, lineCap: .round)
                                )
                            }
                        }
                        func drawLinear(_ values: [Double], maxVal: Double, color: Color) {
                            let n = min(xs.count, values.count)
                            guard n >= 2 else { return }
                            var line = Path()
                            line.move(to: CGPoint(x: xs[0], y: yFor(values[0], maxVal: maxVal)))
                            for i in 1..<n {
                                line.addLine(to: CGPoint(x: xs[i], y: yFor(values[i], maxVal: maxVal)))
                            }
                            var area = line
                            area.addLine(to: CGPoint(x: xs[n - 1], y: padT + pH))
                            area.addLine(to: CGPoint(x: xs[0], y: padT + pH))
                            area.closeSubpath()
                            ctx.fill(
                                area,
                                with: .linearGradient(
                                    Gradient(colors: [color.opacity(0.32), color.opacity(0.02)]),
                                    startPoint: CGPoint(x: 0, y: padT),
                                    endPoint: CGPoint(x: 0, y: padT + pH)
                                )
                            )
                            ctx.stroke(line, with: .color(color), style: StrokeStyle(lineWidth: 1.8, lineCap: .round, lineJoin: .round))
                        }

                        drawLinear(primary, maxVal: maxP, color: primaryColor)
                        drawLinear(secondary, maxVal: maxS, color: secondaryColor)

                        let ax = (activeYearIdx >= 0 && activeYearIdx < xs.count) ? xs[activeYearIdx] : xForIso(state.date)
                        var cur = Path()
                        cur.move(to: CGPoint(x: ax, y: padT - 2))
                        cur.addLine(to: CGPoint(x: ax, y: padT + pH))
                        ctx.stroke(cur, with: .color(Color.primary.opacity(0.45)), lineWidth: 1.25)

                        if activeYearIdx >= 0 {
                            if activeYearIdx < primary.count {
                                drawDot(x: ax, y: yFor(primary[activeYearIdx], maxVal: maxP), color: primaryColor)
                            }
                            if activeYearIdx < secondary.count {
                                drawDot(x: ax, y: yFor(secondary[activeYearIdx], maxVal: maxS), color: secondaryColor)
                            }
                        }

                        for mo in [0, 2, 4, 6, 8, 10] {
                            let iso = GeoMath.shared.formatIsoDate(year: Int32(year), month: Int32(mo + 1), day: 1)
                            let lbl = Text(s.monthShort[mo]).font(.system(size: 10, weight: .bold)).foregroundStyle(secondaryText)
                            ctx.draw(lbl, at: CGPoint(x: xForIso(iso), y: size.height - 9))
                        }
                    }
                }
                .background(cardBg, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(cardBorder, lineWidth: 1))
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { val in
                            let f = min(max(Double((val.location.x - padL) / plotW), 0), 1)
                            if isYear, !dates.isEmpty {
                                let targetMs = yearStartMs + f * yearSpanMs
                                if let nearest = dates.min(by: {
                                    abs(Double(GeoMath.shared.dateHourToEpochMs(dateStr: $0, hour: 0, minute: 0)) - targetMs) <
                                    abs(Double(GeoMath.shared.dateHourToEpochMs(dateStr: $1, hour: 0, minute: 0)) - targetMs)
                                }) {
                                    store.setDateTime(date: nearest, hour: state.hour, minute: state.minute)
                                }
                            } else if state.isContinuousTime {
                                let totalMin = min(max(Int(round(f * 1440.0)), 0), 1439)
                                store.setDateTime(date: state.date, hour: Int32(totalMin / 60), minute: Int32(totalMin % 60))
                            } else {
                                let h = Int32(min(max(Int(floor(f * 24.0)), 0), 23))
                                store.setDateTime(date: state.date, hour: h, minute: 0)
                            }
                        }
                )
            }
            .frame(height: 142)

            let activePText: String? = (isYear && activeYearIdx >= 0 && activeYearIdx < primary.count)
                ? (primaryFormatAsDuration
                    ? (primary[activeYearIdx] > 0 ? GeoMath.shared.formatDurationSeconds(seconds: primary[activeYearIdx]) : s.noData)
                    : "\(Int(round(primary[activeYearIdx])))")
                : nil
            let activeSText: String? = (isYear && activeYearIdx >= 0 && activeYearIdx < secondary.count)
                ? (secondaryFormatAsDuration
                    ? (secondary[activeYearIdx] > 0 ? GeoMath.shared.formatDurationSeconds(seconds: secondary[activeYearIdx]) : s.noData)
                    : "\(Int(round(secondary[activeYearIdx])))")
                : nil

            HStack(spacing: 10) {
                Spacer()
                if let weekdayBaseline {
                    HStack(spacing: 4) {
                        RoundedRectangle(cornerRadius: 2, style: .continuous)
                            .fill(Color.primary.opacity(0.26))
                            .frame(width: 7, height: 9)
                        Text(weekdayBaseline.label)
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(secondaryText)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                    }
                }
                legendDot(primaryLabel, color: primaryColor, valueText: activePText)
                legendDot(secondaryLabel, color: secondaryColor, valueText: activeSText)
            }
            .frame(height: 18)
        }
    }

    private func metricCard(title: String, value: String, subtitle: String, accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(title.uppercased())
                .font(.system(size: 10.5, weight: .bold))
                .tracking(0.3)
                .foregroundStyle(secondaryText)
            Text(value)
                .font(.system(size: 20, weight: .heavy, design: .rounded))
                .foregroundStyle(accent)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
            Text(subtitle)
                .font(.system(size: 11.5, weight: .medium))
                .foregroundStyle(secondaryText)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(cardBg, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(cardBorder, lineWidth: 1))
    }

    private func badgePill(_ text: String, color: Color) -> some View {
        Text(text)
            .font(.system(size: 9.5, weight: .heavy))
            .tracking(0.4)
            .foregroundStyle(.white)
            .frame(width: 44, height: 21)
            .background(color, in: Capsule())
    }

    private func legendDot(_ label: String, color: Color, valueText: String? = nil) -> some View {
        HStack(spacing: 6) {
            Circle().fill(color).frame(width: 10, height: 10)
            Text(label).font(.system(size: 12, weight: .semibold)).foregroundStyle(secondaryText)
            if let valueText {
                Text(valueText).font(.system(size: 12, weight: .bold)).foregroundStyle(primaryText)
            }
        }
    }
}

private struct SheetTopOffsetKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = nextValue()
    }
}
