import SwiftUI
import BolognaShared

/// Exact port of Web's right control rail (`Layers.vue` + `pickers.scss`):
/// 1. Layers FAB (42pt circle) + 28pt Layer Picker card with real Light/Dark 64x64 PNG thumbnails
/// 2. Zoom `+` / `−` vertical capsule (42pt x 84pt)
/// 3. 3D FAB (42pt circle)
/// 4. Auto-hiding Compass FAB on mobile
struct LayerControlsView: View {
    let state: BolognaUiState
    let isDark: Bool
    let isDesktopLayout: Bool
    let bearing: Double
    let onToggleLayerPicker: () -> Void
    let onCloseLayerPicker: () -> Void
    let onSelectMapStyle: (MapStyleType) -> Void
    let onZoomIn: () -> Void
    let onZoomOut: () -> Void
    let onToggle3d: () -> Void
    let onShare: () -> Void
    let onResetNorth: () -> Void

    @State private var showCompass = false
    @State private var hideTask: Task<Void, Never>?

    private var isRotated: Bool {
        abs(((bearing.truncatingRemainder(dividingBy: 360) + 540).truncatingRemainder(dividingBy: 360)) - 180) > 1.5
    }

    var body: some View {
        let accent = ViewTheme.accent(for: state.view, dark: isDark)

        HStack(alignment: .top, spacing: 10) {
            if state.showLayerPicker {
                let backing = isDark ? Color(hex: 0x0E121A, alpha: 0.72) : Color(hex: 0xFFFFFF, alpha: 0.80)
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 12) {
                        Text(state.strings.mapStyleTitle)
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820))
                        Spacer(minLength: 12)
                        Button(action: onCloseLayerPicker) {
                            Image(systemName: "xmark")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(.primary)
                                .frame(width: 30, height: 30)
                                .background(Color.primary.opacity(0.10), in: Circle())
                        }
                        .buttonStyle(.plain)
                    }

