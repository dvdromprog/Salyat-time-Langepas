package com.example.data.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.PrayerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.domain.PrayerType
import com.example.domain.ScheduleSource
import com.example.domain.formatMinutes
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.TimeZone

object PrayerAlarmScheduler {

    const val EXTRA_PRAYER_TYPE = "extra_prayer_type"
    const val EXTRA_TIME_TEXT = "extra_time_text"
    const val EXTRA_LOCATION = "extra_location"
    const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
    const val EXTRA_SOURCE_LABEL = "extra_source_label"
    const val EXTRA_SOUND_MODE = "extra_sound_mode"
    const val EXTRA_CUSTOM_SOUND_PATH = "extra_custom_sound_path"

    private const val REQUEST_CODE_BASE = 5100

    suspend fun rescheduleAll(context: Context) {
        val db = AppDatabase.getInstance(context)
        val settingsStore = SettingsDataStore(context)
        val repository = PrayerRepository(context, db.customScheduleDao(), settingsStore)
        val settings = repository.settingsFlow.first()

        cancelAll(context)
        if (!settings.notifications.enabled) return

        PrayerNotificationHelper.ensureChannel(
            context = context,
            soundMode = settings.notifications.soundMode,
            customSoundPath = settings.notifications.customSoundPath
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val tz = TimeZone.getTimeZone(settings.timeZoneId)
        val nowCal = Calendar.getInstance(tz)
        val nowMillis = nowCal.timeInMillis

        val todayYear = nowCal.get(Calendar.YEAR)
        val todayMonth = nowCal.get(Calendar.MONTH) + 1
        val todayDay = nowCal.get(Calendar.DAY_OF_MONTH)

        val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val tomYear = tomorrowCal.get(Calendar.YEAR)
        val tomMonth = tomorrowCal.get(Calendar.MONTH) + 1
        val tomDay = tomorrowCal.get(Calendar.DAY_OF_MONTH)

        val todaySchedule = repository.getResolvedDay(todayYear, todayMonth, todayDay)
        val tomorrowSchedule = repository.getResolvedDay(tomYear, tomMonth, tomDay)

        val leadMinutes = settings.notifications.leadMinutes

        PrayerType.entries.forEach { prayerType ->
            if (!settings.notifications.isPrayerEnabled(prayerType)) return@forEach

            val todayTargetCal = buildCalendarForMinute(
                tz = tz,
                year = todayYear,
                month = todayMonth,
                day = todayDay,
                minuteOfDay = todaySchedule.minuteFor(prayerType)
            ).apply {
                add(Calendar.MINUTE, -leadMinutes)
            }

            val chosenDayTimes = if (todayTargetCal.timeInMillis > nowMillis + 5000L) {
                todaySchedule
            } else {
                tomorrowSchedule
            }
            val triggerCal = if (todayTargetCal.timeInMillis > nowMillis + 5000L) {
                todayTargetCal
            } else {
                buildCalendarForMinute(
                    tz = tz,
                    year = tomYear,
                    month = tomMonth,
                    day = tomDay,
                    minuteOfDay = tomorrowSchedule.minuteFor(prayerType)
                ).apply {
                    add(Calendar.MINUTE, -leadMinutes)
                }
            }

            val formattedTime = formatMinutes(chosenDayTimes.minuteFor(prayerType))
            val sourceLabel = if (chosenDayTimes.source == ScheduleSource.CUSTOM_MONTHLY) {
                chosenDayTimes.customScheduleName ?: "Своё расписание"
            } else {
                "Расчёт"
            }

            val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
                putExtra(EXTRA_PRAYER_TYPE, prayerType.name)
                putExtra(EXTRA_TIME_TEXT, formattedTime)
                putExtra(EXTRA_LOCATION, settings.locationName)
                putExtra(EXTRA_LEAD_MINUTES, leadMinutes)
                putExtra(EXTRA_SOURCE_LABEL, sourceLabel)
                putExtra(EXTRA_SOUND_MODE, settings.notifications.soundMode.name)
                putExtra(EXTRA_CUSTOM_SOUND_PATH, settings.notifications.customSoundPath)
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_BASE + prayerType.ordinal,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerCal.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerCal.timeInMillis,
                    pendingIntent
                )
            }
        }
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        PrayerType.entries.forEach { prayerType ->
            val intent = Intent(context, PrayerAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_BASE + prayerType.ordinal,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    private fun buildCalendarForMinute(
        tz: TimeZone,
        year: Int,
        month: Int,
        day: Int,
        minuteOfDay: Int
    ): Calendar {
        return Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(Calendar.MINUTE, minuteOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
