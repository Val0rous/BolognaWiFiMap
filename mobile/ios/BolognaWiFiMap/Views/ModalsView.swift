import SwiftUI
import BolognaShared

// --- 1. Date & Time Picker Sheet (1:1 Circular Selected Date Cells) ---

struct DateTimePickerSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    @State private var activeTab = 0
    @State private var viewYear = 2026
    @State private var viewMonth = 1
    @State private var showYearMonthGrid = false
    @State private var pickedDate = ""
    @State private var pickedHour: Int32 = 12
    @State private var pickedMinute: Int32 = 0

    private var minParts: (Int, Int) {
        if let p = GeoMath.shared.parseIsoDate(isoDate: state.minDate) {
            return (p.first?.intValue ?? 2021, p.second?.intValue ?? 1)
        }
        return (2021, 1)
    }

    private var maxParts: (Int, Int) {
        if let p = GeoMath.shared.parseIsoDate(isoDate: state.maxDate) {
            return (p.first?.intValue ?? 2026, p.second?.intValue ?? 12)
        }
        return (2026, 12)
    }

    private var canGoPrev: Bool {
        viewYear > minParts.0 || (viewYear == minParts.0 && viewMonth > minParts.1)
    }

    private var canGoNext: Bool {
        viewYear < maxParts.0 || (viewYear == maxParts.0 && viewMonth < maxParts.1)
    }

    private func isMonthDisabled(_ yr: Int, _ mo: Int) -> Bool {
        let firstIso = GeoMath.shared.formatIsoDate(year: Int32(yr), month: Int32(mo), day: 1)
        let lastDay = Int(GeoMath.shared.daysInMonth(year: Int32(yr), month: Int32(mo)))
        let lastIso = GeoMath.shared.formatIsoDate(year: Int32(yr), month: Int32(mo), day: Int32(lastDay))
        return lastIso < state.minDate || firstIso > state.maxDate
    }

    var body: some View {
        let s = state.strings
        let accent = ViewTheme.accent(for: state.view, dark: isDark)

        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    Picker("", selection: $activeTab) {
                        Text(s.pickerDateTab).tag(0)
                        Text(s.pickerTimeTab).tag(1)
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: activeTab) { _, _ in showYearMonthGrid = false }

                    if activeTab == 0 {
                        HStack {
                            Button {
                                if viewMonth == 1 { viewMonth = 12; viewYear -= 1 } else { viewMonth -= 1 }
                            } label: {
                                Image(systemName: "chevron.left").padding(8)
                            }
                            .disabled(!canGoPrev || showYearMonthGrid)

                            Spacer()

                            Button {
                                showYearMonthGrid.toggle()
                            } label: {
                                HStack(spacing: 4) {
                                    Text("\(s.monthNames[max(0, min(11, viewMonth - 1))]) \(viewYear)")
                                        .font(.subheadline.bold())
                                    Image(systemName: "chevron.down")
                                        .font(.caption.bold())
                                        .foregroundStyle(.secondary)
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(Color.primary.opacity(0.07), in: Capsule())
                                .overlay(Capsule().strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))
                            }
                            .buttonStyle(.plain)

                            Spacer()

                            Button {
                                if viewMonth == 12 { viewMonth = 1; viewYear += 1 } else { viewMonth += 1 }
                            } label: {
                                Image(systemName: "chevron.right").padding(8)
                            }
                            .disabled(!canGoNext || showYearMonthGrid)
                        }

                        if showYearMonthGrid {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 6) {
                                    ForEach((minParts.0...maxParts.0).reversed(), id: \.self) { yr in
                                        let active = yr == viewYear
                                        Button {
                                            viewYear = yr
                                        } label: {
                                            Text("\(yr)")
                                                .font(.system(size: 13, weight: active ? .bold : .medium))
                                                .foregroundStyle(active ? .white : .primary)
                                                .padding(.horizontal, 14)
                                                .padding(.vertical, 7)
                                                .background(active ? accent : Color.primary.opacity(0.08), in: Capsule())
                                                .overlay(Capsule().strokeBorder(active ? accent : Color.primary.opacity(0.14), lineWidth: 1))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }

                            let moCols = Array(repeating: GridItem(.flexible(), spacing: 8), count: 3)
                            LazyVGrid(columns: moCols, spacing: 8) {
                                ForEach(1...12, id: \.self) { mo in
                                    let disabled = isMonthDisabled(viewYear, mo)
                                    let active = mo == viewMonth
                                    Button {
                                        viewMonth = mo
                                        showYearMonthGrid = false
                                    } label: {
                                        Text(s.monthShort[mo - 1])
                                            .font(.system(size: 13, weight: active ? .bold : .medium))
                                            .foregroundStyle(active ? .white : (disabled ? .secondary.opacity(0.35) : .primary))
                                            .frame(maxWidth: .infinity)
                                            .padding(.vertical, 11)
                                            .background(active ? accent : (disabled ? .clear : Color.primary.opacity(0.07)), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(active ? accent : Color.primary.opacity(disabled ? 0.08 : 0.14), lineWidth: 1))
                                    }
                                    .buttonStyle(.plain)
                                    .disabled(disabled)
                                }
                            }
                        } else {
                            let cols = Array(repeating: GridItem(.flexible(), spacing: 4), count: 7)
                            let firstDow = Int(GeoMath.shared.dayOfWeekMonday0(year: Int32(viewYear), month: Int32(viewMonth), day: 1))
                            let totalDays = Int(GeoMath.shared.daysInMonth(year: Int32(viewYear), month: Int32(viewMonth)))
                            let prevY = viewMonth == 1 ? viewYear - 1 : viewYear
                            let prevM = viewMonth == 1 ? 12 : viewMonth - 1
                            let prevDays = Int(GeoMath.shared.daysInMonth(year: Int32(prevY), month: Int32(prevM)))
                            let nextY = viewMonth == 12 ? viewYear + 1 : viewYear
                            let nextM = viewMonth == 12 ? 1 : viewMonth + 1

                            LazyVGrid(columns: cols, spacing: 6) {
                                ForEach(Array(s.weekdayShort.enumerated()), id: \.offset) { _, wd in
                                    Text(wd).font(.caption.bold()).foregroundStyle(.secondary)
                                }

                                // Fixed 42-cell (6-row) grid so height never jumps between months
                                ForEach(0..<42, id: \.self) { idx in
                                    let offset = idx - firstDow + 1
                                    let cell: (Int, Int, Int, Bool) = offset < 1
                                        ? (prevY, prevM, prevDays + offset, false)
                                        : (offset > totalDays ? (nextY, nextM, offset - totalDays, false) : (viewYear, viewMonth, offset, true))
                                    let iso = GeoMath.shared.formatIsoDate(year: Int32(cell.0), month: Int32(cell.1), day: Int32(cell.2))
                                    let disabled = iso < state.minDate || iso > state.maxDate
                                    let selected = iso == pickedDate
                                    let isLatest = iso == state.latestDate

                                    Button {
                                        pickedDate = iso
                                        viewYear = cell.0
                                        viewMonth = cell.1
                                    } label: {
                                        Text("\(cell.2)")
                                            .font(.system(size: 14, weight: (selected || isLatest) ? .bold : .medium))
                                            .foregroundStyle(
                                                selected ? .white : (disabled ? .secondary.opacity(0.28) : (cell.3 ? .primary : .secondary.opacity(0.5)))
                                            )
                                            .frame(width: 38, height: 38)
                                            .background(selected ? accent : .clear, in: Circle())
                                            .overlay(Circle().strokeBorder((!selected && isLatest) ? accent : .clear, lineWidth: 1.5))
                                    }
                                    .buttonStyle(.plain)
                                    .disabled(disabled)
                                }
                            }
                        }
                    } else {
                        let effectiveMinute: Int32 = state.isContinuousTime ? pickedMinute : 0

                        VStack(spacing: 14) {
                            // Crisp native iOS digital readout
                            HStack(spacing: 2) {
                                if state.use24HourTime {
                                    Text(String(format: "%02d", pickedHour))
                                        .foregroundStyle(accent)
                                    Text(":")
                                        .foregroundStyle(.secondary)
                                    Text(String(format: "%02d", effectiveMinute))
                                        .foregroundStyle(state.isContinuousTime ? accent : .secondary.opacity(0.5))
                                } else {
                                    let h12 = pickedHour % 12 == 0 ? 12 : Int(pickedHour % 12)
                                    Text("\(h12)")
                                        .foregroundStyle(accent)
                                    Text(":")
                                        .foregroundStyle(.secondary)
                                    Text(String(format: "%02d", effectiveMinute))
                                        .foregroundStyle(state.isContinuousTime ? accent : .secondary.opacity(0.5))
                                    Text(pickedHour < 12 ? "AM" : "PM")
                                        .font(.system(size: 22, weight: .bold, design: .rounded))
                                        .foregroundStyle(accent)
                                        .padding(.leading, 6)
                                }
                            }
                            .font(.system(size: 36, weight: .bold, design: .rounded))
                            .monospacedDigit()
                            .padding(.top, 2)

                            // Native iOS dual scrolling wheels (minute column locked to 00 when interpolation is off)
                            VStack(spacing: 6) {
                                HStack(spacing: 0) {
                                    Text(s.pickerHour.uppercased())
                                        .font(.system(size: 10.5, weight: .bold))
                                        .tracking(0.6)
                                        .foregroundStyle(.secondary)
                                        .frame(width: 112)

                                    Spacer().frame(width: 24)

                                    Text(s.pickerMinutes.uppercased())
                                        .font(.system(size: 10.5, weight: .bold))
                                        .tracking(0.6)
                                        .foregroundStyle(state.isContinuousTime ? .secondary : .secondary.opacity(0.45))
                                        .frame(width: 104)
                                }

                                HStack(spacing: 0) {
                                    Picker(
                                        s.pickerHour,
                                        selection: Binding(
                                            get: { Int(pickedHour) },
                                            set: {
                                                pickedHour = Int32($0)
                                                if !state.isContinuousTime { pickedMinute = 0 }
                                            }
                                        )
                                    ) {
                                        ForEach(0..<24, id: \.self) { h in
                                            Text(GeoMath.shared.formatHourAmPm(hour: Int32(h), use24Hour: state.use24HourTime))
                                                .font(.system(size: 20, weight: .semibold, design: .rounded))
                                                .monospacedDigit()
                                                .tag(h)
                                        }
                                    }
                                    .pickerStyle(.wheel)
                                    .labelsHidden()
                                    .frame(width: 112, height: 196)
                                    .clipped()

                                    Text(":")
                                        .font(.system(size: 24, weight: .bold, design: .rounded))
                                        .foregroundStyle(.secondary)
                                        .frame(width: 24)

                                    if state.isContinuousTime {
                                        Picker(
                                            s.pickerMinutes,
                                            selection: Binding(
                                                get: { Int(pickedMinute) },
                                                set: { pickedMinute = Int32($0) }
                                            )
                                        ) {
                                            ForEach(0..<60, id: \.self) { m in
                                                Text(String(format: "%02d", m))
                                                    .font(.system(size: 22, weight: .semibold, design: .rounded))
                                                    .monospacedDigit()
                                                    .tag(m)
                                            }
                                        }
                                        .pickerStyle(.wheel)
                                        .labelsHidden()
                                        .frame(width: 104, height: 196)
                                        .clipped()
                                    } else {
                                        ZStack {
                                            RoundedRectangle(cornerRadius: 9, style: .continuous)
                                                .fill(Color.primary.opacity(0.06))
                                                .frame(width: 78, height: 34)
                                            Text("00")
                                                .font(.system(size: 22, weight: .semibold, design: .rounded))
                                                .monospacedDigit()
                                                .foregroundStyle(.secondary.opacity(0.55))
                                        }
                                        .frame(width: 104, height: 196)
                                        .allowsHitTesting(false)
                                    }
                                }
                            }
                            .padding(.vertical, 12)
                            .padding(.horizontal, 16)
                            .frame(maxWidth: .infinity)
                            .background(Color.primary.opacity(isDark ? 0.08 : 0.045), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 20, style: .continuous)
                                    .strokeBorder(Color.primary.opacity(0.10), lineWidth: 1)
                            )

                            if !state.isContinuousTime {
                                Text(s.pickerMinutesLocked)
                                    .font(.system(size: 11.5, weight: .medium))
                                    .foregroundStyle(.secondary)
                                    .multilineTextAlignment(.center)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 5)
                                    .background(Color.primary.opacity(0.06), in: Capsule())
                            }
                        }
                    }

                    HStack(spacing: 10) {
                        Button(activeTab == 0 ? s.pickerLatest : s.pickerNow) {
                            let latest = store.latestDateForActiveView()
                            let hm = PlatformContext.shared.currentLocalHourMinute()
                            pickedDate = latest
                            pickedHour = hm.first?.int32Value ?? 12
                            pickedMinute = state.isContinuousTime ? (hm.second?.int32Value ?? 0) : 0
                            showYearMonthGrid = false
                            if let p = GeoMath.shared.parseIsoDate(isoDate: latest) {
                                viewYear = p.first?.intValue ?? 2026
                                viewMonth = p.second?.intValue ?? 1
                            }
                        }
                        .buttonStyle(.bordered)
                        .clipShape(Capsule())

                        Button(s.pickerDone) {
                            store.setDateTime(
                                date: pickedDate,
                                hour: pickedHour,
                                minute: state.isContinuousTime ? pickedMinute : 0
                            )
                            store.closeDateTimePicker()
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(accent)
                        .clipShape(Capsule())
                    }
                }
                .padding()
            }
            .navigationTitle("\(s.pickerDateTab) & \(s.pickerTimeTab)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(s.close) { store.closeDateTimePicker() }
                }
            }
        }
        .onAppear {
            activeTab = state.pickerInitialTab == .time ? 1 : 0
            pickedDate = state.date
            pickedHour = state.hour
            pickedMinute = state.isContinuousTime ? state.minute : 0
            if let p = GeoMath.shared.parseIsoDate(isoDate: state.date) {
                viewYear = p.first?.intValue ?? 2026
                viewMonth = p.second?.intValue ?? 1
            }
        }
    }
}

