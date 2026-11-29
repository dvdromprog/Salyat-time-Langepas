package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LocationHelper
import com.example.data.PrayerRepository
import com.example.data.ai.FirebasePhotoScheduleExtractor
import com.example.data.ai.PhotoExtractionResult
import com.example.data.ai.PhotoScheduleExtractor
import com.example.data.ai.VkPhotoInspectionResult
import com.example.data.local.AppDatabase
import com.example.data.local.CustomMonthWithDays
import com.example.data.local.SettingsDataStore
import com.example.data.notifications.PrayerAlarmScheduler
import com.example.data.notifications.PrayerNotificationHelper
import com.example.data.vk.DEFAULT_VK_MOSQUE_URL
import com.example.data.vk.VkFetchResult
import com.example.data.vk.VkPostPhotoCandidate
import com.example.data.vk.VkScheduleFetcher
import com.example.domain.AdhkarCatalog
import com.example.domain.AdhkarPeriod
import com.example.domain.AdhkarPreferences
import com.example.domain.AsrJuristicMethod
import com.example.domain.CalculationMethod
import com.example.domain.CityPreset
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
import com.example.widget.PrayerWidgetUpdater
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
    private val photoExtractor: PhotoScheduleExtractor = FirebasePhotoScheduleExtractor(application)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val initialCal = Calendar.getInstance()
    private val selectedYearMonth = MutableStateFlow(
        initialCal.get(Calendar.YEAR) to (initialCal.get(Calendar.MONTH) + 1)
    )

    private val pendingImportDraft = MutableStateFlow<com.example.domain.ParsedMonthDraft?>(null)
    private val editingDay = MutableStateFlow<DailyPrayerTimes?>(null)
    private val isDetectingLocation = MutableStateFlow(false)
    private val photoUiStatus = MutableStateFlow<Pair<Boolean, String?>>(false to null)
    private val vkSyncState = MutableStateFlow(Triple<String?, List<VkRecognizedSchedule>, String>(null, emptyList(), DEFAULT_VK_MOSQUE_URL))

    init {
        viewModelScope.launch {
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
        }
    }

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
        isDetectingLocation,
        repository.adhkarPreferencesFlow,
        photoUiStatus,
        vkSyncState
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
        val rawAdhkarPrefs = values[9] as AdhkarPreferences
        @Suppress("UNCHECKED_CAST")
        val photoStatus = values[10] as Pair<Boolean, String?>
        @Suppress("UNCHECKED_CAST")
        val vkStatus = values[11] as Triple<String?, List<VkRecognizedSchedule>, String>

        val tz = TimeZone.getTimeZone(settings.timeZoneId)
        val nowCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH) + 1
        val curDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val curSecOfDay = nowCal.get(Calendar.HOUR_OF_DAY) * 3600L +
            nowCal.get(Calendar.MINUTE) * 60L +
            nowCal.get(Calendar.SECOND)

        val todayDateKey = String.format(Locale.US, "%04d-%02d-%02d", curYear, curMonth, curDay)
        val normalizedAdhkarPrefs = if (rawAdhkarPrefs.dateKey == todayDateKey) {
            rawAdhkarPrefs
        } else {
            rawAdhkarPrefs.copy(dateKey = todayDateKey, counts = emptyMap())
        }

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
            adhkarPrefs = normalizedAdhkarPrefs,
            todayDateKey = todayDateKey,
            pendingImportDraft = draft,
            editingDay = dayEdit,
            isDetectingLocation = detectingLoc,
            isExtractingPhoto = photoStatus.first,
            photoExtractionError = photoStatus.second,
            vkSyncProgressMessage = vkStatus.first,
            vkFoundSchedules = vkStatus.second,
            vkTargetUrl = vkStatus.third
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

    fun importFromPhotoUri(uri: Uri) {
        if (photoUiStatus.value.first) return
        val (y, m) = selectedYearMonth.value
        val defaultTitle = "По фото (${russianMonthName(m)} $y)"
        viewModelScope.launch {
            photoUiStatus.value = true to null
            when (val result = photoExtractor.extractSchedule(uri, y, m, defaultTitle)) {
                is PhotoExtractionResult.Success -> {
                    photoUiStatus.value = false to null
                    pendingImportDraft.value = result.draft
                    _snackbarEvents.tryEmit(
                        "Распознано ${result.draft.days.size} дн. Проверьте или сохраните в CSV/JSON"
                    )
                }
                is PhotoExtractionResult.Error -> {
                    photoUiStatus.value = false to result.message
                    _snackbarEvents.tryEmit(result.message)
                }
            }
        }
    }

    fun dismissPhotoError() {
        photoUiStatus.value = photoUiStatus.value.first to null
    }

    fun syncFromVkCommunity(communityUrl: String = DEFAULT_VK_MOSQUE_URL) {
        if (photoUiStatus.value.first || vkSyncState.value.first != null) return
        val normalizedUrl = VkScheduleFetcher.normalizeVkUrl(communityUrl)

        viewModelScope.launch {
            photoUiStatus.value = false to null
            vkSyncState.value = Triple("Загружаем записи со стены $normalizedUrl…", emptyList(), normalizedUrl)

            when (val fetchResult = VkScheduleFetcher.fetchWallPhotoCandidates(normalizedUrl, context = getApplication())) {
                is VkFetchResult.Error -> {
                    vkSyncState.value = Triple(null, emptyList(), fetchResult.normalizedUrl)
                    photoUiStatus.value = false to fetchResult.message
                    _snackbarEvents.tryEmit(fetchResult.message)
                }
                is VkFetchResult.Success -> {
                    processVkCandidates(fetchResult.candidates, fetchResult.normalizedUrl)
                }
            }
        }
    }

    fun syncFromVkCandidates(
        candidates: List<VkPostPhotoCandidate>,
        communityUrl: String = DEFAULT_VK_MOSQUE_URL
    ) {
        if (photoUiStatus.value.first || vkSyncState.value.first != null) return
        val normalizedUrl = VkScheduleFetcher.normalizeVkUrl(communityUrl)
        if (candidates.isEmpty()) {
            val msg = "На открытой странице не найдено фото записей. Прокрутите стену до фото расписания и повторите."
            photoUiStatus.value = false to msg
            _snackbarEvents.tryEmit(msg)
            return
        }
        viewModelScope.launch {
            photoUiStatus.value = false to null
            processVkCandidates(candidates, normalizedUrl)
        }
    }

    private suspend fun processVkCandidates(
        rawCandidates: List<VkPostPhotoCandidate>,
        normalizedUrl: String
    ) {
        val (y, m) = selectedYearMonth.value
        val defaultTitle = "Мечеть ВК (${russianMonthName(m)} $y)"
        val candidates = rawCandidates.take(12)
        val foundSchedules = mutableListOf<VkRecognizedSchedule>()
        var rejectedNonSchedule = 0
        var inspectedCount = 0
        var lastInspectionError: String? = null

        for ((idx, candidate) in candidates.withIndex()) {
            vkSyncState.value = Triple(
                "Проверяем фото ${idx + 1} из ${candidates.size} со стены (отбираем расписание молитв)…",
                emptyList(),
                normalizedUrl
            )
            val bitmap = VkScheduleFetcher.downloadCandidateBitmap(candidate.imageUrl) ?: continue
            inspectedCount++
            when (
                val inspection = photoExtractor.inspectAndExtractVkPhoto(
                    bitmap = bitmap,
                    defaultYear = y,
                    defaultMonth = m,
                    defaultName = defaultTitle
                )
            ) {
                is VkPhotoInspectionResult.ScheduleFound -> {
                    foundSchedules.add(VkRecognizedSchedule(candidate, inspection.draft))
                    if (foundSchedules.size >= 3) break
                }
                is VkPhotoInspectionResult.NotPrayerSchedule -> {
                    rejectedNonSchedule++
                }
                is VkPhotoInspectionResult.Error -> {
                    lastInspectionError = inspection.message
                }
            }
        }

        vkSyncState.value = Triple(null, emptyList(), normalizedUrl)

        when {
            foundSchedules.size == 1 -> {
                val item = foundSchedules.first()
                pendingImportDraft.value = item.draft
                val filterNote = if (rejectedNonSchedule > 0) {
                    " (отфильтровано других фото: $rejectedNonSchedule)"
                } else ""
                _snackbarEvents.tryEmit(
                    "Найдено расписание со стены ВК: ${item.draft.days.size} дн.$filterNote"
                )
            }
            foundSchedules.size > 1 -> {
                vkSyncState.value = Triple(null, foundSchedules, normalizedUrl)
                _snackbarEvents.tryEmit(
                    "Найдено расписаний со стены ВК: ${foundSchedules.size}"
                )
            }
            lastInspectionError != null && rejectedNonSchedule == 0 -> {
                photoUiStatus.value = false to lastInspectionError
                _snackbarEvents.tryEmit(lastInspectionError)
            }
            else -> {
                val msg = "В просмотренных записях на стене $normalizedUrl не найдено фото с таблицей молитв (проверено фото: $inspectedCount, пропущено без расписания: $rejectedNonSchedule)."
                photoUiStatus.value = false to msg
                _snackbarEvents.tryEmit(msg)
            }
        }
    }

    fun selectVkSchedule(item: VkRecognizedSchedule) {
        vkSyncState.value = vkSyncState.value.copy(second = emptyList())
        pendingImportDraft.value = item.draft
    }

    fun dismissVkFoundSchedules() {
        vkSyncState.value = vkSyncState.value.copy(second = emptyList())
    }

    fun exportPendingDraftToUri(
        uri: Uri,
        asJson: Boolean,
        customName: String,
        targetYear: Int,
        targetMonth: Int
    ) {
        val draft = pendingImportDraft.value ?: return
        val cleanName = customName.ifBlank { draft.suggestedName }
        val content = if (asJson) {
            MonthlyScheduleParser.exportDraftToJson(cleanName, targetYear, targetMonth, draft.days)
        } else {
            MonthlyScheduleParser.exportDraftToCsv(draft.days)
        }
        viewModelScope.launch {
            repository.writeTextToUri(uri, content)
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        if (asJson) "JSON-файл из фото сохранён" else "CSV-файл из фото сохранён"
                    )
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Ошибка сохранения файла")
                }
        }
    }

    fun confirmImportDraft(customName: String, targetYear: Int, targetMonth: Int) {
        val draft = pendingImportDraft.value ?: return
        viewModelScope.launch {
            repository.setPreferCalculatedPreview(false)
            repository.saveParsedMonth(draft, customName, targetYear, targetMonth)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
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
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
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
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
            editingDay.value = null
            _snackbarEvents.tryEmit("Время на ${updated.dayOfMonth} число обновлено")
        }
    }

    fun activateSchedule(schedule: CustomMonthWithDays) {
        viewModelScope.launch {
            repository.activateSchedule(schedule.month.id, schedule.month.year, schedule.month.month)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
            selectedYearMonth.value = schedule.month.year to schedule.month.month
            _snackbarEvents.tryEmit("Активировано: ${schedule.month.name}")
        }
    }

    fun deactivateCurrentMonthSchedule() {
        val (y, m) = selectedYearMonth.value
        viewModelScope.launch {
            repository.deactivateMonth(y, m)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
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
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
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
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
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
                PrayerAlarmScheduler.rescheduleAll(getApplication())
                PrayerWidgetUpdater.updateAllWidgets(getApplication())
                _snackbarEvents.tryEmit("Определено: ${loc.name}")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Не удалось определить местоположение")
            }
        }
    }

    fun selectCityPreset(city: CityPreset) {
        viewModelScope.launch {
            repository.updateLocation(city.name, city.latitude, city.longitude, city.timeZoneId)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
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
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
            _snackbarEvents.tryEmit("Координаты обновлены")
        }
    }

    fun updateCalculationMethod(method: CalculationMethod) {
        viewModelScope.launch {
            repository.updateCalculationMethod(method)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
        }
    }

    fun updateCustomAngles(fajrAngle: Double, ishaAngle: Double) {
        viewModelScope.launch {
            repository.updateCustomAngles(fajrAngle, ishaAngle)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
        }
    }

    fun updateAsrMethod(method: AsrJuristicMethod) {
        viewModelScope.launch {
            repository.updateAsrMethod(method)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
        }
    }

    fun updateHighLatitudeRule(rule: HighLatitudeRule) {
        viewModelScope.launch {
            repository.updateHighLatitudeRule(rule)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
        }
    }

    fun updateOffset(type: PrayerType, minutes: Int) {
        viewModelScope.launch {
            repository.updateOffset(type, minutes)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            PrayerWidgetUpdater.updateAllWidgets(getApplication())
        }
    }

    // Notifications
    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationsEnabled(enabled)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            _snackbarEvents.tryEmit(
                if (enabled) "Уведомления о молитвах включены" else "Уведомления отключены"
            )
        }
    }

    fun setNotificationLeadMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setNotificationLeadMinutes(minutes)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            _snackbarEvents.tryEmit(
                if (minutes > 0) "Напоминание за $minutes мин до времени" else "Напоминание точно во время"
            )
        }
    }

    fun setNotificationSoundMode(mode: NotificationSoundMode) {
        val ctx = getApplication<Application>()
        val customPath = uiState.value.settings.notifications.customSoundPath
        viewModelScope.launch {
            repository.setNotificationSoundMode(mode)
            PrayerNotificationHelper.ensureChannel(ctx, mode, customPath)
            PrayerAlarmScheduler.rescheduleAll(ctx)
            if (mode != NotificationSoundMode.CUSTOM_FILE || customPath.isNotBlank()) {
                PrayerNotificationHelper.playSoundPreview(ctx, mode, customPath)
            }
            _snackbarEvents.tryEmit("Звук уведомлений: ${mode.displayName}")
        }
    }

    fun importCustomNotificationSound(uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.importCustomSoundFile(uri)
                .onSuccess { (displayName, path) ->
                    PrayerNotificationHelper.ensureChannel(
                        context = ctx,
                        soundMode = NotificationSoundMode.CUSTOM_FILE,
                        customSoundPath = path
                    )
                    PrayerAlarmScheduler.rescheduleAll(ctx)
                    PrayerNotificationHelper.playSoundPreview(
                        context = ctx,
                        soundMode = NotificationSoundMode.CUSTOM_FILE,
                        customSoundPath = path
                    )
                    _snackbarEvents.tryEmit("Установлен свой звук: $displayName")
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Не удалось загрузить аудиофайл")
                }
        }
    }

    fun previewNotificationSound() {
        val ctx = getApplication<Application>()
        val notif = uiState.value.settings.notifications
        val mode = notif.soundMode
        if (mode == NotificationSoundMode.SILENT) {
            _snackbarEvents.tryEmit("Выбран беззвучный режим (только вибрация)")
            return
        }
        if (mode == NotificationSoundMode.CUSTOM_FILE && notif.customSoundPath.isBlank()) {
            _snackbarEvents.tryEmit("Сначала выберите свой аудиофайл")
            return
        }
        val started = PrayerNotificationHelper.playSoundPreview(ctx, mode, notif.customSoundPath)
        if (started) {
            val label = if (mode == NotificationSoundMode.CUSTOM_FILE && notif.customSoundName.isNotBlank()) {
                notif.customSoundName
            } else {
                mode.displayName
            }
            _snackbarEvents.tryEmit("Воспроизведение: $label")
        } else {
            _snackbarEvents.tryEmit("Не удалось воспроизвести звук")
        }
    }

    fun togglePrayerNotification(type: PrayerType, enabled: Boolean) {
        viewModelScope.launch {
            val wasMasterOff = !uiState.value.settings.notifications.enabled
            if (enabled && wasMasterOff) {
                repository.setNotificationsEnabled(true)
            }
            repository.setPrayerNotificationEnabled(type, enabled)
            PrayerAlarmScheduler.rescheduleAll(getApplication())
            _snackbarEvents.tryEmit(
                if (enabled) "Уведомление для ${type.russianName} включено"
                else "Уведомление для ${type.russianName} выключено"
            )
        }
    }

    fun sendTestNotification() {
        val ctx = getApplication<Application>()
        if (!PrayerNotificationHelper.hasNotificationPermission(ctx)) {
            _snackbarEvents.tryEmit("Разрешите отправку уведомлений в системе")
            return
        }
        val state = uiState.value
        val next = state.today.nextPrayer
        val prayerType = next?.prayerType ?: PrayerType.FAJR
        val timeText = next?.formattedTargetTime
            ?: state.today.todayTimes?.formattedFor(prayerType)
            ?: "05:00"
        val sourceLabel = if (state.today.todayTimes?.source == ScheduleSource.CUSTOM_MONTHLY) {
            state.today.activeCustomScheduleName ?: "Своё расписание"
        } else {
            "Расчёт"
        }
        val soundMode = state.settings.notifications.soundMode
        val customSoundPath = state.settings.notifications.customSoundPath
        PrayerNotificationHelper.showPrayerNotification(
            context = ctx,
            prayerType = prayerType,
            formattedTime = timeText,
            locationName = state.settings.locationName,
            leadMinutes = state.settings.notifications.leadMinutes,
            sourceLabel = sourceLabel,
            soundMode = soundMode,
            customSoundPath = customSoundPath
        )
        PrayerNotificationHelper.playSoundPreview(ctx, soundMode, customSoundPath)
        _snackbarEvents.tryEmit("Тестовое уведомление отправлено")
    }

    // Adhkar (Morning & Evening)
    fun updateAdhkarDisplay(showArabic: Boolean, showTranslit: Boolean, showTranslation: Boolean) {
        viewModelScope.launch {
            repository.updateAdhkarDisplay(showArabic, showTranslit, showTranslation)
        }
    }

    fun incrementDhikrCount(dhikrId: String, targetCount: Int) {
        val current = uiState.value.adhkarPrefs
        val dateKey = uiState.value.todayDateKey
        val oldCount = current.counts[dhikrId] ?: 0
        if (oldCount >= targetCount) return
        val updated = current.counts.toMutableMap().apply {
            put(dhikrId, (oldCount + 1).coerceAtMost(targetCount))
        }
        viewModelScope.launch {
            repository.updateAdhkarCounts(dateKey, updated)
        }
    }

    fun resetDhikrCount(dhikrId: String) {
        val current = uiState.value.adhkarPrefs
        val dateKey = uiState.value.todayDateKey
        if (!current.counts.containsKey(dhikrId)) return
        val updated = current.counts.toMutableMap().apply { remove(dhikrId) }
        viewModelScope.launch {
            repository.updateAdhkarCounts(dateKey, updated)
        }
    }

    fun resetAllAdhkarForPeriod(period: AdhkarPeriod) {
        val current = uiState.value.adhkarPrefs
        val dateKey = uiState.value.todayDateKey
        val periodIds = AdhkarCatalog.forPeriod(period).map { it.id }.toSet()
        val updated = current.counts.filterKeys { it !in periodIds }
        viewModelScope.launch {
            repository.updateAdhkarCounts(dateKey, updated)
            _snackbarEvents.tryEmit("Счётчик (${period.title.lowercase()}) сброшен")
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.updateThemeMode(mode) }
    }

    fun updateWidgetScalePercent(percent: Int) {
        val clamped = percent.coerceIn(70, 135)
        viewModelScope.launch {
            repository.setWidgetScalePercent(clamped)
            PrayerWidgetUpdater.updateNextPrayerWidgets(getApplication())
        }
    }

    fun updateWidgetShowPrayerStrip(show: Boolean) {
        viewModelScope.launch {
            repository.setWidgetShowPrayerStrip(show)
            PrayerWidgetUpdater.updateNextPrayerWidgets(getApplication())
        }
    }

    fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        PrayerNotificationHelper.stopSoundPreview()
    }
}
