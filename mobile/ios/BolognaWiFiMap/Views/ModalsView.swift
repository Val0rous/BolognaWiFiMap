import SwiftUI
import AVFoundation
import UniformTypeIdentifiers
@preconcurrency import BolognaShared

// --- 1. Date & Time Picker Sheet (1:1 Circular Selected Date Cells) ---

struct DateTimePickerSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    @State private var activeTab = 0
    @State private var dateSubTab = 0 // 0 = Calendar, 1 = Moments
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
        let hourOnly = state.pickerHourOnly
        let allowMinutes = !hourOnly && state.isContinuousTime

        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    if !hourOnly {
                        Picker("", selection: $activeTab) {
                            Text(s.pickerDateTab).tag(0)
                            Text(s.pickerTimeTab).tag(1)
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: activeTab) { _, _ in showYearMonthGrid = false }
                    }

                    if !hourOnly && activeTab == 0 {
                        Picker("", selection: $dateSubTab) {
                            Label(s.pickerCalendarTab, systemImage: "calendar").tag(0)
                            Label(s.pickerMomentsTab, systemImage: "sparkles").tag(1)
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: dateSubTab) { _, _ in showYearMonthGrid = false }

                        if dateSubTab == 1 {
                            Text(s.pickerMomentsSubtitle)
                                .font(.system(size: 12, weight: .medium))
                                .foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)

                            let moments = NotableMoments.shared.all
                            let hasUnavailable = moments.contains { !store.isMomentAvailable(moment: $0) }

                            VStack(spacing: 8) {
                                ForEach(moments, id: \.id) { m in
                                    let available = store.isMomentAvailable(moment: m)
                                    let mAccent = ViewTheme.accent(for: m.view, dark: isDark)
                                    let mBg = ViewTheme.container(for: m.view, dark: isDark)
                                    let dp = GeoMath.shared.parseIsoDate(isoDate: m.date)
                                    let dateText: String = {
                                        if let p = dp {
                                            let mo = max(1, min(12, p.second?.intValue ?? 1))
                                            return "\(p.third?.intValue ?? 1) \(s.monthShort[mo - 1]) \(p.first?.intValue ?? 2026)"
                                        }
                                        return m.date
                                    }()
                                    let hourText = GeoMath.shared.formatHourClockAmPm(hour: Int32(m.hour), use24Hour: state.use24HourTime)

                                    Button {
                                        if available {
                                            store.jumpToMoment(moment: m)
                                        }
                                    } label: {
                                        HStack(alignment: .top, spacing: 12) {
                                            Image(systemName: momentSymbol(m.category))
                                                .font(.system(size: 16, weight: .semibold))
                                                .foregroundStyle(mAccent)
                                                .frame(width: 36, height: 36)
                                                .background(mBg, in: RoundedRectangle(cornerRadius: 12, style: .continuous))

                                            VStack(alignment: .leading, spacing: 3) {
                                                HStack(spacing: 6) {
                                                    Text(m.title(locale: state.effectiveLocale))
                                                        .font(.system(size: 13.5, weight: .bold))
                                                        .foregroundStyle(.primary)
                                                        .lineLimit(1)
                                                    Spacer(minLength: 4)
                                                    if !available {
                                                        Text(s.pickerMomentUnavailable)
                                                            .font(.system(size: 10, weight: .bold))
                                                            .foregroundStyle(.secondary)
                                                            .padding(.horizontal, 7)
                                                            .padding(.vertical, 2)
                                                            .background(Color.primary.opacity(0.09), in: Capsule())
                                                    }
                                                }
                                                Text(m.summary(locale: state.effectiveLocale))
                                                    .font(.system(size: 12))
                                                    .foregroundStyle(.secondary)
                                                    .multilineTextAlignment(.leading)
                                                HStack {
                                                    Text("\(dateText) · \(hourText)")
                                                        .font(.system(size: 11, weight: .semibold))
                                                        .monospacedDigit()
                                                        .foregroundStyle(.secondary)
                                                    Spacer()
                                                    Text(s.viewName(view: m.view))
                                                        .font(.system(size: 10.5, weight: .bold))
                                                        .foregroundStyle(mAccent)
                                                        .padding(.horizontal, 8)
                                                        .padding(.vertical, 2)
                                                        .background(mBg, in: Capsule())
                                                }
                                                .padding(.top, 2)
                                            }
                                        }
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 11)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .background(Color.primary.opacity(isDark ? 0.07 : 0.045), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                                        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.11), lineWidth: 1))
                                        .opacity(available ? 1.0 : 0.45)
                                    }
                                    .buttonStyle(.plain)
                                    .disabled(!available)
                                }
                            }

                            if hasUnavailable {
                                Text(s.pickerMomentBackfillHint)
                                    .font(.system(size: 11))
                                    .foregroundStyle(.secondary)
                                    .multilineTextAlignment(.center)
                                    .padding(.horizontal, 6)
                            }
                        } else {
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
                        }
                    } else {
                        let effectiveMinute: Int32 = allowMinutes ? pickedMinute : 0

                        VStack(spacing: 14) {
                            // Crisp native iOS digital readout
                            HStack(spacing: 2) {
                                if state.use24HourTime {
                                    Text(String(format: "%02d", pickedHour))
                                        .foregroundStyle(accent)
                                    Text(":")
                                        .foregroundStyle(.secondary)
                                    Text(String(format: "%02d", effectiveMinute))
                                        .foregroundStyle(allowMinutes ? accent : .secondary.opacity(0.5))
                                } else {
                                    let h12 = pickedHour % 12 == 0 ? 12 : Int(pickedHour % 12)
                                    Text("\(h12)")
                                        .foregroundStyle(accent)
                                    Text(":")
                                        .foregroundStyle(.secondary)
                                    Text(String(format: "%02d", effectiveMinute))
                                        .foregroundStyle(allowMinutes ? accent : .secondary.opacity(0.5))
                                    Text(pickedHour < 12 ? "AM" : "PM")
                                        .font(.system(size: 22, weight: .bold, design: .rounded))
                                        .foregroundStyle(accent)
                                        .padding(.leading, 6)
                                }
                            }
                            .font(.system(size: 36, weight: .bold, design: .rounded))
                            .monospacedDigit()
                            .padding(.top, 2)

                            // Native iOS dual scrolling wheels (minute column locked to 00 when interpolation is off or hourOnly)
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
                                        .foregroundStyle(.secondary)
                                        .opacity(allowMinutes ? 1.0 : 0.45)
                                        .frame(width: 104)
                                }

                                HStack(spacing: 0) {
                                    Picker(
                                        s.pickerHour,
                                        selection: Binding(
                                            get: { Int(pickedHour) },
                                            set: {
                                                pickedHour = Int32($0)
                                                if !allowMinutes { pickedMinute = 0 }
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

                                    if allowMinutes {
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

                            if !allowMinutes {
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

                    if !(!hourOnly && activeTab == 0 && dateSubTab == 1) {
                    HStack(spacing: 10) {
                        Button((!hourOnly && activeTab == 0) ? s.pickerLatest : s.pickerNow) {
                            let hm = PlatformContext.shared.currentLocalHourMinute()
                            pickedHour = hm.first?.int32Value ?? 12
                            pickedMinute = allowMinutes ? (hm.second?.int32Value ?? 0) : 0
                            if !hourOnly {
                                let latest = store.latestDateForActiveView()
                                pickedDate = latest
                                showYearMonthGrid = false
                                if let p = GeoMath.shared.parseIsoDate(isoDate: latest) {
                                    viewYear = p.first?.intValue ?? 2026
                                    viewMonth = p.second?.intValue ?? 1
                                }
                            }
                        }
                        .buttonStyle(.bordered)
                        .clipShape(Capsule())

                        Button(s.pickerDone) {
                            store.setDateTime(
                                date: hourOnly ? state.date : pickedDate,
                                hour: pickedHour,
                                minute: allowMinutes ? pickedMinute : 0
                            )
                            store.closeDateTimePicker()
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(accent)
                        .clipShape(Capsule())
                    }
                    }
                }
                .padding()
            }
            .navigationTitle(hourOnly ? s.pickerTimeTab : "\(s.pickerDateTab) & \(s.pickerTimeTab)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(s.close) { store.closeDateTimePicker() }
                }
            }
        }
        .onAppear {
            activeTab = (state.pickerHourOnly || state.pickerInitialTab == .time) ? 1 : 0
            dateSubTab = 0
            pickedDate = state.date
            pickedHour = state.hour
            pickedMinute = (!state.pickerHourOnly && state.isContinuousTime) ? state.minute : 0
            if let p = GeoMath.shared.parseIsoDate(isoDate: state.date) {
                viewYear = p.first?.intValue ?? 2026
                viewMonth = p.second?.intValue ?? 1
            }
        }
    }

    private func momentSymbol(_ cat: MomentCategory) -> String {
        switch cat {
        case .trophy: return "trophy.fill"
        case .rain: return "cloud.heavyrain.fill"
        case .sun: return "sun.max.fill"
        case .film: return "film.fill"
        case .festive: return "sparkles"
        case .lockdown: return "lock.fill"
        default: return "sparkles"
        }
    }
}

// --- 2. Settings Sheet (Grouped 20pt Squircle Sections — Exact Web `SettingsModal.vue` Parity!) ---

struct SettingsSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    var body: some View {
        let s = state.strings
        let cfg = state.settings
        let accent = ViewTheme.accent(for: state.view, dark: isDark)
        let isInterp = cfg.dataMode == .interpolated
        let streetsEnabled = cfg.movementPathMode != .arcs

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
                VStack(spacing: 14) {
                    // Section 1: General (Appearance, Language, 24-hour time)
                    settingsGroupSection(title: s.settingsSectionGeneral) {
                        settingBlockItem(title: s.themeLabel, desc: s.themeDesc) {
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

                        settingGroupDivider()

                        settingBlockItem(title: s.languageLabel, desc: s.languageDesc) {
                            Picker("", selection: Binding(get: { state.effectiveLocale }, set: { store.setLocale(locale: $0) })) {
                                Text("English").tag(AppLocale.en)
                                Text("Italiano").tag(AppLocale.it)
                            }
                            .pickerStyle(.segmented)
                        }

                        settingGroupDivider()

                        settingToggleItem(
                            title: s.use24HourTimeLabel,
                            desc: s.use24HourTimeDesc,
                            isOn: Binding(
                                get: { state.use24HourTime },
                                set: { store.setUse24HourTime(enabled: $0) }
                            ),
                            accent: accent
                        )
                    }

                    // Section 2: Map display (Movement paths, Full street width, Place labels, Ambient animations)
                    settingsGroupSection(title: s.settingsSectionMapDisplay) {
                        settingBlockItem(title: s.movementStyleLabel, desc: s.movementStyleDesc) {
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

                        settingGroupDivider()

                        settingToggleItem(
                            title: s.fullStreetWidthLabel,
                            desc: s.fullStreetWidthDesc,
                            isOn: Binding(
                                get: { streetsEnabled && cfg.fullStreetWidth },
                                set: { store.setFullStreetWidth(enabled: $0) }
                            ),
                            enabled: streetsEnabled,
                            accent: accent
                        )

                        settingGroupDivider()

                        settingToggleItem(
                            title: s.placeLabelsLabel,
                            desc: s.placeLabelsDesc,
                            isOn: Binding(get: { cfg.showPlaceLabels }, set: { store.setShowPlaceLabels(enabled: $0) }),
                            accent: accent
                        )

                        settingGroupDivider()

                        settingToggleItem(
                            title: s.ambientLabel,
                            desc: s.ambientDesc,
                            isOn: Binding(get: { cfg.ambientAnimations }, set: { store.setAmbientAnimations(enabled: $0) }),
                            accent: accent
                        )
                    }

                    // Section 3: Time & playback (Data transitions, Time scrubbing, Timelapse speed)
                    settingsGroupSection(title: s.settingsSectionTimePlayback) {
                        settingBlockItem(title: s.dataModeLabel, desc: s.dataModeDesc) {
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

                        settingGroupDivider()

                        settingBlockItem(title: s.timeScrubLabel, desc: s.timeScrubDesc, muted: !isInterp) {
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

                        settingGroupDivider()

                        settingBlockItem(title: s.timelapseSpeedLabel, desc: nil) {
                            Picker("", selection: Binding(get: { min(cfg.timelapseSpeed, 2.0) }, set: { store.setTimelapseSpeed(speed: $0) })) {
                                Text("0.5×").tag(0.5)
                                Text("1×").tag(1.0)
                                Text("2×").tag(2.0)
                            }
                            .pickerStyle(.segmented)
                        }
                    }

                    // About & Credits shortcut card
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

    private func settingsGroupSection<Content: View>(title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title.uppercased())
                .font(.system(size: 11.5, weight: .bold))
                .tracking(0.5)
                .foregroundStyle(.secondary)
                .padding(.leading, 6)
            VStack(spacing: 0) {
                content()
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
        }
    }

    private func settingGroupDivider() -> some View {
        Divider().opacity(0.45)
    }

    private func settingBlockItem<Content: View>(title: String, desc: String?, muted: Bool = false, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 13.5, weight: .bold))
                if let desc, !desc.isEmpty {
                    Text(desc).font(.caption).foregroundStyle(.secondary)
                }
            }
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .opacity(muted ? 0.48 : 1.0)
    }

    private func settingToggleItem(title: String, desc: String, isOn: Binding<Bool>, enabled: Bool = true, accent: Color) -> some View {
        Toggle(isOn: isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 13.5, weight: .bold))
                Text(desc).font(.caption).foregroundStyle(.secondary)
            }
        }
        .tint(accent)
        .disabled(!enabled)
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .opacity(enabled ? 1.0 : 0.48)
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
                            centeredRow("shoeprints.fill", ViewTheme.accent(for: .attendance, dark: isDark), ViewTheme.container(for: .attendance, dark: isDark), s.viewAttendance, s.attendanceDesc)
                            centeredRow("figure.walk", ViewTheme.accent(for: .movements, dark: isDark), ViewTheme.container(for: .movements, dark: isDark), s.viewMovements, s.passengersDesc)
                            centeredRow("timer", ViewTheme.accent(for: .medians, dark: isDark), ViewTheme.container(for: .medians, dark: isDark), s.viewMedians, s.mediansDesc)
                        }

                        modalCard(heading: s.controlsTitle) {
                            centeredRow("clock.fill", accent, accentBg, s.tipTimeMachineTitle, s.tipTimeMachine)
                            centeredRow("point.topleft.down.curvedto.point.bottomright.up", accent, accentBg, s.tipPacketsTitle, s.tipPackets)
                            // BarChart icon matching Web's "3D Skyline & Charts" item
                            centeredRow("chart.bar.fill", accent, accentBg, s.tipInteractTitle, s.tipInteract)
                        }

                        modalCard(heading: s.contributeTitle) {
                            centeredRow("wifi", accent, accentBg, s.contributeWifiTitle, s.contributeWifiDesc)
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
                    centeredRow("shoeprints.fill", ViewTheme.accent(for: .attendance, dark: isDark), ViewTheme.container(for: .attendance, dark: isDark), s.datasetAttendanceTitle, s.datasetAttendance)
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

                    // Derived severe-weather alert banners (yellow/orange moderate, red severe, purple extreme)
                    if !detail.alerts.isEmpty {
                        VStack(spacing: 8) {
                            ForEach(detail.alerts, id: \.kind.name) { alert in
                                WeatherAlertBannerView(alert: alert, isDark: isDark)
                            }
                        }
                    }

                    // Hero current-hour card (exact Web WeatherModal.vue parity)
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(alignment: .center, spacing: 12) {
                            WeatherIconView(category: detail.active.category, isDark: isDark, size: 40)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(detail.active.tempLabel)
                                    .font(.system(size: 28, weight: .heavy, design: .rounded))
                                    .monospacedDigit()
                                    .foregroundStyle(primaryText)
                                let compTemp: String? = detail.active.feelsLikeLabel.map { fl in
                                    detail.active.isFeelsLike
                                        ? "\(s.weatherActualTemp) \(detail.active.actualTempLabel)"
                                        : "\(s.weatherFeelsLike) \(fl)"
                                }
                                Text(compTemp.map { "\(detail.active.conditionLabel) · \($0)" } ?? detail.active.conditionLabel)
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(secondaryText)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)

                            if detail.hasFeelsLike {
                                let isFeels = state.settings.useFeelsLikeTemp
                                Button {
                                    store.setUseFeelsLikeTemp(enabled: !isFeels)
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "arrow.left.arrow.right")
                                            .font(.system(size: 11, weight: .bold))
                                        Text(isFeels ? s.weatherFeelsLike : s.weatherActualTemp)
                                            .font(.system(size: 12, weight: .bold))
                                            .lineLimit(1)
                                    }
                                    .foregroundStyle(isFeels ? Color.white : primaryText)
                                    .padding(.horizontal, 10)
                                    .frame(height: 32)
                                    .background(
                                        Capsule().fill(isFeels ? accent : Color.primary.opacity(isDark ? 0.11 : 0.07))
                                    )
                                    .overlay(
                                        Capsule().strokeBorder(
                                            isFeels ? accent : Color.primary.opacity(0.16),
                                            lineWidth: 1
                                        )
                                    )
                                }
                                .buttonStyle(.plain)
                                .fixedSize()
                                .accessibilityLabel(s.weatherSwitchTempMode)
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

                        if detail.active.humidity >= 0 || detail.active.windSpeedKmh >= 0 {
                            HStack(spacing: 8) {
                                if detail.active.humidity >= 0 {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(s.weatherHumidity.uppercased())
                                            .font(.system(size: 10, weight: .bold))
                                            .tracking(0.4)
                                            .foregroundStyle(secondaryText)
                                        Text("\(detail.active.humidity)%")
                                            .font(.system(size: 12.5, weight: .bold))
                                            .monospacedDigit()
                                            .foregroundStyle(primaryText)
                                    }
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .background(Color.primary.opacity(isDark ? 0.08 : 0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                }

                                if detail.active.windSpeedKmh >= 0 {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(s.weatherWind.uppercased())
                                            .font(.system(size: 10, weight: .bold))
                                            .tracking(0.4)
                                            .foregroundStyle(secondaryText)
                                        Text("\(detail.active.windSpeedKmh) km/h")
                                            .font(.system(size: 12.5, weight: .bold))
                                            .monospacedDigit()
                                            .foregroundStyle(primaryText)
                                    }
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .background(Color.primary.opacity(isDark ? 0.08 : 0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                }
                            }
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

private struct WeatherAlertBannerView: View {
    let alert: WeatherAlert
    let isDark: Bool

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        let (bgStart, bgEnd, borderCol, iconBg, iconTint, titleCol, chipBg, descCol): (Color, Color, Color, Color, Color, Color, Color, Color) = {
            switch alert.severity {
            case .extreme:
                return (
                    isDark ? Color(hex: 0xA855F7).opacity(0.24) : Color(hex: 0xF3E8FF),
                    isDark ? Color(hex: 0xA855F7).opacity(0.24) : Color(hex: 0xF3E8FF),
                    isDark ? Color(hex: 0xC084FC).opacity(0.50) : Color(hex: 0x9333EA).opacity(0.40),
                    isDark ? Color(hex: 0x9333EA) : Color(hex: 0x7E22CE),
                    Color.white,
                    isDark ? Color(hex: 0xE9D5FF) : Color(hex: 0x581C87),
                    isDark ? Color(hex: 0xC084FC).opacity(0.24) : Color(hex: 0x7E22CE).opacity(0.16),
                    isDark ? Color(hex: 0xD8B4FE) : Color(hex: 0x6B21A8)
                )
            case .severe:
                return (
                    isDark ? Color(hex: 0xEF4444).opacity(0.22) : Color(hex: 0xFEE2E2),
                    isDark ? Color(hex: 0xEF4444).opacity(0.22) : Color(hex: 0xFEE2E2),
                    isDark ? Color(hex: 0xF87171).opacity(0.48) : Color(hex: 0xDC2626).opacity(0.38),
                    isDark ? Color(hex: 0xEF4444) : Color(hex: 0xDC2626),
                    Color.white,
                    isDark ? Color(hex: 0xFECACA) : Color(hex: 0x991B1B),
                    isDark ? Color(hex: 0xF87171).opacity(0.22) : Color(hex: 0xDC2626).opacity(0.15),
                    isDark ? Color(hex: 0xFCA5A5) : Color(hex: 0x7F1D1D)
                )
            default:
                return (
                    isDark ? Color(hex: 0xF59E0B).opacity(0.24) : Color(hex: 0xFEF3C7),
                    isDark ? Color(hex: 0xEA580C).opacity(0.22) : Color(hex: 0xFFEDD5),
                    isDark ? Color(hex: 0xFBBF24).opacity(0.45) : Color(hex: 0xD97706).opacity(0.36),
                    isDark ? Color(hex: 0xF59E0B) : Color(hex: 0xD97706),
                    isDark ? Color(hex: 0x1C1917) : Color.white,
                    isDark ? Color(hex: 0xFDE68A) : Color(hex: 0x92400E),
                    isDark ? Color(hex: 0xFBBF24).opacity(0.20) : Color(hex: 0xD97706).opacity(0.16),
                    isDark ? Color(hex: 0xFCD34D) : Color(hex: 0x78350F)
                )
            }
        }()

        let symbolName: String = {
            switch alert.kind {
            case .heat: return "thermometer.high"
            case .rain: return "drop.fill"
            case .storm: return "cloud.bolt.rain.fill"
            case .wind: return "wind"
            case .cold: return "thermometer.snowflake"
            case .snow: return "snowflake"
            case .aqi: return "facemask.fill"
            default: return "exclamationmark.triangle.fill"
            }
        }()

        HStack(alignment: .center, spacing: 11) {
            Image(systemName: symbolName)
                .font(.system(size: 14, weight: .bold))
                .foregroundStyle(iconTint)
                .frame(width: 30, height: 30)
                .background(iconBg, in: Circle())

            VStack(alignment: .leading, spacing: 2) {
                HStack(alignment: .center, spacing: 8) {
                    Text(alert.title)
                        .font(.system(size: 13, weight: .heavy))
                        .foregroundStyle(titleCol)
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    Text(alert.severityLabel.uppercased())
                        .font(.system(size: 9.5, weight: .heavy))
                        .tracking(0.4)
                        .foregroundStyle(titleCol)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(chipBg, in: Capsule())
                }
                Text(alert.detailText)
                    .font(.system(size: 12, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(descCol)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 13)
        .padding(.vertical, 10)
        .background(
            LinearGradient(colors: [bgStart, bgEnd], startPoint: .topLeading, endPoint: .bottomTrailing),
            in: shape
        )
        .overlay(shape.strokeBorder(borderCol, lineWidth: 1))
    }
}

// --- 7. Share Link & Enhanced Editorial Map Snapshot Sheet ---

struct SnapshotPngTransferable: Transferable {
    let image: UIImage

    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .png) { item in
            item.image.pngData() ?? Data()
        }
    }
}

private struct SnapshotAccentColors {
    let primary: UIColor
    let soft: UIColor
    let glow: UIColor
}

private func snapshotAccentColors(for view: ViewType) -> SnapshotAccentColors {
    switch view {
    case .crowding:
        return SnapshotAccentColors(
            primary: UIColor(red: 0xFB/255.0, green: 0x8C/255.0, blue: 0x00/255.0, alpha: 1),
            soft: UIColor(red: 0xFF/255.0, green: 0xCC/255.0, blue: 0x80/255.0, alpha: 1),
            glow: UIColor(red: 0xE6/255.0, green: 0x51/255.0, blue: 0x00/255.0, alpha: 1)
        )
    case .attendance:
        return SnapshotAccentColors(
            primary: UIColor(red: 0xE5/255.0, green: 0x39/255.0, blue: 0x35/255.0, alpha: 1),
            soft: UIColor(red: 0xEF/255.0, green: 0x9A/255.0, blue: 0x9A/255.0, alpha: 1),
            glow: UIColor(red: 0xB7/255.0, green: 0x1C/255.0, blue: 0x1C/255.0, alpha: 1)
        )
    case .movements:
        return SnapshotAccentColors(
            primary: UIColor(red: 0x67/255.0, green: 0x3A/255.0, blue: 0xB7/255.0, alpha: 1),
            soft: UIColor(red: 0xCE/255.0, green: 0xB7/255.0, blue: 0xFF/255.0, alpha: 1),
            glow: UIColor(red: 0x45/255.0, green: 0x27/255.0, blue: 0xA0/255.0, alpha: 1)
        )
    case .medians:
        return SnapshotAccentColors(
            primary: UIColor(red: 0xD8/255.0, green: 0x1B/255.0, blue: 0x60/255.0, alpha: 1),
            soft: UIColor(red: 0xF8/255.0, green: 0xBB/255.0, blue: 0xD0/255.0, alpha: 1),
            glow: UIColor(red: 0x88/255.0, green: 0x0E/255.0, blue: 0x4F/255.0, alpha: 1)
        )
    default:
        return SnapshotAccentColors(
            primary: UIColor(red: 0x1E/255.0, green: 0x88/255.0, blue: 0xE5/255.0, alpha: 1),
            soft: UIColor(red: 0x90/255.0, green: 0xCA/255.0, blue: 0xF9/255.0, alpha: 1),
            glow: UIColor(red: 0x15/255.0, green: 0x65/255.0, blue: 0xC0/255.0, alpha: 1)
        )
    }
}

private func drawSnapshotBrandMark(ctx: CGContext, x: CGFloat, y: CGFloat, size: CGFloat, accent: SnapshotAccentColors) {
    ctx.saveGState()
    let rect = CGRect(x: x, y: y, width: size, height: size)
    let path = UIBezierPath(roundedRect: rect, cornerRadius: size * 0.28).cgPath
    ctx.addPath(path)
    ctx.clip()

    if let grad = CGGradient(
        colorsSpace: CGColorSpaceCreateDeviceRGB(),
        colors: [accent.primary.cgColor, accent.glow.cgColor] as CFArray,
        locations: [0, 1]
    ) {
        ctx.drawLinearGradient(grad, start: CGPoint(x: x, y: y), end: CGPoint(x: x + size, y: y + size), options: [])
    }

    let scale = size / 512.0
    ctx.translateBy(x: x, y: y)
    ctx.scaleBy(x: scale, y: scale)

    // Subtle top sheen
    ctx.setFillColor(UIColor.white.withAlphaComponent(0.14).cgColor)
    ctx.fillEllipse(in: CGRect(x: 88, y: 4, width: 336, height: 336))

    // 3 radiating Wi-Fi arcs above the Two Towers
    let arcs: [(CGFloat, CGFloat, CGFloat, CGFloat)] = [
        (168, 30, 166, 0.92),
        (112, 30, 206, 0.96),
        (58, 28, 242, 1.0),
    ]
    let deg = CGFloat.pi / 180.0
    ctx.setLineCap(.round)
    for (r, lw, yEnd, op) in arcs {
        let cy = yEnd + sqrt(max(0, r * r - (r * 0.78) * (r * 0.78))) * 0.45
        ctx.setStrokeColor(UIColor.white.withAlphaComponent(op).cgColor)
        ctx.setLineWidth(lw)
        ctx.beginPath()
        ctx.addArc(center: CGPoint(x: 256, y: cy), radius: r, startAngle: 218 * deg, endAngle: 322 * deg, clockwise: false)
        ctx.strokePath()
    }

    // Base plaza arc
    ctx.setStrokeColor(UIColor.white.withAlphaComponent(0.62).cgColor)
    ctx.setLineWidth(14)
    ctx.beginPath()
    ctx.move(to: CGPoint(x: 106, y: 420))
    ctx.addQuadCurve(to: CGPoint(x: 406, y: 420), control: CGPoint(x: 256, y: 398))
    ctx.strokePath()

    // Torre degli Asinelli
    ctx.setFillColor(UIColor.white.cgColor)
    ctx.beginPath()
    ctx.move(to: CGPoint(x: 210, y: 252))
    ctx.addLine(to: CGPoint(x: 246, y: 252))
    ctx.addLine(to: CGPoint(x: 254, y: 406))
    ctx.addLine(to: CGPoint(x: 202, y: 406))
    ctx.closePath()
    ctx.fillPath()
    ctx.addPath(UIBezierPath(roundedRect: CGRect(x: 206, y: 240, width: 44, height: 15), cornerRadius: 4).cgPath)
    ctx.fillPath()

    // Leaning Torre della Garisenda (7.5 deg)
    ctx.saveGState()
    ctx.translateBy(x: 300, y: 406)
    ctx.rotate(by: 7.5 * deg)
    ctx.translateBy(x: -20, y: -108)
    ctx.setFillColor(UIColor.white.withAlphaComponent(0.84).cgColor)
    ctx.beginPath()
    ctx.move(to: CGPoint(x: 4, y: 0))
    ctx.addLine(to: CGPoint(x: 40, y: 0))
    ctx.addLine(to: CGPoint(x: 44, y: 108))
    ctx.addLine(to: CGPoint(x: 0, y: 108))
    ctx.closePath()
    ctx.fillPath()
    ctx.setFillColor(UIColor.white.withAlphaComponent(0.92).cgColor)
    ctx.addPath(UIBezierPath(roundedRect: CGRect(x: 1, y: -10, width: 42, height: 13), cornerRadius: 3).cgPath)
    ctx.fillPath()
    ctx.restoreGState()

    ctx.restoreGState()
}

/// Composite a pure-map `MLNMapView` capture into an editorial, social-ready PNG card
/// matching Web (`src/frontend/utils/snapshot.ts`) and Android (`ShareSnapshot.kt`).
func renderEnhancedSnapshot(
    base: UIImage,
    meta: SnapshotMeta,
    view: ViewType,
    maxEdge: CGFloat = 1520,
    alignMultiple: Int = 2
) -> UIImage {
    let pxW = max(1.0, base.size.width * base.scale)
    let pxH = max(1.0, base.size.height * base.scale)
    let srcRatio = pxW / pxH

    var cropX: CGFloat = 0
    var cropY: CGFloat = 0
    var cropW = pxW
    var cropH = pxH
    if srcRatio > 1.82 {
        cropW = min(pxW, round(pxH * 1.778))
        cropX = (pxW - cropW) / 2.0
    } else if srcRatio < 0.72 {
        cropH = min(pxH, round(pxW / 0.78))
        cropY = (pxH - cropH) / 2.0
    }

    let minLongEdge: CGFloat = min(1040, maxEdge)
    let rawLong = max(cropW, cropH)
    let scaleFactor: CGFloat = rawLong > maxEdge ? (maxEdge / rawLong) : (rawLong < minLongEdge ? (minLongEdge / rawLong) : 1.0)

    let align = CGFloat(max(2, alignMultiple))
    let rawOutW = max(640, round(cropW * scaleFactor))
    let rawOutH = max(540, round(cropH * scaleFactor))
    let outW = round(rawOutW / align) * align
    let outH = round(rawOutH / align) * align
    let outSize = CGSize(width: outW, height: outH)

    let fmt = UIGraphicsImageRendererFormat()
    fmt.scale = 1.0
    fmt.opaque = true
    let renderer = UIGraphicsImageRenderer(size: outSize, format: fmt)

    return renderer.image { renderCtx in
        let ctx = renderCtx.cgContext
        ctx.interpolationQuality = .high

        // 1. Full-bleed crisp map base (cropped & scaled)
        if let cgImg = base.cgImage,
           let cropped = cgImg.cropping(to: CGRect(x: cropX, y: cropY, width: cropW, height: cropH)) {
            UIImage(cgImage: cropped).draw(in: CGRect(origin: .zero, size: outSize))
        } else {
            base.draw(in: CGRect(origin: .zero, size: outSize))
        }

        let unit = min(outW, outH)
        let pad = max(24.0, round(unit * 0.036))
        let accent = snapshotAccentColors(for: view)
        let colorSpace = CGColorSpaceCreateDeviceRGB()

        // 2. Top subtle vignette
        if let topGrad = CGGradient(
            colorsSpace: colorSpace,
            colors: [
                UIColor(red: 8/255, green: 12/255, blue: 20/255, alpha: 0.42).cgColor,
                UIColor(red: 8/255, green: 12/255, blue: 20/255, alpha: 0.0).cgColor,
            ] as CFArray,
            locations: [0, 1]
        ) {
            ctx.drawLinearGradient(topGrad, start: .zero, end: CGPoint(x: 0, y: outH * 0.20), options: [])
        }

        // 3. Bottom editorial scrim
        let scrimTop = outH * 0.56
        if let botGrad = CGGradient(
            colorsSpace: colorSpace,
            colors: [
                UIColor(red: 8/255, green: 12/255, blue: 20/255, alpha: 0.0).cgColor,
                UIColor(red: 8/255, green: 12/255, blue: 20/255, alpha: 0.46).cgColor,
                UIColor(red: 8/255, green: 12/255, blue: 20/255, alpha: 0.78).cgColor,
                UIColor(red: 8/255, green: 12/255, blue: 20/255, alpha: 0.90).cgColor,
            ] as CFArray,
            locations: [0, 0.42, 0.76, 1]
        ) {
            ctx.drawLinearGradient(botGrad, start: CGPoint(x: 0, y: scrimTop), end: CGPoint(x: 0, y: outH), options: [])
        }

        // 4. Top-left floating frosted brand pill
        let brandFontSize = min(max(round(unit * 0.025), 18), 25)
        let chipFontSize = min(max(round(unit * 0.019), 13.5), 18.5)
        let markSize = round(brandFontSize * 1.48)
        let pillH = round(markSize + max(14, unit * 0.018))
        let pillPadX = round(pillH * 0.24)
        let innerGap = round(brandFontSize * 0.52)

        let brandText = "Bologna Wi-Fi Map" as NSString
        let brandAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: brandFontSize, weight: .bold),
            .foregroundColor: UIColor(red: 0xF8/255, green: 0xFA/255, blue: 0xFC/255, alpha: 1),
        ]
        let brandSz = brandText.size(withAttributes: brandAttrs)

        let chipText = meta.viewLabel as NSString
        let chipAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: chipFontSize, weight: .bold),
            .foregroundColor: UIColor.white,
        ]
        let chipTextSz = chipText.size(withAttributes: chipAttrs)
        let chipPadX = round(chipFontSize * 0.72)
        let chipH = round(chipFontSize * 1.72)
        let chipW = round(chipTextSz.width + chipPadX * 2)

        let pillW = min(
            outW - pad * 2,
            round(pillPadX + markSize + innerGap + brandSz.width + innerGap + chipW + pillPadX * 0.9)
        )
        let pillRect = CGRect(x: pad, y: pad, width: pillW, height: pillH)
        let pillPath = UIBezierPath(roundedRect: pillRect, cornerRadius: pillH / 2)

        ctx.saveGState()
        ctx.setShadow(offset: CGSize(width: 0, height: unit * 0.008), blur: unit * 0.022, color: UIColor.black.withAlphaComponent(0.35).cgColor)
        UIColor(red: 14/255, green: 18/255, blue: 26/255, alpha: 0.80).setFill()
        pillPath.fill()
        ctx.restoreGState()

        UIColor.white.withAlphaComponent(0.22).setStroke()
        pillPath.lineWidth = max(1, unit * 0.0014)
        pillPath.stroke()

        let markX = pad + pillPadX
        let markY = pad + (pillH - markSize) / 2
        drawSnapshotBrandMark(ctx: ctx, x: markX, y: markY, size: markSize, accent: accent)

        let brandX = markX + markSize + innerGap
        brandText.draw(at: CGPoint(x: brandX, y: pad + (pillH - brandSz.height) / 2), withAttributes: brandAttrs)

        let chipX = brandX + brandSz.width + innerGap
        let chipY = pad + (pillH - chipH) / 2
        if chipX + chipW <= pad + pillW - pillPadX * 0.5 {
            let chipPath = UIBezierPath(roundedRect: CGRect(x: chipX, y: chipY, width: chipW, height: chipH), cornerRadius: chipH / 2)
            accent.primary.setFill()
            chipPath.fill()
            chipText.draw(
                at: CGPoint(x: chipX + (chipW - chipTextSz.width) / 2, y: chipY + (chipH - chipTextSz.height) / 2),
                withAttributes: chipAttrs
            )
        }

        // 5. Bottom editorial info bar
        let headlineSize = min(max(round(unit * 0.041), 25), 42)
        let kpiSize = min(max(round(unit * 0.025), 16), 26)
        let metaSize = min(max(round(unit * 0.021), 14), 21)
        let wmSize = min(max(round(unit * 0.0185), 13), 18.5)

        let isNarrow = outW < 820
        let wmText = meta.watermark as NSString
        let wmAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: wmSize, weight: .semibold),
            .foregroundColor: UIColor.white.withAlphaComponent(isNarrow ? 0.66 : 0.72),
        ]
        let wmSz = wmText.size(withAttributes: wmAttrs)

        let hasTemp = !(meta.weatherTemp?.isEmpty ?? true)
        let hasAqi = meta.aqiValue >= 0
        let hasWeatherBadge = hasTemp || hasAqi
        let badgeFontSize = round(metaSize * 0.92)
        let badgeAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: badgeFontSize, weight: .bold),
            .foregroundColor: UIColor.white,
        ]
        let weatherBadgeH = round(badgeFontSize * 1.72)
        let weatherPadX = round(badgeFontSize * 0.68)
        let dotSize = round(badgeFontSize * 0.56)
        let badgeGap = round(badgeFontSize * 0.48)

        var weatherBadgeW: CGFloat = 0
        if hasWeatherBadge {
            var innerW: CGFloat = 0
            if let temp = meta.weatherTemp, hasTemp {
                innerW += (temp as NSString).size(withAttributes: badgeAttrs).width
            }
            if hasTemp && hasAqi {
                innerW += badgeGap * 1.3
            }
            if hasAqi {
                innerW += dotSize + badgeGap * 0.6 + ("AQI \(meta.aqiValue)" as NSString).size(withAttributes: badgeAttrs).width
            }
            weatherBadgeW = round(innerW + weatherPadX * 2)
        }

        var cursorY = outH - pad
        let metaRowHeight = max(metaSize * 1.35, hasWeatherBadge ? weatherBadgeH : 0)
        let showMetaRow = !meta.dateTimeLine.isEmpty || hasWeatherBadge
        let rightReserved = isNarrow ? 0 : (wmSz.width + pad * 0.85)
        let maxTextW = max(180, outW - pad * 2 - rightReserved)

        if isNarrow {
            wmText.draw(at: CGPoint(x: outW - pad - wmSz.width, y: cursorY - wmSz.height), withAttributes: wmAttrs)
            cursorY -= wmSz.height + round(wmSize * 0.55)
        } else {
            wmText.draw(at: CGPoint(x: outW - pad - wmSz.width, y: cursorY - wmSz.height - 2), withAttributes: wmAttrs)
        }

        let truncStyle = NSMutableParagraphStyle()
        truncStyle.lineBreakMode = .byTruncatingTail

        if showMetaRow {
            let rowCenterY = cursorY - metaRowHeight / 2
            var xPtr = pad

            if !meta.dateTimeLine.isEmpty {
                let metaAttrs: [NSAttributedString.Key: Any] = [
                    .font: UIFont.systemFont(ofSize: metaSize, weight: .semibold),
                    .foregroundColor: UIColor(red: 0xF1/255, green: 0xF5/255, blue: 0xF9/255, alpha: 0.84),
                    .paragraphStyle: truncStyle,
                ]
                let avail = max(120, maxTextW - (hasWeatherBadge ? weatherBadgeW + badgeGap * 1.4 : 0))
                let nsDate = meta.dateTimeLine as NSString
                let measured = nsDate.size(withAttributes: metaAttrs)
                let drawW = min(measured.width, avail)
                nsDate.draw(
                    in: CGRect(x: xPtr, y: rowCenterY - measured.height / 2, width: drawW, height: measured.height),
                    withAttributes: metaAttrs
                )
                xPtr += drawW + round(badgeGap * 1.35)
            }

            if hasWeatherBadge && xPtr + weatherBadgeW <= outW - pad {
                let by = rowCenterY - weatherBadgeH / 2
                let bRect = CGRect(x: xPtr, y: by, width: weatherBadgeW, height: weatherBadgeH)
                let bPath = UIBezierPath(roundedRect: bRect, cornerRadius: weatherBadgeH / 2)
                UIColor.white.withAlphaComponent(0.14).setFill()
                bPath.fill()
                UIColor.white.withAlphaComponent(0.22).setStroke()
                bPath.lineWidth = max(1, unit * 0.0012)
                bPath.stroke()

                var bx = xPtr + weatherPadX
                if let temp = meta.weatherTemp, hasTemp {
                    let nsTemp = temp as NSString
                    let tSz = nsTemp.size(withAttributes: badgeAttrs)
                    nsTemp.draw(at: CGPoint(x: bx, y: rowCenterY - tSz.height / 2), withAttributes: badgeAttrs)
                    bx += tSz.width
                }
                if hasTemp && hasAqi {
                    bx += round(badgeGap * 0.65)
                    UIColor.white.withAlphaComponent(0.35).setFill()
                    ctx.fill(CGRect(x: bx, y: rowCenterY - badgeFontSize * 0.42, width: max(1, unit * 0.0015), height: badgeFontSize * 0.84))
                    bx += round(badgeGap * 0.65)
                }
                if hasAqi {
                    let hex = UInt32(meta.aqiColorHex != 0 ? meta.aqiColorHex : 0x22C55E)
                    let dotCol = UIColor(
                        red: CGFloat((hex >> 16) & 0xFF) / 255.0,
                        green: CGFloat((hex >> 8) & 0xFF) / 255.0,
                        blue: CGFloat(hex & 0xFF) / 255.0,
                        alpha: 1
                    )
                    dotCol.setFill()
                    ctx.fillEllipse(in: CGRect(x: bx, y: rowCenterY - dotSize / 2, width: dotSize, height: dotSize))
                    bx += dotSize + round(badgeGap * 0.6)

                    let nsAqi = "AQI \(meta.aqiValue)" as NSString
                    let aSz = nsAqi.size(withAttributes: badgeAttrs)
                    nsAqi.draw(at: CGPoint(x: bx, y: rowCenterY - aSz.height / 2), withAttributes: badgeAttrs)
                }
            }

            cursorY -= round(metaRowHeight + max(8, unit * 0.01))
        }

        if let kpi = meta.kpiLine, !kpi.isEmpty {
            let kpiAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: kpiSize, weight: .bold),
                .foregroundColor: accent.soft,
                .paragraphStyle: truncStyle,
            ]
            let nsKpi = kpi as NSString
            let kSz = nsKpi.size(withAttributes: kpiAttrs)
            nsKpi.draw(
                in: CGRect(x: pad, y: cursorY - kSz.height, width: maxTextW, height: kSz.height),
                withAttributes: kpiAttrs
            )
            cursorY -= kSz.height + round(kpiSize * 0.25)
        }

        if !meta.headline.isEmpty {
            let headAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: headlineSize, weight: .heavy),
                .foregroundColor: UIColor.white,
                .paragraphStyle: truncStyle,
            ]
            let nsHead = meta.headline as NSString
            let hSz = nsHead.size(withAttributes: headAttrs)
            ctx.saveGState()
            ctx.setShadow(offset: CGSize(width: 0, height: 2), blur: 10, color: UIColor.black.withAlphaComponent(0.38).cgColor)
            nsHead.draw(
                in: CGRect(x: pad, y: cursorY - hSz.height, width: maxTextW, height: hSz.height),
                withAttributes: headAttrs
            )
            ctx.restoreGState()
        }

        // 6. Subtle inset hairline border
        UIColor.white.withAlphaComponent(0.14).setStroke()
        let border = UIBezierPath(rect: CGRect(x: 0.5, y: 0.5, width: outW - 1, height: outH - 1))
        border.lineWidth = max(1, unit * 0.0015)
        border.stroke()
    }
}