                    HStack(spacing: 12) {
                        layerThumbnailTile(
                            label: state.strings.layerStreets,
                            imageName: isDark ? "streets_dark_96" : "streets_96",
                            style: .default_,
                            accent: accent
                        )
                        layerThumbnailTile(
                            label: state.strings.layerSatellite,
                            imageName: isDark ? "satellite_dark_96" : "satellite_96",
                            style: .satellite,
                            accent: accent
                        )
                        layerThumbnailTile(
                            label: state.strings.layerTerrain,
                            imageName: isDark ? "terrain_dark_96" : "terrain_96",
                            style: .terrain,
                            accent: accent
                        )
                    }
                }
                .fixedSize(horizontal: true, vertical: false)
                .padding(16)
                .background {
                    let shape = RoundedRectangle(cornerRadius: 28, style: .continuous)
                    ZStack {
                        shape.fill(.regularMaterial)
                        shape.fill(backing)
                    }
                }
                .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).strokeBorder(.white.opacity(isDark ? 0.16 : 0.45), lineWidth: 1))
                .shadow(color: .black.opacity(isDark ? 0.40 : 0.16), radius: 14, y: 5)
                .transition(.scale(scale: 0.94, anchor: .topTrailing).combined(with: .opacity))
            }

            VStack(spacing: 10) {
                railButton(active: state.showLayerPicker, accent: accent, action: onToggleLayerPicker) {
                    Image(systemName: "square.3.layers.3d")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(state.showLayerPicker ? .white : .primary)
                }

                // Zoom +/- vertical capsule matching Web MapLibre zoom control
                VStack(spacing: 0) {
                    Button(action: onZoomIn) {
                        Image(systemName: "plus")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundStyle(.primary)
                            .frame(width: 42, height: 42)
                    }
                    .buttonStyle(.plain)

                    Divider().frame(width: 24).opacity(0.5)

                    Button(action: onZoomOut) {
                        Image(systemName: "minus")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundStyle(.primary)
                            .frame(width: 42, height: 42)
                    }
                    .buttonStyle(.plain)
                }
                .background(.ultraThinMaterial, in: Capsule())
                .overlay(Capsule().strokeBorder(.white.opacity(isDark ? 0.16 : 0.45), lineWidth: 1))
                .shadow(color: .black.opacity(isDark ? 0.35 : 0.12), radius: 8, y: 3)

                railButton(active: false, accent: accent, action: onToggle3d) {
                    DimensionModeIconShape(is3d: state.settings.is3d)
                        .fill(.primary)
                        .frame(width: 24, height: 24)
                }
                .accessibilityLabel(state.strings.skyline3dLabel)

                if !isDesktopLayout {
                    railButton(active: false, accent: accent, action: onShare) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundStyle(.primary)
                    }
                    .accessibilityLabel(state.strings.shareMapTooltip)
                }

                if !isDesktopLayout && showCompass {
                    railButton(active: false, accent: accent, action: onResetNorth) {
                        Image(systemName: "location.north.fill")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(.red)
                            .rotationEffect(.degrees(-bearing))
                    }
                    .transition(.scale.combined(with: .opacity))
                }
            }
        }
        .onChange(of: isRotated) { _, rotated in
            hideTask?.cancel()
            if rotated {
                withAnimation(.spring(response: 0.25)) { showCompass = true }
            } else {
                hideTask = Task {
                    try? await Task.sleep(for: .seconds(2.2))
                    if !Task.isCancelled {
                        await MainActor.run {
                            withAnimation(.easeOut(duration: 0.25)) { showCompass = false }
                        }
                    }
                }
            }
        }
    }

    private func railButton<Content: View>(
        active: Bool,
        accent: Color,
        action: @escaping () -> Void,
        @ViewBuilder content: () -> Content
    ) -> some View {
        Button(action: action) {
            ZStack {
                Circle()
                    .fill(active ? AnyShapeStyle(accent) : AnyShapeStyle(.ultraThinMaterial))
                    .frame(width: 42, height: 42)
                    .overlay(Circle().strokeBorder(.white.opacity(isDark ? 0.16 : 0.45), lineWidth: 1))
                content()
            }
            .shadow(color: .black.opacity(isDark ? 0.35 : 0.12), radius: 8, y: 3)
        }
        .buttonStyle(.plain)
    }

    private func layerThumbnailTile(label: String, imageName: String, style: MapStyleType, accent: Color) -> some View {
        let selected = state.mapStyle == style
        return Button {
            onSelectMapStyle(style)
        } label: {
            VStack(spacing: 6) {
                Image(imageName)
                    .resizable()
                    .scaledToFill()
                    .frame(width: 64, height: 64)
                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .padding(selected ? 3 : 0)
                    .overlay(
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .strokeBorder(selected ? accent : .clear, lineWidth: 3)
                    )

                Text(label)
                    .font(.system(size: 12, weight: selected ? .bold : .semibold))
                    .foregroundStyle(selected ? accent : (isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656)))
            }
            .frame(width: 68)
        }
        .buttonStyle(.plain)
    }
}

/// Exact Google Material Symbols Rounded `3d_2` / `2d_2` glyph vectors (`960x960` grid)
/// matching Web and Android while keeping crisp native `.primary` rendering on iOS.
private struct DimensionModeIconShape: Shape {
    let is3d: Bool

    func path(in rect: CGRect) -> Path {
        let sx = rect.width / 960.0
        let sy = rect.height / 960.0
        func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
            CGPoint(x: rect.minX + x * sx, y: rect.minY + y * sy)
        }

