package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.CustomDayEntity
import com.example.data.local.CustomMonthEntity
import com.example.data.local.CustomMonthWithDays
import com.example.data.local.CustomScheduleDao
import com.example.data.local.SettingsDataStore
import com.example.domain.AdhkarPreferences
import com.example.domain.AsrJuristicMethod
import com.example.domain.CalculationMethod
import com.example.domain.CustomDayEntry
import com.example.domain.DailyPrayerTimes
import com.example.domain.HighLatitudeRule
import com.example.domain.MonthlyScheduleParser
import com.example.domain.NotificationSoundMode
import com.example.domain.ParsedMonthDraft
import com.example.domain.PrayerCalculator
import com.example.domain.PrayerSettings
import com.example.domain.PrayerType
import com.example.domain.ScheduleSource
import com.example.domain.ThemeMode
import com.example.domain.daysInMonth
import com.example.domain.russianMonthName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

class PrayerRepository(
    private val context: Context,
    private val dao: CustomScheduleDao,
    private val settingsStore: SettingsDataStore
) {
    val settingsFlow: Flow<PrayerSettings> = settingsStore.settingsFlow
    val adhkarPreferencesFlow: Flow<AdhkarPreferences> = settingsStore.adhkarPreferencesFlow
    val allCustomSchedulesFlow: Flow<List<CustomMonthWithDays>> = dao.observeAllSchedules()

    suspend fun getResolvedDay(year: Int, month: Int, day: Int): DailyPrayerTimes {
        val settings = settingsStore.settingsFlow.first()
        val calc = PrayerCalculator.calculateDay(year, month, day, settings)
        if (settings.preferCalculatedPreview) return calc
        val activeCustom = dao.observeActiveScheduleForMonth(year, month).first() ?: return calc
        val custom = activeCustom.days.find { it.dayOfMonth == day } ?: return calc
        return DailyPrayerTimes(
            year = year,
            month = month,
            day = day,
            fajrMin = custom.fajrMin,
            sunriseMin = custom.sunriseMin,
            dhuhrMin = custom.dhuhrMin,
            asrMin = custom.asrMin,
            maghribMin = custom.maghribMin,
            ishaMin = custom.ishaMin,
            source = ScheduleSource.CUSTOM_MONTHLY,
            customScheduleId = activeCustom.month.id,
            customScheduleName = activeCustom.month.name
        )
    }

    fun observeResolvedMonth(year: Int, month: Int): Flow<Pair<List<DailyPrayerTimes>, CustomMonthWithDays?>> {
        return combine(
            settingsStore.settingsFlow,
            dao.observeActiveScheduleForMonth(year, month)
        ) { settings, activeCustom ->
            val calculatedDays = PrayerCalculator.calculateMonth(year, month, settings)
            if (activeCustom == null || settings.preferCalculatedPreview) {
                calculatedDays to activeCustom
            } else {
                val customMap = activeCustom.days.associateBy { it.dayOfMonth }
                val merged = calculatedDays.map { calc ->
                    val custom = customMap[calc.day]
                    if (custom != null) {
                        DailyPrayerTimes(
                            year = year,
                            month = month,
                            day = calc.day,
                            fajrMin = custom.fajrMin,
                            sunriseMin = custom.sunriseMin,
                            dhuhrMin = custom.dhuhrMin,
                            asrMin = custom.asrMin,
                            maghribMin = custom.maghribMin,
                            ishaMin = custom.ishaMin,
                            source = ScheduleSource.CUSTOM_MONTHLY,
                            customScheduleId = activeCustom.month.id,
                            customScheduleName = activeCustom.month.name
                        )
                    } else {
                        calc
                    }
                }
                merged to activeCustom
            }
        }
    }

    suspend fun saveParsedMonth(
        draft: ParsedMonthDraft,
        customName: String,
        targetYear: Int,
        targetMonth: Int
    ): Long {
        val monthEntity = CustomMonthEntity(
            name = customName.ifBlank { "${russianMonthName(targetMonth)} $targetYear" },
            year = targetYear,
            month = targetMonth,
            sourceFormat = draft.sourceFormat,
            isActive = true
        )
        val dayEntities = draft.days
            .filter { it.dayOfMonth in 1..daysInMonth(targetYear, targetMonth) }
            .map { entry ->
                CustomDayEntity(
                    monthId = 0,
                    dayOfMonth = entry.dayOfMonth,
                    fajrMin = entry.fajrMin,
                    sunriseMin = entry.sunriseMin,
                    dhuhrMin = entry.dhuhrMin,
                    asrMin = entry.asrMin,
                    maghribMin = entry.maghribMin,
                    ishaMin = entry.ishaMin
                )
            }
        return dao.saveAndActivateSchedule(monthEntity, dayEntities)
    }

    suspend fun createEditableCopyFromCalculation(
        year: Int,
        month: Int,
        settings: PrayerSettings,
        title: String
    ): Long {
        val calcDays = PrayerCalculator.calculateMonth(year, month, settings)
        val monthEntity = CustomMonthEntity(
            name = title.ifBlank { "Свой расчёт (${russianMonthName(month)} $year)" },
            year = year,
            month = month,
            sourceFormat = "MANUAL",
            isActive = true
        )
        val dayEntities = calcDays.map { d ->
            CustomDayEntity(
                monthId = 0,
                dayOfMonth = d.day,
                fajrMin = d.fajrMin,
                sunriseMin = d.sunriseMin,
                dhuhrMin = d.dhuhrMin,
                asrMin = d.asrMin,
                maghribMin = d.maghribMin,
                ishaMin = d.ishaMin
            )
        }
        return dao.saveAndActivateSchedule(monthEntity, dayEntities)
    }

    suspend fun updateDayInSchedule(
        scheduleId: Long,
        day: CustomDayEntry
    ) {
        dao.upsertSingleDay(
            monthId = scheduleId,
            dayOfMonth = day.dayOfMonth,
            fajrMin = day.fajrMin,
            sunriseMin = day.sunriseMin,
            dhuhrMin = day.dhuhrMin,
            asrMin = day.asrMin,
            maghribMin = day.maghribMin,
            ishaMin = day.ishaMin
        )
    }

    suspend fun activateSchedule(scheduleId: Long, year: Int, month: Int) {
        settingsStore.setPreferCalculatedPreview(false)
        dao.switchActiveSchedule(scheduleId, year, month)
    }

    suspend fun deactivateMonth(year: Int, month: Int) {
        dao.deactivateMonth(year, month)
    }

    suspend fun renameSchedule(scheduleId: Long, newName: String) {
        if (newName.isNotBlank()) {
            dao.renameSchedule(scheduleId, newName.trim())
        }
    }

    suspend fun deleteSchedule(scheduleId: Long) {
        dao.deleteSchedule(scheduleId)
    }

    suspend fun readTextFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Не удалось открыть файл"))
            val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            Result.success(text)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun writeTextToUri(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Не удалось сохранить файл"))
            stream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateLocation(name: String, lat: Double, lon: Double, timeZoneId: String) =
        settingsStore.updateLocation(name, lat, lon, timeZoneId)

    suspend fun updateCalculationMethod(method: CalculationMethod) =
        settingsStore.updateCalculationMethod(method)

    suspend fun updateCustomAngles(fajrAngle: Double, ishaAngle: Double) =
        settingsStore.updateCustomAngles(fajrAngle, ishaAngle)

    suspend fun updateAsrMethod(method: AsrJuristicMethod) =
        settingsStore.updateAsrMethod(method)

    suspend fun updateHighLatitudeRule(rule: HighLatitudeRule) =
        settingsStore.updateHighLatitudeRule(rule)

    suspend fun updateOffset(type: PrayerType, minutes: Int) =
        settingsStore.updateOffset(type, minutes)

    suspend fun setNotificationsEnabled(enabled: Boolean) =
        settingsStore.setNotificationsEnabled(enabled)

    suspend fun setNotificationLeadMinutes(minutes: Int) =
        settingsStore.setNotificationLeadMinutes(minutes)

    suspend fun setNotificationSoundMode(mode: NotificationSoundMode) =
        settingsStore.setNotificationSoundMode(mode)

    suspend fun importCustomSoundFile(uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            var displayName = "Мой звук"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val rawExt = displayName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }
            val ext = when {
                rawExt.length in 2..5 -> rawExt
                mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
                mimeType.contains("wav") -> "wav"
                mimeType.contains("ogg") -> "ogg"
                mimeType.contains("aac") -> "aac"
                mimeType.contains("mp4") || mimeType.contains("m4a") -> "m4a"
                mimeType.contains("flac") -> "flac"
                else -> "audio"
            }

            val dir = File(context.filesDir, "custom_sounds").apply { mkdirs() }
            dir.listFiles()?.forEach { oldFile -> oldFile.delete() }
            val destFile = File(dir, "custom_adhan_${System.currentTimeMillis()}.$ext")

            val input = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Не удалось открыть аудиофайл"))
            input.use { src ->
                destFile.outputStream().use { dst ->
                    src.copyTo(dst)
                }
            }
            if (!destFile.exists() || destFile.length() == 0L) {
                destFile.delete()
                return@withContext Result.failure(IllegalStateException("Выбранный файл пуст"))
            }

            settingsStore.setCustomNotificationSound(displayName, destFile.absolutePath)
            Result.success(displayName to destFile.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setPrayerNotificationEnabled(type: PrayerType, enabled: Boolean) =
        settingsStore.setPrayerNotificationEnabled(type, enabled)

    suspend fun updateAdhkarDisplay(showArabic: Boolean, showTranslit: Boolean, showTranslation: Boolean) =
        settingsStore.updateAdhkarDisplay(showArabic, showTranslit, showTranslation)

    suspend fun updateAdhkarCounts(dateKey: String, counts: Map<String, Int>) =
        settingsStore.updateAdhkarCounts(dateKey, counts)

    suspend fun updateThemeMode(mode: ThemeMode) =
        settingsStore.updateThemeMode(mode)

    suspend fun setPreferCalculatedPreview(preferCalc: Boolean) =
        settingsStore.setPreferCalculatedPreview(preferCalc)

    suspend fun setWidgetScalePercent(percent: Int) =
        settingsStore.setWidgetScalePercent(percent)

    suspend fun setWidgetShowPrayerStrip(show: Boolean) =
        settingsStore.setWidgetShowPrayerStrip(show)

    fun parseScheduleText(
        rawContent: String,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): ParsedMonthDraft = MonthlyScheduleParser.parseText(rawContent, defaultYear, defaultMonth, defaultName)
}