struct ShareModalSheet: View {
    let state: BolognaUiState
    let meta: SnapshotMeta
    let snapshotImage: UIImage?
    let isRendering: Bool
    let showPlaceLabels: Bool
    let onTogglePlaceLabels: (Bool) -> Void
    let onStartTimelapse: (TimelapseRangeMode, Int, Int) -> Void
    let isDark: Bool
    let isDesktopLayout: Bool
    let onDismiss: () -> Void

    @State private var copiedLink = false
    @State private var timelapseMode: TimelapseRangeMode = .fullday
    @State private var startHour: Int = 8
    @State private var endHour: Int = 22
    @State private var measuredHeight: CGFloat = 640
    @State private var selectedDetent: PresentationDetent = .height(640)

    var body: some View {
        let s = state.strings
        let accent = ViewTheme.accent(for: state.view, dark: isDark)
        let accentBg = ViewTheme.container(for: state.view, dark: isDark)
        let primaryText = isDark ? Color(hex: 0xF5F7FC) : Color(hex: 0x141820)
        let secondaryText = isDark ? Color(hex: 0xC8D0DF) : Color(hex: 0x3D4656)
        let shareUrl = URL(string: meta.url) ?? URL(string: DeepLink.shared.CANONICAL_ORIGIN)!

        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                // Header
                HStack(alignment: .center, spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(s.shareModalTitle)
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(primaryText)
                        Text(meta.shareTitle)
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(secondaryText)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button(action: onDismiss) {
                        Image(systemName: "xmark")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundStyle(.primary)
                            .frame(width: 34, height: 34)
                            .background(Color.primary.opacity(0.09), in: Circle())
                            .overlay(Circle().strokeBorder(Color.primary.opacity(0.18), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }

                // Enhanced map snapshot preview
                ZStack {
                    RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .fill(Color(hex: 0x0C1018))
                    if let img = snapshotImage {
                        Image(uiImage: img)
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: .infinity, maxHeight: 320)
                            .opacity(isRendering ? 0.65 : 1.0)
                            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                    } else {
                        VStack(spacing: 10) {
                            ProgressView()
                                .tint(accent)
                            Text(s.shareRendering)
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Color.white.opacity(0.8))
                        }
                        .padding(.vertical, 48)
                    }
                }
                .overlay(alignment: .topTrailing) {
                    if snapshotImage != nil && isRendering {
                        ProgressView()
                            .tint(accent)
                            .scaleEffect(0.75)
                            .frame(width: 30, height: 30)
                            .background(Color(hex: 0x0E121A, alpha: 0.78), in: Circle())
                            .overlay(Circle().strokeBorder(Color.white.opacity(0.22), lineWidth: 1))
                            .padding(10)
                    }
                }
                .frame(maxWidth: .infinity, minHeight: 190, maxHeight: 320)
                .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))

