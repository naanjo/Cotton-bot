package com.example.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class WeatherCondition(val labelKo: String) {
    CLEAR("맑음"),
    CLOUDY("구름"),
    FOG("안개"),
    RAIN("비"),
    SNOW("눈"),
    THUNDERSTORM("천둥번개")
}

data class WeatherData(
    val locationName: String,
    val temperatureCelsius: Int,
    val apparentCelsius: Int,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val condition: WeatherCondition,
    val isDay: Boolean
)

data class CityOption(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val subtitle: String = ""
)

class WeatherRepository(private val context: Context) {

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val weatherApi: WeatherApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(WeatherApiService::class.java)
    }

    private val geocodingApi: GeocodingApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://geocoding-api.open-meteo.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeocodingApiService::class.java)
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun searchCities(query: String): List<CityOption> {
        if (query.isBlank()) return presetKoreanCities
        return try {
            val res = geocodingApi.searchCity(query.trim())
            res.results.orEmpty().map {
                CityOption(
                    name = it.name,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    subtitle = listOfNotNull(it.admin1, it.country).joinToString(" · ")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchWeather(
        useAutoLocation: Boolean,
        manualCityName: String,
        manualLat: Double,
        manualLon: Double,
        requestedCity: String? = null
    ): Result<WeatherData> {
        return try {
            val targetLat: Double
            val targetLon: Double
            val resolvedName: String

            if (!requestedCity.isNullOrBlank()) {
                val trimmed = requestedCity.trim()
                val preset = presetKoreanCities.firstOrNull {
                    it.name.equals(trimmed, ignoreCase = true) || trimmed.contains(it.name)
                }
                val found = preset ?: searchCities(trimmed).firstOrNull()
                if (found != null) {
                    targetLat = found.latitude
                    targetLon = found.longitude
                    resolvedName = found.name
                } else {
                    targetLat = manualLat
                    targetLon = manualLon
                    resolvedName = manualCityName
                }
            } else if (useAutoLocation && hasLocationPermission()) {
                val loc = getCoarseLocation()
                if (loc != null) {
                    targetLat = loc.latitude
                    targetLon = loc.longitude
                    resolvedName = "현재 위치"
                } else {
                    targetLat = manualLat
                    targetLon = manualLon
                    resolvedName = manualCityName
                }
            } else {
                targetLat = manualLat
                targetLon = manualLon
                resolvedName = manualCityName
            }

            val dto = weatherApi.getCurrentWeather(targetLat, targetLon).current
                ?: return Result.failure(IllegalStateException("날씨 데이터를 받아오지 못했습니다."))

            Result.success(
                WeatherData(
                    locationName = resolvedName,
                    temperatureCelsius = dto.temperature2m.roundToInt(),
                    apparentCelsius = dto.apparentTemperature.roundToInt(),
                    humidityPercent = dto.humidity,
                    windSpeedKmh = dto.windSpeed,
                    condition = mapWmoCode(dto.weatherCode),
                    isDay = dto.isDay == 1
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getCoarseLocation(): Location? {
        if (!hasLocationPermission()) return null
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val fusedLoc = withTimeoutOrNull(4000L) {
            suspendCancellableCoroutine { cont ->
                fused.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
                cont.invokeOnCancellation { cts.cancel() }
            }
        }
        if (fusedLoc != null) return fusedLoc

        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        } catch (_: Exception) {
            null
        }
    }

    private fun mapWmoCode(code: Int): WeatherCondition {
        return when (code) {
            0, 1 -> WeatherCondition.CLEAR
            2, 3 -> WeatherCondition.CLOUDY
            45, 48 -> WeatherCondition.FOG
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> WeatherCondition.RAIN
            71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
            95, 96, 99 -> WeatherCondition.THUNDERSTORM
            else -> WeatherCondition.CLOUDY
        }
    }

    companion object {
        val presetKoreanCities = listOf(
            CityOption("서울", 37.5665, 126.9780, "대한민국"),
            CityOption("부산", 35.1796, 129.0756, "대한민국"),
            CityOption("인천", 37.4563, 126.7052, "대한민국"),
            CityOption("대구", 35.8714, 128.6014, "대한민국"),
            CityOption("대전", 36.3504, 127.3845, "대한민국"),
            CityOption("광주", 35.1595, 126.8526, "대한민국"),
            CityOption("제주", 33.4996, 126.5312, "대한민국")
        )
    }
}
