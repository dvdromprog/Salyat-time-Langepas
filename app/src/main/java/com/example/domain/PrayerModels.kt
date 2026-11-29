package com.example.domain

import java.util.Locale

enum class PrayerType(
    val russianName: String,
    val arabicName: String,
    val isObligatory: Boolean
) {
    FAJR("Фаджр", "الفجر", true),
    SUNRISE("Восход", "الشروق", false),
    DHUHR("Зухр", "الظهر", true),
    ASR("Аср", "العصر", true),
    MAGHRIB("Магриб", "المغرب", true),
    ISHA("Иша", "العشاء", true)
}

enum class CalculationMethod(
    val displayName: String,
    val description: String,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaMinutesAfterMaghrib: Int? = null
) {
    DUM_RF(
        displayName = "ДУМ РФ / СНГ",
        description = "Фаджр 18°, Иша 18° (стандарт духовных управлений)",
        fajrAngle = 18.0,
        ishaAngle = 18.0
    ),
    MWL(
        displayName = "Всемирная исламская лига (MWL)",
        description = "Фаджр 18°, Иша 17°",
        fajrAngle = 18.0,
        ishaAngle = 17.0
    ),
    DIYANET(
        displayName = "Диянет (Турция)",
        description = "Фаджр 18°, Иша 17°",
        fajrAngle = 18.0,
        ishaAngle = 17.0
    ),
    ISNA(
        displayName = "ISNA (Северная Америка)",
        description = "Фаджр 15°, Иша 15°",
        fajrAngle = 15.0,
        ishaAngle = 15.0
    ),
    EGYPT(
        displayName = "Египетское управление",
        description = "Фаджр 19.5°, Иша 17.5°",
        fajrAngle = 19.5,
        ishaAngle = 17.5
    ),
    UMM_AL_QURA(
        displayName = "Умм аль-Кура (Мекка)",
        description = "Фаджр 18.5°, Иша через 90 мин после Магриба",
        fajrAngle = 18.5,
        ishaAngle = null,
        ishaMinutesAfterMaghrib = 90
    ),
    CUSTOM(
        displayName = "Пользовательские углы",
        description = "Свои углы солнца для Фаджра и Иша",
        fajrAngle = 18.0,
        ishaAngle = 17.0
    )
}

enum class AsrJuristicMethod(
    val displayName: String,
    val shadowFactor: Int
) {
    SHAFI("Стандартный (Шафии, 1x)", 1),
    HANAFI("Ханафитский (2x)", 2)
}

enum class HighLatitudeRule(val displayName: String, val subtitle: String) {
    ANGLE_BASED("По углу (рекомендуется)", "Пропорционально углу солнца для северных широт"),
    MID_NIGHT("Половина ночи", "Фаджр и Иша не позже середины ночи"),
    ONE_SEVENTH("Седьмая часть ночи", "Деление ночи на 7 частей"),
    NONE("Не корректировать", "Чистый астрономический расчёт")
}