                // Temporary place labels toggle for this snapshot
                Toggle(isOn: Binding(get: { showPlaceLabels }, set: { onTogglePlaceLabels($0) })) {
                    HStack(spacing: 8) {
                        Image(systemName: "mappin.and.ellipse")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(secondaryText)
                        Text(s.shareShowPlaceLabels)
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(primaryText)
                    }
                }
                .tint(accent)
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))

                // Primary action: Share enhanced PNG snapshot via native OS share sheet
                if let img = snapshotImage, !isRendering {
                    let transferable = SnapshotPngTransferable(image: img)
                    ShareLink(
                        item: transferable,
                        subject: Text(meta.shareTitle),
                        message: Text(meta.url),
                        preview: SharePreview(meta.shareTitle, image: Image(uiImage: img))
                    ) {
                        HStack(spacing: 8) {
                            Image(systemName: "photo")
                                .font(.system(size: 15, weight: .bold))
                            Text(s.shareImageLabel)
                                .font(.system(size: 14.5, weight: .bold))
                        }
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 46)
                        .background(accent, in: Capsule())
                    }
                    .buttonStyle(.plain)
                } else {
                    HStack(spacing: 8) {
                        ProgressView()
                            .tint(.white)
                            .scaleEffect(0.85)
                        Text(s.shareImageLabel)
                            .font(.system(size: 14.5, weight: .bold))
                    }
                    .foregroundStyle(.white.opacity(0.75))
                    .frame(maxWidth: .infinity)
                    .frame(height: 46)
                    .background(accent.opacity(0.45), in: Capsule())
                }

                // Secondary actions: Share link + Copy link
                HStack(spacing: 8) {
                    ShareLink(item: shareUrl, subject: Text(meta.shareTitle)) {
                        HStack(spacing: 7) {
                            Image(systemName: "square.and.arrow.up")
                                .font(.system(size: 14, weight: .semibold))
                            Text(s.shareLinkLabel)
                                .font(.system(size: 13.5, weight: .bold))
                                .lineLimit(1)
                        }
                        .foregroundStyle(accent)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(accentBg.opacity(isDark ? 0.85 : 0.95), in: Capsule())
                    }
                    .buttonStyle(.plain)

                    Button {
                        UIPasteboard.general.string = meta.url
                        withAnimation(.easeInOut(duration: 0.18)) { copiedLink = true }
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                            withAnimation(.easeInOut(duration: 0.18)) { copiedLink = false }
                        }
                    } label: {
                        HStack(spacing: 7) {
                            Image(systemName: copiedLink ? "checkmark" : "doc.on.doc")
                                .font(.system(size: 13.5, weight: .semibold))
                            Text(copiedLink ? s.shareCopied : s.shareCopyLinkLabel)
                                .font(.system(size: 13.5, weight: .bold))
                                .lineLimit(1)
                        }
                        .foregroundStyle(copiedLink ? Color(hex: 0x22C55E) : primaryText)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(Color.primary.opacity(isDark ? 0.09 : 0.06), in: Capsule())
                        .overlay(Capsule().strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }

                // Timelapse video exporter card
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        HStack(spacing: 7) {
                            Image(systemName: "film")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(accent)
                            Text(s.shareTimelapseTitle)
                                .font(.system(size: 13.5, weight: .bold))
                                .foregroundStyle(primaryText)
                        }
                        Spacer()
                        let fromLabel = GeoMath.shared.formatHourClockAmPm(
                            hour: Int32(timelapseMode == .fullday ? 0 : startHour),
                            use24Hour: state.use24HourTime
                        )
                        let toLabel = GeoMath.shared.formatHourClockAmPm(
                            hour: Int32(timelapseMode == .fullday ? 23 : endHour),
                            use24Hour: state.use24HourTime
                        )
                        Text("\(fromLabel) - \(toLabel)")
                            .font(.system(size: 11, weight: .bold))
                            .monospacedDigit()
                            .foregroundStyle(accent)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 3)
                            .background(accentBg.opacity(isDark ? 0.85 : 0.95), in: Capsule())
                    }

                    Picker("", selection: $timelapseMode) {
                        Text(s.shareTimelapseFullDay).tag(TimelapseRangeMode.fullday)
                        Text(s.shareTimelapseInterval).tag(TimelapseRangeMode.interval)
                    }
                    .pickerStyle(.segmented)

                    if timelapseMode == .interval {
                        HStack(spacing: 8) {
                            timelapseHourStepper(
                                label: s.shareTimelapseFrom,
                                valueLabel: GeoMath.shared.formatHourClockAmPm(hour: Int32(startHour), use24Hour: state.use24HourTime),
                                canDecrement: startHour > 0,
                                canIncrement: startHour < 22,
                                primaryText: primaryText,
                                secondaryText: secondaryText,
                                onDecrement: { startHour = max(0, startHour - 1) },
                                onIncrement: {
                                    startHour = min(22, startHour + 1)
                                    if endHour <= startHour { endHour = min(23, startHour + 1) }
                                }
                            )
                            timelapseHourStepper(
                                label: s.shareTimelapseTo,
                                valueLabel: GeoMath.shared.formatHourClockAmPm(hour: Int32(endHour), use24Hour: state.use24HourTime),
                                canDecrement: endHour > 1,
                                canIncrement: endHour < 23,
                                primaryText: primaryText,
                                secondaryText: secondaryText,
                                onDecrement: {
                                    endHour = max(1, endHour - 1)
                                    if startHour >= endHour { startHour = max(0, endHour - 1) }
                                },
                                onIncrement: { endHour = min(23, endHour + 1) }
                            )
                        }
                    }

                    Button {
                        onStartTimelapse(
                            timelapseMode,
                            timelapseMode == .fullday ? 0 : startHour,
                            timelapseMode == .fullday ? 23 : endHour
                        )
                    } label: {
                        HStack(spacing: 7) {
                            Image(systemName: "play.fill")
                                .font(.system(size: 13, weight: .bold))
                            Text(s.shareShareTimelapse)
                                .font(.system(size: 13.5, weight: .bold))
                        }
                        .foregroundStyle(accent)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(accentBg.opacity(isDark ? 0.85 : 0.95), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .disabled(isRendering)
                    .opacity(isRendering ? 0.45 : 1.0)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 12)
                .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))

                // Compact canonical URL readout
                Text(meta.url.replacingOccurrences(of: "https://", with: "").replacingOccurrences(of: "http://", with: ""))
                    .font(.system(size: 11.5, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(secondaryText)
                    .lineLimit(1)
                    .truncationMode(.tail)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 13)
                    .padding(.vertical, 9)
                    .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
            }
            .padding(.horizontal, 18)
            .padding(.top, 18)
            .padding(.bottom, 16)
            .background(
                GeometryReader { geo in
                    Color.clear.preference(key: ShareModalHeightKey.self, value: geo.size.height)
                }
            )
        }
        .scrollBounceBehavior(.basedOnSize)
        .onPreferenceChange(ShareModalHeightKey.self) { h in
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
    private func timelapseHourStepper(
        label: String,
        valueLabel: String,
        canDecrement: Bool,
        canIncrement: Bool,
        primaryText: Color,
        secondaryText: Color,
        onDecrement: @escaping () -> Void,
        onIncrement: @escaping () -> Void
    ) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label.uppercased())
                .font(.system(size: 10, weight: .bold))
                .tracking(0.4)
                .foregroundStyle(secondaryText)
            HStack {
                Button(action: onDecrement) {
                    Image(systemName: "minus")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(primaryText)
                        .frame(width: 28, height: 28)
                        .background(Color.primary.opacity(0.08), in: Circle())
                }
                .buttonStyle(.plain)
                .disabled(!canDecrement)
                .opacity(canDecrement ? 1.0 : 0.35)

                Spacer(minLength: 2)

                Text(valueLabel)
                    .font(.system(size: 13, weight: .bold))
                    .monospacedDigit()
                    .foregroundStyle(primaryText)

                Spacer(minLength: 2)

                Button(action: onIncrement) {
                    Image(systemName: "plus")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(primaryText)
                        .frame(width: 28, height: 28)
                        .background(Color.primary.opacity(0.08), in: Circle())
                }
                .buttonStyle(.plain)
                .disabled(!canIncrement)
                .opacity(canIncrement ? 1.0 : 0.35)
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity)
        .background(Color.primary.opacity(0.055), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
    }
}

