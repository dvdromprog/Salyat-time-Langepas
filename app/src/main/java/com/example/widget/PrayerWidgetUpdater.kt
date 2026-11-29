package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.PrayerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.domain.DailyPrayerTimes
import com.example.domain.PrayerCalculator
import com.example.domain.PrayerType
import com.example.domain.ScheduleSource
import com.example.domain.formatMinutes
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

enum class PinWidgetResult {
    LAUNCHED,
    UNSUPPORTED
}

internal data class MainWidgetLayoutSpec(
    val paddingDp: Int,
    val showHeaderRow: Boolean,
    val showSourceBadge: Boolean,
    val showNextCaption: Boolean,
    val showBottomStrip: Boolean,
    val brandSp: Float,
    val locationSp: Float,
    val captionSp: Float,
    val nameSp: Float,
    val timeSp: Float,
    val chronoSp: Float,
    val stripLabelSp: Float,
    val stripTimeSp: Float
)

object PrayerWidgetUpdater {

    const val ACTION_REFRESH_NEXT_PRAYER = "com.example.widget.ACTION_REFRESH_NEXT_PRAYER"
    const val ACTION_REFRESH_COMPASS = "com.example.widget.ACTION_REFRESH_COMPASS"
    const val ACTION_REFRESH_MINI_COMPASS = "com.example.widget.ACTION_REFRESH_MINI_COMPASS"

    internal fun computeMainWidgetLayout(
        minWidthDp: Int,
        minHeightDp: Int,
        scalePercent: Int,
        showStripPref: Boolean
    ): MainWidgetLayoutSpec {
        val userScale = scalePercent.coerceIn(70, 135) / 100f
        val safeW = if (minWidthDp > 0) minWidthDp else 220
        val safeH = if (minHeightDp > 0) minHeightDp else 64

        // Clamp typography slightly if user shrunk widget bounds on home screen
        val boxFactor = when {
            safeW < 140 || safeH < 52 -> 0.80f
            safeW < 190 || safeH < 70 -> 0.92f
            else -> 1.0f
        }
        val effectiveScale = (userScale * boxFactor).coerceIn(0.65f, 1.38f)

        val showHeaderRow = safeH >= 52
        val showSourceBadge = safeW >= 185
        val showNextCaption = safeH >= 74 && safeW >= 145
        val showBottomStrip = showStripPref && safeH >= 96 && safeW >= 175

        val paddingDp = (9f * effectiveScale).roundToInt().coerceIn(4, 18)

        return MainWidgetLayoutSpec(
            paddingDp = paddingDp,
            showHeaderRow = showHeaderRow,
            showSourceBadge = showSourceBadge,
            showNextCaption = showNextCaption,
            showBottomStrip = showBottomStrip,
            brandSp = (11f * effectiveScale).coerceIn(8.5f, 16f),
            locationSp = (10.5f * effectiveScale).coerceIn(8.5f, 15f),
            captionSp = (9.5f * effectiveScale).coerceIn(8f, 14f),
            nameSp = (16f * effectiveScale).coerceIn(11.5f, 24f),
            timeSp = (21f * effectiveScale).coerceIn(14f, 32f),
            chronoSp = (10.5f * effectiveScale).coerceIn(8.5f, 16f),
            stripLabelSp = (8.5f * effectiveScale).coerceIn(7f, 13f),
            stripTimeSp = (10f * effectiveScale).coerceIn(8f, 15f)
        )
    }

    suspend fun updateAllWidgets(context: Context, liveAzimuthDeg: Float? = null) {
        updateNextPrayerWidgets(context)
        updateCompassWidgets(context, liveAzimuthDeg)
        updateMiniCompassWidgets(context, liveAzimuthDeg)
    }

    suspend fun updateNextPrayerWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, NextPrayerWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val db = AppDatabase.getInstance(context)
        val store = SettingsDataStore(context)
        val repository = PrayerRepository(context, db.customScheduleDao(), store)
        val settings = repository.settingsFlow.first()