// --- 2. Settings Sheet (Exact Web `SettingsModal.vue` 20pt Squircle Cards & Order!) ---

struct SettingsSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    var body: some View {
        let s = state.strings
        let cfg = state.settings
        let accent = ViewTheme.accent(for: state.view, dark: isDark)
        let isInterp = cfg.dataMode == .interpolated

        VStack(spacing: 0) {
            HStack {
                Text(s.settingsTitle)
                    .font(.system(size: 18, weight: .bold))
                Spacer()
                Button { store.closeSettings() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundStyle(.primary)
                        .frame(width: 34, height: 34)
                        .background(Color.primary.opacity(0.08), in: Circle())
                        .overlay(Circle().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 18)
            .padding(.top, 16)
            .padding(.bottom, 8)

            ScrollView {
                VStack(spacing: 10) {
                    // 1. Language
                    settingSquircleCard(title: s.languageLabel, desc: s.languageDesc) {
                        Picker("", selection: Binding(get: { state.effectiveLocale }, set: { store.setLocale(locale: $0) })) {
                            Text("English").tag(AppLocale.en)
                            Text("Italiano").tag(AppLocale.it)
                        }
                        .pickerStyle(.segmented)
                    }

                    // 1b. 24-hour / 12-hour clock format toggle (defaults to system setting)
                    modalCard(heading: nil) {
                        Toggle(isOn: Binding(
                            get: { state.use24HourTime },
                            set: { store.setUse24HourTime(enabled: $0) }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(s.use24HourTimeLabel).font(.system(size: 13.5, weight: .bold))
                                Text(s.use24HourTimeDesc).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .tint(accent)
                    }

                    // 2. Appearance
                    settingSquircleCard(title: s.themeLabel, desc: s.themeDesc) {
                        IconSegmentedControl(
                            options: [
                                (ThemeMode.system, s.themeSystem, "circle.lefthalf.filled"),
                                (ThemeMode.light, s.themeLight, "sun.max.fill"),
                                (ThemeMode.dark, s.themeDark, "moon.fill"),
                            ],
                            selection: cfg.theme,
                            accent: accent,
                            isDark: isDark
                        ) { store.setTheme(mode: $0) }
                    }

                    // 3. Data transitions
                    settingSquircleCard(title: s.dataModeLabel, desc: s.dataModeDesc) {
                        IconSegmentedControl(
                            options: [
                                (DataDisplayMode.raw, s.rawHourly, "chart.bar.fill"),
                                (DataDisplayMode.interpolated, s.interpolated, "waveform.path"),
                            ],
                            selection: cfg.dataMode,
                            accent: accent,
                            isDark: isDark
                        ) { store.setDataMode(mode: $0) }
                    }

                    // 4. Time scrubbing (always visible, muted when Raw — exact Web parity!)
                    settingSquircleCard(title: s.timeScrubLabel, desc: s.timeScrubDesc) {
                        IconSegmentedControl(
                            options: [
                                (TimeScrubMode.continuous, s.continuous, "slider.horizontal.3"),
                                (TimeScrubMode.discrete, s.discreteHours, "clock.fill"),
                            ],
                            selection: isInterp ? cfg.timeScrubMode : TimeScrubMode.discrete,
                            accent: accent,
                            isDark: isDark,
                            enabled: isInterp
                        ) { store.setTimeScrubMode(mode: $0) }
                    }
                    .opacity(isInterp ? 1.0 : 0.48)

                    // 5. Movement paths
                    settingSquircleCard(title: s.movementStyleLabel, desc: s.movementStyleDesc) {
                        IconSegmentedControl(
                            options: [
                                (MovementPathMode.arteries, s.modeArteries, "point.topleft.down.curvedto.point.bottomright.up"),
                                (MovementPathMode.hybrid, s.modeHybrid, "arrow.triangle.branch"),
                                (MovementPathMode.arcs, s.modeArcs, "scribble.variable"),
                            ],
                            selection: cfg.movementPathMode,
                            accent: accent,
                            isDark: isDark
                        ) { store.setMovementPathMode(mode: $0) }
                    }

                    // 5b. Full street width toggle (muted & disabled in Arcs mode)
                    let streetsEnabled = cfg.movementPathMode != .arcs
                    modalCard(heading: nil) {
                        Toggle(isOn: Binding(
                            get: { streetsEnabled && cfg.fullStreetWidth },
                            set: { store.setFullStreetWidth(enabled: $0) }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(s.fullStreetWidthLabel).font(.system(size: 13.5, weight: .bold))
                                Text(s.fullStreetWidthDesc).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .tint(accent)
                        .disabled(!streetsEnabled)
                    }
                    .opacity(streetsEnabled ? 1.0 : 0.48)

                    // 6. Ambient animations card
                    modalCard(heading: nil) {
                        Toggle(isOn: Binding(get: { cfg.ambientAnimations }, set: { store.setAmbientAnimations(enabled: $0) })) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(s.ambientLabel).font(.system(size: 13.5, weight: .bold))
                                Text(s.ambientDesc).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .tint(accent)
                    }

                    // 7. Timelapse speed (0.5x / 1x / 2x)
                    settingSquircleCard(title: s.timelapseSpeedLabel, desc: nil) {
                        Picker("", selection: Binding(get: { min(cfg.timelapseSpeed, 2.0) }, set: { store.setTimelapseSpeed(speed: $0) })) {
                            Text("0.5×").tag(0.5)
                            Text("1×").tag(1.0)
                            Text("2×").tag(2.0)
                        }
                        .pickerStyle(.segmented)
                    }

                    // 8. About & Credits card
                    Button {
                        store.openGuide(tab: .about)
                    } label: {
                        modalCard(heading: nil) {
                            HStack {
                                Image(systemName: "info.circle.fill").foregroundStyle(accent)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(s.aboutTitle).font(.system(size: 13.5, weight: .bold)).foregroundStyle(.primary)
                                    Text(s.aboutLinkDesc).font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").foregroundStyle(.secondary)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 16)
            }
        }
    }

    private func settingSquircleCard<Content: View>(title: String, desc: String?, @ViewBuilder content: () -> Content) -> some View {
        modalCard(heading: nil) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 13.5, weight: .bold))
                if let desc, !desc.isEmpty {
                    Text(desc).font(.caption).foregroundStyle(.secondary)
                }
            }
            content()
        }
    }
}

private struct IconSegmentedControl<T: Hashable>: View {
    let options: [(value: T, label: String, sfSymbol: String)]
    let selection: T
    let accent: Color
    let isDark: Bool
    var enabled: Bool = true
    let onSelect: (T) -> Void

    @Namespace private var thumbNs

    var body: some View {
        HStack(spacing: 3) {
            ForEach(Array(options.enumerated()), id: \.offset) { _, opt in
                let active = opt.value == selection
                Button {
                    guard enabled else { return }
                    withAnimation(.spring(response: 0.24, dampingFraction: 0.84)) {
                        onSelect(opt.value)
                    }
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: opt.sfSymbol)
                            .font(.system(size: 12, weight: .semibold))
                        Text(opt.label)
                            .font(.system(size: 12, weight: active ? .bold : .medium))
                            .lineLimit(1)
                            .minimumScaleFactor(0.82)
                    }
                    .foregroundStyle(active ? .white : .primary.opacity(0.76))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 7)
                    .padding(.horizontal, 6)
                    .background {
                        if active {
                            Capsule()
                                .fill(accent)
                                .matchedGeometryEffect(id: "segThumb", in: thumbNs)
                        }
                    }
                }
                .buttonStyle(.plain)
                .disabled(!enabled)
            }
        }
        .padding(3)
        .background(Color.primary.opacity(isDark ? 0.10 : 0.065), in: Capsule())
        .overlay(Capsule().strokeBorder(Color.primary.opacity(0.10), lineWidth: 1))
    }
}

// --- 3. Segmented Guide | About Sheet (Exact Web `GuideModal.vue` Parity!) ---

struct GuideAboutSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    var body: some View {
        let s = state.strings
        let accent = ViewTheme.accent(for: state.view, dark: isDark)
        let accentBg = ViewTheme.container(for: state.view, dark: isDark)

        VStack(spacing: 0) {
            // Header: BrandMark + Bologna Wi-Fi Map + Close
            HStack {
                HStack(spacing: 10) {
                    BrandMarkView(accent: accent, isDark: isDark, size: 28)
                    Text(s.appTitle)
                        .font(.system(size: 18, weight: .bold))
                }
                Spacer()
                Button { store.closeGuide() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundStyle(.primary)
                        .frame(width: 34, height: 34)
                        .background(Color.primary.opacity(0.08), in: Circle())
                        .overlay(Circle().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 18)
            .padding(.top, 16)
            .padding(.bottom, 8)

            // Segmented Guide | About pill
            Picker("", selection: Binding(
                get: { state.guideTab },
                set: { store.setGuideTab(tab: $0) }
            )) {
                Text(s.tabGuide).tag(GuideTab.guide)
                Text(s.tabAbout).tag(GuideTab.about)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 18)
            .padding(.bottom, 10)

            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if state.guideTab == .guide {
                        Text(s.guideSubtitle)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)

                        modalCard(heading: s.viewsTitle) {
                            centeredRow("map.fill", ViewTheme.accent(for: .areas, dark: isDark), ViewTheme.container(for: .areas, dark: isDark), s.viewAreas, s.areasDesc)
                            centeredRow("person.3.fill", ViewTheme.accent(for: .crowding, dark: isDark), ViewTheme.container(for: .crowding, dark: isDark), s.viewCrowding, s.crowdingDesc)
                            centeredRow("chart.bar.fill", ViewTheme.accent(for: .attendance, dark: isDark), ViewTheme.container(for: .attendance, dark: isDark), s.viewAttendance, s.attendanceDesc)
                            centeredRow("figure.walk", ViewTheme.accent(for: .movements, dark: isDark), ViewTheme.container(for: .movements, dark: isDark), s.viewMovements, s.passengersDesc)
                            centeredRow("percent", ViewTheme.accent(for: .medians, dark: isDark), ViewTheme.container(for: .medians, dark: isDark), s.viewMedians, s.mediansDesc)
                        }

                        modalCard(heading: s.controlsTitle) {
                            centeredRow("clock.fill", accent, accentBg, s.tipTimeMachineTitle, s.tipTimeMachine)
                            centeredRow("point.topleft.down.curvedto.point.bottomright.up", accent, accentBg, s.tipPacketsTitle, s.tipPackets)
                            // BarChart icon matching Web's "3D Skyline & Charts" item
                            centeredRow("chart.bar.fill", accent, accentBg, s.tipInteractTitle, s.tipInteract)
                        }
                    } else {
                        // 1. 3-stat strip
                        HStack(spacing: 8) {
                            statChip(s.statZonesValue, s.statZonesLabel, accent)
                            statChip(s.statArchiveValue, s.statArchiveLabel, accent)
                            statChip(s.statSyncValue, s.statSyncLabel, accent)
                        }

                        // 2. About & Credits card
                        modalCard(heading: s.aboutTitle) {
                            Text(s.aboutStory)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)

                            HStack(spacing: 8) {
                                Link(s.sourceCode, destination: URL(string: "https://github.com/Val0rous/BolognaWiFiMap")!)
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(Color.primary.opacity(0.08), in: Capsule())
                                    .overlay(Capsule().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                                Link(s.followGithub, destination: URL(string: "https://github.com/Val0rous")!)
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(Color.primary.opacity(0.08), in: Capsule())
                                    .overlay(Capsule().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                            }
                            .tint(.primary)
                            .padding(.top, 4)
                        }

                        // 3. Under the Hood card
                        modalCard(heading: s.archTitle) {
                            centeredRow("map.fill", accent, accentBg, s.archMapsTitle, s.archMapsDesc)
                            centeredRow("square.3.layers.3d", accent, accentBg, s.archStackTitle, s.archStackDesc)
                            centeredRow("shield", accent, accentBg, s.archPrivacyTitle, s.archPrivacyDesc)
                        }

                        // 4. Map & Data Attributions card
                        modalCard(heading: s.attributionsLabel) {
                            let attribs: [(String, String)] = [
                                ("Protomaps", "https://protomaps.com"),
                                ("© OpenStreetMap", "https://www.openstreetmap.org/copyright"),
                                ("© Mapterhorn", "https://mapterhorn.com/attribution"),
                                ("AGEA 2023 © Regione Emilia-Romagna", "https://geoportale.regione.emilia-romagna.it"),
                                ("Open Data Bologna", "https://opendata.comune.bologna.it"),
                                ("Open-Meteo (CC BY 4.0)", "https://open-meteo.com"),
                            ]
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 115), spacing: 6)], alignment: .leading, spacing: 6) {
                                ForEach(attribs, id: \.0) { label, url in
                                    Link(label, destination: URL(string: url)!)
                                        .font(.system(size: 11, weight: .medium))
                                        .foregroundStyle(.secondary)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(Color.primary.opacity(0.07), in: Capsule())
                                        .overlay(Capsule().strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))
                                }
                            }
                        }

                        // 5. Legal links + v2.0 copyright
                        HStack(spacing: 8) {
                            Spacer()
                            legalChip(s.privacyTab, accent: accent, bg: accentBg) { store.openLegal(tab: .privacy) }
                            legalChip(s.termsTab, accent: accent, bg: accentBg) { store.openLegal(tab: .terms) }
                            legalChip(s.thanksTab, accent: accent, bg: accentBg) { store.openLegal(tab: .thanks) }
                            Spacer()
                        }

                        Text(s.copyrightLine)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 18)
            }
        }
    }

    private func statChip(_ value: String, _ label: String, _ accent: Color) -> some View {
        VStack(spacing: 2) {
            Text(value).font(.headline.bold()).foregroundStyle(accent)
            Text(label).font(.caption2).foregroundStyle(.secondary).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
    }

    private func legalChip(_ title: String, accent: Color, bg: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 11.5, weight: .semibold))
                .foregroundStyle(accent)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(bg.opacity(0.55), in: Capsule())
                .overlay(Capsule().strokeBorder(accent.opacity(0.35), lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}

// --- 4. Open Data Sheet (Exact Web `OpenDataModal.vue` Parity!) ---

struct OpenDataSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    var body: some View {
        let s = state.strings

        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Image(isDark ? "opendata_bw" : "opendata")
                        .resizable()
                        .scaledToFit()
                        .frame(height: 30)
                    Spacer()
                    Button { store.closeOpenData() } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundStyle(.primary)
                            .frame(width: 34, height: 34)
                            .background(Color.primary.opacity(0.09), in: Circle())
                            .overlay(Circle().strokeBorder(Color.primary.opacity(0.18), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }

                Text(s.openDataTitle)
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820))

                Text(s.openDataIntro)
                    .font(.subheadline)
                    .foregroundStyle(isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656))

                Text(s.openDataBolognaDetail)
                    .font(.subheadline)
                    .foregroundStyle(isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656))

                modalCard(heading: s.openDataDatasetsTitle) {
                    centeredRow("person.3.fill", ViewTheme.accent(for: .crowding, dark: isDark), ViewTheme.container(for: .crowding, dark: isDark), s.datasetCrowdingTitle, s.datasetCrowding)
                    centeredRow("chart.bar.fill", ViewTheme.accent(for: .attendance, dark: isDark), ViewTheme.container(for: .attendance, dark: isDark), s.datasetAttendanceTitle, s.datasetAttendance)
                    centeredRow("figure.walk", ViewTheme.accent(for: .movements, dark: isDark), ViewTheme.container(for: .movements, dark: isDark), s.datasetMovementsTitle, s.datasetMovements)
                    Link(destination: URL(string: "https://opendata.comune.bologna.it")!) {
                        HStack(spacing: 5) {
                            Text(s.visitPortal)
                                .font(.system(size: 12, weight: .semibold))
                            Image(systemName: "arrow.up.right.square")
                                .font(.system(size: 11.5, weight: .semibold))
                        }
                        .foregroundStyle(isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820))
                        .padding(.horizontal, 11)
                        .padding(.vertical, 5)
                        .background(Color.primary.opacity(isDark ? 0.10 : 0.06), in: Capsule())
                        .overlay(Capsule().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                    }
                    .padding(.top, 4)
                }

                modalCard(heading: s.externalWeatherTitle) {
                    centeredRow("cloud.sun.fill", Color(hex: isDark ? 0x7DD3FC : 0x0284C7), Color(hex: 0x38BDF8, alpha: isDark ? 0.20 : 0.16), s.datasetWeatherTitle, s.datasetWeather)
                    Link(destination: URL(string: "https://open-meteo.com")!) {
                        HStack(spacing: 5) {
                            Text(s.visitOpenMeteo)
                                .font(.system(size: 12, weight: .semibold))
                            Image(systemName: "arrow.up.right.square")
                                .font(.system(size: 11.5, weight: .semibold))
                        }
                        .foregroundStyle(isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820))
                        .padding(.horizontal, 11)
                        .padding(.vertical, 5)
                        .background(Color.primary.opacity(isDark ? 0.10 : 0.06), in: Capsule())
                        .overlay(Capsule().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
                    }
                    .padding(.top, 4)
                }
            }
            .padding(.horizontal, 18)
            .padding(.top, 20)
            .padding(.bottom, 18)
        }
        .scrollBounceBehavior(.basedOnSize)
        .presentationDragIndicator(.visible)
    }
}

