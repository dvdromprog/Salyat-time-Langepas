package com.example

import com.example.domain.MonthlyScheduleParser
import com.example.domain.PrayerCalculator
import com.example.domain.PrayerSettings
import com.example.domain.formatMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrayerUnitTest {

    @Test
    fun astronomicalCalculationProducesOrderedPrayerTimesForMoscow() {
        val settings = PrayerSettings()
        val nov = PrayerCalculator.calculateMonth(2026, 11, settings)
        assertEquals(30, nov.size)

        nov.forEach { day ->
            assertTrue("Fajr < Sunrise on day ${day.day}", day.fajrMin < day.sunriseMin)
            assertTrue("Sunrise < Dhuhr on day ${day.day}", day.sunriseMin < day.dhuhrMin)
            assertTrue("Dhuhr < Asr on day ${day.day}", day.dhuhrMin < day.asrMin)
            assertTrue("Asr < Maghrib on day ${day.day}", day.asrMin < day.maghribMin)
            assertTrue("Maghrib < Isha on day ${day.day}", day.maghribMin < day.ishaMin)
        }
    }

    @Test
    fun csvParserSupportsSemicolonRussianHeadersAndDates() {
        val csv = """
            Дата;Фаджр;Восход;Зухр;Аср;Магриб;Иша
            01.11.2026;5:40;7:32;12:15;14:22;16:08;17:55
            02.11.2026;05:42;07:34;12:15;14:21;16:06;17:53
        """.trimIndent()

        val draft = MonthlyScheduleParser.parseText(csv, 2026, 10, "Тест")
        assertNull(draft.errorMessage)
        assertEquals(2026, draft.year)
        assertEquals(11, draft.month)
        assertEquals(2, draft.days.size)
        assertEquals("05:40", formatMinutes(draft.days[0].fajrMin))
        assertEquals("17:53", formatMinutes(draft.days[1].ishaMin))
    }

    @Test
    fun jsonExportAndRoundTripParsePreservesAllDays() {
        val settings = PrayerSettings()
        val calcMonth = PrayerCalculator.calculateMonth(2026, 11, settings)
        val json = MonthlyScheduleParser.exportToJson("Мечеть Тест", 2026, 11, calcMonth)

        val reparsed = MonthlyScheduleParser.parseText(json, 2026, 1, "Fallback")
        assertNull(reparsed.errorMessage)
        assertEquals("Мечеть Тест", reparsed.suggestedName)
        assertEquals(2026, reparsed.year)
        assertEquals(11, reparsed.month)
        assertEquals(30, reparsed.days.size)
        assertEquals(calcMonth[14].asrMin, reparsed.days[14].asrMin)
    }

    @Test
    fun qiblaBearingForMoscowPointsSouthSoutheast() {
        val qibla = PrayerCalculator.calculateQibla(55.7558, 37.6173)
        assertTrue("Expected bearing near 176 deg, was ${qibla.bearingDegrees}", qibla.bearingDegrees in 170.0..182.0)
        assertTrue("Expected distance ~3815 km, was ${qibla.distanceKm}", qibla.distanceKm in 3750.0..3900.0)
    }
}