enum class ThemeMode(val displayName: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

enum class ScheduleSource {
    ASTRONOMICAL,
    CUSTOM_MONTHLY
}

data class PrayerOffsets(
    val fajr: Int = 0,
    val sunrise: Int = 0,
    val dhuhr: Int = 0,
    val asr: Int = 0,
    val maghrib: Int = 0,
    val isha: Int = 0
) {
    fun get(type: PrayerType): Int = when (type) {
        PrayerType.FAJR -> fajr
        PrayerType.SUNRISE -> sunrise
        PrayerType.DHUHR -> dhuhr
        PrayerType.ASR -> asr
        PrayerType.MAGHRIB -> maghrib
        PrayerType.ISHA -> isha
    }
}

enum class NotificationSoundMode(
    val displayName: String,
    val channelId: String
) {
    SYSTEM_DEFAULT("Системный звук", "prayer_times_system_v2"),
    CUSTOM_FILE("Свой файл", "prayer_times_custom_v3"),
    SILENT("Без звука", "prayer_times_silent_v2")
}

data class NotificationSettings(
    val enabled: Boolean = false,
    val leadMinutes: Int = 0, // 0, 5, 10, 15
    val soundMode: NotificationSoundMode = NotificationSoundMode.SYSTEM_DEFAULT,
    val customSoundName: String = "",
    val customSoundPath: String = "",
    val fajrEnabled: Boolean = true,
    val sunriseEnabled: Boolean = true,
    val dhuhrEnabled: Boolean = true,
    val asrEnabled: Boolean = true,
    val maghribEnabled: Boolean = true,
    val ishaEnabled: Boolean = true
) {
    fun isPrayerEnabled(type: PrayerType): Boolean = when (type) {
        PrayerType.FAJR -> fajrEnabled
        PrayerType.SUNRISE -> sunriseEnabled
        PrayerType.DHUHR -> dhuhrEnabled
        PrayerType.ASR -> asrEnabled
        PrayerType.MAGHRIB -> maghribEnabled
        PrayerType.ISHA -> ishaEnabled
    }

    fun withPrayerEnabled(type: PrayerType, enabled: Boolean): NotificationSettings = when (type) {
        PrayerType.FAJR -> copy(fajrEnabled = enabled)
        PrayerType.SUNRISE -> copy(sunriseEnabled = enabled)
        PrayerType.DHUHR -> copy(dhuhrEnabled = enabled)
        PrayerType.ASR -> copy(asrEnabled = enabled)
        PrayerType.MAGHRIB -> copy(maghribEnabled = enabled)
        PrayerType.ISHA -> copy(ishaEnabled = enabled)
    }
}

data class AdhkarPreferences(
    val showArabic: Boolean = true,
    val showTransliteration: Boolean = true,
    val showTranslation: Boolean = true,
    val dateKey: String = "",
    val counts: Map<String, Int> = emptyMap()
)

data class PrayerSettings(
    val locationName: String = "Москва",
    val latitude: Double = 55.7558,
    val longitude: Double = 37.6173,
    val timeZoneId: String = "Europe/Moscow",
    val calculationMethod: CalculationMethod = CalculationMethod.DUM_RF,
    val customFajrAngle: Double = 18.0,
    val customIshaAngle: Double = 17.0,
    val asrMethod: AsrJuristicMethod = AsrJuristicMethod.HANAFI,
    val highLatitudeRule: HighLatitudeRule = HighLatitudeRule.ANGLE_BASED,
    val offsets: PrayerOffsets = PrayerOffsets(),
    val notifications: NotificationSettings = NotificationSettings(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val preferCalculatedPreview: Boolean = false,
    val widgetScalePercent: Int = 85,
    val widgetShowPrayerStrip: Boolean = true
)

data class CityPreset(
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String
)

object CityPresets {
    val all = listOf(
        CityPreset("Москва", "Россия", 55.7558, 37.6173, "Europe/Moscow"),
        CityPreset("Казань", "Россия", 55.7961, 49.1064, "Europe/Moscow"),
        CityPreset("Махачкала", "Россия", 42.9849, 47.5047, "Europe/Moscow"),
        CityPreset("Грозный", "Россия", 43.3178, 45.6982, "Europe/Moscow"),
        CityPreset("Уфа", "Россия", 54.7388, 55.9721, "Asia/Yekaterinburg"),
        CityPreset("Санкт-Петербург", "Россия", 59.9311, 30.3609, "Europe/Moscow"),
        CityPreset("Екатеринбург", "Россия", 56.8389, 60.6057, "Asia/Yekaterinburg"),
        CityPreset("Лангепас", "Россия", 61.2533, 75.1742, "Asia/Yekaterinburg"),
        CityPreset("Новосибирск", "Россия", 55.0084, 82.9357, "Asia/Novosibirsk"),
        CityPreset("Ташкент", "Узбекистан", 41.2995, 69.2401, "Asia/Tashkent"),
        CityPreset("Алматы", "Казахстан", 43.2220, 76.8512, "Asia/Almaty"),
        CityPreset("Астана", "Казахстан", 51.1605, 71.4704, "Asia/Almaty"),
        CityPreset("Бишкек", "Кыргызстан", 42.8746, 74.5698, "Asia/Bishkek"),
        CityPreset("Баку", "Азербайджан", 40.4093, 49.8671, "Asia/Baku"),
        CityPreset("Стамбул", "Турция", 41.0082, 28.9784, "Europe/Istanbul"),
        CityPreset("Мекка", "Саудовская Аравия", 21.4225, 39.8262, "Asia/Riyadh"),
        CityPreset("Медина", "Саудовская Аравия", 24.4672, 39.6112, "Asia/Riyadh"),
        CityPreset("Дубай", "ОАЭ", 25.2048, 55.2708, "Asia/Dubai")
    )
}

data class DailyPrayerTimes(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
    val fajrMin: Int,
    val sunriseMin: Int,
    val dhuhrMin: Int,
    val asrMin: Int,
    val maghribMin: Int,
    val ishaMin: Int,
    val source: ScheduleSource = ScheduleSource.ASTRONOMICAL,
    val customScheduleId: Long? = null,
    val customScheduleName: String? = null
) {
    fun minuteFor(type: PrayerType): Int = when (type) {
        PrayerType.FAJR -> fajrMin
        PrayerType.SUNRISE -> sunriseMin
        PrayerType.DHUHR -> dhuhrMin
        PrayerType.ASR -> asrMin
        PrayerType.MAGHRIB -> maghribMin
        PrayerType.ISHA -> ishaMin
    }

    fun formattedFor(type: PrayerType): String = formatMinutes(minuteFor(type))
}

data class CustomDayEntry(
    val dayOfMonth: Int,
    val fajrMin: Int,
    val sunriseMin: Int,
    val dhuhrMin: Int,
    val asrMin: Int,
    val maghribMin: Int,
    val ishaMin: Int
)

data class ParsedMonthDraft(
    val suggestedName: String,
    val year: Int,
    val month: Int,
    val sourceFormat: String,
    val days: List<CustomDayEntry>,
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null
)

fun formatMinutes(totalMinutes: Int): String {
    val wrapped = ((totalMinutes % 1440) + 1440) % 1440
    val hours = wrapped / 60
    val minutes = wrapped % 60
    return String.format(Locale.US, "%02d:%02d", hours, minutes)
}

fun parseTimeToMinutes(raw: String): Int? {
    val cleaned = raw.trim()
        .replace('.', ':')
        .replace(';', ':')
    val match = Regex("""^(\d{1,2}):(\d{2})(?::\d{2})?$""").matchEntire(cleaned) ?: return null
    val h = match.groupValues[1].toIntOrNull() ?: return null
    val m = match.groupValues[2].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

fun russianMonthName(month: Int): String = when (month) {
    1 -> "Январь"
    2 -> "Февраль"
    3 -> "Март"
    4 -> "Апрель"
    5 -> "Май"
    6 -> "Июнь"
    7 -> "Июль"
    8 -> "Август"
    9 -> "Сентябрь"
    10 -> "Октябрь"
    11 -> "Ноябрь"
    12 -> "Декабрь"
    else -> "Месяц $month"
}

fun russianMonthGenitive(month: Int): String = when (month) {
    1 -> "января"
    2 -> "февраля"
    3 -> "марта"
    4 -> "апреля"
    5 -> "мая"
    6 -> "июня"
    7 -> "июля"
    8 -> "августа"
    9 -> "сентября"
    10 -> "октября"
    11 -> "ноября"
    12 -> "декабря"
    else -> ""
}

fun daysInMonth(year: Int, month: Int): Int {
    return when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
        else -> 30
    }
}
