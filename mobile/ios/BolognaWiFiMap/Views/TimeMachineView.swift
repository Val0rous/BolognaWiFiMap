import SwiftUI
import BolognaShared

private let kMsPerHour: Double = 3_600_000.0
private let kMsPerDay: Double = 86_400_000.0

/// Exact Helios V-notched scrolling TimeMachine matching Web (`TimeMachine.vue`) and Android (`TimeMachine.kt`):
/// - Centered V-notched rounded-rect (20pt corners, 8pt top & bottom notches, 58pt height)
/// - Current epoch ALWAYS centered under the V-notch; dragging scrolls smoothly across hours & days
/// - Tap left/right of center dead-zone to step ±1 hour (Day) / ±1 day (Year)
/// - Circadian gradient + smooth 24h wave + outlined 2h/midnight labels (Day) & yearly peaks (Year)
/// - Header: uppercase accent Date | centered tabular Time | morphing pulsing Live dot <-> Reset + Play + fixed-width Day/Year pill
struct TimeMachineView: View {
    let state: BolognaUiState
    let isDark: Bool
    let onOpenDateTimePicker: (PickerTab) -> Void
    let onCommitDateTime: (String, Int32, Int32) -> Void
    let onResetLatest: () -> Void
    let onTogglePlay: () -> Void
    let onToggleChartRange: (ChartRange) -> Void

    @State private var visualEpochMs: Double = 0
    @State private var isDragging = false
    @State private var dragStartEpochMs: Double = 0

