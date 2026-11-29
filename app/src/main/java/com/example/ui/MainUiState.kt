package com.example.ui

import com.example.data.local.CustomMonthWithDays
import com.example.data.vk.DEFAULT_VK_MOSQUE_URL
import com.example.data.vk.VkPostPhotoCandidate
import com.example.domain.AdhkarPreferences
import com.example.domain.DailyPrayerTimes
import com.example.domain.ParsedMonthDraft
import com.example.domain.PrayerSettings
import com.example.domain.PrayerType

data class NextPrayerCountdown(
    val prayerType: PrayerType,
    val formattedTargetTime: String,
    val countdownText: String,
    val remainingSeconds: Long,
    val isTomorrow: Boolean,
    val progressFraction: Float
)

data class TodayUiState(
    val gregorianDateLabel: String = "",
    val hijriDateLabel: String = "",
    val todayTimes: DailyPrayerTimes? = null,
    val calculatedComparison: DailyPrayerTimes? = null,
    val activeCustomScheduleName: String? = null,
    val hasCustomForCurrentMonth: Boolean = false,
    val nextPrayer: NextPrayerCountdown? = null
)

data class MonthUiState(
    val year: Int = 2026,
    val month: Int = 11,
    val currentDayOfMonth: Int = -1, // >0 if viewing the actual current month
    val days: List<DailyPrayerTimes> = emptyList(),
    val activeSchedule: CustomMonthWithDays? = null,
    val schedulesForSelectedMonth: List<CustomMonthWithDays> = emptyList(),
    val allSavedSchedules: List<CustomMonthWithDays> = emptyList()
)

data class VkRecognizedSchedule(
    val candidate: VkPostPhotoCandidate,
    val draft: ParsedMonthDraft
)

data class MainUiState(
    val isLoading: Boolean = true,
    val settings: PrayerSettings = PrayerSettings(),
    val today: TodayUiState = TodayUiState(),
    val month: MonthUiState = MonthUiState(),
    val adhkarPrefs: AdhkarPreferences = AdhkarPreferences(),
    val todayDateKey: String = "",
    val pendingImportDraft: ParsedMonthDraft? = null,
    val editingDay: DailyPrayerTimes? = null,
    val isDetectingLocation: Boolean = false,
    val isExtractingPhoto: Boolean = false,
    val photoExtractionError: String? = null,
    val vkSyncProgressMessage: String? = null,
    val vkFoundSchedules: List<VkRecognizedSchedule> = emptyList(),
    val vkTargetUrl: String = DEFAULT_VK_MOSQUE_URL
)
