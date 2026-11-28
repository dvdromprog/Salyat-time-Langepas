import SwiftUI
import UniformTypeIdentifiers

struct CsvExportDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.commaSeparatedText, .plainText] }
    var text: String

    init(text: String) { self.text = text }

    init(configuration: ReadConfiguration) throws {
        text = configuration.file.regularFileContents.flatMap { String(data: $0, encoding: .utf8) } ?? ""
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}

struct ContentView: View {
    @StateObject private var store = SafaPlusStore()

    var body: some View {
        TabView {
            TodayTabView(store: store)
                .tabItem { Label("Сегодня", systemImage: "clock.fill") }

            MonthTabView(store: store)
                .tabItem { Label("Месяц", systemImage: "calendar") }

            Compass3DTabView(store: store)
                .tabItem { Label("Компас 3D", systemImage: "safari.fill") }

            SettingsTabView(store: store)
                .tabItem { Label("Настройки", systemImage: "gearshape.fill") }
        }
        .tint(Color(red: 0.06, green: 0.30, blue: 0.27))
    }
}

private struct TodayTabView: View {
    @ObservedObject var store: SafaPlusStore

    var body: some View {
        NavigationStack {
            let today = store.todayTimes()
            let next = store.nextPrayerCountdown()

            ScrollView {
                VStack(spacing: 14) {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Label(store.settings.locationName, systemImage: "location.fill")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(Color(red: 0.89, green: 0.72, blue: 0.34))
                            Spacer()
                            Text(today.isCustom ? "Своё расписание" : "Авто-расчёт")
                                .font(.caption.weight(.medium))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(Color.white.opacity(0.15))
                                .clipShape(Capsule())
                                .foregroundStyle(.white)
                        }

                        Text("До молитвы \(next.prayer.russianName)")
                            .font(.subheadline)
                            .foregroundStyle(.white.opacity(0.85))

                        Text(next.countdown)
                            .font(.system(size: 38, weight: .bold, design: .monospaced))
                            .foregroundStyle(.white)
                    }
                    .padding(20)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(
                        LinearGradient(
                            colors: [Color(red: 0.04, green: 0.18, blue: 0.17), Color(red: 0.07, green: 0.30, blue: 0.27)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 22))

                    ForEach(PrayerType.allCases) { type in
                        let isNext = next.prayer == type
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(type.russianName).font(.headline)
                                Text(type.arabicName).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text(DailyPrayerTimes.formatMinutes(today.minute(for: type)))
                                .font(.system(size: 20, weight: isNext ? .bold : .semibold, design: .monospaced))
                                .foregroundStyle(isNext ? Color(red: 0.06, green: 0.30, blue: 0.27) : .primary)
                        }
                        .padding()
                        .background(isNext ? Color(red: 0.80, green: 0.91, blue: 0.89) : Color(.secondarySystemBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                }
                .padding()
            }
            .navigationTitle("Safa+")
        }
    }
}

private struct MonthTabView: View {
    @ObservedObject var store: SafaPlusStore
    @State private var showImporter = false
    @State private var showExporter = false
    @State private var showPasteSheet = false
    @State private var pasteTitle = "Моё расписание"
    @State private var pasteText = ""
    @State private var editingDay: DailyPrayerTimes?

