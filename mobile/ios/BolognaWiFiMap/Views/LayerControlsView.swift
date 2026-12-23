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
    let shareUrl: URL
    let shareTitle: String
    let onToggleLayerPicker: () -> Void
    let onCloseLayerPicker: () -> Void
    let onSelectMapStyle: (MapStyleType) -> Void
    let onZoomIn: () -> Void
    let onZoomOut: () -> Void
    let onToggle3d: () -> Void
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

                railButton(active: state.settings.is3d, accent: accent, action: onToggle3d) {
                    Text("3D")
                        .font(.system(size: 13, weight: .heavy, design: .rounded))
                        .foregroundStyle(state.settings.is3d ? .white : .primary)
                }

                if !isDesktopLayout {
                    ShareLink(item: shareUrl, subject: Text(shareTitle)) {
                        ZStack {
                            Circle()
                                .fill(.ultraThinMaterial)
                            Image(systemName: "square.and.arrow.up")
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundStyle(.primary)
                        }
                        .frame(width: 42, height: 42)
                        .overlay(Circle().strokeBorder(.white.opacity(isDark ? 0.16 : 0.45), lineWidth: 1))
                        .shadow(color: .black.opacity(isDark ? 0.35 : 0.12), radius: 8, y: 3)
                    }
                    .buttonStyle(.plain)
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