private struct ShareModalHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 640
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = max(value, nextValue())
    }
}

// --- Native iOS / macOS H.264 MP4 Timelapse Exporter & Recording HUD ---

struct IdentifiableShareUrl: Identifiable {
    let id = UUID()
    let url: URL
}

struct ActivityShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

private final class IosMp4TimelapseWriter {
    let outputURL: URL
    let width: Int
    let height: Int
    let fps: Int32
    private let writer: AVAssetWriter
    private let input: AVAssetWriterInput
    private let adaptor: AVAssetWriterInputPixelBufferAdaptor
    private var frameIndex: Int64 = 0

    init(outputURL: URL, width: Int, height: Int, fps: Int32) throws {
        self.outputURL = outputURL
        self.width = width
        self.height = height
        self.fps = max(1, fps)
        try? FileManager.default.removeItem(at: outputURL)

        let writer = try AVAssetWriter(outputURL: outputURL, fileType: .mp4)
        let settings: [String: Any] = [
            AVVideoCodecKey: AVVideoCodecType.h264,
            AVVideoWidthKey: width,
            AVVideoHeightKey: height,
            AVVideoCompressionPropertiesKey: [
                AVVideoAverageBitRateKey: 4_000_000,
                AVVideoProfileLevelKey: AVVideoProfileLevelH264HighAutoLevel,
            ],
        ]
        let input = AVAssetWriterInput(mediaType: .video, outputSettings: settings)
        input.expectsMediaDataInRealTime = false

        let sourceAttrs: [String: Any] = [
            kCVPixelBufferPixelFormatTypeKey as String: Int(kCVPixelFormatType_32BGRA),
            kCVPixelBufferWidthKey as String: width,
            kCVPixelBufferHeightKey as String: height,
            kCVPixelBufferCGImageCompatibilityKey as String: true,
            kCVPixelBufferCGBitmapContextCompatibilityKey as String: true,
        ]
        let adaptor = AVAssetWriterInputPixelBufferAdaptor(
            assetWriterInput: input,
            sourcePixelBufferAttributes: sourceAttrs
        )

        guard writer.canAdd(input) else {
            throw NSError(domain: "BolognaTimelapse", code: 1, userInfo: [NSLocalizedDescriptionKey: "Cannot add video input"])
        }
        writer.add(input)
        guard writer.startWriting() else {
            throw writer.error ?? NSError(domain: "BolognaTimelapse", code: 2)
        }
        writer.startSession(atSourceTime: .zero)

        self.writer = writer
        self.input = input
        self.adaptor = adaptor
    }