    var body: some View {
        NavigationStack {
            let days = store.resolvedMonth(year: store.selectedYear, month: store.selectedMonth)
            let isCustom = store.customSchedules.contains { $0.year == store.selectedYear && $0.month == store.selectedMonth && $0.isActive }

            VStack(spacing: 10) {
                HStack {
                    Button {
                        if store.selectedMonth == 1 { store.selectedMonth = 12; store.selectedYear -= 1 }
                        else { store.selectedMonth -= 1 }
                    } label: { Image(systemName: "chevron.left") }

                    Spacer()
                    Text("\(russianMonthName(store.selectedMonth)) \(String(store.selectedYear))")
                        .font(.title3.bold())
                    Spacer()

                    Button {
                        if store.selectedMonth == 12 { store.selectedMonth = 1; store.selectedYear += 1 }
                        else { store.selectedMonth += 1 }
                    } label: { Image(systemName: "chevron.right") }
                }
                .padding(.horizontal)

                HStack(spacing: 8) {
                    Button("Файл CSV") { showImporter = true }
                        .buttonStyle(.borderedProminent)
                    Button("Вставить") { showPasteSheet = true }
                        .buttonStyle(.bordered)
                    Button("Экспорт") { showExporter = true }
                        .buttonStyle(.bordered)
                    if isCustom {
                        Button("Сброс") { store.deactivateCurrentMonth() }
                            .buttonStyle(.bordered)
                            .tint(.red)
                    }
                }
                .padding(.horizontal)

                List(days) { d in
                    Button {
                        editingDay = d
                    } label: {
                        HStack {
                            Text("\(d.day)").font(.caption.monospacedDigit().bold()).frame(width: 24, alignment: .leading)
                            Spacer()
                            Group {
                                Text(DailyPrayerTimes.formatMinutes(d.fajrMin))
                                Text(DailyPrayerTimes.formatMinutes(d.dhuhrMin))
                                Text(DailyPrayerTimes.formatMinutes(d.asrMin))
                                Text(DailyPrayerTimes.formatMinutes(d.maghribMin))
                                Text(DailyPrayerTimes.formatMinutes(d.ishaMin))
                            }
                            .font(.caption.monospacedDigit())
                            .frame(maxWidth: .infinity)
                        }
                    }
                    .foregroundStyle(.primary)
                }
                .listStyle(.plain)
            }
            .navigationTitle("Месяц")
            .fileImporter(isPresented: $showImporter, allowedContentTypes: [.commaSeparatedText, .plainText]) { res in
                if case .success(let url) = res, url.startAccessingSecurityScopedResource() {
                    defer { url.stopAccessingSecurityScopedResource() }
                    if let content = try? String(contentsOf: url, encoding: .utf8) {
                        store.importScheduleText(content, title: url.deletingPathExtension().lastPathComponent)
                    }
                }
            }
            .fileExporter(
                isPresented: $showExporter,
                document: CsvExportDocument(text: MonthlyScheduleParser.exportCsv(days: days)),
                contentType: .commaSeparatedText,
                defaultFilename: "safaplus_\(store.selectedYear)_\(store.selectedMonth).csv"
            ) { _ in }
            .sheet(isPresented: $showPasteSheet) {
                NavigationStack {
                    Form {
                        TextField("Название", text: $pasteTitle)
                        TextEditor(text: $pasteText).frame(minHeight: 180)
                    }
                    .navigationTitle("Вставить таблицу")
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) { Button("Отмена") { showPasteSheet = false } }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Загрузить") {
                                store.importScheduleText(pasteText, title: pasteTitle)
                                showPasteSheet = false
                            }
                        }
                    }
                }
            }
            .sheet(item: $editingDay) { day in
                DayEditorSheet(day: day) { updated in
                    store.updateDay(updated)
                }
            }
        }
    }
}

private struct DayEditorSheet: View {
    @Environment(\.dismiss) private var dismiss
    let day: DailyPrayerTimes
    let onSave: (DailyPrayerTimes) -> Void

    @State private var fajr: String
    @State private var sunrise: String
    @State private var dhuhr: String
    @State private var asr: String
    @State private var maghrib: String
    @State private var isha: String

    init(day: DailyPrayerTimes, onSave: @escaping (DailyPrayerTimes) -> Void) {
        self.day = day
        self.onSave = onSave
        _fajr = State(initialValue: DailyPrayerTimes.formatMinutes(day.fajrMin))
        _sunrise = State(initialValue: DailyPrayerTimes.formatMinutes(day.sunriseMin))
        _dhuhr = State(initialValue: DailyPrayerTimes.formatMinutes(day.dhuhrMin))
        _asr = State(initialValue: DailyPrayerTimes.formatMinutes(day.asrMin))
        _maghrib = State(initialValue: DailyPrayerTimes.formatMinutes(day.maghribMin))
        _isha = State(initialValue: DailyPrayerTimes.formatMinutes(day.ishaMin))
    }

    var body: some View {
        NavigationStack {
            Form {
                HStack { Text("Фаджр"); Spacer(); TextField("05:00", text: $fajr).multilineTextAlignment(.trailing) }
                HStack { Text("Восход"); Spacer(); TextField("07:00", text: $sunrise).multilineTextAlignment(.trailing) }
                HStack { Text("Зухр"); Spacer(); TextField("12:30", text: $dhuhr).multilineTextAlignment(.trailing) }
                HStack { Text("Аср"); Spacer(); TextField("15:00", text: $asr).multilineTextAlignment(.trailing) }
                HStack { Text("Магриб"); Spacer(); TextField("17:00", text: $maghrib).multilineTextAlignment(.trailing) }
                HStack { Text("Иша"); Spacer(); TextField("18:30", text: $isha).multilineTextAlignment(.trailing) }
            }
            .navigationTitle("День \(day.day)")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Отмена") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Сохранить") {
                        var copy = day
                        copy.fajrMin = MonthlyScheduleParser.parseTime(fajr) ?? day.fajrMin
                        copy.sunriseMin = MonthlyScheduleParser.parseTime(sunrise) ?? day.sunriseMin
                        copy.dhuhrMin = MonthlyScheduleParser.parseTime(dhuhr) ?? day.dhuhrMin
                        copy.asrMin = MonthlyScheduleParser.parseTime(asr) ?? day.asrMin
                        copy.maghribMin = MonthlyScheduleParser.parseTime(maghrib) ?? day.maghribMin
                        copy.ishaMin = MonthlyScheduleParser.parseTime(isha) ?? day.ishaMin
                        copy.isCustom = true
                        onSave(copy)
                        dismiss()
                    }
                }
            }
        }
    }
}

