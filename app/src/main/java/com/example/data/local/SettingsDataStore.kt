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
import com.example.domain.AsrJuristicMethod
import com.example.domain.CalculationMethod
import com.example.domain.HighLatitudeRule
import com.example.domain.PrayerOffsets
import com.example.domain.PrayerSettings
import com.example.domain.PrayerType
import com.example.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.find { it.name == name }
            } ?: ThemeMode.SYSTEM,
            preferCalculatedPreview = prefs[Keys.PREFER_CALC_PREVIEW] ?: false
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
}