    private func makePixelBuffer(from image: UIImage) -> CVPixelBuffer? {
        guard let cgImage = image.cgImage, let pool = adaptor.pixelBufferPool else { return nil }
        var pbOut: CVPixelBuffer?
        let status = CVPixelBufferPoolCreatePixelBuffer(kCFAllocatorDefault, pool, &pbOut)
        guard status == kCVReturnSuccess, let pixelBuffer = pbOut else { return nil }

        CVPixelBufferLockBaseAddress(pixelBuffer, [])
        defer { CVPixelBufferUnlockBaseAddress(pixelBuffer, []) }
        guard let baseAddr = CVPixelBufferGetBaseAddress(pixelBuffer) else { return nil }

        let bitmapInfo = CGBitmapInfo.byteOrder32Little.rawValue | CGImageAlphaInfo.premultipliedFirst.rawValue
        guard let ctx = CGContext(
            data: baseAddr,
            width: width,
            height: height,
            bitsPerComponent: 8,
            bytesPerRow: CVPixelBufferGetBytesPerRow(pixelBuffer),
            space: CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: bitmapInfo
        ) else { return nil }

        ctx.interpolationQuality = .high
        ctx.draw(cgImage, in: CGRect(x: 0, y: 0, width: width, height: height))
        return pixelBuffer
    }

