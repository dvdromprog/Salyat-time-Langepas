package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LocationHelper
import com.example.data.PrayerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CustomMonthWithDays
import com.example.data.local.SettingsDataStore
import com.example.domain.AsrJuristicMethod
import com.example.domain.CalculationMethod
import com.example.domain.CityPreset
import com.example.domain.CustomDayEntry
import com.example.domain.DailyPrayerTimes
import com.example.domain.HighLatitudeRule
import com.example.domain.MonthlyScheduleParser
import com.example.domain.PrayerCalculator
import com.example.domain.PrayerSettings
import com.example.domain.PrayerType
import com.example.domain.ThemeMode
import com.example.domain.daysInMonth
import com.example.domain.formatMinutes
import com.example.domain.russianMonthGenitive
import com.example.domain.russianMonthName
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    private val repository = PrayerRepository(application, database.customScheduleDao(), settingsStore)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val initialCal = Calendar.getInstance()
    private val selectedYearMonth = MutableStateFlow(
        initialCal.get(Calendar.YEAR) to (initialCal.get(Calendar.MONTH) + 1)
    )

    private val pendingImportDraft = MutableStateFlow<com.example.domain.ParsedMonthDraft?>(null)
    private val editingDay = MutableStateFlow<DailyPrayerTimes?>(null)
    private val isDetectingLocation = MutableStateFlow(false)

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    private val selectedMonthFlow = selectedYearMonth.flatMapLatest { (year, month) ->
        repository.observeResolvedMonth(year, month)
    }

    private val currentMonthFlow = tickerFlow.flatMapLatest { nowMillis ->
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        repository.observeResolvedMonth(year, month)
    }

    val uiState: StateFlow<MainUiState> = combine(
        repository.settingsFlow,
        tickerFlow,
        currentMonthFlow,
        selectedYearMonth,
        selectedMonthFlow,
        repository.allCustomSchedulesFlow,
        pendingImportDraft,
        editingDay,
        isDetectingLocation
    ) { values ->
        val settings = values[0] as PrayerSettings
        val nowMillis = values[1] as Long
        @Suppress("UNCHECKED_CAST")
        val currentMonthPair = values[2] as Pair<List<DailyPrayerTimes>, CustomMonthWithDays?>
        @Suppress("UNCHECKED_CAST")
        val selYm = values[3] as Pair<Int, Int>
        @Suppress("UNCHECKED_CAST")
        val selMonthPair = values[4] as Pair<List<DailyPrayerTimes>, CustomMonthWithDays?>
        @Suppress("UNCHECKED_CAST")
        val allSchedules = values[5] as List<CustomMonthWithDays>
        val draft = values[6] as com.example.domain.ParsedMonthDraft?
        val dayEdit = values[7] as DailyPrayerTimes?
        val detectingLoc = values[8] as Boolean

        val tz = TimeZone.getTimeZone(settings.timeZoneId)
        val nowCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH) + 1
        val curDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val curSecOfDay = nowCal.get(Calendar.HOUR_OF_DAY) * 3600L +
            nowCal.get(Calendar.MINUTE) * 60L +
            nowCal.get(Calendar.SECOND)

        val currentMonthDays = currentMonthPair.first
        val currentMonthActiveCustom = currentMonthPair.second
        val todayTimes = currentMonthDays.find { it.day == curDay }
            ?: PrayerCalculator.calculateDay(curYear, curMonth, curDay, settings)
        val calculatedToday = PrayerCalculator.calculateDay(curYear, curMonth, curDay, settings)

        val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val tomorrowYear = tomorrowCal.get(Calendar.YEAR)
        val tomorrowMonth = tomorrowCal.get(Calendar.MONTH) + 1
        val tomorrowDay = tomorrowCal.get(Calendar.DAY_OF_MONTH)
        val tomorrowTimes = if (tomorrowYear == curYear && tomorrowMonth == curMonth) {
            currentMonthDays.find { it.day == tomorrowDay }
                ?: PrayerCalculator.calculateDay(tomorrowYear, tomorrowMonth, tomorrowDay, settings)
        } else {
            PrayerCalculator.calculateDay(tomorrowYear, tomorrowMonth, tomorrowDay, settings)
        }

        val nextPrayer = computeNextPrayer(curSecOfDay, todayTimes, tomorrowTimes)

        val dayOfWeekLabel = russianDayOfWeek(nowCal.get(Calendar.DAY_OF_WEEK))
        val gregorianLabel = "$dayOfWeekLabel, $curDay ${russianMonthGenitive(curMonth)} $curYear"
        val hijriLabel = PrayerCalculator.toHijriDateString(curYear, curMonth, curDay)

        val schedulesForSelected = allSchedules.filter {
            it.month.year == selYm.first && it.month.month == selYm.second
        }

        MainUiState(
            isLoading = false,
            settings = settings,
            today = TodayUiState(
                gregorianDateLabel = gregorianLabel,
                hijriDateLabel = hijriLabel,
                todayTimes = todayTimes,
                calculatedComparison = calculatedToday,
                activeCustomScheduleName = currentMonthActiveCustom?.month?.name,
                hasCustomForCurrentMonth = currentMonthActiveCustom != null,
                nextPrayer = nextPrayer
            ),
            month = MonthUiState(
                year = selYm.first,
                month = selYm.second,
                currentDayOfMonth = if (selYm.first == curYear && selYm.second == curMonth) curDay else -1,
                days = selMonthPair.first,
                activeSchedule = selMonthPair.second,
                schedulesForSelectedMonth = schedulesForSelected,
                allSavedSchedules = allSchedules
            ),
            pendingImportDraft = draft,
            editingDay = dayEdit,
            isDetectingLocation = detectingLoc
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    private fun computeNextPrayer(
        nowSeconds: Long,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes
    ): NextPrayerCountdown {
        val ordered = listOf(
            PrayerType.FAJR,
            PrayerType.SUNRISE,
            PrayerType.DHUHR,
            PrayerType.ASR,
            PrayerType.MAGHRIB,
            PrayerType.ISHA
        )

        for (i in ordered.indices) {
            val type = ordered[i]
            val targetSec = today.minuteFor(type) * 60L
            if (targetSec > nowSeconds) {
                val prevSec = if (i == 0) 0L else today.minuteFor(ordered[i - 1]) * 60L
                val span = (targetSec - prevSec).coerceAtLeast(1L)
                val remaining = targetSec - nowSeconds
                val progress = ((nowSeconds - prevSec).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                return NextPrayerCountdown(
                    prayerType = type,
                    formattedTargetTime = formatMinutes(today.minuteFor(type)),
                    countdownText = formatCountdown(remaining),
                    remainingSeconds = remaining,
                    isTomorrow = false,
                    progressFraction = progress
                )
            }
        }

        // After Isha -> countdown to tomorrow's Fajr
        val ishaSec = today.ishaMin * 60L
        val tomorrowFajrSec = tomorrow.fajrMin * 60L + 86400L
        val span = (tomorrowFajrSec - ishaSec).coerceAtLeast(1L)
        val remaining = (tomorrowFajrSec - nowSeconds).coerceAtLeast(0L)
        val progress = ((nowSeconds - ishaSec).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return NextPrayerCountdown(
            prayerType = PrayerType.FAJR,
            formattedTargetTime = formatMinutes(tomorrow.fajrMin),
            countdownText = formatCountdown(remaining),
            remainingSeconds = remaining,
            isTomorrow = true,
            progressFraction = progress
        )
    }

    private fun formatCountdown(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    private fun russianDayOfWeek(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.MONDAY -> "Понедельник"
        Calendar.TUESDAY -> "Вторник"
        Calendar.WEDNESDAY -> "Среда"
        Calendar.THURSDAY -> "Четверг"
        Calendar.FRIDAY -> "Пятница"
        Calendar.SATURDAY -> "Суббота"
        Calendar.SUNDAY -> "Воскресенье"
        else -> ""
    }

    // Month navigation
    fun previousMonth() {
        val (y, m) = selectedYearMonth.value
        selectedYearMonth.value = if (m == 1) (y - 1) to 12 else y to (m - 1)
    }

    fun nextMonth() {
        val (y, m) = selectedYearMonth.value
        selectedYearMonth.value = if (m == 12) (y + 1) to 1 else y to (m + 1)
    }

    fun jumpToCurrentMonth() {
        val cal = Calendar.getInstance()
        selectedYearMonth.value = cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }

    fun selectYearMonth(year: Int, month: Int) {
        selectedYearMonth.value = year to month.coerceIn(1, 12)
    }

    // Import & Custom Monthly Schedules
    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            val res = repository.readTextFromUri(uri)
            res.onSuccess { text ->
                val (y, m) = selectedYearMonth.value
                val draft = repository.parseScheduleText(
                    rawContent = text,
                    defaultYear = y,
                    defaultMonth = m,
                    defaultName = "Моё расписание (${russianMonthName(m)})"
                )
                if (draft.errorMessage != null) {
                    _snackbarEvents.tryEmit(draft.errorMessage)
                } else {
                    pendingImportDraft.value = draft
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Ошибка чтения файла")
            }
        }
    }

    fun importFromPastedText(rawText: String, scheduleName: String) {
        val (y, m) = selectedYearMonth.value
        val draft = repository.parseScheduleText(
            rawContent = rawText,
            defaultYear = y,
            defaultMonth = m,
            defaultName = scheduleName.ifBlank { "Моё расписание (${russianMonthName(m)})" }
        )
        if (draft.errorMessage != null) {
            _snackbarEvents.tryEmit(draft.errorMessage)
        } else {
            pendingImportDraft.value = draft
        }
    }

    fun confirmImportDraft(customName: String, targetYear: Int, targetMonth: Int) {
        val draft = pendingImportDraft.value ?: return
        viewModelScope.launch {
            repository.setPreferCalculatedPreview(false)
            repository.saveParsedMonth(draft, customName, targetYear, targetMonth)
            pendingImportDraft.value = null
            selectedYearMonth.value = targetYear to targetMonth
            _snackbarEvents.tryEmit("Загружено расписание: $customName (${draft.days.size} дн.)")
        }
    }

    fun dismissImportDraft() {
        pendingImportDraft.value = null
    }

    fun createEditableMonthFromCalculation(title: String) {
        val (y, m) = selectedYearMonth.value
        val settings = uiState.value.settings
        viewModelScope.launch {
            repository.setPreferCalculatedPreview(false)
            repository.createEditableCopyFromCalculation(y, m, settings, title)
            _snackbarEvents.tryEmit("Создано редактируемое расписание на ${russianMonthName(m)} $y")
        }
    }

    fun startEditingDay(day: DailyPrayerTimes) {
        editingDay.value = day
    }

    fun dismissDayEditor() {
        editingDay.value = null
    }

    fun saveEditedDay(updated: CustomDayEntry) {
        val currentMonthState = uiState.value.month
        val settings = uiState.value.settings
        viewModelScope.launch {
            var scheduleId = currentMonthState.activeSchedule?.month?.id
            if (scheduleId == null) {
                scheduleId = repository.createEditableCopyFromCalculation(
                    year = currentMonthState.year,
                    month = currentMonthState.month,
                    settings = settings,
                    title = "Свой расчёт (${russianMonthName(currentMonthState.month)} ${currentMonthState.year})"
                )
            }
            repository.setPreferCalculatedPreview(false)
            repository.updateDayInSchedule(scheduleId, updated)
            editingDay.value = null
            _snackbarEvents.tryEmit("Время на ${updated.dayOfMonth} число обновлено")
        }
    }

    fun activateSchedule(schedule: CustomMonthWithDays) {
        viewModelScope.launch {
            repository.activateSchedule(schedule.month.id, schedule.month.year, schedule.month.month)
            selectedYearMonth.value = schedule.month.year to schedule.month.month
            _snackbarEvents.tryEmit("Активировано: ${schedule.month.name}")
        }
    }

    fun deactivateCurrentMonthSchedule() {
        val (y, m) = selectedYearMonth.value
        viewModelScope.launch {
            repository.deactivateMonth(y, m)
            _snackbarEvents.tryEmit("Включён астрономический расчёт на ${russianMonthName(m)} $y")
        }
    }

    fun renameSchedule(scheduleId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameSchedule(scheduleId, newName)
            _snackbarEvents.tryEmit("Название расписания обновлено")
        }
    }

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch {
            repository.deleteSchedule(scheduleId)
            _snackbarEvents.tryEmit("Расписание удалено")
        }
    }

    fun exportMonthToUri(uri: Uri, asJson: Boolean) {
        val monthState = uiState.value.month
        val days = monthState.days
        val title = monthState.activeSchedule?.month?.name
            ?: "${uiState.value.settings.locationName} (${russianMonthName(monthState.month)} ${monthState.year})"
        val content = if (asJson) {
            MonthlyScheduleParser.exportToJson(title, monthState.year, monthState.month, days)
        } else {
            MonthlyScheduleParser.exportToCsv(days)
        }
        viewModelScope.launch {
            repository.writeTextToUri(uri, content)
                .onSuccess {
                    _snackbarEvents.tryEmit("Расписание сохранено в файл")
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Ошибка сохранения файла")
                }
        }
    }

    fun buildSampleCsvForCurrentMonth(): String {
        val (y, m) = selectedYearMonth.value
        return MonthlyScheduleParser.sampleCsvPreview(y, m, uiState.value.settings)
    }

    fun togglePreferCalculatedPreview(preferCalc: Boolean) {
        viewModelScope.launch {
            repository.setPreferCalculatedPreview(preferCalc)
        }
    }

    // Settings & Location
    fun detectCoarseLocation() {
        viewModelScope.launch {
            isDetectingLocation.value = true
            val result = LocationHelper.detectCoarseLocation(getApplication())
            isDetectingLocation.value = false
            result.onSuccess { loc ->
                repository.updateLocation(loc.name, loc.latitude, loc.longitude, loc.timeZoneId)
                _snackbarEvents.tryEmit("Определено: ${loc.name}")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Не удалось определить местоположение")
            }
        }
    }

    fun selectCityPreset(city: CityPreset) {
        viewModelScope.launch {
            repository.updateLocation(city.name, city.latitude, city.longitude, city.timeZoneId)
            _snackbarEvents.tryEmit("Выбран город: ${city.name}")
        }
    }

    fun updateManualLocation(name: String, lat: Double, lon: Double, tzId: String) {
        viewModelScope.launch {
            repository.updateLocation(
                name = name.ifBlank { String.format(Locale.US, "%.2f°, %.2f°", lat, lon) },
                lat = lat.coerceIn(-89.9, 89.9),
                lon = lon.coerceIn(-180.0, 180.0),
                timeZoneId = tzId
            )
            _snackbarEvents.tryEmit("Координаты обновлены")
        }
    }

    fun updateCalculationMethod(method: CalculationMethod) {
        viewModelScope.launch { repository.updateCalculationMethod(method) }
    }

    fun updateCustomAngles(fajrAngle: Double, ishaAngle: Double) {
        viewModelScope.launch { repository.updateCustomAngles(fajrAngle, ishaAngle) }
    }

    fun updateAsrMethod(method: AsrJuristicMethod) {
        viewModelScope.launch { repository.updateAsrMethod(method) }
    }

    fun updateHighLatitudeRule(rule: HighLatitudeRule) {
        viewModelScope.launch { repository.updateHighLatitudeRule(rule) }
    }

    fun updateOffset(type: PrayerType, minutes: Int) {
        viewModelScope.launch { repository.updateOffset(type, minutes) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.updateThemeMode(mode) }
    }

    fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }
}
