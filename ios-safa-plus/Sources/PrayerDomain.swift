import Foundation

enum PrayerType: String, CaseIterable, Identifiable, Codable {
    case fajr, sunrise, dhuhr, asr, maghrib, isha

    var id: String { rawValue }

    var russianName: String {
        switch self {
        case .fajr: return "Фаджр"
        case .sunrise: return "Восход"
        case .dhuhr: return "Зухр"
        case .asr: return "Аср"
        case .maghrib: return "Магриб"
        case .isha: return "Иша"
        }
    }

    var arabicName: String {
        switch self {
        case .fajr: return "الفجر"
        case .sunrise: return "الشروق"
        case .dhuhr: return "الظهر"
        case .asr: return "العصر"
        case .maghrib: return "المغرب"
        case .isha: return "العشاء"
        }
    }
}

enum CalculationMethod: String, CaseIterable, Identifiable, Codable {
    case dumRf, mwl, diyanet, isna, egypt, ummAlQura

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .dumRf: return "ДУМ РФ / СНГ (18° / 18°)"
        case .mwl: return "MWL (18° / 17°)"
        case .diyanet: return "Диянет (18° / 17°)"
        case .isna: return "ISNA (15° / 15°)"
        case .egypt: return "Египет (19.5° / 17.5°)"
        case .ummAlQura: return "Умм аль-Кура (18.5° / 90 мин)"
        }
    }

    var fajrAngle: Double {
        switch self {
        case .dumRf, .mwl, .diyanet: return 18.0
        case .isna: return 15.0
        case .egypt: return 19.5
        case .ummAlQura: return 18.5
        }
    }

    var ishaAngle: Double? {
        switch self {
        case .dumRf: return 18.0
        case .mwl, .diyanet: return 17.0
        case .isna: return 15.0
        case .egypt: return 17.5
        case .ummAlQura: return nil
        }
    }
}

enum AsrMethod: Int, CaseIterable, Identifiable, Codable {
    case shafi = 1
    case hanafi = 2

    var id: Int { rawValue }

    var displayName: String {
        self == .shafi ? "Шафии (1x)" : "Ханафи (2x)"
    }
}

struct DailyPrayerTimes: Codable, Identifiable, Hashable {
    var id: String { "\(year)-\(month)-\(day)" }
    let year: Int
    let month: Int
    let day: Int
    var fajrMin: Int
    var sunriseMin: Int
    var dhuhrMin: Int
    var asrMin: Int
    var maghribMin: Int
    var ishaMin: Int
    var isCustom: Bool = false
    var customName: String? = nil

    func minute(for type: PrayerType) -> Int {
        switch type {
        case .fajr: return fajrMin
        case .sunrise: return sunriseMin
        case .dhuhr: return dhuhrMin
        case .asr: return asrMin
        case .maghrib: return maghribMin
        case .isha: return ishaMin
        }
    }

    static func formatMinutes(_ totalMinutes: Int) -> String {
        let wrapped = ((totalMinutes % 1440) + 1440) % 1440
        return String(format: "%02d:%02d", wrapped / 60, wrapped % 60)
    }
}

struct CustomMonthSchedule: Codable, Identifiable {
    var id: String = UUID().uuidString
    var name: String
    var year: Int
    var month: Int
    var isActive: Bool
    var days: [DailyPrayerTimes]
}

struct CityPreset: Identifiable, Hashable {
    var id: String { name }
    let name: String
    let country: String
    let latitude: Double
    let longitude: Double
    let timeZoneId: String