    func append(image: UIImage, repeatCount: Int) async throws {
        guard let pixelBuffer = makePixelBuffer(from: image) else {
            throw NSError(domain: "BolognaTimelapse", code: 3)
        }
        let count = max(1, repeatCount)
        for _ in 0..<count {
            try Task.checkCancellation()
            while !input.isReadyForMoreMediaData {
                try Task.checkCancellation()
                try await Task.sleep(nanoseconds: 5_000_000)
            }
            let pts = CMTime(value: frameIndex, timescale: CMTimeScale(fps))
            if !adaptor.append(pixelBuffer, withPresentationTime: pts) {
                throw writer.error ?? NSError(domain: "BolognaTimelapse", code: 4)
            }
            frameIndex += 1
        }
    }

    func finish() async throws -> URL {
        input.markAsFinished()
        await withCheckedContinuation { (cont: CheckedContinuation<Void, Never>) in
            writer.finishWriting {
                cont.resume()
            }
        }
        if writer.status != .completed {
            throw writer.error ?? NSError(domain: "BolognaTimelapse", code: 5)
        }
        return outputURL
    }

    func abort() {
        writer.cancelWriting()
        try? FileManager.default.removeItem(at: outputURL)
    }
}

@MainActor
func exportIosTimelapse(
    store: BolognaMapStore,
    state: BolognaUiState,
    captureController: IosMapCaptureController,
    mode: TimelapseRangeMode,
    startHour: Int,
    endHour: Int,
    showPlaceLabels: Bool,
    onProgress: @escaping (Double, String, Bool) -> Void
) async -> URL? {
    let savedHour = state.hour
    let savedMinute = state.minute
    let defaultPoiVisible = state.settings.showPlaceLabels
    let activeView = state.view
    let use24Hour = state.use24HourTime
    let isInterp = state.interpolated

    let plan = TimelapsePlan.companion.build(
        mode: mode,
        customStartHour: Int32(startHour),
        customEndHour: Int32(endHour),
        interpolated: isInterp
    )

    let cleanView = activeView.name.lowercased()
    let cleanDate = state.date.filter { $0.isNumber || $0 == "-" }
    let fileName = "bologna-wifi-map-timelapse-\(cleanView)-\(cleanDate.isEmpty ? "bologna" : cleanDate).mp4"
    let outURL = FileManager.default.temporaryDirectory.appendingPathComponent(fileName)

    var writer: IosMp4TimelapseWriter? = nil
    defer {
        captureController.restorePoi(defaultPoiVisible)
        store.restoreAfterTimelapse(hour: savedHour, minute: savedMinute)
    }

    do {
        await captureController.applyPoiOverride(showPlaceLabels)
        let steps = plan.steps
        let total = max(1, steps.count)

        for (index, step) in steps.enumerated() {
            try Task.checkCancellation()

            let frameMeta = store.setTimelapseFrame(hour: step.hour, minute: step.minute)
            if let nextState = store.state.value as? BolognaUiState {
                captureController.pushGeoJson(nextState)
            }
            let clock = GeoMath.shared.formatTimeAmPm(
                hour: step.hour,
                minute: isInterp ? step.minute : 0,
                use24Hour: use24Hour
            )
            onProgress(Double(index) / Double(total), clock, false)

            // Let Metal render the newly pushed GeoJSON frame
            try await Task.sleep(nanoseconds: 55_000_000)
            try Task.checkCancellation()

            guard let rawImg = captureController.captureRawImage() else {
                throw NSError(domain: "BolognaTimelapse", code: 6)
            }

            let cardImg: UIImage = await withCheckedContinuation { cont in
                DispatchQueue.global(qos: .userInitiated).async {
                    let rendered = renderEnhancedSnapshot(
                        base: rawImg,
                        meta: frameMeta,
                        view: activeView,
                        maxEdge: 1088,
                        alignMultiple: 16
                    )
                    cont.resume(returning: rendered)
                }
            }

            if writer == nil {
                let w = Int(round(cardImg.size.width * cardImg.scale))
                let h = Int(round(cardImg.size.height * cardImg.scale))
                writer = try IosMp4TimelapseWriter(outputURL: outURL, width: w, height: h, fps: plan.fps)
            }
            try await writer?.append(image: cardImg, repeatCount: Int(step.repeatFrames))
            onProgress(Double(index + 1) / Double(total), clock, false)
        }

        let endClock = GeoMath.shared.formatTimeAmPm(hour: plan.endHour, minute: 0, use24Hour: use24Hour)
        onProgress(1.0, endClock, true)
        return try await writer?.finish()
    } catch {
        writer?.abort()
        return nil
    }
}