    private var minEpochMs: Double {
        Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.minDate, hour: 0, minute: 0))
    }

    private var maxEpochMs: Double {
        Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.maxDate, hour: 23, minute: state.isContinuousTime ? 59 : 0))
    }

    var body: some View {
        let accent = ViewTheme.accent(for: state.view, dark: isDark)
        let isYear = state.chartRange == .year

        VStack(spacing: 2) {
            // Header row (42pt height)
            HStack(spacing: 0) {
                // Left: uppercase accent date
                HStack {
                    Button { onOpenDateTimePicker(.date) } label: {
                        Text(formattedDate)
                            .font(.system(size: 12, weight: .semibold))
                            .tracking(0.2)
                            .foregroundStyle(accent)
                            .lineLimit(1)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 4)
                    }
                    .buttonStyle(.plain)
                    Spacer(minLength: 0)
                }
                .frame(maxWidth: .infinity)

                // Center: bold tabular time
                Button { onOpenDateTimePicker(.time) } label: {
                    Text(GeoMath.shared.formatTime(hour: state.hour, minute: state.minute, use24Hour: state.use24HourTime))
                        .font(.system(size: 17, weight: .bold, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(accent)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 4)
                }
                .buttonStyle(.plain)

                // Right: Morphing Live dot (next to time) <-> Reset + Play + fixed-width Day/Year pill
                HStack(spacing: 8) {
                    ZStack(alignment: state.isAtLatest ? .leading : .trailing) {
                        Color.clear.frame(height: 28)
                        if state.isAtLatest {
                            PulsingLiveDot(color: accent)
                                .padding(.leading, 2)
                                .transition(.scale(scale: 0.45).combined(with: .opacity))
                        } else {
                            Button(action: onResetLatest) {
                                Image(systemName: "clock.arrow.circlepath")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(accent)
                                    .frame(width: 28, height: 28)
                                    .background(Color.primary.opacity(isDark ? 0.12 : 0.08), in: Circle())
                                    .overlay(Circle().strokeBorder(accent.opacity(0.45), lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                            .padding(.trailing, 2)
                            .transition(.scale(scale: 0.45).combined(with: .opacity))
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .animation(.spring(response: 0.34, dampingFraction: 0.78), value: state.isAtLatest)

                    Button(action: onTogglePlay) {
                        Image(systemName: state.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundStyle(state.isPlaying ? .white : .primary)
                            .frame(width: 28, height: 28)
                            .background(
                                state.isPlaying ? AnyShapeStyle(accent) : AnyShapeStyle(Color.primary.opacity(isDark ? 0.12 : 0.08)),
                                in: Circle()
                            )
                            .overlay(Circle().strokeBorder(state.isPlaying ? accent : Color.primary.opacity(0.16), lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    // Fixed-width 62pt x 28pt Day / Year pill
                    Button {
                        onToggleChartRange(isYear ? .day : .year)
                    } label: {
                        Text(isYear ? state.strings.tmYear : state.strings.tmDay)
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(.primary)
                            .frame(width: 62, height: 28)
                            .background(Color.primary.opacity(isDark ? 0.12 : 0.08), in: Capsule())
                            .overlay(Capsule().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
                .frame(maxWidth: .infinity)
            }
            .frame(height: 42)
            .padding(.horizontal, 10)

            // Signature V-notched Helios scrolling canvas (58pt height)
            GeometryReader { geo in
                let w = max(1, geo.size.width)
                let borderColor = isDark ? Color(hex: 0xB6BECE, alpha: 0.35) : Color(hex: 0x465266, alpha: 0.35)

                Canvas { ctx, size in
                    let cw = size.width
                    let ch = size.height
                    let center = cw / 2
                    let mpp = isYear ? (365.0 * kMsPerDay) / Double(cw) : kMsPerDay / Double(cw)
                    let halfWidthMs = Double(center) * mpp
                    let curMs = visualEpochMs > 0 ? visualEpochMs : Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.date, hour: state.hour, minute: state.minute))
                    let startMs = curMs - halfWidthMs
                    let endMs = curMs + halfWidthMs

                    let notched = buildNotchedPath(w: cw, h: ch, stroke: 1, radius: 20, triH: 8)

                    ctx.drawLayer { layer in
                        layer.clip(to: notched)

                        if !isYear {
                            // 1A. Circadian gradient anchored to 15-minute marks
                            let stepMs = 15.0 * 60_000.0
                            let anchorStart = floor(startMs / stepMs) * stepMs
                            var stops: [Gradient.Stop] = []
                            var tMs = anchorStart
                            while tMs <= endMs + stepMs {
                                let frac = min(max((tMs - startMs) / (halfWidthMs * 2.0), 0), 1)
                                let dhm = GeoMath.shared.epochMsToDateHour(epochMs: Int64(tMs))
                                let hf = Double(dhm.hour) + Double(dhm.minute) / 60.0
                                stops.append(Gradient.Stop(color: circadianColor(hourFloat: hf, dark: isDark), location: frac))
                                tMs += stepMs
                            }
                            if stops.count >= 2 {
                                layer.fill(
                                    Path(CGRect(origin: .zero, size: size)),
                                    with: .linearGradient(Gradient(stops: stops), startPoint: .zero, endPoint: CGPoint(x: cw, y: 0))
                                )
                            }

                            // 1A-bis. Subtle discrete 24-hour typical-weekday background histogram (excluding Areas)
                            let baseline = state.timeMachineWeekdayBaseline
                            if state.view != .areas && baseline.count == 7 {
                                let barW = max(CGFloat(3), CGFloat(kMsPerHour / mpp) * 0.66)
                                let halfBarW = barW / 2
                                let maxBarR = min(CGFloat(2.5), barW * 0.45)
                                let barColor = isDark
                                    ? Color.white.opacity(0.14)
                                    : Color(red: 18 / 255, green: 28 / 255, blue: 48 / 255).opacity(0.14)
                                var barMs = floor(startMs / kMsPerHour) * kMsPerHour - kMsPerHour
                                while barMs <= endMs + kMsPerHour {
                                    let days = Int64(floor(barMs / kMsPerDay))
                                    let dow = Int(((days + 3) % 7 + 7) % 7)
                                    let hr = max(0, min(23, Int((barMs - Double(days) * kMsPerDay) / kMsPerHour)))
                                    let row = baseline[dow]
                                    if hr < row.count {
                                        let rawVal = row[hr].doubleValue
                                        if rawVal > 0.005 {
                                            let v = min(max(rawVal, 0), 1)
                                            let cx = center + CGFloat((barMs + kMsPerHour * 0.5 - curMs) / mpp)
                                            let barTop = ch - 4 - CGFloat(v) * (ch - 20)
                                            let barR = min(maxBarR, max(CGFloat(0), (ch - barTop) * 0.6))
                                            let barRect = CGRect(x: cx - halfBarW, y: barTop, width: barW, height: ch - barTop + barR)
                                            layer.fill(Path(roundedRect: barRect, cornerRadius: barR), with: .color(barColor))
                                        }
                                    }
                                    barMs += kMsPerHour
                                }
                            }

                            // 1B. Continuous multi-day activity wave strictly from cached days (split cleanly across uncached gaps)
                            let hourlyPts = state.hourlyActivityPoints
                            if hourlyPts.count > 1 && state.view != .areas {
                                let visible = hourlyPts.filter {
                                    Double($0.epochMs) >= startMs - 2 * kMsPerHour && Double($0.epochMs) <= endMs + 2 * kMsPerHour
                                }
                                if visible.count > 1 {
                                    var segments: [[CGPoint]] = []
                                    var curSeg: [CGPoint] = []
                                    var prevEpoch: Double = -.infinity
                                    for p in visible {
                                        let ep = Double(p.epochMs)
                                        if !curSeg.isEmpty && ep - prevEpoch > 5_400_000.0 {
                                            if curSeg.count > 1 { segments.append(curSeg) }
                                            curSeg = []
                                        }
                                        let x = center + CGFloat((ep + kMsPerHour * 0.5 - curMs) / mpp)
                                        let v = min(max(p.value, 0), 1)
                                        let y = ch - 4 - CGFloat(v) * (ch - 20)
                                        curSeg.append(CGPoint(x: x, y: y))
                                        prevEpoch = ep
                                    }
                                    if curSeg.count > 1 { segments.append(curSeg) }

                                    for pts in segments {
                                        var fillP = Path()
                                        var lineP = Path()
                                        fillP.move(to: CGPoint(x: pts[0].x, y: ch))
                                        fillP.addLine(to: pts[0])
                                        lineP.move(to: pts[0])
                                        for i in 0..<(pts.count - 1) {
                                            let c = pts[i], n = pts[i + 1]
                                            let mid = CGPoint(x: (c.x + n.x) / 2, y: (c.y + n.y) / 2)
                                            fillP.addQuadCurve(to: mid, control: c)
                                            lineP.addQuadCurve(to: mid, control: c)
                                        }
                                        fillP.addLine(to: pts.last!)
                                        fillP.addLine(to: CGPoint(x: pts.last!.x, y: ch))
                                        fillP.closeSubpath()
                                        lineP.addLine(to: pts.last!)

                                        layer.fill(
                                            fillP,
                                            with: .linearGradient(
                                                Gradient(colors: [accent.opacity(0.47), accent.opacity(0.08)]),
                                                startPoint: CGPoint(x: 0, y: 10),
                                                endPoint: CGPoint(x: 0, y: ch)
                                            )
                                        )
                                        layer.stroke(lineP, with: .color(accent), style: StrokeStyle(lineWidth: 2, lineCap: .round))
                                    }
                                }
                            }

                            // 1C. Hourly ticks + 2-hour outlined labels + midnight date
                            var tickMs = floor(startMs / kMsPerHour) * kMsPerHour
                            while tickMs <= endMs {
                                let x = center + CGFloat((tickMs - curMs) / mpp)
                                let dhm = GeoMath.shared.epochMsToDateHour(epochMs: Int64(tickMs))
                                let isMidnight = dhm.hour == 0
                                var tp = Path()
                                tp.move(to: CGPoint(x: x, y: 1))
                                tp.addLine(to: CGPoint(x: x, y: isMidnight ? 11 : 9))
                                tp.move(to: CGPoint(x: x, y: ch - 1))
                                tp.addLine(to: CGPoint(x: x, y: ch - (isMidnight ? 5 : 9)))
                                layer.stroke(tp, with: .color(isMidnight ? accent : borderColor), lineWidth: isMidnight ? 1.6 : 1)

                                let labelStep: Int32 = state.use24HourTime ? 2 : 3
                                let labelSize: CGFloat = state.use24HourTime ? 11 : 10
                                if dhm.hour % labelStep == 0 {
                                    if isMidnight {
                                        drawBadgeText(in: &layer, text: GeoMath.shared.formatHourAmPm(hour: 0, use24Hour: state.use24HourTime), x: x, y: ch / 2, bold: true, size: labelSize)
                                        if let p = GeoMath.shared.parseIsoDate(isoDate: dhm.date) {
                                            let mo = p.second?.intValue ?? 1
                                            let dy = p.third?.intValue ?? 1
                                            let mShort = state.strings.monthShort[max(0, min(11, mo - 1))].uppercased()
                                            drawBadgeText(in: &layer, text: "\(mShort) \(dy)", x: x, y: ch - 13, bold: false, size: 8.5)
                                        }
                                    } else {
                                        drawBadgeText(in: &layer, text: GeoMath.shared.formatHourAmPm(hour: dhm.hour, use24Hour: state.use24HourTime), x: x, y: ch / 2, bold: false, size: labelSize)
                                    }
                                }
                                tickMs += kMsPerHour
                            }
                        } else {
                            // Year mode background + waveform + monthly/JAN labels
                            layer.fill(
                                Path(CGRect(origin: .zero, size: size)),
                                with: .color(isDark ? Color(hex: 0x181D29) : Color(hex: 0x8B9AB8))
                            )

                            let yearlyPts = state.yearlyActivityPoints
                            if yearlyPts.count > 1 && state.view != .areas {
                                let visible = yearlyPts.filter {
                                    Double($0.epochMs) >= startMs - 7 * kMsPerDay && Double($0.epochMs) <= endMs + 7 * kMsPerDay
                                }
                                if visible.count > 1 {
                                    // Split into contiguous data runs (break on gaps > 4 days so uncached years/outages stay blank)
                                    var segments: [[CGPoint]] = []
                                    var curSeg: [CGPoint] = []
                                    var prevEpoch: Double = -.infinity
                                    for p in visible {
                                        let ep = Double(p.epochMs)
                                        if !curSeg.isEmpty && ep - prevEpoch > 4 * kMsPerDay {
                                            if curSeg.count > 1 { segments.append(curSeg) }
                                            curSeg = []
                                        }
                                        let x = center + CGFloat((ep - curMs) / mpp)
                                        let y = ch - 10 - CGFloat(min(max(p.value, 0), 1)) * (ch - 24)
                                        curSeg.append(CGPoint(x: x, y: y))
                                        prevEpoch = ep
                                    }
                                    if curSeg.count > 1 { segments.append(curSeg) }

                                    for pts in segments {
                                        var fillP = Path()
                                        var lineP = Path()
                                        fillP.move(to: CGPoint(x: pts[0].x, y: ch))
                                        pts.forEach { fillP.addLine(to: $0) }
                                        fillP.addLine(to: CGPoint(x: pts.last!.x, y: ch))
                                        fillP.closeSubpath()
                                        lineP.move(to: pts[0])
                                        pts.dropFirst().forEach { lineP.addLine(to: $0) }

                                        layer.fill(
                                            fillP,
                                            with: .linearGradient(
                                                Gradient(colors: [accent.opacity(0.47), accent.opacity(0.08)]),
                                                startPoint: CGPoint(x: 0, y: 10),
                                                endPoint: CGPoint(x: 0, y: ch)
                                            )
                                        )
                                        layer.stroke(lineP, with: .color(accent), lineWidth: 1.75)
                                    }
                                }
                            }

                            let startDhm = GeoMath.shared.epochMsToDateHour(epochMs: Int64(startMs))
                            let sp = GeoMath.shared.parseIsoDate(isoDate: startDhm.date)
                            var yr = sp?.first?.intValue ?? Int(state.currentYear)
                            var mo = sp?.second?.intValue ?? 1
                            while true {
                                let iso = GeoMath.shared.formatIsoDate(year: Int32(yr), month: Int32(mo), day: 1)
                                let tickMs = Double(GeoMath.shared.dateHourToEpochMs(dateStr: iso, hour: 0, minute: 0))
                                if tickMs > endMs { break }
                                if tickMs >= startMs - 32 * kMsPerDay {
                                    let x = center + CGFloat((tickMs - curMs) / mpp)
                                    let isJan = mo == 1
                                    var tp = Path()
                                    tp.move(to: CGPoint(x: x, y: 1))
                                    tp.addLine(to: CGPoint(x: x, y: 9))
                                    tp.move(to: CGPoint(x: x, y: ch - 1))
                                    tp.addLine(to: CGPoint(x: x, y: ch - (isJan ? 5 : 9)))
                                    layer.stroke(tp, with: .color(isJan ? accent : borderColor), lineWidth: isJan ? 1.6 : 1)

                                    let mLbl = state.strings.monthShort[max(0, min(11, mo - 1))].uppercased()
                                    drawBadgeText(in: &layer, text: mLbl, x: x, y: ch / 2, bold: isJan, size: 11)
                                    if isJan {
                                        drawBadgeText(in: &layer, text: "\(yr)", x: x, y: ch - 13, bold: true, size: 9)
                                    }
                                }
                                mo += 1
                                if mo > 12 { mo = 1; yr += 1 }
                            }
                        }

                        // Out-of-bounds shading
                        let minX = center + CGFloat((minEpochMs - curMs) / mpp)
                        let maxX = center + CGFloat((maxEpochMs - curMs) / mpp)
                        let oob = isDark ? Color(hex: 0x080A0E, alpha: 0.55) : Color(hex: 0x19202E, alpha: 0.35)
                        if minX > 0 {
                            layer.fill(Path(CGRect(x: 0, y: 0, width: min(cw, minX), height: ch)), with: .color(oob))
                        }
                        if maxX < cw {
                            let sx = max(0, maxX)
                            layer.fill(Path(CGRect(x: sx, y: 0, width: cw - sx, height: ch)), with: .color(oob))
                        }

                        // Subtle center crosshair
                        var chPath = Path()
                        chPath.move(to: CGPoint(x: center, y: 9))
                        chPath.addLine(to: CGPoint(x: center, y: ch - 9))
                        layer.stroke(chPath, with: .color(.white.opacity(isDark ? 0.22 : 0.45)), lineWidth: 1)
                    }

                    // Stroke V-notched border
                    ctx.stroke(notched, with: .color(borderColor), lineWidth: 1)
                }
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            if !isDragging {
                                isDragging = true
                                dragStartEpochMs = visualEpochMs > 0
                                    ? visualEpochMs
                                    : Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.date, hour: state.hour, minute: state.minute))
                            }
                            if abs(value.translation.width) > 4 {
                                let mpp = isYear ? (365.0 * kMsPerDay) / Double(w) : kMsPerDay / Double(w)
                                commitEpoch(dragStartEpochMs - Double(value.translation.width) * mpp, snapToDay: isYear)
                            }
                        }
                        .onEnded { value in
                            defer { isDragging = false }
                            if abs(value.translation.width) <= 4 {
                                // Discrete tap stepping outside 16pt center dead zone
                                let center = w / 2
                                if abs(value.location.x - center) <= 16 { return }
                                let dir: Double = value.location.x < center ? -1 : 1
                                let stepMs = isYear ? kMsPerDay : kMsPerHour
                                let cur = visualEpochMs > 0
                                    ? visualEpochMs
                                    : Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.date, hour: state.hour, minute: state.minute))
                                let snapped = round(cur / stepMs) * stepMs
                                commitEpoch(snapped + dir * stepMs, snapToDay: isYear)
                            } else {
                                // Gentle momentum projection from drag end velocity
                                let extra = Double(value.predictedEndTranslation.width - value.translation.width) * 0.35
                                let mpp = isYear ? (365.0 * kMsPerDay) / Double(w) : kMsPerDay / Double(w)
                                commitEpoch(visualEpochMs - extra * mpp, snapToDay: isYear)
                            }
                        }
                )
            }
            .frame(height: 58)
            .padding(.horizontal, 8)
            .padding(.bottom, 2)
        }
        .onAppear {
            visualEpochMs = Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.date, hour: state.hour, minute: state.minute))
        }
        .onChange(of: "\(state.date)-\(state.hour)-\(state.minute)") { _, _ in
            if !isDragging {
                visualEpochMs = Double(GeoMath.shared.dateHourToEpochMs(dateStr: state.date, hour: state.hour, minute: state.minute))
            }
        }
    }

    /// Always-animated live indicator driven by `TimelineView` so SwiftUI state/transition updates
    /// never stall or freeze the pulse ring.
    private struct PulsingLiveDot: View {
        let color: Color

        var body: some View {
            TimelineView(.animation(minimumInterval: 1.0 / 60.0)) { context in
                let period: TimeInterval = 1.8
                let raw = context.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: period) / period
                let t = raw < 0 ? raw + 1.0 : raw
                let eased = 1.0 - pow(1.0 - t, 2.2)

                ZStack {
                    Circle()
                        .fill(color.opacity((1.0 - eased) * 0.34))
                        .overlay(Circle().stroke(color.opacity((1.0 - eased) * 0.92), lineWidth: 1.6))
                        .frame(width: 10, height: 10)
                        .scaleEffect(0.75 + eased * 1.45)
                    Circle()
                        .fill(color)
                        .frame(width: 8, height: 8)
                }
                .frame(width: 22, height: 22)
            }
        }
    }

    private func commitEpoch(_ rawMs: Double, snapToDay: Bool) {
        let clamped = min(max(rawMs, minEpochMs), maxEpochMs)
        visualEpochMs = clamped
        let next: DateHourMinute
        if snapToDay {
            let dayStart = round(clamped / kMsPerDay) * kMsPerDay
            let snapped = min(max(dayStart + Double(state.hour) * kMsPerHour + Double(state.minute) * 60_000, minEpochMs), maxEpochMs)
            next = GeoMath.shared.epochMsToDateHour(epochMs: Int64(snapped))
        } else if state.isContinuousTime {
            let roundedMin = round(clamped / 60_000) * 60_000
            next = GeoMath.shared.epochMsToDateHour(epochMs: Int64(min(max(roundedMin, minEpochMs), maxEpochMs)))
        } else {
            let roundedHr = round(clamped / kMsPerHour) * kMsPerHour
            let sn = GeoMath.shared.epochMsToDateHour(epochMs: Int64(min(max(roundedHr, minEpochMs), maxEpochMs)))
            next = DateHourMinute(date: sn.date, hour: sn.hour, minute: 0)
        }
        if next.date != state.date || next.hour != state.hour || next.minute != state.minute {
            onCommitDateTime(next.date, next.hour, next.minute)
        }
    }

    private var formattedDate: String {
        if let p = GeoMath.shared.parseIsoDate(isoDate: state.date) {
            let y = p.first?.intValue ?? 2026
            let m = p.second?.intValue ?? 1
            let d = p.third?.intValue ?? 1
            let dow = Int(GeoMath.shared.dayOfWeekMonday0(year: Int32(y), month: Int32(m), day: Int32(d)))
            let isIt = state.effectiveLocale == .it
            let wds = isIt ? ["LUN", "MAR", "MER", "GIO", "VEN", "SAB", "DOM"] : ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"]
            let mShort = state.strings.monthShort[max(0, min(11, m - 1))].uppercased()
            return isIt ? "\(wds[dow]) \(d) \(mShort) \(y)" : "\(wds[dow]) \(mShort) \(d) \(y)"
        }
        return state.date
    }

    private func drawBadgeText(in ctx: inout GraphicsContext, text: String, x: CGFloat, y: CGFloat, bold: Bool, size: CGFloat) {
        let shadowText = Text(text).font(.system(size: size, weight: bold ? .bold : .semibold)).foregroundStyle(Color.black.opacity(0.75))
        let fgText = Text(text).font(.system(size: size, weight: bold ? .bold : .semibold)).foregroundStyle(Color(hex: 0xF5F7FC))
        for offset in [CGPoint(x: -1, y: 0), CGPoint(x: 1, y: 0), CGPoint(x: 0, y: -1), CGPoint(x: 0, y: 1)] {
            ctx.draw(shadowText, at: CGPoint(x: x + offset.x, y: y + offset.y))
        }
        ctx.draw(fgText, at: CGPoint(x: x, y: y))
    }

    private func buildNotchedPath(w: CGFloat, h: CGFloat, stroke: CGFloat, radius: CGFloat, triH: CGFloat) -> Path {
        let half = stroke / 2
        let center = w / 2
        let r = max(0, radius - half)
        let triHalf = min(triH * 2, max(0, w / 2 - half - r))
        var p = Path()
        p.move(to: CGPoint(x: half + r, y: half))
        p.addLine(to: CGPoint(x: center - triHalf, y: half))
        p.addLine(to: CGPoint(x: center, y: half + triH))
        p.addLine(to: CGPoint(x: center + triHalf, y: half))
        p.addLine(to: CGPoint(x: w - half - r, y: half))
        p.addArc(center: CGPoint(x: w - half - r, y: half + r), radius: r, startAngle: .degrees(-90), endAngle: .degrees(0), clockwise: false)
        p.addLine(to: CGPoint(x: w - half, y: h - half - r))
        p.addArc(center: CGPoint(x: w - half - r, y: h - half - r), radius: r, startAngle: .degrees(0), endAngle: .degrees(90), clockwise: false)
        p.addLine(to: CGPoint(x: center + triHalf, y: h - half))
        p.addLine(to: CGPoint(x: center, y: h - half - triH))
        p.addLine(to: CGPoint(x: center - triHalf, y: h - half))
        p.addLine(to: CGPoint(x: half + r, y: h - half))
        p.addArc(center: CGPoint(x: half + r, y: h - half - r), radius: r, startAngle: .degrees(90), endAngle: .degrees(180), clockwise: false)
        p.addLine(to: CGPoint(x: half, y: half + r))
        p.addArc(center: CGPoint(x: half + r, y: half + r), radius: r, startAngle: .degrees(180), endAngle: .degrees(270), clockwise: false)
        p.closeSubpath()
        return p
    }

    private func circadianColor(hourFloat: Double, dark: Bool) -> Color {
        let h = (hourFloat.truncatingRemainder(dividingBy: 24) + 24).truncatingRemainder(dividingBy: 24)
        let dayFactor = (1.0 - cos(((h - 1.0) / 24.0) * .pi * 2.0)) / 2.0
        let dawn = exp(-pow((h - 6.5) / 2.2, 2))
        let dusk = exp(-pow((h - 19.0) / 2.4, 2))
        let tw = max(dawn, dusk)
        if dark {
            return Color(
                red: (24 + dayFactor * 36 + tw * 28) / 255.0,
                green: (28 + dayFactor * 44 + tw * 14) / 255.0,
                blue: (44 + dayFactor * 54 - tw * 6) / 255.0
            )
        }
        return Color(
            red: (140 + dayFactor * 96 + tw * 16) / 255.0,
            green: (152 + dayFactor * 88 + tw * 6) / 255.0,
            blue: (186 + dayFactor * 60 - tw * 18) / 255.0
        )
    }
}
