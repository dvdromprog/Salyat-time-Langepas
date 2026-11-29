package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AdhkarPreferences
import com.example.domain.AsrJuristicMethod
import com.example.domain.CalculationMethod
import com.example.domain.HighLatitudeRule
import com.example.domain.NotificationSettings
import com.example.domain.NotificationSoundMode
import com.example.domain.PrayerOffsets
import com.example.domain.PrayerSettings
import com.example.domain.PrayerType
import com.example.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "mihrab_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LOCATION_NAME = stringPreferencesKey("location_name")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val TIMEZONE_ID = stringPreferencesKey("timezone_id")
        val CALC_METHOD = stringPreferencesKey("calc_method")
        val CUSTOM_FAJR_ANGLE = doublePreferencesKey("custom_fajr_angle")
        val CUSTOM_ISHA_ANGLE = doublePreferencesKey("custom_isha_angle")
        val ASR_METHOD = stringPreferencesKey("asr_method")
        val HIGH_LAT_RULE = stringPreferencesKey("high_lat_rule")
        val OFFSET_FAJR = intPreferencesKey("offset_fajr")
        val OFFSET_SUNRISE = intPreferencesKey("offset_sunrise")
        val OFFSET_DHUHR = intPreferencesKey("offset_dhuhr")
        val OFFSET_ASR = intPreferencesKey("offset_asr")
        val OFFSET_MAGHRIB = intPreferencesKey("offset_maghrib")
        val OFFSET_ISHA = intPreferencesKey("offset_isha")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREFER_CALC_PREVIEW = booleanPreferencesKey("prefer_calc_preview")

        // Notifications
        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val NOTIF_LEAD_MINUTES = intPreferencesKey("notif_lead_minutes")
        val NOTIF_SOUND_MODE = stringPreferencesKey("notif_sound_mode")
        val NOTIF_CUSTOM_SOUND_NAME = stringPreferencesKey("notif_custom_sound_name")
        val NOTIF_CUSTOM_SOUND_PATH = stringPreferencesKey("notif_custom_sound_path")
        val NOTIF_FAJR = booleanPreferencesKey("notif_fajr")
        val NOTIF_SUNRISE = booleanPreferencesKey("notif_sunrise")
        val NOTIF_DHUHR = booleanPreferencesKey("notif_dhuhr")
        val NOTIF_ASR = booleanPreferencesKey("notif_asr")
        val NOTIF_MAGHRIB = booleanPreferencesKey("notif_maghrib")
        val NOTIF_ISHA = booleanPreferencesKey("notif_isha")

        // Adhkar
        val ADHKAR_SHOW_ARABIC = booleanPreferencesKey("adhkar_show_arabic")
        val ADHKAR_SHOW_TRANSLIT = booleanPreferencesKey("adhkar_show_translit")
        val ADHKAR_SHOW_TRANSLATION = booleanPreferencesKey("adhkar_show_translation")
        val ADHKAR_DATE_KEY = stringPreferencesKey("adhkar_date_key")
        val ADHKAR_COUNTS_JSON = stringPreferencesKey("adhkar_counts_json")

        // Widgets
        val WIDGET_SCALE_PERCENT = intPreferencesKey("widget_scale_percent")
        val WIDGET_SHOW_STRIP = booleanPreferencesKey("widget_show_strip")
    }

    val settingsFlow: Flow<PrayerSettings> = context.settingsDataStore.data.map { prefs ->
        PrayerSettings(
            locationName = prefs[Keys.LOCATION_NAME] ?: "Москва",
            latitude = prefs[Keys.LATITUDE] ?: 55.7558,
            longitude = prefs[Keys.LONGITUDE] ?: 37.6173,
            timeZoneId = prefs[Keys.TIMEZONE_ID] ?: "Europe/Moscow",
            calculationMethod = prefs[Keys.CALC_METHOD]?.let { name ->
                CalculationMethod.entries.find { it.name == name }
            } ?: CalculationMethod.DUM_RF,
            customFajrAngle = prefs[Keys.CUSTOM_FAJR_ANGLE] ?: 18.0,
            customIshaAngle = prefs[Keys.CUSTOM_ISHA_ANGLE] ?: 17.0,
            asrMethod = prefs[Keys.ASR_METHOD]?.let { name ->
                AsrJuristicMethod.entries.find { it.name == name }
            } ?: AsrJuristicMethod.HANAFI,
            highLatitudeRule = prefs[Keys.HIGH_LAT_RULE]?.let { name ->
                HighLatitudeRule.entries.find { it.name == name }
            } ?: HighLatitudeRule.ANGLE_BASED,
            offsets = PrayerOffsets(
                fajr = prefs[Keys.OFFSET_FAJR] ?: 0,
                sunrise = prefs[Keys.OFFSET_SUNRISE] ?: 0,
                dhuhr = prefs[Keys.OFFSET_DHUHR] ?: 0,
                asr = prefs[Keys.OFFSET_ASR] ?: 0,
                maghrib = prefs[Keys.OFFSET_MAGHRIB] ?: 0,
                isha = prefs[Keys.OFFSET_ISHA] ?: 0
            ),
            notifications = NotificationSettings(
                enabled = prefs[Keys.NOTIF_ENABLED] ?: false,
                leadMinutes = prefs[Keys.NOTIF_LEAD_MINUTES] ?: 0,
                soundMode = prefs[Keys.NOTIF_SOUND_MODE]?.let { name ->
                    NotificationSoundMode.entries.find { it.name == name }
                } ?: NotificationSoundMode.SYSTEM_DEFAULT,
                customSoundName = prefs[Keys.NOTIF_CUSTOM_SOUND_NAME] ?: "",
                customSoundPath = prefs[Keys.NOTIF_CUSTOM_SOUND_PATH] ?: "",
                fajrEnabled = prefs[Keys.NOTIF_FAJR] ?: true,
                sunriseEnabled = prefs[Keys.NOTIF_SUNRISE] ?: true,
                dhuhrEnabled = prefs[Keys.NOTIF_DHUHR] ?: true,
                asrEnabled = prefs[Keys.NOTIF_ASR] ?: true,
                maghribEnabled = prefs[Keys.NOTIF_MAGHRIB] ?: true,
                ishaEnabled = prefs[Keys.NOTIF_ISHA] ?: true
            ),
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.find { it.name == name }
            } ?: ThemeMode.SYSTEM,
            preferCalculatedPreview = prefs[Keys.PREFER_CALC_PREVIEW] ?: false,
            widgetScalePercent = (prefs[Keys.WIDGET_SCALE_PERCENT] ?: 85).coerceIn(70, 135),
            widgetShowPrayerStrip = prefs[Keys.WIDGET_SHOW_STRIP] ?: true
        )
    }

    val adhkarPreferencesFlow: Flow<AdhkarPreferences> = context.settingsDataStore.data.map { prefs ->
        val rawJson = prefs[Keys.ADHKAR_COUNTS_JSON] ?: "{}"
        val counts = mutableMapOf<String, Int>()
        runCatching {
            val obj = JSONObject(rawJson)
            val iter = obj.keys()
            while (iter.hasNext()) {
                val k = iter.next()
                counts[k] = obj.optInt(k, 0)
            }
        }
        AdhkarPreferences(
            showArabic = prefs[Keys.ADHKAR_SHOW_ARABIC] ?: true,
            showTransliteration = prefs[Keys.ADHKAR_SHOW_TRANSLIT] ?: true,
            showTranslation = prefs[Keys.ADHKAR_SHOW_TRANSLATION] ?: true,
            dateKey = prefs[Keys.ADHKAR_DATE_KEY] ?: "",
            counts = counts
        )
    }

    suspend fun updateLocation(name: String, lat: Double, lon: Double, timeZoneId: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LOCATION_NAME] = name
            prefs[Keys.LATITUDE] = lat
            prefs[Keys.LONGITUDE] = lon
            prefs[Keys.TIMEZONE_ID] = timeZoneId
        }
    }

    suspend fun updateCalculationMethod(method: CalculationMethod) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CALC_METHOD] = method.name
        }
    }

    suspend fun updateCustomAngles(fajrAngle: Double, ishaAngle: Double) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_FAJR_ANGLE] = fajrAngle.coerceIn(10.0, 24.0)
            prefs[Keys.CUSTOM_ISHA_ANGLE] = ishaAngle.coerceIn(10.0, 24.0)
            prefs[Keys.CALC_METHOD] = CalculationMethod.CUSTOM.name
        }
    }

    suspend fun updateAsrMethod(method: AsrJuristicMethod) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ASR_METHOD] = method.name
        }
    }

    suspend fun updateHighLatitudeRule(rule: HighLatitudeRule) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HIGH_LAT_RULE] = rule.name
        }
    }

    suspend fun updateOffset(type: PrayerType, minutes: Int) {
        val clamped = minutes.coerceIn(-60, 60)
        context.settingsDataStore.edit { prefs ->
            when (type) {
                PrayerType.FAJR -> prefs[Keys.OFFSET_FAJR] = clamped
                PrayerType.SUNRISE -> prefs[Keys.OFFSET_SUNRISE] = clamped
                PrayerType.DHUHR -> prefs[Keys.OFFSET_DHUHR] = clamped
                PrayerType.ASR -> prefs[Keys.OFFSET_ASR] = clamped
                PrayerType.MAGHRIB -> prefs[Keys.OFFSET_MAGHRIB] = clamped
                PrayerType.ISHA -> prefs[Keys.OFFSET_ISHA] = clamped
            }
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIF_ENABLED] = enabled
        }
    }

    suspend fun setNotificationLeadMinutes(minutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIF_LEAD_MINUTES] = minutes.coerceIn(0, 30)
        }
    }

    suspend fun setNotificationSoundMode(mode: NotificationSoundMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIF_SOUND_MODE] = mode.name
        }
    }

    suspend fun setCustomNotificationSound(name: String, path: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIF_CUSTOM_SOUND_NAME] = name
            prefs[Keys.NOTIF_CUSTOM_SOUND_PATH] = path
            prefs[Keys.NOTIF_SOUND_MODE] = NotificationSoundMode.CUSTOM_FILE.name
        }
    }

    suspend fun setPrayerNotificationEnabled(type: PrayerType, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            when (type) {
                PrayerType.FAJR -> prefs[Keys.NOTIF_FAJR] = enabled
                PrayerType.SUNRISE -> prefs[Keys.NOTIF_SUNRISE] = enabled
                PrayerType.DHUHR -> prefs[Keys.NOTIF_DHUHR] = enabled
                PrayerType.ASR -> prefs[Keys.NOTIF_ASR] = enabled
                PrayerType.MAGHRIB -> prefs[Keys.NOTIF_MAGHRIB] = enabled
                PrayerType.ISHA -> prefs[Keys.NOTIF_ISHA] = enabled
            }
        }
    }

    suspend fun updateAdhkarDisplay(showArabic: Boolean, showTranslit: Boolean, showTranslation: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ADHKAR_SHOW_ARABIC] = showArabic
            prefs[Keys.ADHKAR_SHOW_TRANSLIT] = showTranslit
            prefs[Keys.ADHKAR_SHOW_TRANSLATION] = showTranslation
        }
    }

    suspend fun updateAdhkarCounts(dateKey: String, counts: Map<String, Int>) {
        val obj = JSONObject()
        counts.forEach { (k, v) -> obj.put(k, v) }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ADHKAR_DATE_KEY] = dateKey
            prefs[Keys.ADHKAR_COUNTS_JSON] = obj.toString()
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setPreferCalculatedPreview(preferCalc: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PREFER_CALC_PREVIEW] = preferCalc
        }
    }

    suspend fun setWidgetScalePercent(percent: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WIDGET_SCALE_PERCENT] = percent.coerceIn(70, 135)
        }
    }

    suspend fun setWidgetShowPrayerStrip(show: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WIDGET_SHOW_STRIP] = show
        }
    }
}
