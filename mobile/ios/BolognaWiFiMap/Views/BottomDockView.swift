import SwiftUI
import BolognaShared

/// Exact port of Web's `BottomDock.vue` + `Navbar.vue`:
/// - Icons ONLY on mobile (iPhone), inside 40pt full pills (maxWidth: 88)
/// - Icon + label side-by-side on desktop/iPad (`isDesktopLayout`)
struct BottomDockView: View {
    let state: BolognaUiState
    let isDark: Bool
    let isDesktopLayout: Bool
    let onSelectView: (ViewType) -> Void
    let onOpenDateTimePicker: (PickerTab) -> Void
    let onCommitDateTime: (String, Int32, Int32) -> Void
    let onResetLatest: () -> Void
    let onTogglePlay: () -> Void
    let onToggleChartRange: (ChartRange) -> Void
    let onRetry: () -> Void
    let onOpenWeather: () -> Void

    private let navViews: [ViewType] = [.areas, .crowding, .attendance, .movements, .medians]

    var body: some View {
        let accent = ViewTheme.accent(for: state.view, dark: isDark)

        VStack(spacing: 8) {
            if let weather = state.activeWeather {
                HStack {
                    WeatherBadgeView(weather: weather, isDark: isDark, onTap: onOpenWeather)
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 4)
                .zIndex(2)
            }

            if let snack = state.snackbar {
                let isError = snack.actionType == .retry
                let iconBg: Color = isError
                    ? Color(hex: isDark ? 0x5C4100 : 0xFEF3C7)
                    : ViewTheme.container(for: state.view, dark: isDark)
                let iconFg: Color = isError
                    ? Color(hex: isDark ? 0xFDE68A : 0xB45309)
                    : ViewTheme.onContainer(for: state.view, dark: isDark)
                HStack(spacing: 10) {
                    ZStack {
                        Image(systemName: isError ? "exclamationmark.triangle.fill" : ViewTheme.sfSymbol(for: state.view))
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(iconFg)
                        if !isError {
                            Canvas { ctx, sz in
                                let pad = sz.width * 0.21
                                var p = Path()
                                p.move(to: CGPoint(x: pad, y: pad))
                                p.addLine(to: CGPoint(x: sz.width - pad, y: sz.height - pad))
                                ctx.stroke(p, with: .color(iconBg), style: StrokeStyle(lineWidth: 3.6, lineCap: .round))
                                ctx.stroke(p, with: .color(iconFg), style: StrokeStyle(lineWidth: 1.9, lineCap: .round))
                            }
                        }
                    }
                    .frame(width: 28, height: 28)
                    .background(iconBg, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    Text(snack.message)
                        .font(.system(size: 12.5, weight: .medium))
                        .lineSpacing(1.5)
                        .lineLimit(2)
                        .fixedSize(horizontal: false, vertical: true)
                        .foregroundStyle(isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820))

                    if let actionLabel = snack.actionLabel {
                        Button {
                            switch snack.actionType {
                            case .jumptolatest: onResetLatest()
                            case .retry: onRetry()
                            default: break
                            }
                        } label: {
                            Text(actionLabel)
                                .font(.system(size: 12, weight: .bold))
                                .lineLimit(1)
                                .fixedSize(horizontal: true, vertical: false)
                                .foregroundStyle(accent)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 5)
                                .background(Color.primary.opacity(isDark ? 0.14 : 0.08), in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.leading, 9)
                .padding(.trailing, 10)
                .padding(.vertical, 7)
                .background {
                    ZStack {
                        Capsule().fill(.regularMaterial)
                        Capsule().fill(isDark ? Color(hex: 0x0E121A, alpha: 0.68) : Color(hex: 0xFFFFFF, alpha: 0.78))
                    }
                }
                .overlay(Capsule().strokeBorder(.white.opacity(isDark ? 0.16 : 0.48), lineWidth: 1))
                .shadow(color: .black.opacity(isDark ? 0.38 : 0.14), radius: 10, y: 4)
                .zIndex(1)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }

            VStack(spacing: 0) {
                TimeMachineView(
                    state: state,
                    isDark: isDark,
                    onOpenDateTimePicker: onOpenDateTimePicker,
                    onCommitDateTime: onCommitDateTime,
                    onResetLatest: onResetLatest,
                    onTogglePlay: onTogglePlay,
                    onToggleChartRange: onToggleChartRange
                )

                HStack(spacing: 2) {
                    ForEach(navViews, id: \.name) { v in
                        let selected = v == state.view
                        let vAccent = ViewTheme.accent(for: v, dark: isDark)
                        let vContainer = ViewTheme.container(for: v, dark: isDark)

                        Button {
                            withAnimation(.spring(response: 0.28, dampingFraction: 0.8)) {
                                onSelectView(v)
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: ViewTheme.sfSymbol(for: v))
                                    .font(.system(size: 18, weight: selected ? .bold : .semibold))
                                    .foregroundStyle(selected ? vAccent : (isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656)))
                                if isDesktopLayout {
                                    Text(state.strings.viewName(view: v))
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(selected ? .primary : (isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656)))
                                        .lineLimit(1)
                                }
                            }
                            .frame(maxWidth: isDesktopLayout ? .infinity : 88)
                            .frame(height: 40)
                            .padding(.horizontal, 10)
                            .background(
                                Capsule().fill(selected ? vContainer.opacity(isDark ? 0.85 : 0.92) : .clear)
                            )
                        }
                        .buttonStyle(.plain)
                        .frame(maxWidth: .infinity)
                        .accessibilityLabel(state.strings.viewName(view: v))
                    }
                }
                .padding(.horizontal, 6)
                .padding(.vertical, 6)
            }
            .background {
                let shape = RoundedRectangle(cornerRadius: 28, style: .continuous)
                ZStack {
                    shape.fill(.regularMaterial)
                    shape.fill(isDark ? Color(hex: 0x0E121A, alpha: 0.64) : Color(hex: 0xFFFFFF, alpha: 0.74))
                }
            }
            .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).strokeBorder(.white.opacity(isDark ? 0.16 : 0.48), lineWidth: 1))
            .shadow(color: .black.opacity(isDark ? 0.45 : 0.14), radius: 18, y: 6)
            .zIndex(2)
        }
        .animation(.spring(response: 0.32, dampingFraction: 0.86), value: state.snackbar != nil)
        .padding(.horizontal, 12)
        .padding(.bottom, 6)
    }
}