        var p = Path()
        if is3d {
            p.move(to: pt(530, 681))
            p.addQuadCurve(to: pt(501.5, 669.5), control: pt(513, 681))
            p.addQuadCurve(to: pt(490, 641), control: pt(490, 658))
            p.addLine(to: pt(490, 320))
            p.addQuadCurve(to: pt(501.5, 291.5), control: pt(490, 303))
            p.addQuadCurve(to: pt(530, 280), control: pt(513, 280))
            p.addLine(to: pt(623, 280))
            p.addQuadCurve(to: pt(771.5, 331.5), control: pt(720, 280))
            p.addQuadCurve(to: pt(823, 480), control: pt(823, 383))
            p.addQuadCurve(to: pt(771, 629), control: pt(823, 577))
            p.addQuadCurve(to: pt(623, 681), control: pt(719, 681))
            p.addLine(to: pt(530, 681))
            p.closeSubpath()

            p.move(to: pt(565, 609))
            p.addLine(to: pt(620, 609))
            p.addQuadCurve(to: pt(717, 577.5), control: pt(686, 609))
            p.addQuadCurve(to: pt(748, 480), control: pt(748, 546))
            p.addQuadCurve(to: pt(717, 382.5), control: pt(748, 414))
            p.addQuadCurve(to: pt(620, 351), control: pt(686, 351))
            p.addLine(to: pt(565, 351))
            p.addLine(to: pt(565, 609))
            p.closeSubpath()

            p.move(to: pt(276, 690))
            p.addQuadCurve(to: pt(198, 672.5), control: pt(231, 690))
            p.addQuadCurve(to: pt(149, 620), control: pt(165, 655))
            p.addQuadCurve(to: pt(148, 591), control: pt(142, 606))
            p.addQuadCurve(to: pt(168, 569), control: pt(154, 576))
            p.addQuadCurve(to: pt(196.5, 567.5), control: pt(182, 562))
            p.addQuadCurve(to: pt(219, 587), control: pt(211, 573))
            p.addQuadCurve(to: pt(241.5, 611.5), control: pt(227, 603))
            p.addQuadCurve(to: pt(276, 620), control: pt(256, 620))
            p.addQuadCurve(to: pt(321, 604.5), control: pt(304, 620))
            p.addQuadCurve(to: pt(338, 562), control: pt(338, 589))
            p.addQuadCurve(to: pt(320, 519), control: pt(338, 536))
            p.addQuadCurve(to: pt(269, 502), control: pt(302, 502))
            p.addLine(to: pt(267, 502))
            p.addQuadCurve(to: pt(244, 493), control: pt(253, 502))
            p.addQuadCurve(to: pt(235, 470), control: pt(235, 484))
            p.addQuadCurve(to: pt(244, 447), control: pt(235, 456))
            p.addQuadCurve(to: pt(267, 438), control: pt(253, 438))
            p.addQuadCurve(to: pt(312, 424), control: pt(297, 438))
            p.addQuadCurve(to: pt(327, 387), control: pt(327, 410))
            p.addQuadCurve(to: pt(312.5, 350.5), control: pt(327, 364))
            p.addQuadCurve(to: pt(274, 337), control: pt(298, 337))
            p.addQuadCurve(to: pt(243, 345), control: pt(256, 337))
            p.addQuadCurve(to: pt(222, 367), control: pt(230, 353))
            p.addQuadCurve(to: pt(201, 385), control: pt(215, 381))
            p.addQuadCurve(to: pt(173, 382), control: pt(187, 389))
            p.addQuadCurve(to: pt(155, 361), control: pt(159, 375))
            p.addQuadCurve(to: pt(158, 333), control: pt(151, 347))
            p.addQuadCurve(to: pt(172.5, 311.5), control: pt(164, 321))
            p.addQuadCurve(to: pt(192, 294), control: pt(181, 302))
            p.addQuadCurve(to: pt(229, 277), control: pt(208, 283))
            p.addQuadCurve(to: pt(275, 271), control: pt(250, 271))
            p.addQuadCurve(to: pt(364.5, 298.5), control: pt(330, 271))
            p.addQuadCurve(to: pt(399, 379), control: pt(399, 326))
            p.addQuadCurve(to: pt(385.5, 429.5), control: pt(399, 409))
            p.addQuadCurve(to: pt(350, 464), control: pt(372, 450))
            p.addLine(to: pt(350, 468))
            p.addQuadCurve(to: pt(396, 507), control: pt(380, 479))
            p.addQuadCurve(to: pt(412, 568), control: pt(412, 535))
            p.addQuadCurve(to: pt(374.5, 658.5), control: pt(412, 627))
            p.addQuadCurve(to: pt(276, 690), control: pt(337, 690))
            p.closeSubpath()
        } else {
            p.move(to: pt(376, 681))
            p.addLine(to: pt(172, 681))
            p.addQuadCurve(to: pt(154, 674), control: pt(161, 681))
            p.addQuadCurve(to: pt(147, 656), control: pt(147, 667))
            p.addLine(to: pt(147, 624))
            p.addQuadCurve(to: pt(148.5, 613.5), control: pt(147, 619))
            p.addQuadCurve(to: pt(155, 605), control: pt(150, 608))
            p.addQuadCurve(to: pt(239.5, 536.5), control: pt(206, 564))
            p.addQuadCurve(to: pt(292, 482), control: pt(273, 509))
            p.addQuadCurve(to: pt(316, 440.5), control: pt(308, 460))
            p.addQuadCurve(to: pt(324, 394), control: pt(324, 421))
            p.addQuadCurve(to: pt(307, 354.5), control: pt(324, 371))
            p.addQuadCurve(to: pt(266, 338), control: pt(290, 338))
            p.addQuadCurve(to: pt(236.5, 347.5), control: pt(249, 338))
            p.addQuadCurve(to: pt(216, 371), control: pt(224, 357))
            p.addQuadCurve(to: pt(195.5, 389), control: pt(209, 384))
            p.addQuadCurve(to: pt(169, 388), control: pt(182, 394))
            p.addQuadCurve(to: pt(152, 366), control: pt(155, 381))
            p.addQuadCurve(to: pt(155, 337), control: pt(149, 351))
            p.addQuadCurve(to: pt(200.5, 287.5), control: pt(169, 305))
            p.addQuadCurve(to: pt(266, 270), control: pt(232, 270))
            p.addQuadCurve(to: pt(363.5, 302), control: pt(329, 270))
            p.addQuadCurve(to: pt(398, 392), control: pt(398, 334))
            p.addQuadCurve(to: pt(384, 461), control: pt(398, 429))
            p.addQuadCurve(to: pt(348, 522), control: pt(370, 493))
            p.addQuadCurve(to: pt(301.5, 572.5), control: pt(325, 553))
            p.addQuadCurve(to: pt(249, 614), control: pt(278, 592))
            p.addLine(to: pt(251, 617))
            p.addLine(to: pt(376, 617))
            p.addQuadCurve(to: pt(399, 626), control: pt(390, 617))
            p.addQuadCurve(to: pt(408, 649), control: pt(408, 635))
            p.addQuadCurve(to: pt(399, 672), control: pt(408, 663))
            p.addQuadCurve(to: pt(376, 681), control: pt(390, 681))
            p.closeSubpath()

            p.move(to: pt(528, 680))
            p.addQuadCurve(to: pt(499.5, 668.5), control: pt(511, 680))
            p.addQuadCurve(to: pt(488, 640), control: pt(488, 657))
            p.addLine(to: pt(488, 319))
            p.addQuadCurve(to: pt(499.5, 290.5), control: pt(488, 302))
            p.addQuadCurve(to: pt(528, 279), control: pt(511, 279))
            p.addLine(to: pt(622, 279))
            p.addQuadCurve(to: pt(770.5, 331), control: pt(719, 279))
            p.addQuadCurve(to: pt(822, 480), control: pt(822, 383))
            p.addQuadCurve(to: pt(770, 628.5), control: pt(822, 577))
            p.addQuadCurve(to: pt(622, 680), control: pt(718, 680))
            p.addLine(to: pt(528, 680))
            p.closeSubpath()

            p.move(to: pt(564, 608))
            p.addLine(to: pt(618, 608))
            p.addQuadCurve(to: pt(715.5, 577), control: pt(684, 608))
            p.addQuadCurve(to: pt(747, 480), control: pt(747, 546))
            p.addQuadCurve(to: pt(715.5, 382.5), control: pt(747, 414))
            p.addQuadCurve(to: pt(618, 351), control: pt(684, 351))
            p.addLine(to: pt(564, 351))
            p.addLine(to: pt(564, 608))
            p.closeSubpath()
        }
        return p
    }
}
