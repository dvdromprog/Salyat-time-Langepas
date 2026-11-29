package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.notifications.PrayerNotificationHelper
import com.example.data.vk.DEFAULT_VK_MOSQUE_URL
import com.example.data.vk.VkScheduleFetcher
import com.example.domain.AdhkarCatalog
import com.example.domain.AdhkarPeriod
import com.example.domain.MonthlyScheduleParser
import com.example.domain.NotificationSettings
import com.example.domain.NotificationSoundMode
import com.example.domain.PrayerCalculator
import com.example.domain.PrayerSettings
import com.example.domain.PrayerType
import com.example.domain.formatMinutes
import com.example.widget.QiblaWidgetRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun adhkarCatalogHasValidMorningAndEveningEntries() {
        val morning = AdhkarCatalog.forPeriod(AdhkarPeriod.MORNING)
        val evening = AdhkarCatalog.forPeriod(AdhkarPeriod.EVENING)

        assertTrue("Morning adhkar should not be empty", morning.size >= 15)
        assertTrue("Evening adhkar should not be empty", evening.size >= 15)

        val uniqueIds = AdhkarCatalog.all.map { it.id }.toSet()
        assertEquals(AdhkarCatalog.all.size, uniqueIds.size)

        AdhkarCatalog.all.forEach { item ->
            assertTrue("Target count must be > 0 for ${item.id}", item.targetCount > 0)
            assertTrue("Arabic must not be blank for ${item.id}", item.arabic.isNotBlank())
            assertTrue("Transliteration must not be blank for ${item.id}", item.transliteration.isNotBlank())
            assertTrue("Translation must not be blank for ${item.id}", item.translation.isNotBlank())
            assertTrue("Virtue must not be blank for ${item.id}", item.virtue.isNotBlank())
        }
    }

    @Test
    fun notificationSettingsTracksEachPrayerTime() {
        val custom = NotificationSettings(
            enabled = true,
            leadMinutes = 10,
            fajrEnabled = true,
            sunriseEnabled = false,
            dhuhrEnabled = true,
            asrEnabled = false,
            maghribEnabled = true,
            ishaEnabled = true
        )
        assertTrue(custom.isPrayerEnabled(PrayerType.FAJR))
        assertFalse(custom.isPrayerEnabled(PrayerType.SUNRISE))
        assertTrue(custom.isPrayerEnabled(PrayerType.DHUHR))
        assertFalse(custom.isPrayerEnabled(PrayerType.ASR))
        assertTrue(custom.isPrayerEnabled(PrayerType.MAGHRIB))
        assertTrue(custom.isPrayerEnabled(PrayerType.ISHA))
    }

    @Test
    fun notificationSoundModesHaveUniqueChannelsAndResolveUris() {
        val channelIds = NotificationSoundMode.entries.map { it.channelId }.toSet()
        assertEquals(NotificationSoundMode.entries.size, channelIds.size)
        assertEquals(NotificationSoundMode.ADHAN_CHIME, NotificationSettings().soundMode)

        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val adhanUri = PrayerNotificationHelper.resolveSoundUri(ctx, NotificationSoundMode.ADHAN_CHIME)
        assertNotNull(adhanUri)
        assertEquals(android.content.ContentResolver.SCHEME_ANDROID_RESOURCE, adhanUri?.scheme)
        assertTrue(adhanUri.toString().endsWith("/${R.raw.safa_adhan_chime}"))
        assertNull(PrayerNotificationHelper.resolveSoundUri(ctx, NotificationSoundMode.SILENT))
        assertNull(PrayerNotificationHelper.resolveSoundUri(ctx, NotificationSoundMode.CUSTOM_FILE, ""))

        val ch1 = PrayerNotificationHelper.effectiveChannelId(NotificationSoundMode.CUSTOM_FILE, "/tmp/a.mp3")
        val ch2 = PrayerNotificationHelper.effectiveChannelId(NotificationSoundMode.CUSTOM_FILE, "/tmp/b.mp3")
        assertTrue(ch1 != ch2)
        assertTrue(ch1.startsWith("prayer_times_custom_"))
    }

    @Test
    fun qiblaWidgetRendererProducesDialBitmap() {
        val bmp = QiblaWidgetRenderer.renderDialBitmap(
            qiblaBearingDeg = 176f,
            phoneAzimuthDeg = 42f,
            sizePx = 300
        )
        assertEquals(300, bmp.width)
        assertEquals(300, bmp.height)
    }

    @Test
    fun visionJsonDraftParsesAndExportsToCsvAndJson() {
        val visionJson = """
            {
              "name": "Мечеть Лангепас",
              "year": 2026,
              "month": 12,
              "days": [
                {"day": 1, "fajr": "06:12", "sunrise": "08:30", "dhuhr": "12:41", "asr": "14:15", "maghrib": "15:52", "isha": "18:05"},
                {"day": 2, "fajr": "06:14", "sunrise": "08:32", "dhuhr": "12:42", "asr": "14:15", "maghrib": "15:51", "isha": "18:04"}
              ]
            }
        """.trimIndent()

        val draft = MonthlyScheduleParser.parseStructuredVisionJson(
            rawJson = visionJson,
            defaultYear = 2026,
            defaultMonth = 11,
            defaultName = "Fallback"
        )

        assertNull(draft.errorMessage)
        assertEquals("PHOTO", draft.sourceFormat)
        assertEquals("Мечеть Лангепас", draft.suggestedName)
        assertEquals(2026, draft.year)
        assertEquals(12, draft.month)
        assertEquals(2, draft.days.size)

        val csv = MonthlyScheduleParser.exportDraftToCsv(draft.days)
        val reparsedCsv = MonthlyScheduleParser.parseText(csv, 2026, 12, "CSV Test")
        assertNull(reparsedCsv.errorMessage)
        assertEquals(2, reparsedCsv.days.size)
        assertEquals("06:12", formatMinutes(reparsedCsv.days[0].fajrMin))

        val json = MonthlyScheduleParser.exportDraftToJson(draft.suggestedName, draft.year, draft.month, draft.days)
        val reparsedJson = MonthlyScheduleParser.parseText(json, 2026, 1, "JSON Test")
        assertNull(reparsedJson.errorMessage)
        assertEquals(2026, reparsedJson.year)
        assertEquals(12, reparsedJson.month)
        assertEquals(2, reparsedJson.days.size)
        assertEquals("18:04", formatMinutes(reparsedJson.days[1].ishaMin))
    }

    @Test
    fun notificationWithPrayerToggledUpdatesSinglePrayerIndependently() {
        val base = NotificationSettings(enabled = true)
        val updated = base.withPrayerEnabled(PrayerType.ASR, false)
            .withPrayerEnabled(PrayerType.SUNRISE, false)

        assertTrue(updated.isPrayerEnabled(PrayerType.FAJR))
        assertFalse(updated.isPrayerEnabled(PrayerType.SUNRISE))
        assertTrue(updated.isPrayerEnabled(PrayerType.DHUHR))
        assertFalse(updated.isPrayerEnabled(PrayerType.ASR))
        assertTrue(updated.isPrayerEnabled(PrayerType.MAGHRIB))
        assertTrue(updated.isPrayerEnabled(PrayerType.ISHA))
    }

    @Test
    fun vkUrlNormalizerHandlesLinksAndSlugs() {
        assertEquals(DEFAULT_VK_MOSQUE_URL, VkScheduleFetcher.normalizeVkUrl("https://m.vk.ru/mechetlangepas"))
        assertEquals(DEFAULT_VK_MOSQUE_URL, VkScheduleFetcher.normalizeVkUrl("vk.com/mechetlangepas"))
        assertEquals(DEFAULT_VK_MOSQUE_URL, VkScheduleFetcher.normalizeVkUrl("mechetlangepas"))
        assertEquals(DEFAULT_VK_MOSQUE_URL, VkScheduleFetcher.normalizeVkUrl(""))
    }

    @Test
    fun vkHtmlExtractorParsesWallPostsFiltersAvatarsAndPrioritizesPrayerPosts() {
        val sampleHtml = """
            <div class="wall_item" id="wall-100_1">
                <a class="wi_date" href="/wall-100_1">вчера в 14:00</a>
                <img src="https://sun9-10.userapi.com/c123/ava.jpg?ava=1" />
                <div class="pi_text">Приглашаем всех на пятничную проповедь в мечеть!</div>
                <div class="thumbs_map" style="background-image: url('https://sun9-11.userapi.com/impf/mosque_photo.jpg?size=1280x960');"></div>
            </div>
            <div class="wall_item" id="wall-100_2">
                <a class="wi_date" href="/wall-100_2">1 ноя в 09:15</a>
                <div class="pi_text">Расписание времени намаза на ноябрь для мечети г. Лангепас</div>
                <a data-src_big="https://sun9-42.userapi.com/impf/namaz_nov.jpg?size=1200x1600|1200|1600"></a>
            </div>
        """.trimIndent()

        val candidates = VkScheduleFetcher.extractPhotoCandidatesFromHtml(sampleHtml)
        assertEquals(2, candidates.size)
        // Avatar (?ava=1) must be excluded, and prayer-keyword post must be ranked first
        assertEquals("https://sun9-42.userapi.com/impf/namaz_nov.jpg?size=1200x1600", candidates[0].imageUrl)
        assertEquals("wall-100_2", candidates[0].postId)
        assertTrue(candidates[0].keywordScore > 0)
        assertEquals("https://sun9-11.userapi.com/impf/mosque_photo.jpg?size=1280x960", candidates[1].imageUrl)
    }
}