        val tz = TimeZone.getTimeZone(settings.timeZoneId)
        val nowCal = Calendar.getInstance(tz)
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH) + 1
        val curDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val nowSecOfDay = nowCal.get(Calendar.HOUR_OF_DAY) * 3600L +
            nowCal.get(Calendar.MINUTE) * 60L +
            nowCal.get(Calendar.SECOND)

        val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val todayTimes = repository.getResolvedDay(curYear, curMonth, curDay)
        val tomorrowTimes = repository.getResolvedDay(
            tomorrowCal.get(Calendar.YEAR),
            tomorrowCal.get(Calendar.MONTH) + 1,
            tomorrowCal.get(Calendar.DAY_OF_MONTH)
        )

        val nextInfo = resolveNextPrayer(nowSecOfDay, todayTimes, tomorrowTimes)
        val chronometerBase = SystemClock.elapsedRealtime() + nextInfo.remainingSeconds * 1000L

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, "today")
        }
        val openPending = PendingIntent.getActivity(
            context,
            7101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val refreshIntent = Intent(context, NextPrayerWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_NEXT_PRAYER
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            7102,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val density = context.resources.displayMetrics.density

        ids.forEach { widgetId ->
            val options = manager.getAppWidgetOptions(widgetId)
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 220)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 64)
            val spec = computeMainWidgetLayout(
                minWidthDp = minW,
                minHeightDp = minH,
                scalePercent = settings.widgetScalePercent,
                showStripPref = settings.widgetShowPrayerStrip
            )

            val views = RemoteViews(context.packageName, R.layout.widget_next_prayer)
            views.setOnClickPendingIntent(R.id.widget_next_prayer_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

            val padPx = (spec.paddingDp * density).roundToInt()
            views.setViewPadding(R.id.widget_next_prayer_root, padPx, padPx, padPx, padPx)

            views.setViewVisibility(
                R.id.widget_header_row,
                if (spec.showHeaderRow) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                R.id.widget_source_badge,
                if (spec.showSourceBadge) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                R.id.widget_next_caption,
                if (spec.showNextCaption) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                R.id.widget_bottom_strip,
                if (spec.showBottomStrip) View.VISIBLE else View.GONE
            )

            views.setTextViewTextSize(R.id.widget_brand_text, TypedValue.COMPLEX_UNIT_SP, spec.brandSp)
            views.setTextViewTextSize(R.id.widget_location_text, TypedValue.COMPLEX_UNIT_SP, spec.locationSp)
            views.setTextViewTextSize(R.id.widget_next_caption, TypedValue.COMPLEX_UNIT_SP, spec.captionSp)
            views.setTextViewTextSize(R.id.widget_next_name, TypedValue.COMPLEX_UNIT_SP, spec.nameSp)
            views.setTextViewTextSize(R.id.widget_next_time, TypedValue.COMPLEX_UNIT_SP, spec.timeSp)
            views.setTextViewTextSize(R.id.widget_countdown_chronometer, TypedValue.COMPLEX_UNIT_SP, spec.chronoSp)

            listOf(
                R.id.widget_lbl_fajr,
                R.id.widget_lbl_sunrise,
                R.id.widget_lbl_dhuhr,
                R.id.widget_lbl_asr,
                R.id.widget_lbl_maghrib,
                R.id.widget_lbl_isha
            ).forEach { id ->
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, spec.stripLabelSp)
            }
            listOf(
                R.id.widget_time_fajr,
                R.id.widget_time_sunrise,
                R.id.widget_time_dhuhr,
                R.id.widget_time_asr,
                R.id.widget_time_maghrib,
                R.id.widget_time_isha
            ).forEach { id ->
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, spec.stripTimeSp)
            }

            views.setTextViewText(R.id.widget_location_text, settings.locationName)
            views.setTextViewText(
                R.id.widget_source_badge,
                if (todayTimes.source == ScheduleSource.CUSTOM_MONTHLY) "Своё" else "Расчёт"
            )
            views.setTextViewText(
                R.id.widget_next_caption,
                if (nextInfo.isTomorrow) "Следующая завтра" else "Следующая молитва"
            )
            val displayName = if (spec.showNextCaption) {
                "${nextInfo.prayerType.russianName} • ${nextInfo.prayerType.arabicName}"
            } else {
                nextInfo.prayerType.russianName
            }
            views.setTextViewText(R.id.widget_next_name, displayName)
            views.setTextViewText(R.id.widget_next_time, nextInfo.formattedTime)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                views.setChronometerCountDown(R.id.widget_countdown_chronometer, true)
            }
            views.setChronometer(R.id.widget_countdown_chronometer, chronometerBase, "Через %s", true)

            views.setTextViewText(R.id.widget_time_fajr, formatMinutes(todayTimes.fajrMin))
            views.setTextViewText(R.id.widget_time_sunrise, formatMinutes(todayTimes.sunriseMin))
            views.setTextViewText(R.id.widget_time_dhuhr, formatMinutes(todayTimes.dhuhrMin))
            views.setTextViewText(R.id.widget_time_asr, formatMinutes(todayTimes.asrMin))
            views.setTextViewText(R.id.widget_time_maghrib, formatMinutes(todayTimes.maghribMin))
            views.setTextViewText(R.id.widget_time_isha, formatMinutes(todayTimes.ishaMin))

            highlightPrayerRow(views, nextInfo.prayerType, nextInfo.isTomorrow)
            manager.updateAppWidget(widgetId, views)
        }
    }

    suspend fun updateCompassWidgets(context: Context, liveAzimuthDeg: Float? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, QiblaCompassWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val store = SettingsDataStore(context)
        val settings = store.settingsFlow.first()
        val qibla = PrayerCalculator.calculateQibla(settings.latitude, settings.longitude)
        val bearingDeg = qibla.bearingDegrees.toFloat()
        val bitmap = QiblaWidgetRenderer.renderDialBitmap(
            qiblaBearingDeg = bearingDeg,
            phoneAzimuthDeg = liveAzimuthDeg
        )

        val openCompassIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, "compass")
        }
        val openPending = PendingIntent.getActivity(
            context,
            7201,
            openCompassIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val refreshIntent = Intent(context, QiblaCompassWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_COMPASS
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            7202,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cardinal = cardinalDirectionRu(bearingDeg)
        val details = if (liveAzimuthDeg != null) {
            "${bearingDeg.roundToInt()}° $cardinal • Азимут ${liveAzimuthDeg.roundToInt()}°"
        } else {
            "${bearingDeg.roundToInt()}° $cardinal • ${qibla.distanceKm.roundToInt()} км"
        }

        ids.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_qibla_compass)
            views.setOnClickPendingIntent(R.id.widget_compass_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_compass_image, openPending)
            views.setOnClickPendingIntent(R.id.widget_compass_refresh_btn, refreshPending)

            views.setTextViewText(R.id.widget_compass_title, "Кибла • ${settings.locationName}")
            views.setImageViewBitmap(R.id.widget_compass_image, bitmap)
            views.setTextViewText(R.id.widget_compass_details, details)

            manager.updateAppWidget(widgetId, views)
        }
    }

    suspend fun updateMiniCompassWidgets(context: Context, liveAzimuthDeg: Float? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, MiniQiblaArrowWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val store = SettingsDataStore(context)
        val settings = store.settingsFlow.first()
        val qibla = PrayerCalculator.calculateQibla(settings.latitude, settings.longitude)
        val bearingDeg = qibla.bearingDegrees.toFloat()
        val bitmap = QiblaWidgetRenderer.renderMiniArrowBitmap(
            qiblaBearingDeg = bearingDeg,
            phoneAzimuthDeg = liveAzimuthDeg
        )

        val refreshIntent = Intent(context, MiniQiblaArrowWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_MINI_COMPASS
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            7301,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        ids.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_qibla_arrow_mini)
            views.setOnClickPendingIntent(R.id.widget_arrow_mini_root, refreshPending)
            views.setOnClickPendingIntent(R.id.widget_arrow_mini_image, refreshPending)
            views.setImageViewBitmap(R.id.widget_arrow_mini_image, bitmap)
            manager.updateAppWidget(widgetId, views)
        }
    }

    fun requestPinNextPrayerWidget(context: Context): PinWidgetResult {
        return requestPinProvider(context, NextPrayerWidgetProvider::class.java)
    }

    fun requestPinCompassWidget(context: Context): PinWidgetResult {
        return requestPinProvider(context, QiblaCompassWidgetProvider::class.java)
    }

    fun requestPinMiniArrowWidget(context: Context): PinWidgetResult {
        return requestPinProvider(context, MiniQiblaArrowWidgetProvider::class.java)
    }

    private fun requestPinProvider(context: Context, providerClass: Class<*>): PinWidgetResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = AppWidgetManager.getInstance(context)
            if (manager.isRequestPinAppWidgetSupported) {
                val provider = ComponentName(context, providerClass)
                val success = manager.requestPinAppWidget(provider, null, null)
                if (success) return PinWidgetResult.LAUNCHED
            }
        }
        return PinWidgetResult.UNSUPPORTED
    }

    private fun highlightPrayerRow(
        views: RemoteViews,
        nextType: PrayerType,
        isTomorrow: Boolean
    ) {
        val pairs = listOf(
            PrayerType.FAJR to R.id.widget_time_fajr,
            PrayerType.SUNRISE to R.id.widget_time_sunrise,
            PrayerType.DHUHR to R.id.widget_time_dhuhr,
            PrayerType.ASR to R.id.widget_time_asr,
            PrayerType.MAGHRIB to R.id.widget_time_maghrib,
            PrayerType.ISHA to R.id.widget_time_isha
        )
        pairs.forEach { (type, viewId) ->
            val active = !isTomorrow && type == nextType
            views.setTextColor(viewId, if (active) 0xFFD4AF37.toInt() else 0xFFFFFFFF.toInt())
        }
    }

    private data class NextWidgetPrayer(
        val prayerType: PrayerType,
        val formattedTime: String,
        val remainingSeconds: Long,
        val isTomorrow: Boolean
    )

    private fun resolveNextPrayer(
        nowSeconds: Long,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes
    ): NextWidgetPrayer {
        for (type in PrayerType.entries) {
            val targetSec = today.minuteFor(type) * 60L
            if (targetSec > nowSeconds) {
                return NextWidgetPrayer(
                    prayerType = type,
                    formattedTime = formatMinutes(today.minuteFor(type)),
                    remainingSeconds = targetSec - nowSeconds,
                    isTomorrow = false
                )
            }
        }
        val tomorrowFajrSec = tomorrow.fajrMin * 60L + 86400L
        return NextWidgetPrayer(
            prayerType = PrayerType.FAJR,
            formattedTime = formatMinutes(tomorrow.fajrMin),
            remainingSeconds = (tomorrowFajrSec - nowSeconds).coerceAtLeast(1L),
            isTomorrow = true
        )
    }

    private fun cardinalDirectionRu(degrees: Float): String {
        val dirs = arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
        val idx = (((degrees + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
        return dirs[idx]
    }
}
