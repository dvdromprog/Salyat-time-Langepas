package com.example.ui

import com.example.data.local.CustomMonthWithDays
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

data class MainUiState(
    val isLoading: Boolean = true,
    val settings: PrayerSettings = PrayerSettings(),
    val today: TodayUiState = TodayUiState(),
    val month: MonthUiState = MonthUiState(),
    val pendingImportDraft: ParsedMonthDraft? = null,
    val editingDay: DailyPrayerTimes? = null,
    val isDetectingLocation: Boolean = false
)