func weatherIconColor(for category: WeatherCategory, isDark: Bool) -> Color {
    switch category {
    case .clearday:
        return Color(hex: isDark ? 0xFBBF24 : 0xD97706)
    case .clearnight, .partlycloudynight:
        return Color(hex: isDark ? 0xA5B4FC : 0x4F46E5)
    case .drizzle, .rain:
        return Color(hex: isDark ? 0x38BDF8 : 0x0284C7)
    case .snow:
        return Color(hex: isDark ? 0xBAE6FD : 0x0EA5E9)
    case .storm:
        return Color(hex: isDark ? 0xA5B4FC : 0x6366F1)
    default:
        return Color(hex: isDark ? 0xCBD5E1 : 0x64748B)
    }
}

/// Exact 24x24 vector port of Web `WeatherIcon.vue` (multi-tone sun, crescent, clouds, rain, snow, storm, fog).
struct WeatherIconView: View {
    let category: WeatherCategory
    let isDark: Bool
    var size: CGFloat = 15

    var body: some View {
        let tone = weatherIconColor(for: category, isDark: isDark)
        let amber = Color(hex: 0xF59E0B)
        let nightMoon = Color(hex: 0x818CF8)

        Canvas { context, sz in
            var ctx = context
            ctx.scaleBy(x: sz.width / 24.0, y: sz.height / 24.0)

            func addCircleArc(to p: inout Path, to end: CGPoint, r: CGFloat, largeArc: Bool, sweep: Bool) {
                let start = p.currentPoint ?? .zero
                let dx = (end.x - start.x) / 2.0
                let dy = (end.y - start.y) / 2.0
                let d = hypot(dx, dy)
                guard d > 0.0001 else { return }
                let effR = max(r, d)
                let h = sqrt(max(0.0, effR * effR - d * d))
                let mx = (start.x + end.x) / 2.0
                let my = (start.y + end.y) / 2.0
                let sign: CGFloat = (largeArc == sweep) ? -1.0 : 1.0
                let cx = mx + sign * h * (-dy / d)
                let cy = my + sign * h * (dx / d)
                let a1 = atan2(start.y - cy, start.x - cx)
                let a2 = atan2(end.y - cy, end.x - cx)
                p.addArc(
                    center: CGPoint(x: cx, y: cy),
                    radius: effR,
                    startAngle: .radians(a1),
                    endAngle: .radians(a2),
                    clockwise: !sweep
                )
            }

            func addRelCircleArc(to p: inout Path, dx: CGFloat, dy: CGFloat, r: CGFloat, largeArc: Bool, sweep: Bool) {
                let cur = p.currentPoint ?? .zero
                addCircleArc(to: &p, to: CGPoint(x: cur.x + dx, y: cur.y + dy), r: r, largeArc: largeArc, sweep: sweep)
            }

            func circlePath(_ cx: CGFloat, _ cy: CGFloat, _ r: CGFloat) -> Path {
                Path(ellipseIn: CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2))
            }

            func partlyCloudPath() -> Path {
                var p = Path()
                p.move(to: CGPoint(x: 8.5, y: 18.5))
                p.addLine(to: CGPoint(x: 16.7, y: 18.5))
                addRelCircleArc(to: &p, dx: 0.3, dy: -6.6, r: 3.3, largeArc: false, sweep: false)
                addRelCircleArc(to: &p, dx: -8.6, dy: -1.0, r: 4.5, largeArc: false, sweep: false)
                addRelCircleArc(to: &p, dx: 0.1, dy: 7.6, r: 3.4, largeArc: false, sweep: false)
                p.closeSubpath()
                return p
            }

            func precipCloudPath(baseY: CGFloat) -> Path {
                var p = Path()
                p.move(to: CGPoint(x: 7.0, y: baseY))
                p.addLine(to: CGPoint(x: 17.0, y: baseY))
                addRelCircleArc(to: &p, dx: 0.4, dy: -7.0, r: 3.5, largeArc: false, sweep: false)
                addRelCircleArc(to: &p, dx: -9.6, dy: -1.2, r: 5.0, largeArc: false, sweep: false)
                addCircleArc(to: &p, to: CGPoint(x: 7.0, y: baseY), r: 3.6, largeArc: false, sweep: false)
                p.closeSubpath()
                return p
            }

            switch category {
            case .clearday:
                ctx.fill(circlePath(12, 12, 4), with: .color(tone))
                var rays = Path()
                let segs: [(CGFloat, CGFloat, CGFloat, CGFloat)] = [
                    (12, 2.5, 12, 4.7), (12, 19.3, 12, 21.5),
                    (4.7, 4.7, 6.3, 6.3), (17.7, 17.7, 19.3, 19.3),
                    (2.5, 12, 4.7, 12), (19.3, 12, 21.5, 12),
                    (4.7, 19.3, 6.3, 17.7), (17.7, 6.3, 19.3, 4.7),
                ]
                for (x1, y1, x2, y2) in segs {
                    rays.move(to: CGPoint(x: x1, y: y1))
                    rays.addLine(to: CGPoint(x: x2, y: y2))
                }
                ctx.stroke(rays, with: .color(tone), style: StrokeStyle(lineWidth: 2, lineCap: .round))

            case .clearnight:
                var moon = Path()
                moon.move(to: CGPoint(x: 19.5, y: 14.5))
                addCircleArc(to: &moon, to: CGPoint(x: 9.5, y: 4.5), r: 7.5, largeArc: false, sweep: true)
                addRelCircleArc(to: &moon, dx: 10, dy: 10, r: 7.5, largeArc: true, sweep: false)
                moon.closeSubpath()
                ctx.fill(moon, with: .color(tone))

            case .partlycloudyday:
                ctx.fill(circlePath(9.5, 9, 3.2), with: .color(amber))
                var rays = Path()
                let segs: [(CGFloat, CGFloat, CGFloat, CGFloat)] = [
                    (9.5, 3.2, 9.5, 4.6), (5, 5, 6, 6), (4, 9, 5.4, 9), (13.5, 5, 12.5, 6),
                ]
                for (x1, y1, x2, y2) in segs {
                    rays.move(to: CGPoint(x: x1, y: y1))
                    rays.addLine(to: CGPoint(x: x2, y: y2))
                }
                ctx.stroke(rays, with: .color(amber), style: StrokeStyle(lineWidth: 1.6, lineCap: .round))
                ctx.fill(partlyCloudPath(), with: .color(tone))

            case .partlycloudynight:
                var moon = Path()
                moon.move(to: CGPoint(x: 13, y: 5.2))
                addRelCircleArc(to: &moon, dx: -4.8, dy: 4.8, r: 4.3, largeArc: false, sweep: true)
                addRelCircleArc(to: &moon, dx: 4.8, dy: -4.8, r: 4.3, largeArc: true, sweep: false)
                moon.closeSubpath()
                ctx.fill(moon, with: .color(nightMoon))
                ctx.fill(partlyCloudPath(), with: .color(tone))

            case .fog:
                var lines = Path()
                lines.move(to: CGPoint(x: 4, y: 9)); lines.addLine(to: CGPoint(x: 20, y: 9))
                lines.move(to: CGPoint(x: 3, y: 13)); lines.addLine(to: CGPoint(x: 17, y: 13))
                lines.move(to: CGPoint(x: 6, y: 17)); lines.addLine(to: CGPoint(x: 21, y: 17))
                ctx.stroke(lines, with: .color(tone), style: StrokeStyle(lineWidth: 2, lineCap: .round))

            case .drizzle:
                ctx.fill(precipCloudPath(baseY: 14.5), with: .color(tone.opacity(0.88)))
                var drops = Path()
                for x in [CGFloat(9.0), 12.5, 16.0] {
                    drops.move(to: CGPoint(x: x, y: 17.5))
                    drops.addLine(to: CGPoint(x: x - 0.6, y: 19.0))
                }
                ctx.stroke(drops, with: .color(tone), style: StrokeStyle(lineWidth: 1.9, lineCap: .round))

            case .rain:
                ctx.fill(precipCloudPath(baseY: 14.0), with: .color(tone.opacity(0.88)))
                var streaks = Path()
                for x in [CGFloat(8.5), 12.3, 16.1] {
                    streaks.move(to: CGPoint(x: x, y: 16.5))
                    streaks.addLine(to: CGPoint(x: x - 1.0, y: 19.7))
                }
                ctx.stroke(streaks, with: .color(tone), style: StrokeStyle(lineWidth: 2, lineCap: .round))

            case .snow:
                ctx.fill(precipCloudPath(baseY: 14.0), with: .color(tone.opacity(0.86)))
                ctx.fill(circlePath(8.8, 17.8, 1.3), with: .color(tone))
                ctx.fill(circlePath(12.4, 19.2, 1.3), with: .color(tone))
                ctx.fill(circlePath(15.8, 17.8, 1.3), with: .color(tone))

            case .storm:
                ctx.fill(precipCloudPath(baseY: 14.0), with: .color(tone.opacity(0.88)))
                var bolt = Path()
                bolt.move(to: CGPoint(x: 13.0, y: 14.2))
                bolt.addLine(to: CGPoint(x: 10.2, y: 18.0))
                bolt.addLine(to: CGPoint(x: 12.6, y: 18.0))
                bolt.addLine(to: CGPoint(x: 11.6, y: 21.2))
                bolt.addLine(to: CGPoint(x: 15.6, y: 16.6))
                bolt.addLine(to: CGPoint(x: 13.3, y: 16.6))
                bolt.addLine(to: CGPoint(x: 14.2, y: 14.2))
                bolt.closeSubpath()
                ctx.fill(bolt, with: .color(amber))

            default:
                var cloud = Path()
                cloud.move(to: CGPoint(x: 6.8, y: 18.0))
                cloud.addLine(to: CGPoint(x: 17.2, y: 18.0))
                addRelCircleArc(to: &cloud, dx: 0.5, dy: -7.6, r: 3.8, largeArc: false, sweep: false)
                addCircleArc(to: &cloud, to: CGPoint(x: 7.2, y: 9.1), r: 5.4, largeArc: false, sweep: false)
                addCircleArc(to: &cloud, to: CGPoint(x: 6.8, y: 18.0), r: 4.0, largeArc: false, sweep: false)
                cloud.closeSubpath()
                ctx.fill(cloud, with: .color(tone))
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

struct WeatherBadgeView: View {
    let weather: ActiveWeatherSample
    let isDark: Bool
    var compact: Bool = false
    var onTap: () -> Void = {}

    var body: some View {
        let primaryText = isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820)
        let secondaryText = isDark ? Color(hex: 0xB8C2D6) : Color(hex: 0x475569)
        let hasAqi = weather.aqi >= 0 && weather.aqiColorHex != 0
        let aqiColor = hasAqi ? Color(hex: UInt32(weather.aqiColorHex)) : .clear
        let leadSize: CGFloat = compact ? 13 : 14
        let cornerR: CGFloat = (hasAqi && !compact) ? 14 : 999

        Button(action: onTap) {
            Group {
                if compact {
                    HStack(spacing: 8) {
                        HStack(spacing: 4) {
                            WeatherIconView(category: weather.category, isDark: isDark, size: leadSize)
                            Text(weather.tempLabel)
                                .font(.system(size: 11, weight: .bold))
                                .monospacedDigit()
                                .foregroundStyle(primaryText)
                                .lineLimit(1)
                        }

                        if hasAqi {
                            HStack(spacing: 4) {
                                Circle()
                                    .fill(aqiColor)
                                    .frame(width: 6, height: 6)
                                Text("AQI \(weather.aqi)")
                                    .font(.system(size: 10.5, weight: .semibold))
                                    .monospacedDigit()
                                    .foregroundStyle(secondaryText)
                                    .lineLimit(1)
                            }
                        }
                    }
                    .padding(.leading, 8)
                    .padding(.trailing, 9)
                    .padding(.vertical, 4)
                } else {
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 5) {
                            WeatherIconView(category: weather.category, isDark: isDark, size: leadSize)
                            Text(weather.tempLabel)
                                .font(.system(size: 12, weight: .bold))
                                .monospacedDigit()
                                .foregroundStyle(primaryText)
                                .lineLimit(1)
                        }

                        if hasAqi {
                            HStack(spacing: 5) {
                                Circle()
                                    .fill(aqiColor)
                                    .frame(width: 7, height: 7)
                                    .frame(width: leadSize, height: 11)
                                Text("AQI \(weather.aqi)")
                                    .font(.system(size: 11, weight: .semibold))
                                    .monospacedDigit()
                                    .foregroundStyle(secondaryText)
                                    .lineLimit(1)
                            }
                        }
                    }
                    .padding(.leading, 8)
                    .padding(.trailing, 9)
                    .padding(.vertical, hasAqi ? 5 : 6)
                }
            }
            .background {
                let shape = RoundedRectangle(cornerRadius: cornerR, style: .continuous)
                if compact {
                    shape.fill(Color.primary.opacity(isDark ? 0.10 : 0.06))
                } else {
                    ZStack {
                        shape.fill(.regularMaterial)
                        shape.fill(isDark ? Color(hex: 0x0E121A, alpha: 0.68) : Color(hex: 0xFFFFFF, alpha: 0.78))
                    }
                }
            }
            .overlay(
                RoundedRectangle(cornerRadius: cornerR, style: .continuous)
                    .strokeBorder(.white.opacity(isDark ? 0.16 : 0.45), lineWidth: 1)
            )
            .shadow(color: compact ? .clear : .black.opacity(isDark ? 0.34 : 0.12), radius: 8, y: 3)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(
            hasAqi
                ? "\(weather.conditionLabel), \(weather.tempLabel), AQI \(weather.aqi)"
                : "\(weather.conditionLabel), \(weather.tempLabel)"
        )
    }
}