// --- 5. Legal & Credits Sheet ---

struct LegalSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    var body: some View {
        let s = state.strings
        let accent = ViewTheme.accent(for: state.view, dark: isDark)

        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Picker("", selection: Binding(
                        get: { state.legalTab },
                        set: { store.setLegalTab(tab: $0) }
                    )) {
                        Text(s.privacyTab).tag(LegalTab.privacy)
                        Text(s.termsTab).tag(LegalTab.terms)
                        Text(s.thanksTab).tag(LegalTab.thanks)
                    }
                    .pickerStyle(.segmented)

                    switch state.legalTab {
                    case .privacy:
                        Text(s.privacyUpdated).font(.caption).foregroundStyle(.secondary)
                        legalCard(s.privacyZeroTitle, s.privacyZeroBody)
                        legalCard(s.privacyLocalTitle, s.privacyLocalBody)
                        legalCard(s.privacyEdgeTitle, s.privacyEdgeBody)
                        legalCard(s.privacyDataTitle, s.privacyDataBody)
                    case .terms:
                        legalCard(s.termsLicenseTitle, s.termsLicenseBody)
                        legalCard(s.termsDisclaimerTitle, s.termsDisclaimerBody)
                        legalCard(s.termsThirdPartyTitle, s.termsThirdPartyBody)
                        legalCard(s.termsContactTitle, s.termsContactBody)
                        Link(s.openGithubIssues, destination: URL(string: "https://github.com/Val0rous/BolognaWiFiMap/issues")!)
                            .buttonStyle(.bordered)
                            .clipShape(Capsule())
                    default:
                        Text(s.thanksIntro).font(.subheadline).foregroundStyle(.secondary)
                        legalCard(s.thanksOpenDataTitle, s.thanksOpenDataBody)
                        legalCard(s.thanksMapsTitle, s.thanksMapsBody)
                        legalCard(s.thanksEcosystemTitle, s.thanksEcosystemBody)
                    }
                }
                .padding()
            }
            .navigationTitle(s.legalTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(s.close) { store.closeLegal() }
                }
            }
            .tint(accent)
        }
    }

    private func legalCard(_ title: String, _ body: String) -> some View {
        modalCard(heading: nil) {
            Text(title).font(.subheadline.bold())
            Text(body).font(.caption).foregroundStyle(.secondary)
        }
    }
}

