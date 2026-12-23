import SwiftUI
import BolognaShared

@main
struct BolognaWiFiMapApp: App {
    @State private var bridge = StoreBridge()

    var body: some Scene {
        WindowGroup {
            ContentView(bridge: bridge)
                .preferredColorScheme(preferredScheme)
                .onOpenURL { url in
                    _ = bridge.store.applyDeepLink(rawUrl: url.absoluteString)
                }
        }
        .defaultSize(width: 1280, height: 840)
    }

    private var preferredScheme: ColorScheme? {
        switch bridge.state.settings.theme {
        case .light: return .light
        case .dark: return .dark
        default: return nil
        }
    }
}