    static let all: [CityPreset] = [
        CityPreset(name: "Москва", country: "Россия", latitude: 55.7558, longitude: 37.6173, timeZoneId: "Europe/Moscow"),
        CityPreset(name: "Казань", country: "Россия", latitude: 55.7961, longitude: 49.1064, timeZoneId: "Europe/Moscow"),
        CityPreset(name: "Махачкала", country: "Россия", latitude: 42.9849, longitude: 47.5047, timeZoneId: "Europe/Moscow"),
        CityPreset(name: "Грозный", country: "Россия", latitude: 43.3178, longitude: 45.6982, timeZoneId: "Europe/Moscow"),
        CityPreset(name: "Уфа", country: "Россия", latitude: 54.7388, longitude: 55.9721, timeZoneId: "Asia/Yekaterinburg"),
        CityPreset(name: "Санкт-Петербург", country: "Россия", latitude: 59.9311, longitude: 30.3609, timeZoneId: "Europe/Moscow"),
        CityPreset(name: "Ташкент", country: "Узбекистан", latitude: 41.2995, longitude: 69.2401, timeZoneId: "Asia/Tashkent"),
        CityPreset(name: "Алматы", country: "Казахстан", latitude: 43.2220, longitude: 76.8512, timeZoneId: "Asia/Almaty"),
        CityPreset(name: "Стамбул", country: "Турция", latitude: 41.0082, longitude: 28.9784, timeZoneId: "Europe/Istanbul"),
        CityPreset(name: "Мекка", country: "Саудовская Аравия", latitude: 21.4225, longitude: 39.8262, timeZoneId: "Asia/Riyadh")
    ]
}

struct PrayerSettings: Codable {
    var locationName: String = "Москва"
    var latitude: Double = 55.7558
    var longitude: Double = 37.6173
    var timeZoneId: String = "Europe/Moscow"
    var method: CalculationMethod = .dumRf
    var asrMethod: AsrMethod = .hanafi
}

enum PrayerCalculator {
    static func calculateDay(year: Int, month: Int, day: Int, settings: PrayerSettings) -> DailyPrayerTimes {
        let tz = TimeZone(identifier: settings.timeZoneId) ?? .current
        var comps = DateComponents(year: year, month: month, day: day, hour: 12)
        comps.timeZone = tz
        let date = Calendar(identifier: .gregorian).date(from: comps) ?? Date()
        let tzOffsetHours = Double(tz.secondsFromGMT(for: date)) / 3600.0

        let jd = julianDate(year: year, month: month, day: day) - settings.longitude / (15.0 * 24.0)
        let fajrAngle = settings.method.fajrAngle
        let ishaAngle = settings.method.ishaAngle

        var fajr = sunAngleTime(jd: jd, frac: 5.0 / 24.0, angle: fajrAngle, lat: settings.latitude, ccw: true)
        var sunrise = sunAngleTime(jd: jd, frac: 6.0 / 24.0, angle: 0.833, lat: settings.latitude, ccw: true)
        var dhuhr = midDay(jd: jd, frac: 12.0 / 24.0)
        var asr = asrTime(jd: jd, frac: 13.0 / 24.0, factor: settings.asrMethod.rawValue, lat: settings.latitude)
        var sunset = sunAngleTime(jd: jd, frac: 18.0 / 24.0, angle: 0.833, lat: settings.latitude, ccw: false)
        var isha = ishaAngle != nil
            ? sunAngleTime(jd: jd, frac: 18.0 / 24.0, angle: ishaAngle!, lat: settings.latitude, ccw: false)
            : sunset

        fajr = adjustTime(fajr * 24.0, tzOffsetHours, settings.longitude)
        sunrise = adjustTime(sunrise * 24.0, tzOffsetHours, settings.longitude)
        dhuhr = adjustTime(dhuhr * 24.0, tzOffsetHours, settings.longitude)
        asr = adjustTime(asr * 24.0, tzOffsetHours, settings.longitude)
        sunset = adjustTime(sunset * 24.0, tzOffsetHours, settings.longitude)
        isha = ishaAngle != nil
            ? adjustTime(isha * 24.0, tzOffsetHours, settings.longitude)
            : sunset + 1.5

        let nightDuration = timeDiff(sunset, sunrise)
        let fajrDiff = timeDiff(fajr, sunrise)
        let fajrPortion = (fajrAngle / 60.0) * nightDuration
        if fajr.isNaN || fajrDiff > fajrPortion { fajr = sunrise - fajrPortion }

        if let ia = ishaAngle {
            let ishaDiff = timeDiff(sunset, isha)
            let ishaPortion = (ia / 60.0) * nightDuration
            if isha.isNaN || ishaDiff > ishaPortion { isha = sunset + ishaPortion }
        }

        return DailyPrayerTimes(
            year: year,
            month: month,
            day: day,
            fajrMin: toMin(fajr, fallback: 240),
            sunriseMin: toMin(sunrise, fallback: 360),
            dhuhrMin: toMin(dhuhr, fallback: 750),
            asrMin: toMin(asr, fallback: 930),
            maghribMin: toMin(sunset, fallback: 1110),
            ishaMin: toMin(isha, fallback: 1200)
        )
    }