struct TimelapseRecordingHud: View {
    let label: String
    let clockLabel: String
    let cancelLabel: String
    let progress: Double
    let accent: Color
    let onCancel: () -> Void

    @State private var pulse = false

    var body: some View {
        HStack(spacing: 10) {
            Circle()
                .fill(Color(hex: 0xEF4444))
                .frame(width: 10, height: 10)
                .opacity(pulse ? 0.35 : 1.0)
                .animation(.easeInOut(duration: 0.65).repeatForever(autoreverses: true), value: pulse)

            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 8) {
                    Text(label)
                        .font(.system(size: 12.5, weight: .bold))
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    Text(clockLabel)
                        .font(.system(size: 12.5, weight: .bold))
                        .monospacedDigit()
                        .foregroundStyle(accent)
                }

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(Color.primary.opacity(0.14))
                        Capsule()
                            .fill(accent)
                            .frame(width: max(0, geo.size.width * min(1, max(0, progress))))
                    }
                }
                .frame(height: 4)
            }

            Button(action: onCancel) {
                Text(cancelLabel)
                    .font(.system(size: 12, weight: .bold))
                    .foregroundStyle(.primary)
                    .padding(.horizontal, 11)
                    .padding(.vertical, 6)
                    .background(Color.primary.opacity(0.09), in: Capsule())
                    .overlay(Capsule().strokeBorder(Color.primary.opacity(0.16), lineWidth: 1))
            }
            .buttonStyle(.plain)
        }
        .padding(.leading, 14)
        .padding(.trailing, 10)
        .padding(.vertical, 9)
        .frame(minWidth: 268, maxWidth: 380)
        .background(.ultraThinMaterial, in: Capsule())
        .overlay(Capsule().strokeBorder(Color.primary.opacity(0.14), lineWidth: 1))
        .shadow(color: .black.opacity(0.2), radius: 14, y: 6)
        .onAppear { pulse = true }
    }
}

// --- Zone Search & Busiest Spots Sheet (100% local, 0 API calls) ---

struct ZoneSearchSheet: View {
    let store: BolognaMapStore
    let state: BolognaUiState
    let isDark: Bool

    @State private var query: String = ""

