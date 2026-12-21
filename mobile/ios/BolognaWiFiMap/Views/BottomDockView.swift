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

    private let navViews: [ViewType] = [.areas, .crowding, .attendance, .movements, .medians]

    var body: some View {
        let accent = ViewTheme.accent(for: state.view, dark: isDark)

        VStack(spacing: 8) {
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
        }
        .padding(.horizontal, 12)
        .padding(.bottom, 6)
    }
}