    static func calculateMonth(year: Int, month: Int, settings: PrayerSettings) -> [DailyPrayerTimes] {
        let count = daysInMonth(year: year, month: month)
        return (1...count).map { calculateDay(year: year, month: month, day: $0, settings: settings) }
    }

    static func calculateQibla(latitude: Double, longitude: Double) -> (bearing: Double, distanceKm: Double) {
        let kaabaLat = 21.422487
        let kaabaLon = 39.826206
        let lat1 = dtr(latitude), lon1 = dtr(longitude)
        let lat2 = dtr(kaabaLat), lon2 = dtr(kaabaLon)
        let dLon = lon2 - lon1
        let y = sin(dLon) * cos(lat2)
        let x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        let bearing = (rtd(atan2(y, x)) + 360.0).truncatingRemainder(dividingBy: 360.0)
        let dLat = lat2 - lat1
        let a = sin(dLat / 2.0) * sin(dLat / 2.0) + cos(lat1) * cos(lat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        let c = 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
        return (bearing, 6371.0 * c)
    }

    static func daysInMonth(year: Int, month: Int) -> Int {
        var comps = DateComponents(year: year, month: month)
        let cal = Calendar(identifier: .gregorian)
        guard let date = cal.date(from: comps), let range = cal.range(of: .day, in: .month, for: date) else {
            return 30
        }
        return range.count
    }

    private static func julianDate(year: Int, month: Int, day: Int) -> Double {
        var y = year, m = month
        if m <= 2 { y -= 1; m += 12 }
        let a = floor(Double(y) / 100.0)
        let b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * Double(y + 4716)) + floor(30.6001 * Double(m + 1)) + Double(day) + b - 1524.5
    }

    private static func sunPosition(jd: Double) -> (decl: Double, eqt: Double) {
        let d = jd - 2451545.0
        let g = fixAngle(357.529 + 0.98560028 * d)
        let q = fixAngle(280.459 + 0.98564736 * d)
        let l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        let e = 23.439 - 0.00000036 * d
        let ra = rtd(atan2(dcos(e) * dsin(l), dcos(l))) / 15.0
        let eqt = q / 15.0 - fixHour(ra)
        let decl = rtd(asin(max(-1.0, min(1.0, dsin(e) * dsin(l)))))
        return (decl, eqt)
    }

    private static func midDay(jd: Double, frac: Double) -> Double {
        fixHour(12.0 - sunPosition(jd: jd + frac).eqt) / 24.0
    }

    private static func sunAngleTime(jd: Double, frac: Double, angle: Double, lat: Double, ccw: Bool) -> Double {
        let decl = sunPosition(jd: jd + frac).decl
        let noon = midDay(jd: jd, frac: frac) * 24.0
        let cosT = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
        if cosT < -1.0 || cosT > 1.0 { return .nan }
        let t = rtd(acos(max(-1.0, min(1.0, cosT)))) / 15.0
        return (noon + (ccw ? -t : t)) / 24.0
    }

    private static func asrTime(jd: Double, frac: Double, factor: Int, lat: Double) -> Double {
        let decl = sunPosition(jd: jd + frac).decl
        let angle = -rtd(atan(1.0 / (Double(factor) + tan(dtr(abs(lat - decl))))))
        return sunAngleTime(jd: jd, frac: frac, angle: angle, lat: lat, ccw: false)
    }

    private static func adjustTime(_ hours: Double, _ tz: Double, _ lon: Double) -> Double {
        hours.isNaN ? .nan : fixHour(hours + tz - lon / 15.0)
    }

    private static func timeDiff(_ t1: Double, _ t2: Double) -> Double {
        (t1.isNaN || t2.isNaN) ? .nan : fixHour(t2 - t1)
    }

    private static func toMin(_ hours: Double, fallback: Int) -> Int {
        guard !hours.isNaN && !hours.isInfinite else { return fallback }
        return ((Int((hours * 60.0).rounded()) % 1440) + 1440) % 1440
    }

