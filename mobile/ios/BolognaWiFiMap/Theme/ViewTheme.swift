import SwiftUI
import BolognaShared

enum ViewTheme {
    static let rossoBologna = Color(hex: 0xA6192E)
    static let fromBadge = Color(hex: 0x10B981)
    static let toBadge = Color(hex: 0xEF4444)

    static func accent(for view: ViewType, dark: Bool) -> Color {
        switch view {
        case .areas: return Color(hex: dark ? 0x64B5F6 : 0x1E88E5)
        case .crowding: return Color(hex: dark ? 0xFFB74D : 0xFB8C00)
        case .attendance: return Color(hex: dark ? 0xEF6C6A : 0xE53935)
        case .movements: return Color(hex: dark ? 0xB39DDB : 0x673AB7)
        case .medians: return Color(hex: dark ? 0xF48FB1 : 0xD81B60)
        default: return Color(hex: dark ? 0x64B5F6 : 0x1E88E5)
        }
    }

    static func container(for view: ViewType, dark: Bool) -> Color {
        switch view {
        case .areas: return Color(hex: dark ? 0x123C69 : 0xD6EAFF)
        case .crowding: return Color(hex: dark ? 0x5C3300 : 0xFFE0B2)
        case .attendance: return Color(hex: dark ? 0x631618 : 0xFFCDD2)
        case .movements: return Color(hex: dark ? 0x381F6E : 0xDFD3F8)
        case .medians: return Color(hex: dark ? 0x5C1434 : 0xFFD6E7)
        default: return Color(hex: dark ? 0x123C69 : 0xD6EAFF)
        }
    }

    static func onContainer(for view: ViewType, dark: Bool) -> Color {
        switch view {
        case .areas: return Color(hex: dark ? 0xCCE6FF : 0x083B72)
        case .crowding: return Color(hex: dark ? 0xFFE2BC : 0x663000)
        case .attendance: return Color(hex: dark ? 0xFFD8D9 : 0x6E0F10)
        case .movements: return Color(hex: dark ? 0xE8DDFF : 0x2E1065)
        case .medians: return Color(hex: dark ? 0xFFD6E7 : 0x5E0B2B)
        default: return Color(hex: dark ? 0xCCE6FF : 0x083B72)
        }
    }

    static func sfSymbol(for view: ViewType) -> String {
        switch view {
        case .areas: return "map.fill"
        case .crowding: return "person.3.fill"
        case .attendance: return "shoeprints.fill"
        case .movements: return "figure.walk"
        case .medians: return "timer"
        default: return "map.fill"
        }
    }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }

    init?(hexString: String) {
        let cleaned = hexString.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "#", with: "")
        guard cleaned.count == 6, let val = UInt32(cleaned, radix: 16) else { return nil }
        self.init(hex: val)
    }
}
