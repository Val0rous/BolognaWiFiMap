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
        let s = BolognaMapStore()
        self.store = s
        self.state = s.state.value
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
