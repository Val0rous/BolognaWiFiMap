import SwiftUI
import CoreLocation
import MapLibre
import BolognaShared

/// Native iOS `MLNMapView` bridge consuming our shared KMP `MapStyleBuilder` & `MapDataBuilder`
/// with native `pmtiles://`, 60fps `CADisplayLink` ambient/packet updates, bearing-preserving
/// selection zoom, camera restore on close, and polygon-centered FROM/TO pins.
struct BolognaMapView: UIViewRepresentable {
    let state: BolognaUiState
    let isDark: Bool
    let isDesktopLayout: Bool
    let resetNorthToken: Int
    let zoomInToken: Int
    let zoomOutToken: Int
    let requestedBearing: Double?
    let requestedBearingToken: Int
    let onBearingChanged: (Double) -> Void
    let onSelectArea: (String) -> Void
    let onSelectMovement: (String, String) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> MLNMapView {
        // Inject Referer & X-Bologna-Client headers into MapLibre's URLSession for tiles.valorous.dev WAF
        let sessionCfg = URLSessionConfiguration.default
        sessionCfg.httpAdditionalHeaders = [
            "Referer": "https://bolognawifimap.valorous.dev/",
            "X-Bologna-Client": "ios",
        ]
        MLNNetworkConfiguration.sharedManager.sessionConfiguration = sessionCfg

        let mapView = MLNMapView(frame: .zero)
        mapView.delegate = context.coordinator
        mapView.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        mapView.allowsRotating = true
        mapView.allowsTilting = true
        mapView.compassView.isHidden = true
        mapView.logoView.isHidden = true
        mapView.attributionButton.isHidden = true

        mapView.setCenter(
            CLLocationCoordinate2D(latitude: GeoMath.shared.BOLOGNA_LAT, longitude: GeoMath.shared.BOLOGNA_LON),
            zoomLevel: GeoMath.shared.DEFAULT_ZOOM,
            animated: false
        )

        let tap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleMapTap(_:)))
        mapView.addGestureRecognizer(tap)

        context.coordinator.mapView = mapView
        context.coordinator.applyStyleIfNeeded(state: state, isDark: isDark)
        context.coordinator.startDisplayLink()
        return mapView
    }

    func updateUIView(_ mapView: MLNMapView, context: Context) {
        context.coordinator.parent = self
        context.coordinator.latestState = state
        context.coordinator.applyStyleIfNeeded(state: state, isDark: isDark)
        context.coordinator.pushGeoJson(state: state)
        context.coordinator.handleSelectionCamera(state: state)
        context.coordinator.handleResetNorth(token: resetNorthToken)
        context.coordinator.handleZoom(inToken: zoomInToken, outToken: zoomOutToken)
        context.coordinator.handleRequestedBearing(bearing: requestedBearing, token: requestedBearingToken)
        context.coordinator.handleCameraRestore(token: Int(state.cameraRestoreToken))
    }

    static func dismantleUIView(_ uiView: MLNMapView, coordinator: Coordinator) {
        coordinator.stopDisplayLink()
    }

    final class Coordinator: NSObject, MLNMapViewDelegate {
        var parent: BolognaMapView
        weak var mapView: MLNMapView?
        var latestState: BolognaUiState

        private var lastStyleKey: String = ""
        private var styleReady: Bool = false
        private var lastResetNorthToken: Int = 0
        private var lastZoomInToken: Int = 0
        private var lastZoomOutToken: Int = 0
        private var lastBearingToken: Int = 0
        private var lastRestoreToken: Int = 0
        private var lastSelectionKey: String = ""
        private var savedCamera: MLNMapCamera?

        private var displayLink: CADisplayLink?
        private var animStartTime: CFTimeInterval = CACurrentMediaTime()
        private var lastAnimPush: CFTimeInterval = 0

        private var fromDotView: UIView?
        private var toDotView: UIView?
        private var fromPillView: UIView?
        private var toPillView: UIView?

        init(_ parent: BolognaMapView) {
            self.parent = parent
            self.latestState = parent.state
        }

        private func clearEndpointOverlays() {
            fromDotView?.removeFromSuperview(); fromDotView = nil
            toDotView?.removeFromSuperview(); toDotView = nil
            fromPillView?.removeFromSuperview(); fromPillView = nil
            toPillView?.removeFromSuperview(); toPillView = nil
        }

        private func makeDotView(color: UIColor) -> UIView {
            let dot = UIView(frame: CGRect(x: 0, y: 0, width: 14, height: 14))
            dot.backgroundColor = color
            dot.layer.cornerRadius = 7
            dot.layer.borderColor = UIColor.white.cgColor
            dot.layer.borderWidth = 2.5
            dot.layer.shadowColor = UIColor.black.cgColor
            dot.layer.shadowOpacity = 0.35
            dot.layer.shadowRadius = 4
            dot.isUserInteractionEnabled = false
            return dot
        }

        private func makePillView(badge: String, badgeColor: UIColor, zoneName: String) -> UIView {
            let container = UIVisualEffectView(effect: UIBlurEffect(style: .systemUltraThinMaterial))
            container.layer.cornerRadius = 12
            container.clipsToBounds = true
            container.isUserInteractionEnabled = false

            let badgeLbl = UILabel()
            badgeLbl.text = badge
            badgeLbl.font = .systemFont(ofSize: 9, weight: .bold)
            badgeLbl.textColor = .white
            badgeLbl.backgroundColor = badgeColor
            badgeLbl.textAlignment = .center
            badgeLbl.layer.cornerRadius = 7
            badgeLbl.clipsToBounds = true
            badgeLbl.translatesAutoresizingMaskIntoConstraints = false

            let nameLbl = UILabel()
            nameLbl.text = zoneName
            nameLbl.font = .systemFont(ofSize: 11, weight: .semibold)
            nameLbl.textColor = .label
            nameLbl.lineBreakMode = .byTruncatingTail
            nameLbl.translatesAutoresizingMaskIntoConstraints = false

            container.contentView.addSubview(badgeLbl)
            container.contentView.addSubview(nameLbl)
            NSLayoutConstraint.activate([
                badgeLbl.leadingAnchor.constraint(equalTo: container.contentView.leadingAnchor, constant: 6),
                badgeLbl.centerYAnchor.constraint(equalTo: container.contentView.centerYAnchor),
                badgeLbl.widthAnchor.constraint(equalToConstant: 44),
                badgeLbl.heightAnchor.constraint(equalToConstant: 15),
                nameLbl.leadingAnchor.constraint(equalTo: badgeLbl.trailingAnchor, constant: 5),
                nameLbl.trailingAnchor.constraint(equalTo: container.contentView.trailingAnchor, constant: -8),
                nameLbl.centerYAnchor.constraint(equalTo: container.contentView.centerYAnchor),
                nameLbl.widthAnchor.constraint(lessThanOrEqualToConstant: 145),
                container.contentView.heightAnchor.constraint(equalToConstant: 24),
            ])
            let size = container.contentView.systemLayoutSizeFitting(UIView.layoutFittingCompressedSize)
            container.frame = CGRect(origin: .zero, size: CGSize(width: max(80, size.width), height: 24))
            return container
        }

        func refreshEndpointOverlays(state: BolognaUiState) {
            guard let mapView else { return }
            guard let fromArea = state.selectedFromArea, let toArea = state.selectedToArea else {
                clearEndpointOverlays()
                return
            }
            let fPt = mapView.convert(CLLocationCoordinate2D(latitude: fromArea.latitude, longitude: fromArea.longitude), toPointTo: mapView)
            let tPt = mapView.convert(CLLocationCoordinate2D(latitude: toArea.latitude, longitude: toArea.longitude), toPointTo: mapView)

            if fromDotView == nil {
                let fd = makeDotView(color: UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 1))
                let td = makeDotView(color: UIColor(red: 0.94, green: 0.27, blue: 0.27, alpha: 1))
                let fp = makePillView(badge: state.strings.fromBadge, badgeColor: UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 1), zoneName: fromArea.zoneName)
                let tp = makePillView(badge: state.strings.toBadge, badgeColor: UIColor(red: 0.94, green: 0.27, blue: 0.27, alpha: 1), zoneName: toArea.zoneName)
                mapView.addSubview(fd); mapView.addSubview(td)
                mapView.addSubview(fp); mapView.addSubview(tp)
                fromDotView = fd; toDotView = td; fromPillView = fp; toPillView = tp
            }

            let fromAbove = fPt.y <= tPt.y
            fromDotView?.center = fPt
            toDotView?.center = tPt
            fromPillView?.center = CGPoint(x: fPt.x, y: fPt.y + (fromAbove ? -24 : 24))
            toPillView?.center = CGPoint(x: tPt.x, y: tPt.y + (fromAbove ? 24 : -24))
        }

        func startDisplayLink() {
            let link = CADisplayLink(target: self, selector: #selector(tickAnimation(_:)))
            link.preferredFrameRateRange = CAFrameRateRange(minimum: 24, maximum: 60, preferred: 30)
            link.add(to: .main, forMode: .common)
            displayLink = link
        }

        func stopDisplayLink() {
            displayLink?.invalidate()
            displayLink = nil
        }

        @objc private func tickAnimation(_ link: CADisplayLink) {
            guard styleReady, let mapView, let style = mapView.style else { return }
            let now = CACurrentMediaTime()
            guard now - lastAnimPush >= 0.033 else { return }
            lastAnimPush = now

            if !latestState.settings.ambientAnimations {
                setSourceGeoJson(style: style, id: MapStyleBuilder.shared.AMBIENT_SOURCE, json: MapDataBuilder.shared.EMPTY_FEATURE_COLLECTION)
                setSourceGeoJson(style: style, id: MapStyleBuilder.shared.PACKETS_SOURCE, json: MapDataBuilder.shared.EMPTY_FEATURE_COLLECTION)
                return
            }

            let elapsed = now - animStartTime
            let ambJson = MapDataBuilder.shared.buildAmbientFrameGeoJson(
                pulses: latestState.activePulses,
                view: latestState.view,
                elapsedSeconds: elapsed
            )
            let pktJson = MapDataBuilder.shared.buildPacketsFrameGeoJson(
                arcs: latestState.activeArcs,
                elapsedSeconds: elapsed
            )
            setSourceGeoJson(style: style, id: MapStyleBuilder.shared.AMBIENT_SOURCE, json: ambJson)
            setSourceGeoJson(style: style, id: MapStyleBuilder.shared.PACKETS_SOURCE, json: pktJson)
        }

        func applyStyleIfNeeded(state: BolognaUiState, isDark: Bool) {
            guard let mapView else { return }
            let key = "\(state.mapStyle.name)-\(isDark)-\(state.settings.is3d)"
            guard key != lastStyleKey else { return }
            lastStyleKey = key
            styleReady = false

            let styleJson = MapStyleBuilder.shared.buildStyleJson(
                mapStyle: state.mapStyle,
                dark: isDark,
                is3d: state.settings.is3d
            )
            // Write style JSON to a temp file URL for MLNMapView.styleURL
            let tmpUrl = FileManager.default.temporaryDirectory.appendingPathComponent("bwfm_style_\(key).json")
            try? styleJson.data(using: .utf8)?.write(to: tmpUrl, options: .atomic)
            mapView.styleURL = tmpUrl

            // Smooth pitch transition on 2D <-> 3D toggle
            let cam = mapView.camera
            cam.pitch = state.settings.is3d ? 52.0 : 0.0
            mapView.setCamera(cam, withDuration: 0.5, animationTimingFunction: nil)
        }

        func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) {
            styleReady = true
            pushGeoJson(state: latestState)
        }

        func mapViewRegionIsChanging(_ mapView: MLNMapView) {
            parent.onBearingChanged(mapView.direction)
            refreshEndpointOverlays(state: latestState)
        }

        func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) {
            parent.onBearingChanged(mapView.direction)
            refreshEndpointOverlays(state: latestState)
        }

        func pushGeoJson(state: BolognaUiState) {
            guard styleReady, let style = mapView?.style else { return }
            setSourceGeoJson(style: style, id: MapStyleBuilder.shared.AREAS_SOURCE, json: state.areasGeoJson)
            setSourceGeoJson(style: style, id: MapStyleBuilder.shared.MOVEMENTS_SOURCE, json: state.movementsGeoJson)
            refreshEndpointOverlays(state: state)
        }

        private func setSourceGeoJson(style: MLNStyle, id: String, json: String) {
            guard let source = style.source(withIdentifier: id) as? MLNShapeSource,
                  let data = json.data(using: .utf8),
                  let shape = try? MLNShape(data: data, encoding: String.Encoding.utf8.rawValue) else {
                return
            }
            source.shape = shape
        }

        func handleResetNorth(token: Int) {
            guard token != lastResetNorthToken, let mapView else { return }
            lastResetNorthToken = token
            mapView.setDirection(0, animated: true)
        }

        func handleZoom(inToken: Int, outToken: Int) {
            guard let mapView else { return }
            if inToken != lastZoomInToken {
                lastZoomInToken = inToken
                mapView.setZoomLevel(mapView.zoomLevel + 1, animated: true)
            }
            if outToken != lastZoomOutToken {
                lastZoomOutToken = outToken
                mapView.setZoomLevel(max(1, mapView.zoomLevel - 1), animated: true)
            }
        }

        func handleRequestedBearing(bearing: Double?, token: Int) {
            guard token != lastBearingToken, let bearing, let mapView else { return }
            lastBearingToken = token
            mapView.setDirection(bearing, animated: false)
        }

        func handleSelectionCamera(state: BolognaUiState) {
            guard let mapView else { return }
            let selKey = "\(state.selectedAreaId ?? "")|\(state.selectedMovement?.fromId ?? "")->\(state.selectedMovement?.toId ?? "")"
            guard selKey != lastSelectionKey else { return }
            lastSelectionKey = selKey
            clearEndpointOverlays()
            refreshEndpointOverlays(state: state)

            let area = state.selectedArea
            let fromArea = state.selectedFromArea
            let toArea = state.selectedToArea
            guard area != nil || (fromArea != nil && toArea != nil) else { return }

            if savedCamera == nil {
                savedCamera = mapView.camera.copy() as? MLNMapCamera
            }

            let preservedHeading = mapView.camera.heading
            let preservedPitch = mapView.camera.pitch
            // Desktop centers horizontally across the total viewport width (matching Web desktop parity);
            // Mobile leaves extra room at the bottom for the Details sheet.
            let insets = parent.isDesktopLayout
                ? UIEdgeInsets(top: 100, left: 80, bottom: 168, right: 80)
                : UIEdgeInsets(top: 96, left: 44, bottom: 320, right: 44)

            if let area {
                var minLat = area.latitude, maxLat = area.latitude
                var minLon = area.longitude, maxLon = area.longitude
                for pt in area.coordinates {
                    if pt.count >= 2 {
                        let lat = pt[0].doubleValue
                        let lon = pt[1].doubleValue
                        minLat = min(minLat, lat); maxLat = max(maxLat, lat)
                        minLon = min(minLon, lon); maxLon = max(maxLon, lon)
                    }
                }
                let bounds = MLNCoordinateBounds(
                    sw: CLLocationCoordinate2D(latitude: minLat, longitude: minLon),
                    ne: CLLocationCoordinate2D(latitude: maxLat, longitude: maxLon)
                )
                let fitted = mapView.cameraThatFitsCoordinateBounds(bounds, edgePadding: insets)
                fitted.heading = preservedHeading
                fitted.pitch = preservedPitch
                mapView.setCamera(fitted, withDuration: 0.55, animationTimingFunction: nil)
            } else if let fromArea, let toArea {
                let bounds = MLNCoordinateBounds(
                    sw: CLLocationCoordinate2D(latitude: min(fromArea.latitude, toArea.latitude), longitude: min(fromArea.longitude, toArea.longitude)),
                    ne: CLLocationCoordinate2D(latitude: max(fromArea.latitude, toArea.latitude), longitude: max(fromArea.longitude, toArea.longitude))
                )
                let fitted = mapView.cameraThatFitsCoordinateBounds(bounds, edgePadding: insets)
                fitted.heading = preservedHeading
                fitted.pitch = preservedPitch
                mapView.setCamera(fitted, withDuration: 0.55, animationTimingFunction: nil)
            }
        }

        func handleCameraRestore(token: Int) {
            guard token != lastRestoreToken, let mapView else { return }
            lastRestoreToken = token
            guard let prev = savedCamera else { return }
            savedCamera = nil
            mapView.setCamera(prev, withDuration: 0.5, animationTimingFunction: nil)
        }

        private var cachedHeightsGeoJson: String = ""
        private var cachedHeights: [String: Double] = [:]

        @objc func handleMapTap(_ gesture: UITapGestureRecognizer) {
            guard let mapView else { return }
            let pt = gesture.location(in: mapView)
            let hitRect = CGRect(x: pt.x - 14, y: pt.y - 14, width: 28, height: 28)

            // 1. Check movement lines first (14pt hit tolerance)
            let movFeatures = mapView.visibleFeatures(
                in: hitRect,
                styleLayerIdentifiers: [
                    MapStyleBuilder.shared.LAYER_MOVEMENTS_SELECTED_LINE,
                    MapStyleBuilder.shared.LAYER_MOVEMENTS_LINE,
                ]
            )
            if let mov = movFeatures.first,
               let fromId = mov.attribute(forKey: "from_id") as? String,
               let toId = mov.attribute(forKey: "to_id") as? String,
               !fromId.isEmpty, !toId.isEmpty {
                parent.onSelectMovement(fromId, toId)
                return
            }

            // 2. 3D fill-extrusion volume hit-test (roof + side walls + base, depth-sorted).
            // MapLibre Native only hit-tests fill-extrusion at ground level (z = 0), so tapping
            // tall or short 3D towers above their base requires 3D prism projection.
            if latestState.settings.is3d && mapView.camera.pitch > 0.5 {
                if let extrudedId = findExtrudedAreaAtPoint(tap: pt, mapView: mapView, state: latestState) {
                    parent.onSelectArea(extrudedId)
                    return
                }
            }

            // 3. Exact ground footprint hit
            let areaFeatures = mapView.visibleFeatures(
                at: pt,
                styleLayerIdentifiers: [
                    MapStyleBuilder.shared.LAYER_AREAS_EXTRUSION,
                    MapStyleBuilder.shared.LAYER_AREAS_FILL,
                ]
            )
            if let area = areaFeatures.first,
               let zoneId = area.attribute(forKey: "zone_id") as? String,
               !zoneId.isEmpty {
                parent.onSelectArea(zoneId)
                return
            }

            // 4. Small-area proximity halo (±10pt, matching Web's findAreaAtPoint)
            let nearRect = CGRect(x: pt.x - 10, y: pt.y - 10, width: 20, height: 20)
            let nearby = mapView.visibleFeatures(
                in: nearRect,
                styleLayerIdentifiers: [
                    MapStyleBuilder.shared.LAYER_AREAS_EXTRUSION,
                    MapStyleBuilder.shared.LAYER_AREAS_FILL,
                ]
            )
            if !nearby.isEmpty {
                let areaById = Dictionary(uniqueKeysWithValues: latestState.areas.map { ($0.zoneId, $0) })
                var bestId: String?
                var bestDistSq = Double.infinity
                for feat in nearby {
                    guard let id = feat.attribute(forKey: "zone_id") as? String,
                          let a = areaById[id] else { continue }
                    let projected = mapView.convert(
                        CLLocationCoordinate2D(latitude: a.latitude, longitude: a.longitude),
                        toPointTo: mapView
                    )
                    let dx = Double(projected.x - pt.x)
                    let dy = Double(projected.y - pt.y)
                    let d2 = dx * dx + dy * dy
                    if d2 < bestDistSq {
                        bestDistSq = d2
                        bestId = id
                    }
                }
                if let bestId {
                    parent.onSelectArea(bestId)
                }
            }
        }

        private func parseExtrusionHeights(_ geoJson: String) -> [String: Double] {
            if geoJson == cachedHeightsGeoJson && !cachedHeights.isEmpty {
                return cachedHeights
            }
            guard let data = geoJson.data(using: .utf8),
                  let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let features = obj["features"] as? [[String: Any]] else {
                return [:]
            }
            var out: [String: Double] = [:]
            out.reserveCapacity(features.count)
            for feat in features {
                guard let props = feat["properties"] as? [String: Any],
                      let id = props["zone_id"] as? String,
                      let h = (props["extrusionHeight"] as? NSNumber)?.doubleValue,
                      h.isFinite, h > 0 else { continue }
                out[id] = h
            }
            cachedHeightsGeoJson = geoJson
            cachedHeights = out
            return out
        }

        /// Exact 3D perspective prism hit-testing for MapLibre Native `fill-extrusion` polygons.
        /// Tests the projected roof, every side wall quad, and base footprint, returning the frontmost
        /// (smallest camera depth) elevated zone containing `tap`.
        private func findExtrudedAreaAtPoint(tap: CGPoint, mapView: MLNMapView, state: BolognaUiState) -> String? {
            let viewW = Double(mapView.bounds.width)
            let viewH = Double(mapView.bounds.height)
            let pitchDeg = Double(mapView.camera.pitch)
            guard viewW > 1, viewH > 1, pitchDeg > 0.5, !state.areas.isEmpty else { return nil }

            let heights = parseExtrusionHeights(state.areasGeoJson)
            guard !heights.isEmpty else { return nil }

            // Empirical horizontal scale calibration at camera center (exact across zoom, heading, scale)
            let center = mapView.camera.centerCoordinate
            let headingRad = Double(mapView.camera.heading) * .pi / 180.0
            let stepM = 100.0
            let dLat = (-stepM * sin(headingRad)) / 111320.0
            let dLon = (stepM * cos(headingRad)) / (111320.0 * cos(center.latitude * .pi / 180.0))
            let p0 = mapView.convert(center, toPointTo: mapView)
            let p1 = mapView.convert(
                CLLocationCoordinate2D(latitude: center.latitude + dLat, longitude: center.longitude + dLon),
                toPointTo: mapView
            )
            let distPt = hypot(Double(p1.x - p0.x), Double(p1.y - p0.y))
            guard distPt > 0.001 else { return nil }
            let metersPerPt = stepM / distPt

            let tapX = Double(tap.x)
            let tapY = Double(tap.y)
            let cx = viewW * 0.5
            let cy = viewH * 0.5
            let focalD = 1.5 * viewH // MapLibre Native default vertical FOV (~36.87 deg, tan(fov/2) = 1/3)
            let phi = pitchDeg * .pi / 180.0
            let sinPhi = sin(phi)
            let cosPhi = cos(phi)

            var bestZoneId: String?
            var bestDepth = Double.infinity

            for area in state.areas {
                guard let hMeters = heights[area.zoneId], hMeters > 0.5 else { continue }
                let coords = area.coordinates
                guard coords.count >= 3 else { continue }
                let hPt = hMeters / metersPerPt

                var baseX: [Double] = []
                var baseY: [Double] = []
                var topX: [Double] = []
                var topY: [Double] = []
                var zBase: [Double] = []
                var zTop: [Double] = []
                baseX.reserveCapacity(coords.count)
                baseY.reserveCapacity(coords.count)
                topX.reserveCapacity(coords.count)
                topY.reserveCapacity(coords.count)
                zBase.reserveCapacity(coords.count)
                zTop.reserveCapacity(coords.count)

                var minX = Double.infinity
                var maxX = -Double.infinity
                var minY = Double.infinity
                var maxY = -Double.infinity

                for pt in coords {
                    guard pt.count >= 2 else { continue }
                    let sp = mapView.convert(
                        CLLocationCoordinate2D(latitude: pt[0].doubleValue, longitude: pt[1].doubleValue),
                        toPointTo: mapView
                    )
                    let bx = Double(sp.x)
                    let by = Double(sp.y)
                    let px = bx - cx
                    let py = by - cy
                    let denom = max(0.08, cosPhi + (py / focalD) * sinPhi)
                    let zb = (focalD * cosPhi) / denom
                    let xCam = (px / focalD) * zb
                    let yCam = (py / focalD) * zb
                    let zt = max(focalD * 0.08, zb - hPt * cosPhi)
                    let yTopCam = yCam - hPt * sinPhi
                    let tx = cx + focalD * (xCam / zt)
                    let ty = cy + focalD * (yTopCam / zt)

                    baseX.append(bx); baseY.append(by)
                    topX.append(tx); topY.append(ty)
                    zBase.append(zb); zTop.append(zt)

                    if bx < minX { minX = bx }
                    if bx > maxX { maxX = bx }
                    if by < minY { minY = by }
                    if by > maxY { maxY = by }
                    if tx < minX { minX = tx }
                    if tx > maxX { maxX = tx }
                    if ty < minY { minY = ty }
                    if ty > maxY { maxY = ty }
                }

                let n = baseX.count
                guard n >= 3 else { continue }
                if tapX < minX - 4 || tapX > maxX + 4 || tapY < minY - 4 || tapY > maxY + 4 { continue }

                // Roof polygon hit
                if pointInPolygon2D(x: tapX, y: tapY, polyX: topX, polyY: topY) {
                    let depth = zTop.reduce(0, +) / Double(n)
                    if depth < bestDepth {
                        bestDepth = depth
                        bestZoneId = area.zoneId
                    }
                }

                // Side wall quads hit
                for i in 0..<n {
                    let j = (i + 1) % n
                    let qx = [baseX[i], baseX[j], topX[j], topX[i]]
                    let qy = [baseY[i], baseY[j], topY[j], topY[i]]
                    if pointInPolygon2D(x: tapX, y: tapY, polyX: qx, polyY: qy) {
                        let depth = 0.25 * (zBase[i] + zBase[j] + zTop[i] + zTop[j])
                        if depth < bestDepth {
                            bestDepth = depth
                            bestZoneId = area.zoneId
                        }
                    }
                }

                // Base footprint hit
                if pointInPolygon2D(x: tapX, y: tapY, polyX: baseX, polyY: baseY) {
                    let depth = zBase.reduce(0, +) / Double(n)
                    if depth < bestDepth {
                        bestDepth = depth
                        bestZoneId = area.zoneId
                    }
                }
            }

            return bestZoneId
        }

        private func pointInPolygon2D(x: Double, y: Double, polyX: [Double], polyY: [Double]) -> Bool {
            let n = polyX.count
            var inside = false
            var j = n - 1
            for i in 0..<n {
                let xi = polyX[i], yi = polyY[i]
                let xj = polyX[j], yj = polyY[j]
                if ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / ((yj - yi) + 1e-12) + xi) {
                    inside.toggle()
                }
                j = i
            }
            return inside
        }
    }
}