/// Shared enclosed 20pt rounded card matching Web's `.guide-card` / `.datasets-card`.
private func modalCard<Content: View>(heading: String?, @ViewBuilder content: () -> Content) -> some View {
    VStack(alignment: .leading, spacing: 8) {
        if let heading, !heading.isEmpty {
            Text(heading.uppercased())
                .font(.system(size: 11.5, weight: .bold))
                .tracking(0.4)
                .foregroundStyle(.primary)
        }
        content()
    }
    .frame(maxWidth: .infinity, alignment: .leading)
    .padding(.horizontal, 14)
    .padding(.vertical, 12)
    .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
}

/// Shared vertically-centered 34x34 rounded-12 icon row matching Android & Web parity.
private func centeredRow(_ symbol: String, _ tint: Color, _ bg: Color, _ title: String, _ desc: String) -> some View {
    HStack(alignment: .center, spacing: 12) {
        Image(systemName: symbol)
            .font(.system(size: 16, weight: .semibold))
            .foregroundStyle(tint)
            .frame(width: 34, height: 34)
            .background(bg, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.subheadline.bold()).foregroundStyle(.primary)
            Text(desc).font(.caption).foregroundStyle(Color.primary.opacity(0.75))
        }
    }
}

// --- 6. Weather & Air Quality Sheet (Google Maps-style details + 24h strip + EEA AQI) ---