    var body: some View {
        let s = state.strings
        let accent = ViewTheme.accent(for: state.view, dark: isDark)
        let accentBg = ViewTheme.container(for: state.view, dark: isDark)
        let hasQuery = !query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        let isRouteView = state.view == .movements || state.view == .medians
        let clockLabel = GeoMath.shared.formatTimeAmPm(
            hour: state.hour,
            minute: state.interpolated ? state.minute : 0,
            use24Hour: state.use24HourTime
        )
        let busiestHeading: String = {
            if state.view == .movements { return "\(s.searchBusiestRoutesAt) \(clockLabel)" }
            if state.view == .medians { return "\(s.searchSlowestRoutesAt) \(clockLabel)" }
            return "\(s.searchBusiestZonesAt) \(clockLabel)"
        }()
        let metricBadge: String = {
            switch state.view {
            case .attendance: return s.attendance
            case .movements: return s.passengers
            case .medians: return s.medianTime
            default: return s.crowding
            }
        }()

        let busiestZones = isRouteView ? [] : store.busiestZonesAtActiveTime(limit: 5)
        let busiestRoutes = isRouteView ? store.busiestRoutesAtActiveTime(limit: 5) : []
        let filteredZones = store.searchZones(query: query)

        NavigationStack {
            VStack(spacing: 0) {
                // Sticky rounded pill search field
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(.secondary)

                    TextField(s.searchPlaceholder, text: $query)
                        .font(.system(size: 14.5, weight: .medium))
                        .textInputAutocapitalization(.never)
                        .disableAutocorrection(true)
                        .submitLabel(.search)
                        .onSubmit {
                            if hasQuery, let first = filteredZones.first {
                                store.selectAreaFromSearch(zoneId: first.zoneId)
                            }
                        }

                    if hasQuery {
                        Button {
                            query = ""
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 16))
                                .foregroundStyle(.secondary)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(s.searchClear)
                    }
                }
                .padding(.horizontal, 14)
                .frame(height: 44)
                .background(Color.primary.opacity(isDark ? 0.09 : 0.06), in: Capsule())
                .overlay(Capsule().strokeBorder(Color.primary.opacity(0.12), lineWidth: 1))
                .padding(.horizontal, 16)
                .padding(.top, 4)
                .padding(.bottom, 10)

                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        if !hasQuery {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack(spacing: 8) {
                                    Text(busiestHeading.uppercased())
                                        .font(.system(size: 11.5, weight: .bold))
                                        .tracking(0.4)
                                        .foregroundStyle(.secondary)
                                    Spacer()
                                    Text(metricBadge)
                                        .font(.system(size: 10.5, weight: .bold))
                                        .foregroundStyle(accent)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 2)
                                        .background(accentBg, in: Capsule())
                                }
                                .padding(.horizontal, 2)

                                if !isRouteView && !busiestZones.isEmpty {
                                    VStack(spacing: 7) {
                                        ForEach(Array(busiestZones.enumerated()), id: \.element.zoneId) { idx, item in
                                            Button {
                                                store.selectAreaFromSearch(zoneId: item.zoneId)
                                            } label: {
                                                HStack(spacing: 11) {
                                                    Text("\(idx + 1)")
                                                        .font(.system(size: 12, weight: .heavy))
                                                        .monospacedDigit()
                                                        .foregroundStyle(idx == 0 ? accent : .secondary)
                                                        .frame(width: 24, height: 24)
                                                        .background(
                                                            idx == 0 ? accentBg : Color.primary.opacity(0.08),
                                                            in: RoundedRectangle(cornerRadius: 8, style: .continuous)
                                                        )

                                                    VStack(alignment: .leading, spacing: 5) {
                                                        HStack(spacing: 8) {
                                                            Text(item.zoneName)
                                                                .font(.system(size: 13.5, weight: .semibold))
                                                                .foregroundStyle(.primary)
                                                                .lineLimit(1)
                                                            Spacer(minLength: 4)
                                                            Text(item.valueLabel)
                                                                .font(.system(size: 13, weight: .heavy))
                                                                .monospacedDigit()
                                                                .foregroundStyle(accent)
                                                        }

                                                        GeometryReader { geo in
                                                            ZStack(alignment: .leading) {
                                                                Capsule().fill(Color.primary.opacity(0.1))
                                                                Capsule()
                                                                    .fill(accent)
                                                                    .frame(width: max(8, geo.size.width * min(1, max(0.06, item.ratio))))
                                                            }
                                                        }
                                                        .frame(height: 4)
                                                    }
                                                }
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 10)
                                                .background(Color.primary.opacity(isDark ? 0.07 : 0.045), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
                                            }
                                            .buttonStyle(.plain)
                                        }
                                    }
                                } else if isRouteView && !busiestRoutes.isEmpty {
                                    VStack(spacing: 7) {
                                        ForEach(Array(busiestRoutes.enumerated()), id: \.offset) { idx, route in
                                            Button {
                                                store.selectMovementFromSearch(fromId: route.fromId, toId: route.toId)
                                            } label: {
                                                HStack(spacing: 11) {
                                                    Text("\(idx + 1)")
                                                        .font(.system(size: 12, weight: .heavy))
                                                        .monospacedDigit()
                                                        .foregroundStyle(idx == 0 ? accent : .secondary)
                                                        .frame(width: 24, height: 24)
                                                        .background(
                                                            idx == 0 ? accentBg : Color.primary.opacity(0.08),
                                                            in: RoundedRectangle(cornerRadius: 8, style: .continuous)
                                                        )

                                                    VStack(alignment: .leading, spacing: 5) {
                                                        HStack(spacing: 6) {
                                                            Text("\(route.fromName) → \(route.toName)")
                                                                .font(.system(size: 13.5, weight: .semibold))
                                                                .foregroundStyle(.primary)
                                                                .lineLimit(1)
                                                            Spacer(minLength: 4)
                                                            Text(route.primaryLabel)
                                                                .font(.system(size: 13, weight: .heavy))
                                                                .monospacedDigit()
                                                                .foregroundStyle(accent)
                                                            if !route.secondaryLabel.isEmpty {
                                                                Text(route.secondaryLabel)
                                                                    .font(.system(size: 11, weight: .semibold))
                                                                    .monospacedDigit()
                                                                    .foregroundStyle(.secondary)
                                                            }
                                                        }

                                                        GeometryReader { geo in
                                                            ZStack(alignment: .leading) {
                                                                Capsule().fill(Color.primary.opacity(0.1))
                                                                Capsule()
                                                                    .fill(accent)
                                                                    .frame(width: max(8, geo.size.width * min(1, max(0.08, route.ratio))))
                                                            }
                                                        }
                                                        .frame(height: 4)
                                                    }
                                                }
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 10)
                                                .background(Color.primary.opacity(isDark ? 0.07 : 0.045), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
                                            }
                                            .buttonStyle(.plain)
                                        }
                                    }
                                } else {
                                    Text(s.searchNoActivityHint)
                                        .font(.system(size: 12.5))
                                        .foregroundStyle(.secondary)
                                        .multilineTextAlignment(.center)
                                        .frame(maxWidth: .infinity)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 12)
                                        .background(Color.primary.opacity(isDark ? 0.07 : 0.045), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
                                }
                            }
                        }

                        // All 81 Zones or Filtered Search Results
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                Text((hasQuery ? s.searchMatchingZones : s.searchAllZones).uppercased())
                                    .font(.system(size: 11.5, weight: .bold))
                                    .tracking(0.4)
                                    .foregroundStyle(.secondary)
                                Spacer()
                                Text("\(filteredZones.count)")
                                    .font(.system(size: 11, weight: .bold))
                                    .monospacedDigit()
                                    .foregroundStyle(.secondary)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 2)
                                    .background(Color.primary.opacity(0.08), in: Capsule())
                            }
                            .padding(.horizontal, 2)

                            if !filteredZones.isEmpty {
                                VStack(spacing: 0) {
                                    ForEach(Array(filteredZones.enumerated()), id: \.element.zoneId) { idx, item in
                                        Button {
                                            store.selectAreaFromSearch(zoneId: item.zoneId)
                                        } label: {
                                            HStack(spacing: 8) {
                                                Text(item.zoneName)
                                                    .font(.system(size: 13.5, weight: .semibold))
                                                    .foregroundStyle(.primary)
                                                    .lineLimit(1)
                                                Spacer(minLength: 4)
                                                if !item.valueLabel.isEmpty {
                                                    Text(item.valueLabel)
                                                        .font(.system(size: 12, weight: .bold))
                                                        .monospacedDigit()
                                                        .foregroundStyle(.secondary)
                                                        .padding(.horizontal, 8)
                                                        .padding(.vertical, 2)
                                                        .background(Color.primary.opacity(0.08), in: Capsule())
                                                }
                                                Image(systemName: "chevron.right")
                                                    .font(.system(size: 11, weight: .semibold))
                                                    .foregroundStyle(.secondary.opacity(0.7))
                                            }
                                            .padding(.horizontal, 14)
                                            .padding(.vertical, 11)
                                            .contentShape(Rectangle())
                                        }
                                        .buttonStyle(.plain)

                                        if idx < filteredZones.count - 1 {
                                            Divider().opacity(0.45).padding(.leading, 14)
                                        }
                                    }
                                }
                                .background(Color.primary.opacity(isDark ? 0.07 : 0.045), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
                            } else {
                                Text(s.searchNoMatches)
                                    .font(.system(size: 12.5))
                                    .foregroundStyle(.secondary)
                                    .multilineTextAlignment(.center)
                                    .frame(maxWidth: .infinity)
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 12)
                                    .background(Color.primary.opacity(isDark ? 0.07 : 0.045), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                    .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 1))
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 20)
                }
            }
            .navigationTitle(s.searchTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        store.closeZoneSearch()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 13, weight: .bold))
                    }
                }
            }
        }
    }
}
