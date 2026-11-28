import Combine
import CoreLocation
import CoreMotion
import Foundation

@MainActor
final class SafaPlusStore: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var settings: PrayerSettings = PrayerSettings()
    @Published var customSchedules: [CustomMonthSchedule] = []
    @Published var selectedYear: Int
    @Published var selectedMonth: Int
    @Published var now: Date = Date()
    @Published var headingDegrees: Double = 0
    @Published var pitchDegrees: Double = 20
    @Published var rollDegrees: Double = 0
    @Published var hasCompassSensor: Bool = CLLocationManager.headingAvailable()
    @Published var statusMessage: String?

    private var timerCancellable: AnyCancellable?
    private let locationManager = CLLocationManager()
    private let motionManager = CMMotionManager()
    private let settingsKey = "safa_plus_settings_v1"

    private var schedulesFileURL: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("safa_custom_schedules.json")
    }

    override init() {
        let cal = Calendar(identifier: .gregorian)
        let today = Date()
        self.selectedYear = cal.component(.year, from: today)
        self.selectedMonth = cal.component(.month, from: today)
        super.init()

        loadSettings()
        loadSchedules()

        locationManager.delegate = self
        if CLLocationManager.headingAvailable() {
            locationManager.startUpdatingHeading()
        }

        if motionManager.isDeviceMotionAvailable {
            motionManager.deviceMotionUpdateInterval = 0.05
            motionManager.startDeviceMotionUpdates(to: .main) { [weak self] motion, _ in
                guard let self, let motion else { return }
                let pitch = (motion.attitude.pitch * 180.0 / .pi).clamped(to: -30...30)
                let roll = (motion.attitude.roll * 180.0 / .pi).clamped(to: -25...25)
                self.pitchDegrees = 20.0 - pitch * 0.45
                self.rollDegrees = roll * 0.5
            }
        }

        timerCancellable = Timer.publish(every: 1.0, on: .main, in: .common)
            .autoconnect()
            .sink { [weak self] tick in
                self?.now = tick
            }
    }

    func resolvedMonth(year: Int, month: Int) -> [DailyPrayerTimes] {
        let base = PrayerCalculator.calculateMonth(year: year, month: month, settings: settings)
        guard let active = customSchedules.first(where: { $0.year == year && $0.month == month && $0.isActive }) else {
            return base
        }
        let map = Dictionary(uniqueKeysWithValues: active.days.map { ($0.day, $0) })
        return base.map { day in map[day.day] ?? day }
    }

    func todayTimes() -> DailyPrayerTimes {
        let tz = TimeZone(identifier: settings.timeZoneId) ?? .current
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = tz
        let y = cal.component(.year, from: now)
        let m = cal.component(.month, from: now)
        let d = cal.component(.day, from: now)
        return resolvedMonth(year: y, month: m).first(where: { $0.day == d })
            ?? PrayerCalculator.calculateDay(year: y, month: m, day: d, settings: settings)
    }

    func nextPrayerCountdown() -> (prayer: PrayerType, countdown: String) {
        let tz = TimeZone(identifier: settings.timeZoneId) ?? .current
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = tz
        let curSec = cal.component(.hour, from: now) * 3600 + cal.component(.minute, from: now) * 60 + cal.component(.second, from: now)
        let today = todayTimes()
        for p in PrayerType.allCases {
            let target = today.minute(for: p) * 60
            if target > curSec {
                return (p, formatDuration(target - curSec))
            }
        }
        let rem = (today.fajrMin * 60 + 86400) - curSec
        return (.fajr, formatDuration(max(0, rem)))
    }

    func importScheduleText(_ text: String, title: String) {
        guard let parsed = MonthlyScheduleParser.parse(rawText: text, defaultYear: selectedYear, defaultMonth: selectedMonth, title: title) else {
            statusMessage = "Не удалось распознать таблицу. Формат: День;Фаджр;Восход;Зухр;Аср;Магриб;Иша"
            return
        }
        for idx in customSchedules.indices where customSchedules[idx].year == parsed.year && customSchedules[idx].month == parsed.month {
            customSchedules[idx].isActive = false
        }
        customSchedules.append(parsed)
        selectedYear = parsed.year
        selectedMonth = parsed.month
        saveSchedules()
        statusMessage = "Загружено расписание: \(parsed.name) (\(parsed.days.count) дн.)"
    }

    func createEditableFromCalculation() {
        let days = PrayerCalculator.calculateMonth(year: selectedYear, month: selectedMonth, settings: settings)
            .map { d -> DailyPrayerTimes in
                var copy = d
                copy.isCustom = true
                copy.customName = "Свой расчёт (\(russianMonthName(selectedMonth)))"
                return copy
            }
        for idx in customSchedules.indices where customSchedules[idx].year == selectedYear && customSchedules[idx].month == selectedMonth {
            customSchedules[idx].isActive = false
        }
        customSchedules.append(CustomMonthSchedule(
            name: "Свой расчёт (\(russianMonthName(selectedMonth)) \(selectedYear))",
            year: selectedYear,
            month: selectedMonth,
            isActive: true,
            days: days
        ))
        saveSchedules()
    }

    func updateDay(_ updated: DailyPrayerTimes) {
        guard let idx = customSchedules.firstIndex(where: { $0.year == updated.year && $0.month == updated.month && $0.isActive }) else {
            createEditableFromCalculation()
            updateDay(updated)
            return
        }
        if let dIdx = customSchedules[idx].days.firstIndex(where: { $0.day == updated.day }) {
            customSchedules[idx].days[dIdx] = updated
        } else {
            customSchedules[idx].days.append(updated)
        }
        saveSchedules()
    }

    func deactivateCurrentMonth() {
        for idx in customSchedules.indices where customSchedules[idx].year == selectedYear && customSchedules[idx].month == selectedMonth {
            customSchedules[idx].isActive = false
        }
        saveSchedules()
    }

    func requestLocation() {
        locationManager.requestWhenInUseAuthorization()
        locationManager.requestLocation()
    }

    func selectCity(_ city: CityPreset) {
        settings.locationName = city.name
        settings.latitude = city.latitude
        settings.longitude = city.longitude
        settings.timeZoneId = city.timeZoneId
        saveSettings()
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) {
        let heading = newHeading.trueHeading >= 0 ? newHeading.trueHeading : newHeading.magneticHeading
        Task { @MainActor in
            self.headingDegrees = heading
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last else { return }
        let lat = loc.coordinate.latitude
        let lon = loc.coordinate.longitude
        Task { @MainActor in
            self.settings.latitude = lat
            self.settings.longitude = lon
            self.settings.locationName = String(format: "%.2f°, %.2f°", lat, lon)
            self.settings.timeZoneId = TimeZone.current.identifier
            self.saveSettings()
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}

    private func formatDuration(_ seconds: Int) -> String {
        String(format: "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
    }

    func saveSettings() {
        if let data = try? JSONEncoder().encode(settings) {
            UserDefaults.standard.set(data, forKey: settingsKey)
        }
    }

    private func loadSettings() {
        if let data = UserDefaults.standard.data(forKey: settingsKey),
           let decoded = try? JSONDecoder().decode(PrayerSettings.self, from: data) {
            settings = decoded
        }
    }

    private func saveSchedules() {
        if let data = try? JSONEncoder().encode(customSchedules) {
            try? data.write(to: schedulesFileURL)
        }
    }

    private func loadSchedules() {
        if let data = try? Data(contentsOf: schedulesFileURL),
           let decoded = try? JSONDecoder().decode([CustomMonthSchedule].self, from: data) {
            customSchedules = decoded
        }
    }
}

private extension Double {
    func clamped(to range: ClosedRange<Double>) -> Double {
        min(max(self, range.lowerBound), range.upperBound)
    }
}
