package com.example.domain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Astronomical prayer time calculator based on standard solar ephemeris equations
 * (Julian Date, solar declination, equation of time, hour angle, and high-latitude adjustments).
 */
object PrayerCalculator {

    fun calculateDay(
        year: Int,
        month: Int,
        day: Int,
        settings: PrayerSettings
    ): DailyPrayerTimes {
        val tz = TimeZone.getTimeZone(settings.timeZoneId)
        val cal = Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val tzOffsetHours = tz.getOffset(cal.timeInMillis) / 3600000.0
        val jd = julianDate(year, month, day) - settings.longitude / (15.0 * 24.0)

        val fajrAngle = if (settings.calculationMethod == CalculationMethod.CUSTOM) {
            settings.customFajrAngle
        } else {
            settings.calculationMethod.fajrAngle
        }
        val ishaAngle = if (settings.calculationMethod == CalculationMethod.CUSTOM) {
            settings.customIshaAngle
        } else {
            settings.calculationMethod.ishaAngle
        }

        // Initial pass times in fractional day (0..1)
        var fajr = sunAngleTime(jd, 5.0 / 24.0, fajrAngle, settings.latitude, ccw = true)
        var sunrise = sunAngleTime(jd, 6.0 / 24.0, 0.833, settings.latitude, ccw = true)
        var dhuhr = midDay(jd, 12.0 / 24.0)
        var asr = asrTime(jd, 13.0 / 24.0, settings.asrMethod.shadowFactor, settings.latitude)
        var sunset = sunAngleTime(jd, 18.0 / 24.0, 0.833, settings.latitude, ccw = false)
        var isha = if (ishaAngle != null) {
            sunAngleTime(jd, 18.0 / 24.0, ishaAngle, settings.latitude, ccw = false)
        } else {
            sunset + (settings.calculationMethod.ishaMinutesAfterMaghrib ?: 90) / (24.0 * 60.0) * 24.0
        }

        // Convert fractional days to local hours
        fajr = adjustTimeHours(fajr * 24.0, tzOffsetHours, settings.longitude)
        sunrise = adjustTimeHours(sunrise * 24.0, tzOffsetHours, settings.longitude)
        dhuhr = adjustTimeHours(dhuhr * 24.0, tzOffsetHours, settings.longitude)
        asr = adjustTimeHours(asr * 24.0, tzOffsetHours, settings.longitude)
        sunset = adjustTimeHours(sunset * 24.0, tzOffsetHours, settings.longitude)
        isha = if (ishaAngle != null) {
            adjustTimeHours(isha * 24.0, tzOffsetHours, settings.longitude)
        } else {
            sunset + (settings.calculationMethod.ishaMinutesAfterMaghrib ?: 90) / 60.0
        }

        // High latitude adjustment for northern cities (e.g., Moscow, Kazan, St. Petersburg in summer)
        val nightDuration = timeDiff(sunset, sunrise)
        if (settings.highLatitudeRule != HighLatitudeRule.NONE) {
            val fajrDiff = timeDiff(fajr, sunrise)
            val fajrPortion = nightPortion(settings.highLatitudeRule, fajrAngle, nightDuration)
            if (fajr.isNaN() || fajrDiff > fajrPortion) {
                fajr = sunrise - fajrPortion
            }

            if (ishaAngle != null) {
                val ishaDiff = timeDiff(sunset, isha)
                val ishaPortion = nightPortion(settings.highLatitudeRule, ishaAngle, nightDuration)
                if (isha.isNaN() || ishaDiff > ishaPortion) {
                    isha = sunset + ishaPortion
                }
            }
        }

        val fajrMin = toValidMinutes(fajr, 4 * 60) + settings.offsets.fajr
        val sunriseMin = toValidMinutes(sunrise, 6 * 60) + settings.offsets.sunrise
        val dhuhrMin = toValidMinutes(dhuhr, 12 * 60 + 30) + settings.offsets.dhuhr
        val asrMin = toValidMinutes(asr, 15 * 60 + 30) + settings.offsets.asr
        val maghribMin = toValidMinutes(sunset, 18 * 60 + 30) + settings.offsets.maghrib
        val ishaMin = toValidMinutes(isha, 20 * 60) + settings.offsets.isha

        return DailyPrayerTimes(
            year = year,
            month = month,
            day = day,
            fajrMin = wrapMinute(fajrMin),
            sunriseMin = wrapMinute(sunriseMin),
            dhuhrMin = wrapMinute(dhuhrMin),
            asrMin = wrapMinute(asrMin),
            maghribMin = wrapMinute(maghribMin),
            ishaMin = wrapMinute(ishaMin),
            source = ScheduleSource.ASTRONOMICAL
        )
    }

    fun calculateMonth(year: Int, month: Int, settings: PrayerSettings): List<DailyPrayerTimes> {
        val totalDays = daysInMonth(year, month)
        return (1..totalDays).map { day ->
            calculateDay(year, month, day, settings)
        }
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private data class SunPosition(val declinationDeg: Double, val equationOfTimeHours: Double)

    private fun sunPosition(jd: Double): SunPosition {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))

