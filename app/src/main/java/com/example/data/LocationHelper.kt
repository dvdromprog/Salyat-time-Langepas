package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone

data class DetectedLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String
)

object LocationHelper {

    @SuppressLint("MissingPermission")
    suspend fun detectCoarseLocation(context: Context): Result<DetectedLocation> = withContext(Dispatchers.IO) {
        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@withContext Result.failure(IllegalStateException("Сервис геолокации недоступен"))

            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )

            var bestLocation: Location? = null
            for (provider in providers) {
                if (runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false)) {
                    val loc = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                    if (loc != null && (bestLocation == null || loc.accuracy < bestLocation.accuracy)) {
                        bestLocation = loc
                    }
                }
            }

            if (bestLocation == null) {
                return@withContext Result.failure(
                    IllegalStateException("Координаты пока не определены системой. Выберите город из списка или введите координаты вручную.")
                )
            }

            val lat = bestLocation.latitude
            val lon = bestLocation.longitude
            val cityName = resolveCityName(context, lat, lon)
                ?: String.format(Locale.US, "%.2f°, %.2f°", lat, lon)
            val tzId = TimeZone.getDefault().id

            Result.success(
                DetectedLocation(
                    name = cityName,
                    latitude = lat,
                    longitude = lon,
                    timeZoneId = tzId
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveCityName(context: Context, lat: Double, lon: Double): String? {
        return try {
            if (!Geocoder.isPresent()) return null
            val geocoder = Geocoder(context, Locale("ru"))
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull()
            addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
        } catch (_: Exception) {
            null
        }
    }
}