struct WeatherModalSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool
    let isDesktopLayout: Bool

    @State private var measuredHeight: CGFloat = 620
    @State private var selectedDetent: PresentationDetent = .height(620)

    private let eeaColors: [Color] = [
        Color(hex: 0x22C55E),
        Color(hex: 0x84CC16),
        Color(hex: 0xF59E0B),
        Color(hex: 0xF97316),
        Color(hex: 0xEF4444),
        Color(hex: 0xA855F7),
    ]

    var body: some View {
        if let detail = state.activeWeatherDetail() {
            let s = state.strings
            let accent = ViewTheme.accent(for: state.view, dark: isDark)
            let accentBg = ViewTheme.container(for: state.view, dark: isDark)
            let precipColor = Color(hex: isDark ? 0x7DD3FC : 0x0284C7)
            let primaryText = isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820)
            let secondaryText = isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656)
            let timeText = GeoMath.shared.formatTimeAmPm(hour: state.hour, minute: state.minute, use24Hour: state.use24HourTime)

            let formattedDate = s.formatDisplayDate(isoDate: detail.date)

            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    // Header
                    HStack(alignment: .center) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(s.weatherModalTitle)
                                .font(.system(size: 18, weight: .bold))
                                .foregroundStyle(primaryText)
                            Text("Bologna · \(formattedDate) · \(timeText)")
                                .font(.system(size: 12, weight: .semibold))
                                .monospacedDigit()
                                .foregroundStyle(secondaryText)
                        }
                        Spacer()
                        Button { store.closeWeatherModal() } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(.primary)
                                .frame(width: 34, height: 34)
                                .background(Color.primary.opacity(0.09), in: Circle())
                                .overlay(Circle().strokeBorder(Color.primary.opacity(0.18), lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }

                    // Hero current-hour card (exact Web WeatherModal.vue parity)
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(spacing: 14) {
                            WeatherIconView(category: detail.active.category, isDark: isDark, size: 40)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(detail.active.tempLabel)
                                    .font(.system(size: 28, weight: .heavy, design: .rounded))
                                    .monospacedDigit()
                                    .foregroundStyle(primaryText)
                                Text(detail.active.conditionLabel)
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(secondaryText)
                            }
                        }

                        let minT = Int(round(detail.minTempC))
                        let maxT = Int(round(detail.maxTempC))
                        let activeP = detail.active.precipMm
                        let totalP = detail.totalPrecipMm
                        let isRainy = activeP >= 0.2 || totalP >= 0.2
                        let precipText: String = {
                            if activeP >= 0.2 {
                                return String(format: "%.1f mm · %@ %.1f mm", activeP, s.weatherDayTotal, totalP)
                            } else if totalP >= 0.2 {
                                return String(format: "%@ %.1f mm", s.weatherDayTotal, totalP)
                            }
                            return s.weatherNoRain
                        }()

                        HStack(spacing: 8) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(s.weatherMinMax.uppercased())
                                    .font(.system(size: 10, weight: .bold))
                                    .tracking(0.4)
                                    .foregroundStyle(secondaryText)
                                Text("\(minT)° / \(maxT)°C")
                                    .font(.system(size: 12.5, weight: .bold))
                                    .monospacedDigit()
                                    .foregroundStyle(primaryText)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(Color.primary.opacity(isDark ? 0.08 : 0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))

                            VStack(alignment: .leading, spacing: 2) {
                                Text(s.weatherPrecipitation.uppercased())
                                    .font(.system(size: 10, weight: .bold))
                                    .tracking(0.4)
                                    .foregroundStyle(secondaryText)
                                Text(precipText)
                                    .font(.system(size: 12.5, weight: .bold))
                                    .monospacedDigit()
                                    .foregroundStyle(isRainy ? precipColor : primaryText)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.8)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(Color.primary.opacity(isDark ? 0.08 : 0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 12)
                    .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))

                    // 24-hour horizontal strip
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(alignment: .firstTextBaseline) {
                            Text(s.weatherHourlyTitle.uppercased())
                                .font(.system(size: 11, weight: .bold))
                                .tracking(0.4)
                                .foregroundStyle(secondaryText)
                            Spacer()
                            Text(s.weatherTapHourHint)
                                .font(.system(size: 10.5, weight: .medium))
                                .foregroundStyle(secondaryText.opacity(0.8))
                        }

                        ScrollViewReader { proxy in
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 6) {
                                    ForEach(detail.hours, id: \.hour) { item in
                                        let isSel = item.hour == state.hour
                                        Button {
                                            store.setDateTime(date: state.date, hour: item.hour, minute: 0)
                                        } label: {
                                            VStack(spacing: 4) {
                                                Text(GeoMath.shared.formatHourClockAmPm(hour: item.hour, use24Hour: state.use24HourTime))
                                                    .font(.system(size: 10.5, weight: .bold))
                                                    .monospacedDigit()
                                                    .foregroundStyle(secondaryText)
                                                    .lineLimit(1)
                                                WeatherIconView(category: item.category, isDark: isDark, size: 20)
                                                Text(item.tempLabel)
                                                    .font(.system(size: 13, weight: .heavy))
                                                    .monospacedDigit()
                                                    .foregroundStyle(primaryText)
                                                    .lineLimit(1)
                                                Text(item.precipLabel ?? "—")
                                                    .font(.system(size: 9.5, weight: .semibold))
                                                    .foregroundStyle(item.precipLabel != nil ? precipColor : .clear)
                                                    .lineLimit(1)
                                            }
                                            .frame(minWidth: 56)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 7)
                                            .background(
                                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                                    .fill(isSel ? accentBg.opacity(isDark ? 0.9 : 0.95) : Color.primary.opacity(isDark ? 0.08 : 0.05))
                                            )
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                                    .strokeBorder(isSel ? accent : .clear, lineWidth: 1)
                                            )
                                        }
                                        .buttonStyle(.plain)
                                        .id(Int(item.hour))
                                    }
                                }
                            }
                            .onAppear {
                                proxy.scrollTo(Int(state.hour), anchor: .center)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 11)
                    .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))

                    // European Air Quality Index card (Aug 2022+)
                    if detail.hasAqi && detail.active.aqi >= 0 {
                        let activeAqiColor = Color(hex: UInt32(detail.active.aqiColorHex))
                        let aqiPeak = max(60, Int(detail.hours.map { $0.aqi }.max() ?? 60))

                        VStack(alignment: .leading, spacing: 8) {
                            HStack(alignment: .firstTextBaseline) {
                                Text(s.weatherAqiTitle.uppercased())
                                    .font(.system(size: 11, weight: .bold))
                                    .tracking(0.4)
                                    .foregroundStyle(secondaryText)
                                Spacer()
                                Text(s.weatherAqiScaleLabel)
                                    .font(.system(size: 10.5, weight: .medium))
                                    .foregroundStyle(secondaryText.opacity(0.8))
                            }

                            HStack(spacing: 12) {
                                Text("\(detail.active.aqi)")
                                    .font(.system(size: 16.5, weight: .heavy))
                                    .monospacedDigit()
                                    .foregroundStyle(.white)
                                    .frame(minWidth: 42, minHeight: 34)
                                    .padding(.horizontal, 10)
                                    .background(activeAqiColor, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(detail.aqiRatingLabel ?? "")
                                        .font(.system(size: 14.5, weight: .bold))
                                        .foregroundStyle(primaryText)
                                    Text("AQI \(detail.active.aqi) · \(timeText)")
                                        .font(.system(size: 12, weight: .medium))
                                        .monospacedDigit()
                                        .foregroundStyle(secondaryText)
                                }
                            }

                            // 6-tier EEA color scale with live marker
                            VStack(spacing: 3) {
                                let frac = min(max(Double(detail.active.aqi) / 120.0, 0.02), 0.98)
                                GeometryReader { geo in
                                    ZStack(alignment: .leading) {
                                        HStack(spacing: 2) {
                                            ForEach(0..<eeaColors.count, id: \.self) { i in
                                                eeaColors[i]
                                            }
                                        }
                                        .frame(height: 7)
                                        .clipShape(Capsule())

                                        Circle()
                                            .fill(isDark ? Color(hex: 0x161B26) : Color.white)
                                            .overlay(Circle().strokeBorder(primaryText, lineWidth: 2.5))
                                            .frame(width: 12, height: 12)
                                            .offset(x: max(0, (geo.size.width - 12) * CGFloat(frac)))
                                    }
                                    .frame(height: 13)
                                }
                                .frame(height: 13)

                                HStack {
                                    ForEach(["0", "20", "40", "60", "80", "100+"], id: \.self) { lbl in
                                        Text(lbl)
                                            .font(.system(size: 10, weight: .semibold))
                                            .monospacedDigit()
                                            .foregroundStyle(secondaryText)
                                        if lbl != "100+" { Spacer() }
                                    }
                                }
                            }

                            // 24-hour AQI mini bar chart
                            VStack(spacing: 4) {
                                HStack(alignment: .bottom, spacing: 3) {
                                    ForEach(detail.hours, id: \.hour) { item in
                                        let isSel = item.hour == state.hour
                                        let hFrac = min(max(Double(max(0, item.aqi)) / Double(aqiPeak), 0.12), 1.0)
                                        let barCol = item.aqiColorHex != 0
                                            ? Color(hex: UInt32(item.aqiColorHex)).opacity(isSel ? 1.0 : 0.55)
                                            : Color.primary.opacity(0.15)
                                        Button {
                                            store.setDateTime(date: state.date, hour: item.hour, minute: 0)
                                        } label: {
                                            VStack(spacing: 0) {
                                                Spacer(minLength: 0)
                                                RoundedRectangle(cornerRadius: 2.5, style: .continuous)
                                                    .fill(barCol)
                                                    .frame(height: CGFloat(hFrac) * 40.0)
                                            }
                                            .frame(maxWidth: .infinity, maxHeight: 40)
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                                .frame(height: 40)

                                HStack {
                                    ForEach([0, 6, 12, 18, 23], id: \.self) { hr in
                                        Text(GeoMath.shared.formatHourAmPm(hour: Int32(hr), use24Hour: state.use24HourTime))
                                            .font(.system(size: 10, weight: .semibold))
                                            .monospacedDigit()
                                            .foregroundStyle(secondaryText)
                                        if hr != 23 { Spacer() }
                                    }
                                }
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 11)
                        .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
                    }

                    Link(destination: URL(string: "https://open-meteo.com")!) {
                        HStack(spacing: 4) {
                            Text("\(s.weatherAttribution) (ERA5 & CAMS · CC BY 4.0)")
                                .font(.system(size: 11, weight: .medium))
                            Image(systemName: "arrow.up.right.square")
                                .font(.system(size: 10.5))
                        }
                        .foregroundStyle(secondaryText)
                        .frame(maxWidth: .infinity)
                        .padding(.top, 2)
                    }
                }
                .padding(.horizontal, 18)
                .padding(.top, 18)
                .padding(.bottom, 16)
                .background(
                    GeometryReader { geo in
                        Color.clear.preference(key: WeatherModalHeightKey.self, value: geo.size.height)
                    }
                )
            }
            .scrollBounceBehavior(.basedOnSize)
            .onPreferenceChange(WeatherModalHeightKey.self) { h in
                if h > 100 {
                    let target = ceil(h) + 12
                    if abs(target - measuredHeight) > 2 {
                        measuredHeight = target
                        selectedDetent = .height(target)
                    }
                }
            }
            .modifier(
                WeatherModalPresentationModifier(
                    isDesktopLayout: isDesktopLayout,
                    measuredHeight: measuredHeight,
                    selectedDetent: $selectedDetent
                )
            )
        }
    }
}

private struct WeatherModalPresentationModifier: ViewModifier {
    let isDesktopLayout: Bool
    let measuredHeight: CGFloat
    @Binding var selectedDetent: PresentationDetent

    func body(content: Content) -> some View {
        if isDesktopLayout {
            content
                .frame(minWidth: 440, idealWidth: 460, minHeight: 440, idealHeight: min(measuredHeight, 620))
        } else {
            content
                .presentationDetents([.height(measuredHeight), .large], selection: $selectedDetent)
                .presentationDragIndicator(.visible)
        }
    }
}

private struct WeatherModalHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 620
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = max(value, nextValue())
    }
}