private struct Compass3DTabView: View {
    @ObservedObject var store: SafaPlusStore

    var body: some View {
        NavigationStack {
            let qibla = PrayerCalculator.calculateQibla(latitude: store.settings.latitude, longitude: store.settings.longitude)
            let needleAngle = qibla.bearing - store.headingDegrees

            VStack(spacing: 24) {
                HStack {
                    VStack(alignment: .leading) {
                        Text(store.settings.locationName).font(.headline)
                        Text("До Мекки: \(Int(qibla.distanceKm.rounded())) км").font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Text("\(Int(qibla.bearing.rounded()))°")
                        .font(.title.monospacedDigit().bold())
                        .foregroundStyle(Color(red: 0.06, green: 0.30, blue: 0.27))
                }
                .padding()
                .background(Color(.secondarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 16))

                ZStack {
                    Circle()
                        .strokeBorder(
                            LinearGradient(
                                colors: [Color(red: 0.89, green: 0.72, blue: 0.34), Color(red: 0.06, green: 0.30, blue: 0.27)],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            ),
                            lineWidth: 14
                        )
                        .frame(width: 250, height: 250)
                        .shadow(color: .black.opacity(0.25), radius: 14, y: 10)

                    Circle()
                        .fill(Color(.systemBackground))
                        .frame(width: 222, height: 222)

                    Text("N")
                        .font(.caption.bold())
                        .foregroundStyle(.red)
                        .offset(y: -94)
                        .rotationEffect(.degrees(-store.headingDegrees))

                    VStack(spacing: 0) {
                        Image(systemName: "location.north.fill")
                            .resizable()
                            .frame(width: 36, height: 90)
                            .foregroundStyle(Color(red: 0.89, green: 0.72, blue: 0.34))
                        Spacer().frame(height: 40)
                    }
                    .rotationEffect(.degrees(needleAngle))
                }
                .rotation3DEffect(.degrees(store.pitchDegrees), axis: (x: 1, y: 0, z: 0))
                .rotation3DEffect(.degrees(store.rollDegrees), axis: (x: 0, y: 1, z: 0))
                .animation(.spring(response: 0.35), value: store.headingDegrees)

                Text(store.hasCompassSensor
                     ? "Держите iPhone горизонтально — золотая стрелка указывает на Каабу."
                     : "Компас недоступен (симулятор): показан расчётный азимут Киблы.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)

                Spacer()
            }
            .padding()
            .navigationTitle("Компас 3D")
        }
    }
}

private struct SettingsTabView: View {
    @ObservedObject var store: SafaPlusStore

    var body: some View {
        NavigationStack {
            Form {
                Section("Местоположение") {
                    Text(store.settings.locationName)
                    Button("Определить по GPS") { store.requestLocation() }
                    Picker("Выбрать город", selection: Binding(
                        get: { store.settings.locationName },
                        set: { name in
                            if let city = CityPreset.all.first(where: { $0.name == name }) {
                                store.selectCity(city)
                            }
                        }
                    )) {
                        ForEach(CityPreset.all) { city in
                            Text(city.name).tag(city.name)
                        }
                    }
                }

                Section("Расчёт") {
                    Picker("Метод", selection: $store.settings.method) {
                        ForEach(CalculationMethod.allCases) { m in
                            Text(m.displayName).tag(m)
                        }
                    }
                    .onChange(of: store.settings.method) { _ in store.saveSettings() }

                    Picker("Мазхаб Аср", selection: $store.settings.asrMethod) {
                        ForEach(AsrMethod.allCases) { m in
                            Text(m.displayName).tag(m)
                        }
                    }
                    .onChange(of: store.settings.asrMethod) { _ in store.saveSettings() }
                }
            }
            .navigationTitle("Настройки")
        }
    }
}
