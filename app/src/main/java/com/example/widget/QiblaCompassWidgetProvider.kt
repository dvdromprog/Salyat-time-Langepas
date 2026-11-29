package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class QiblaCompassWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        refreshWithOptionalSensor(context.applicationContext)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        refreshWithOptionalSensor(context.applicationContext)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == PrayerWidgetUpdater.ACTION_REFRESH_COMPASS) {
            refreshWithOptionalSensor(context.applicationContext)
        }
    }

    private fun refreshWithOptionalSensor(appContext: Context) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val azimuth = CompassSensorReader.readQuickAzimuth(appContext)
                PrayerWidgetUpdater.updateCompassWidgets(appContext, azimuth)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
