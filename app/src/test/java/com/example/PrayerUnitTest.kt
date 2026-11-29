package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.ensureFirebaseApp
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
import com.example.widget.PrayerWidgetUpdater
import com.example.widget.QiblaWidgetRenderer
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.ai.ai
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
        assertEquals(NotificationSoundMode.SYSTEM_DEFAULT, NotificationSettings().soundMode)
        assertFalse(NotificationSoundMode.entries.any { it.name == "ADHAN_CHIME" })

        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertNull(PrayerNotificationHelper.resolveSoundUri(ctx, NotificationSoundMode.SILENT))
        assertNull(PrayerNotificationHelper.resolveSoundUri(ctx, NotificationSoundMode.CUSTOM_FILE, ""))

        val ch1 = PrayerNotificationHelper.effectiveChannelId(NotificationSoundMode.CUSTOM_FILE, "/tmp/a.mp3")
        val ch2 = PrayerNotificationHelper.effectiveChannelId(NotificationSoundMode.CUSTOM_FILE, "/tmp/b.mp3")
        assertTrue(ch1 != ch2)
        assertTrue(ch1.startsWith("prayer_times_custom_"))
    }

    @Test
    fun qiblaWidgetRendererProducesDialAndMiniArrowBitmaps() {
        val bmp = QiblaWidgetRenderer.renderDialBitmap(
            qiblaBearingDeg = 176f,
            phoneAzimuthDeg = 42f,
            sizePx = 300
        )
        assertEquals(300, bmp.width)
        assertEquals(300, bmp.height)

        val miniBmp = QiblaWidgetRenderer.renderMiniArrowBitmap(
            qiblaBearingDeg = 176f,
            phoneAzimuthDeg = 42f,
            sizePx = 180
        )
        assertEquals(180, miniBmp.width)
        assertEquals(180, miniBmp.height)
    }

    @Test
    fun mainWidgetLayoutSpecAdaptsToCompactAndCustomSizes() {
        val compactSpec = PrayerWidgetUpdater.computeMainWidgetLayout(
            minWidthDp = 180,
            minHeightDp = 56,
            scalePercent = 75,
            showStripPref = true
        )
        assertFalse(compactSpec.showBottomStrip)
        assertFalse(compactSpec.showNextCaption)
        assertTrue(compactSpec.nameSp < 15f)

        val largeSpec = PrayerWidgetUpdater.computeMainWidgetLayout(
            minWidthDp = 280,
            minHeightDp = 130,
            scalePercent = 125,
            showStripPref = true
        )
        assertTrue(largeSpec.showBottomStrip)
        assertTrue(largeSpec.showNextCaption)
        assertTrue(largeSpec.timeSp > compactSpec.timeSp)

        val hiddenStripSpec = PrayerWidgetUpdater.computeMainWidgetLayout(
            minWidthDp = 280,
            minHeightDp = 130,
            scalePercent = 100,
            showStripPref = false
        )
        assertFalse(hiddenStripSpec.showBottomStrip)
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

    @Test
    fun vkWallExtractorKeepsNestedWiBodyWithWallItemAndParsesModernWallEntries() {
        assertEquals(
            listOf("https://m.vk.ru/mechetlangepas?own=1", "https://m.vk.ru/mechetlangepas"),
            VkScheduleFetcher.buildWallRequestUrls("https://m.vk.ru/mechetlangepas")
        )

        val classicNestedHtml = """
            <div class="wall_item" id="wall-222_15">
                <a class="wi_date" href="/wall-222_15">сегодня в 08:30</a>
                <div class="wi_body">
                    <div class="pi_text">Запись на стене: расписание намаза на декабрь</div>
                    <img srcset="https://sun9-5.vkusercdn.net/img_s.jpg 320w, https://sun9-5.vkusercdn.net/img_xl.jpg 1280w" />
                </div>
            </div>
        """.trimIndent()

        val classicCandidates = VkScheduleFetcher.extractPhotoCandidatesFromHtml(classicNestedHtml)
        assertEquals(1, classicCandidates.size)
        assertEquals("wall-222_15", classicCandidates[0].postId)
        assertEquals("сегодня в 08:30", classicCandidates[0].postDate)
        assertEquals("https://sun9-5.vkusercdn.net/img_xl.jpg", classicCandidates[0].imageUrl)
        assertTrue(classicCandidates[0].keywordScore > 0)

        val modernSpaHtml = """
            <article data-post-id="wall-333_77">
                <div>Расписание времени молитв (Фаджр, Зухр, Аср, Магриб, Иша)</div>
                <script>{"orig_url":"https://sun9-77.userapi.com/c999/schedule_dec.jpg"}</script>
            </article>
        """.trimIndent()

        val modernCandidates = VkScheduleFetcher.extractPhotoCandidatesFromHtml(modernSpaHtml)
        assertEquals(1, modernCandidates.size)
        assertEquals("wall-333_77", modernCandidates[0].postId)
        assertEquals("https://sun9-77.userapi.com/c999/schedule_dec.jpg", modernCandidates[0].imageUrl)
        assertTrue(modernCandidates[0].keywordScore >= 4)
    }

    @Test
    fun ensureFirebaseAppInitializesAndConstructsAiInstance() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val hasGoogleAppId = listOf(ctx.packageName, "com.example").distinct().any { pkg ->
            ctx.resources.getIdentifier("google_app_id", "string", pkg) != 0
        }

        val app = if (hasGoogleAppId) {
            ensureFirebaseApp(ctx).also {
                assertNotNull("FirebaseApp should initialize from bundled resources", it)
            }
        } else {
            // In clean CI environments where google-services.json is excluded from git,
            // ensureFirebaseApp must return null without crashing and accept explicit FirebaseOptions.
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                assertNull(ensureFirebaseApp(ctx))
                val testOptions = FirebaseOptions.Builder()
                    .setApplicationId("1:123456789000:android:0123456789abcdef")
                    .setApiKey("AIzaSyTestPlaceholderKeyForCiUnitTests00")
                    .setProjectId("test-ci-project")
                    .build()
                FirebaseApp.initializeApp(ctx, testOptions)
            }
            ensureFirebaseApp(ctx).also {
                assertNotNull("FirebaseApp should resolve existing default instance", it)
            }
        }

        val aiClient = Firebase.ai(app = app!!)
        assertNotNull(aiClient)
    }

    @Test
    fun onDeviceOcrParserReconstructsRowsAndHandlesSplitTimesAndTwoColumns() {
        val tokens = listOf(
            // Header with month & year
            com.example.data.ai.OcrToken("Ноябрь", 40, 10, 120, 34),
            com.example.data.ai.OcrToken("2026", 130, 10, 190, 34),
            // Row 1 (two columns side-by-side: day 1 on left, day 16 on right, plus split "05:" "14")
            com.example.data.ai.OcrToken("1", 10, 60, 26, 80),
            com.example.data.ai.OcrToken("05:", 40, 60, 72, 80),
            com.example.data.ai.OcrToken("14", 75, 60, 98, 80),
            com.example.data.ai.OcrToken("07.35", 110, 60, 160, 80),
            com.example.data.ai.OcrToken("12:18", 170, 60, 220, 80),
            com.example.data.ai.OcrToken("14:25", 230, 60, 280, 80),
            com.example.data.ai.OcrToken("16:08", 290, 60, 340, 80),
            com.example.data.ai.OcrToken("17:52", 350, 60, 400, 80),

            com.example.data.ai.OcrToken("16", 430, 62, 456, 82),
            com.example.data.ai.OcrToken("05:45", 470, 62, 520, 82),
            com.example.data.ai.OcrToken("08:05", 530, 62, 580, 82),
            com.example.data.ai.OcrToken("12:16", 590, 62, 640, 82),
            com.example.data.ai.OcrToken("14:05", 650, 62, 700, 82),
            com.example.data.ai.OcrToken("15:42", 710, 62, 760, 82),
            com.example.data.ai.OcrToken("17:30", 770, 62, 820, 82),

            // Row 2 (12h PM afternoon times that should convert to 24h)
            com.example.data.ai.OcrToken("2", 10, 100, 26, 120),
            com.example.data.ai.OcrToken("O5:16", 40, 100, 90, 120),
            com.example.data.ai.OcrToken("07:37", 110, 100, 160, 120),
            com.example.data.ai.OcrToken("12:18", 170, 100, 220, 120),
            com.example.data.ai.OcrToken("2:24", 230, 100, 280, 120),
            com.example.data.ai.OcrToken("4:06", 290, 100, 340, 120),
            com.example.data.ai.OcrToken("5:50", 350, 100, 400, 120)
        )

        val draft = com.example.data.ai.OnDeviceScheduleOcrParser.parseTokens(
            tokens = tokens,
            rawText = "Расписание намазов Ноябрь 2026",
            defaultYear = 2026,
            defaultMonth = 10,
            defaultName = "Тест"
        )

        assertNull(draft.errorMessage)
        assertEquals(2026, draft.year)
        assertEquals(11, draft.month)
        assertEquals(3, draft.days.size)
        assertEquals(1, draft.days[0].dayOfMonth)
        assertEquals(5 * 60 + 14, draft.days[0].fajrMin)
        assertEquals(2, draft.days[1].dayOfMonth)
        assertEquals(14 * 60 + 24, draft.days[1].asrMin)
        assertEquals(16 * 60 + 6, draft.days[1].maghribMin)
        assertEquals(16, draft.days[2].dayOfMonth)
        assertTrue(com.example.data.ai.OnDeviceScheduleOcrParser.isLikelyPrayerSchedule(draft, "Ноябрь 2026"))
    }
}
