package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.util.Log
import com.example.model.PeriodSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

private const val TAG = "SolarScheduleService"
private const val GPS_TIMEOUT_MS = 18_000L

data class SolarTimesResult(
    val schedule: PeriodSchedule,
    val summaryRu: String,
    val latitude: Double,
    val longitude: Double,
)

class SolarScheduleService(private val context: Context) {

    /**
     * Reads coordinates strictly from device GPS (`LocationManager.GPS_PROVIDER`),
     * NOT from network/IP location providers.
     */
    @SuppressLint("MissingPermission")
    suspend fun getGpsLocationOnly(): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            Log.w(TAG, "GPS provider is disabled on device.")
            return null
        }

        val lastGps = try {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        } catch (_: SecurityException) {
            null
        }
        // Reuse recent GPS fix (<= 30 min) immediately for speed
        if (lastGps != null && (System.currentTimeMillis() - lastGps.time) < 30 * 60 * 1000L) {
            return lastGps
        }

        // Otherwise request a fresh single GPS fix with timeout
        val freshGps = withTimeoutOrNull(GPS_TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val cancelSignal = CancellationSignal()
                    cont.invokeOnCancellation { cancelSignal.cancel() }
                    try {
                        lm.getCurrentLocation(
                            LocationManager.GPS_PROVIDER,
                            cancelSignal,
                            context.mainExecutor,
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (e: SecurityException) {
                        if (cont.isActive) cont.resume(null)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            lm.removeUpdates(this)
                            if (cont.isActive) cont.resume(location)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    cont.invokeOnCancellation {
                        try {
                            lm.removeUpdates(listener)
                        } catch (_: Exception) {
                        }
                    }
                    try {
                        @Suppress("DEPRECATION")
                        lm.requestSingleUpdate(LocationManager.GPS_PROVIDER, listener, Looper.getMainLooper())
                    } catch (e: SecurityException) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

        return freshGps ?: lastGps
    }

    /**
     * Fetches real sunrise/sunset/twilight times from `api.sunrise-sunset.org` over the internet
     * using the provided GPS coordinates (no API key required).
     */
    suspend fun fetchSolarSchedule(latitude: Double, longitude: Double): Result<SolarTimesResult> {
        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val urlStr = String.format(
                    Locale.US,
                    "https://api.sunrise-sunset.org/json?lat=%.6f&lng=%.6f&formatted=0",
                    latitude,
                    longitude,
                )
                connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 12_000
                }
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    return@withContext Result.failure(
                        IllegalStateException("Сервер времени суток ответил кодом $code")
                    )
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (json.optString("status") != "OK") {
                    return@withContext Result.failure(
                        IllegalStateException("Не удалось рассчитать восход и закат")
                    )
                }
                val results = json.getJSONObject("results")
                val dawnMin = parseIsoUtcToLocalMinutes(results.optString("civil_twilight_begin"))
                val sunriseMin = parseIsoUtcToLocalMinutes(results.getString("sunrise"))
                    ?: return@withContext Result.failure(IllegalStateException("Не удалось разобрать время восхода"))
                val sunsetMin = parseIsoUtcToLocalMinutes(results.getString("sunset"))
                    ?: return@withContext Result.failure(IllegalStateException("Не удалось разобрать время заката"))
                val duskMin = parseIsoUtcToLocalMinutes(results.optString("civil_twilight_end"))

                val morningStart = dawnMin ?: (sunriseMin - 30).coerceAtLeast(0)
                val dayStart = (sunriseMin + 90).coerceIn(0, 1439)
                val eveningStart = (sunsetMin - 60).coerceIn(0, 1439)
                val nightStart = duskMin ?: (sunsetMin + 30).coerceIn(0, 1439)

                val schedule = PeriodSchedule(
                    morningStartMin = morningStart,
                    dayStartMin = dayStart,
                    eveningStartMin = eveningStart,
                    nightStartMin = nightStart,
                )

                val summary = "GPS: ${"%.2f".format(Locale.US, latitude)}, ${"%.2f".format(Locale.US, longitude)} • " +
                    "Восход ${PeriodSchedule.formatTime(sunriseMin)}, закат ${PeriodSchedule.formatTime(sunsetMin)}"

                Result.success(
                    SolarTimesResult(
                        schedule = schedule,
                        summaryRu = summary,
                        latitude = latitude,
                        longitude = longitude,
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Solar API fetch failed", e)
                Result.failure(e)
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun parseIsoUtcToLocalMinutes(isoString: String?): Int? {
        if (isoString.isNullOrBlank()) return null
        val cleaned = isoString.replace("+00:00", "Z")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        )
        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = parser.parse(cleaned) ?: continue
                val localCal = Calendar.getInstance(TimeZone.getDefault()).apply {
                    time = date
                }
                return localCal.get(Calendar.HOUR_OF_DAY) * 60 + localCal.get(Calendar.MINUTE)
            } catch (_: Exception) {
            }
        }
        return null
    }
}
