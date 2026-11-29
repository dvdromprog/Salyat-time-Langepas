package com.example.data.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.domain.NotificationSoundMode
import com.example.domain.PrayerType
import com.example.widget.PrayerWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val typeName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_TYPE) ?: return
        val prayerType = PrayerType.entries.find { it.name == typeName } ?: return
        val timeText = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_TIME_TEXT) ?: ""
        val location = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_LOCATION) ?: ""
        val leadMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_LEAD_MINUTES, 0)
        val sourceLabel = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SOURCE_LABEL) ?: "Расчёт"
        val soundModeName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SOUND_MODE)
        val customSoundPath = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_CUSTOM_SOUND_PATH) ?: ""
        val soundMode = NotificationSoundMode.entries.find { it.name == soundModeName }
            ?: NotificationSoundMode.SYSTEM_DEFAULT

        PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = prayerType,
            formattedTime = timeText,
            locationName = location,
            leadMinutes = leadMinutes,
            sourceLabel = sourceLabel,
            soundMode = soundMode,
            customSoundPath = customSoundPath
        )

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PrayerAlarmScheduler.rescheduleAll(context.applicationContext)
                PrayerWidgetUpdater.updateAllWidgets(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