        val e = 23.439 - 0.00000036 * d
        val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = darcsin(dsin(e) * dsin(l))
        return SunPosition(declinationDeg = decl, equationOfTimeHours = eqt)
    }

    private fun midDay(jd: Double, timeFrac: Double): Double {
        val eqt = sunPosition(jd + timeFrac).equationOfTimeHours
        return fixHour(12.0 - eqt) / 24.0
    }

    private fun sunAngleTime(
        jd: Double,
        timeFrac: Double,
        angleDeg: Double,
        latitude: Double,
        ccw: Boolean
    ): Double {
        val decl = sunPosition(jd + timeFrac).declinationDeg
        val noon = midDay(jd, timeFrac) * 24.0
        val cosT = (-dsin(angleDeg) - dsin(decl) * dsin(latitude)) /
            (dcos(decl) * dcos(latitude))
        if (cosT < -1.0 || cosT > 1.0) return Double.NaN
        val t = darccos(cosT) / 15.0
        val resultHours = noon + if (ccw) -t else t
        return resultHours / 24.0
    }

    private fun asrTime(
        jd: Double,
        timeFrac: Double,
        shadowFactor: Int,
        latitude: Double
    ): Double {
        val decl = sunPosition(jd + timeFrac).declinationDeg
        val angle = -darccot(shadowFactor + dtan(abs(latitude - decl)))
        return sunAngleTime(jd, timeFrac, angle, latitude, ccw = false)
    }

    private fun adjustTimeHours(hours: Double, tzOffsetHours: Double, longitude: Double): Double {
        if (hours.isNaN()) return Double.NaN
        return fixHour(hours + tzOffsetHours - longitude / 15.0)
    }

    private fun nightPortion(rule: HighLatitudeRule, angle: Double, nightHours: Double): Double {
        val portion = when (rule) {
            HighLatitudeRule.ANGLE_BASED -> angle / 60.0
            HighLatitudeRule.MID_NIGHT -> 0.5
            HighLatitudeRule.ONE_SEVENTH -> 1.0 / 7.0
            HighLatitudeRule.NONE -> 0.0
        }
        return portion * nightHours
    }

    private fun timeDiff(time1: Double, time2: Double): Double {
        if (time1.isNaN() || time2.isNaN()) return Double.NaN
        return fixHour(time2 - time1)
    }

    private fun toValidMinutes(hours: Double, fallbackMinutes: Int): Int {
        if (hours.isNaN() || hours.isInfinite()) return fallbackMinutes
        return (hours * 60.0).roundToInt()
    }

    private fun wrapMinute(min: Int): Int = ((min % 1440) + 1440) % 1440

    private fun fixAngle(a: Double): Double {
        val res = a - 360.0 * floor(a / 360.0)
        return if (res < 0) res + 360.0 else res
    }

    private fun fixHour(a: Double): Double {
        val res = a - 24.0 * floor(a / 24.0)
        return if (res < 0) res + 24.0 else res
    }

    private fun dtr(d: Double) = d * Math.PI / 180.0
    private fun rtd(r: Double) = r * 180.0 / Math.PI
    private fun dsin(d: Double) = sin(dtr(d))
    private fun dcos(d: Double) = cos(dtr(d))
    private fun dtan(d: Double) = tan(dtr(d))
    private fun darcsin(x: Double) = rtd(asin(x.coerceIn(-1.0, 1.0)))
    private fun darccos(x: Double) = rtd(acos(x.coerceIn(-1.0, 1.0)))
    private fun darctan2(y: Double, x: Double) = rtd(atan2(y, x))
    private fun darccot(x: Double) = rtd(atan(1.0 / x))

    /**
     * Converts Gregorian date to approximate Hijri date (Kuwaiti tabular algorithm) for display.
     */
    fun toHijriDateString(year: Int, month: Int, day: Int): String {
        val m = if (month < 3) month + 12 else month
        val y = if (month < 3) year - 1 else year
        val jd = floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day +
            (2 - floor(y / 100.0) + floor(floor(y / 100.0) / 4.0)) - 1524.5

        val z = floor(jd + 0.5).toLong()
        val l = z - 1948440L + 10632L
        val n = floor((l - 1.0) / 10631.0).toLong()
        var rem = l - 10631L * n + 354L
        val j = (floor((10985.0 - rem) / 5316.0) * floor((50.0 * rem) / 17719.0) +
            floor(rem / 5670.0) * floor((43.0 * rem) / 15238.0)).toLong()
        rem = rem - (floor((30.0 - j) / 15.0) * floor((17719.0 * j) / 50.0) +
            floor(j / 16.0) * floor((15238.0 * j) / 43.0)).toLong() + 29L
        val hMonth = floor((24.0 * rem) / 709.0).toInt()
        val hDay = rem - floor((709.0 * hMonth) / 24.0).toInt()
        val hYear = (30 * n + j - 30).toInt()

        val monthNames = arrayOf(
            "Мухаррам", "Сафар", "Раби аль-авваль", "Раби ас-сани",
            "Джумада аль-уля", "Джумада ас-сания", "Раджаб", "Шаабан",
            "Рамадан", "Шавваль", "Зуль-каада", "Зуль-хиджа"
        )
        val monthLabel = monthNames.getOrElse(hMonth - 1) { "" }
        return "$hDay $monthLabel $hYear г.х."
    }

    data class QiblaInfo(
        val bearingDegrees: Double,
        val distanceKm: Double
    )

    fun calculateQibla(latitude: Double, longitude: Double): QiblaInfo {
        val kaabaLat = 21.422487
        val kaabaLon = 39.826206

        val lat1 = dtr(latitude)
        val lon1 = dtr(longitude)
        val lat2 = dtr(kaabaLat)
        val lon2 = dtr(kaabaLon)
        val dLon = lon2 - lon1

        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val bearing = (rtd(atan2(y, x)) + 360.0) % 360.0

        val dLat = lat2 - lat1
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(kotlin.math.sqrt(a), kotlin.math.sqrt((1.0 - a).coerceAtLeast(0.0)))
        val earthRadiusKm = 6371.0

        return QiblaInfo(
            bearingDegrees = bearing,
            distanceKm = earthRadiusKm * c
        )
    }
}