    private static func fixAngle(_ a: Double) -> Double {
        let r = a - 360.0 * floor(a / 360.0)
        return r < 0 ? r + 360.0 : r
    }

    private static func fixHour(_ a: Double) -> Double {
        let r = a - 24.0 * floor(a / 24.0)
        return r < 0 ? r + 24.0 : r
    }

    private static func dtr(_ d: Double) -> Double { d * .pi / 180.0 }
    private static func rtd(_ r: Double) -> Double { r * 180.0 / .pi }
    private static func dsin(_ d: Double) -> Double { sin(dtr(d)) }
    private static func dcos(_ d: Double) -> Double { cos(dtr(d)) }
}

enum MonthlyScheduleParser {
    static func parse(rawText: String, defaultYear: Int, defaultMonth: Int, title: String) -> CustomMonthSchedule? {
        let trimmed = rawText.replacingOccurrences(of: "\u{FEFF}", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }

        let lines = trimmed.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        guard !lines.isEmpty else { return nil }

        let sep: Character = lines[0].contains(";") ? ";" : (lines[0].contains("\t") ? "\t" : ",")
        let firstLow = lines[0].lowercased()
        let startIdx = (firstLow.contains("fajr") || firstLow.contains("фаджр") || firstLow.contains("день")) ? 1 : 0

        var year = defaultYear
        var month = defaultMonth
        var days: [DailyPrayerTimes] = []

        for i in startIdx..<lines.count {
            let cols = lines[i].split(separator: sep).map { String($0).trimmingCharacters(in: CharacterSet(charactersIn: " \"'")) }
            guard cols.count >= 7 else { continue }
            guard let day = parseDay(cols[0], yearOut: &year, monthOut: &month, isFirst: days.isEmpty),
                  let f = parseTime(cols[1]),
                  let s = parseTime(cols[2]),
                  let d = parseTime(cols[3]),
                  let a = parseTime(cols[4]),
                  let m = parseTime(cols[5]),
                  let isha = parseTime(cols[6]) else { continue }

            days.append(DailyPrayerTimes(
                year: year, month: month, day: day,
                fajrMin: f, sunriseMin: s, dhuhrMin: d, asrMin: a, maghribMin: m, ishaMin: isha,
                isCustom: true, customName: title
            ))
        }

        guard !days.isEmpty else { return nil }
        return CustomMonthSchedule(name: title, year: year, month: month, isActive: true, days: days.sorted { $0.day < $1.day })
    }

    static func exportCsv(days: [DailyPrayerTimes]) -> String {
        var out = "День;Фаджр;Восход;Зухр;Аср;Магриб;Иша\n"
        for d in days.sorted(by: { $0.day < $1.day }) {
            out += "\(d.day);\(DailyPrayerTimes.formatMinutes(d.fajrMin));\(DailyPrayerTimes.formatMinutes(d.sunriseMin));\(DailyPrayerTimes.formatMinutes(d.dhuhrMin));\(DailyPrayerTimes.formatMinutes(d.asrMin));\(DailyPrayerTimes.formatMinutes(d.maghribMin));\(DailyPrayerTimes.formatMinutes(d.ishaMin))\n"
        }
        return out
    }

    static func parseTime(_ raw: String) -> Int? {
        let parts = raw.replacingOccurrences(of: ".", with: ":").split(separator: ":")
        guard parts.count >= 2, let h = Int(parts[0]), let m = Int(parts[1]), (0...23).contains(h), (0...59).contains(m) else {
            return nil
        }
        return h * 60 + m
    }

    private static func parseDay(_ raw: String, yearOut: inout Int, monthOut: inout Int, isFirst: Bool) -> Int? {
        if let d = Int(raw), (1...31).contains(d) { return d }
        let parts = raw.split(separator: ".")
        if parts.count == 3, let d = Int(parts[0]), let m = Int(parts[1]), let y = Int(parts[2]), (1...31).contains(d), (1...12).contains(m) {
            if isFirst { yearOut = y; monthOut = m }
            return d
        }
        return nil
    }
}

func russianMonthName(_ month: Int) -> String {
    let names = ["Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"]
    return (1...12).contains(month) ? names[month - 1] : "Месяц"
}
