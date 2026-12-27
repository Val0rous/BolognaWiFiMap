import Foundation
import Observation
import BolognaShared

/// `@Observable` Swift bridge wrapping the shared Kotlin Multiplatform `BolognaMapStore`.
@Observable
final class StoreBridge {
    let store: BolognaMapStore
    var state: BolognaUiState
    private var cancelObserver: (() -> Void)?

    init() {
        let api = BolognaApiClient(
            baseUrl: BolognaApiClient.companion.PROD_BASE_URL,
            statsBaseUrl: BolognaApiClient.companion.PROD_STATS_BASE_URL,
            http: PlatformContext.shared.createHttpClient(),
            cache: PlatformContext.shared.createDiskCache(),
            clientHeader: PlatformContext.shared.clientHeaderValue
        )
        let s = BolognaMapStore(
            api: api,
            storage: PlatformContext.shared.createKeyValueStorage()
        )
        self.store = s
        self.state = s.state.value as! BolognaUiState
        self.cancelObserver = s.observe { [weak self] nextState in
            DispatchQueue.main.async {
                self?.state = nextState
            }
        }
        s.start()
    }

    deinit {
        cancelObserver?()
        store.dispose()
    }
}
