import SwiftUI
import BolognaShared

/// Google Earth-style draggable desktop compass for macOS & iPad landscape (bottom-right corner).
/// Drag circularly around the ring to rotate the map bearing; tap to smoothly reset North.
struct DesktopCompassView: View {
    let bearing: Double
    let isDark: Bool
    let accent: Color
    let onSetBearing: (Double) -> Void
    let onResetNorth: () -> Void

    @State private var dragStartAngle: Double?
    @State private var dragStartBearing: Double = 0
    @State private var didDrag = false

    private let size: CGFloat = 78

    var body: some View {
        ZStack {
            Circle()
                .fill(.ultraThinMaterial)
                .frame(width: size, height: size)
                .overlay(
                    Circle().strokeBorder(.white.opacity(isDark ? 0.16 : 0.5), lineWidth: 1.2)
                )
                .shadow(color: .black.opacity(isDark ? 0.45 : 0.16), radius: 14, y: 4)

            // Rotating compass rose (ticks + cardinal points + red North pointer)
            ZStack {
                ForEach(0..<12, id: \.self) { i in
                    Rectangle()
                        .fill(Color.secondary.opacity(i % 3 == 0 ? 0.55 : 0.25))
                        .frame(width: i % 3 == 0 ? 1.5 : 1, height: i % 3 == 0 ? 6 : 4)
                        .offset(y: -(size / 2 - 7))
                        .rotationEffect(.degrees(Double(i) * 30))
                }

                // North / South diamond needle
                VStack(spacing: 1) {
                    Text("N")
                        .font(.system(size: 10, weight: .black, design: .rounded))
                        .foregroundStyle(.red)
                    Image(systemName: "arrowtriangle.up.fill")
                        .font(.system(size: 11))
                        .foregroundStyle(.red)
                    Image(systemName: "arrowtriangle.down.fill")
                        .font(.system(size: 11))
                        .foregroundStyle(.secondary.opacity(0.6))
                }
            }
            .rotationEffect(.degrees(-bearing))
        }
        .contentShape(Circle())
        .gesture(
            DragGesture(minimumDistance: 0)
                .onChanged { value in
                    let center = CGPoint(x: size / 2, y: size / 2)
                    let dx = value.location.x - center.x
                    let dy = value.location.y - center.y
                    let angle = atan2(dy, dx) * 180 / .pi

                    if dragStartAngle == nil {
                        dragStartAngle = angle
                        dragStartBearing = bearing
                        didDrag = false
                    } else if hypot(value.translation.width, value.translation.height) > 4 {
                        didDrag = true
                        let delta = angle - (dragStartAngle ?? angle)
                        var next = (dragStartBearing - delta).truncatingRemainder(dividingBy: 360)
                        if next < 0 { next += 360 }
                        onSetBearing(next)
                    }
                }
                .onEnded { _ in
                    if !didDrag {
                        onResetNorth()
                    }
                    dragStartAngle = nil
                    didDrag = false
                }
        )
    }
}
