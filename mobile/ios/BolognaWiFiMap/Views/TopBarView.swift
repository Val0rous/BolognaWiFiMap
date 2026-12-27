import SwiftUI
import BolognaShared

/// Exact SwiftUI port of Web's `BrandMark.vue` (Bologna Two Towers + radiating Wi-Fi arcs).
struct BrandMarkView: View {
    let accent: Color
    let isDark: Bool
    var size: CGFloat = 26

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(accent.opacity(isDark ? 0.26 : 0.24))
                .frame(width: size + 7, height: size + 7)

            ZStack {
                RoundedRectangle(cornerRadius: 9, style: .continuous)
                    .fill(
                        LinearGradient(
                            colors: isDark
                                ? [accent.opacity(0.85), accent.opacity(0.65), accent.opacity(0.42)]
                                : [accent.opacity(0.95), accent, accent.opacity(0.72)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )

                Canvas { ctx, sz in
                    let sx = sz.width / 512.0
                    let sy = sz.height / 512.0
                    ctx.scaleBy(x: sx, y: sy)

                    // Subtle top-center sheen
                    ctx.fill(
                        Path(ellipseIn: CGRect(x: 88, y: 4, width: 336, height: 336)),
                        with: .color(.white.opacity(0.14))
                    )

                    // 3 Radiating Wi-Fi arcs above the Two Towers
                    let arcs: [(CGFloat, CGFloat, CGFloat, Double)] = [
                        (168, 28, 166, 0.92),
                        (112, 28, 206, 0.96),
                        (58, 26, 242, 1.0),
                    ]
                    for (r, lw, yEnd, op) in arcs {
                        var p = Path()
                        let cy = yEnd + sqrt(max(0, r * r - (r * 0.78) * (r * 0.78))) * 0.45
                        p.addArc(
                            center: CGPoint(x: 256, y: cy),
                            radius: r,
                            startAngle: .degrees(218),
                            endAngle: .degrees(322),
                            clockwise: false
                        )
                        ctx.stroke(p, with: .color(.white.opacity(op)), style: StrokeStyle(lineWidth: lw, lineCap: .round))
                    }

                    // Base plaza arc
                    var plaza = Path()
                    plaza.move(to: CGPoint(x: 106, y: 420))
                    plaza.addQuadCurve(to: CGPoint(x: 406, y: 420), control: CGPoint(x: 256, y: 398))
                    ctx.stroke(plaza, with: .color(.white.opacity(0.58)), style: StrokeStyle(lineWidth: 14, lineCap: .round))

                    // Torre degli Asinelli
                    var asinelli = Path()
                    asinelli.move(to: CGPoint(x: 210, y: 252))
                    asinelli.addLine(to: CGPoint(x: 246, y: 252))
                    asinelli.addLine(to: CGPoint(x: 254, y: 406))
                    asinelli.addLine(to: CGPoint(x: 202, y: 406))
                    asinelli.closeSubpath()
                    ctx.fill(asinelli, with: .color(.white))
                    ctx.fill(Path(roundedRect: CGRect(x: 206, y: 240, width: 44, height: 15), cornerRadius: 4), with: .color(.white))

                    // Leaning Torre della Garisenda (7.5 deg)
                    var gCtx = ctx
                    gCtx.translateBy(x: 300, y: 406)
                    gCtx.rotate(by: .degrees(7.5))
                    gCtx.translateBy(x: -20, y: -108)
                    var garisenda = Path()
                    garisenda.move(to: CGPoint(x: 4, y: 0))
                    garisenda.addLine(to: CGPoint(x: 40, y: 0))
                    garisenda.addLine(to: CGPoint(x: 44, y: 108))
                    garisenda.addLine(to: CGPoint(x: 0, y: 108))
                    garisenda.closeSubpath()
                    gCtx.fill(garisenda, with: .color(.white.opacity(0.82)))
                    gCtx.fill(Path(roundedRect: CGRect(x: 1, y: -10, width: 42, height: 13), cornerRadius: 3), with: .color(.white.opacity(0.9)))
                }
            }
            .frame(width: size, height: size)
            .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
        }
    }
}

/// Exact port of Web's `TopBar.vue` + `topbar.scss`:
/// - Fixed full width (12pt horizontal margins on mobile, 560pt max centered on desktop/iPad)
/// - Fixed 56pt height, 28pt dock corner radius
/// - BrandMark + view title on left; circular 36pt Settings + real Open Data Bologna logo on right
/// - Indeterminate loading bar clipped along the bottom inner edge
struct TopBarView: View {
    let state: BolognaUiState
    let isDark: Bool
    let isDesktopLayout: Bool
    let onOpenGuide: () -> Void
    let onOpenSearch: () -> Void
    let onShare: () -> Void
    let onOpenSettings: () -> Void
    let onOpenOpenData: () -> Void

    var body: some View {
        let accent = ViewTheme.accent(for: state.view, dark: isDark)

        ZStack(alignment: .bottom) {
            HStack(spacing: 8) {
                Button(action: onOpenGuide) {
                    HStack(spacing: 9) {
                        BrandMarkView(accent: accent, isDark: isDark, size: 26)
                        Text(state.strings.topBarTitle(view: state.view))
                            .font(.system(size: 17, weight: .bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                    }
                    .padding(.vertical, 5)
                    .padding(.horizontal, 4)
                }
                .buttonStyle(.plain)

                Spacer(minLength: 4)

                Button(action: onOpenSearch) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(.primary)
                        .frame(width: 36, height: 36)
                        .background(Color.primary.opacity(isDark ? 0.08 : 0.05), in: Circle())
                        .overlay(Circle().strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(state.strings.searchOpenTooltip)

                if isDesktopLayout {
                    Button(action: onShare) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundStyle(.primary)
                            .frame(width: 36, height: 36)
                            .background(Color.primary.opacity(isDark ? 0.08 : 0.05), in: Circle())
                            .overlay(Circle().strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(state.strings.shareMapTooltip)
                }

                Button(action: onOpenSettings) {
                    Image(systemName: "gearshape.fill")
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(.primary)
                        .frame(width: 36, height: 36)
                        .background(Color.primary.opacity(isDark ? 0.08 : 0.05), in: Circle())
                        .overlay(Circle().strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(state.strings.settingsTitle)

                Button(action: onOpenOpenData) {
                    Image(isDark ? "opendata_bw" : "opendata")
                        .resizable()
                        .scaledToFit()
                        .frame(width: 100, height: 26)
                        .padding(.horizontal, 4)
                        .padding(.vertical, 4)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(state.strings.openDataAlt)
            }
            .padding(.horizontal, 12)
            .frame(height: 56)

            if state.isLoadingData {
                ProgressView()
                    .progressViewStyle(.linear)
                    .tint(accent)
                    .frame(height: 2.5)
                    .padding(.horizontal, 14)
            }
        }
        .frame(maxWidth: isDesktopLayout ? 560 : .infinity)
        .background {
            let shape = RoundedRectangle(cornerRadius: 28, style: .continuous)
            ZStack {
                shape.fill(.regularMaterial)
                shape.fill(isDark ? Color(hex: 0x0E121A, alpha: 0.62) : Color(hex: 0xFFFFFF, alpha: 0.72))
            }
        }
        .overlay(
            RoundedRectangle(cornerRadius: 28, style: .continuous)
                .strokeBorder(.white.opacity(isDark ? 0.16 : 0.48), lineWidth: 1)
        )
        .shadow(color: .black.opacity(isDark ? 0.35 : 0.12), radius: 12, y: 4)
        .padding(.horizontal, 12)
    }
}
