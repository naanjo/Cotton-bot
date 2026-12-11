package com.example.ui.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.weather.WeatherData
import com.example.ui.common.CutoutSafeInfo
import com.example.ui.common.CutoutSoftMaskOverlay
import com.example.ui.theme.GoogleSansFlexFontFamily
import com.example.ui.theme.SurfaceCardDark
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.TrueBlack
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WeatherScreen(
    weatherData: WeatherData?,
    isLoading: Boolean,
    errorMessage: String?,
    cutoutInfo: CutoutSafeInfo,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val dateTimeLabel = remember(nowMillis) {
        SimpleDateFormat("M월 d일 EEEE · a h:mm", Locale.KOREAN).format(Date(nowMillis))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TrueBlack)
    ) {
        if (weatherData != null) {
            WeatherBackgroundEffects(
                condition = weatherData.condition,
                isDay = weatherData.isDay
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(cutoutInfo.safePadding)
                .padding(horizontal = 36.dp, vertical = 22.dp)
        ) {
            val isCompactWidth = maxWidth < 680.dp
            val isCompactHeight = maxHeight < 380.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header: Location & Date/Time aligned top-left away from top-right eye badge
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = weatherData?.locationName ?: "날씨",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = dateTimeLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondaryDark
                    )
                }

                // Center Hero Section
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading && weatherData == null -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                Text(
                                    text = "날씨 정보를 불러오는 중이에요",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextSecondaryDark
                                )
                            }
                        }
                        errorMessage != null && weatherData == null -> {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                        }
                        weatherData != null -> {
                            val iconSize = if (isCompactWidth || isCompactHeight) 92.dp else 118.dp
                            val tempSize = if (isCompactWidth || isCompactHeight) 82.sp else 104.sp

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                WeatherAnimatedIcon(
                                    condition = weatherData.condition,
                                    isDay = weatherData.isDay,
                                    size = iconSize
                                )
                                Spacer(modifier = Modifier.width(if (isCompactWidth) 18.dp else 28.dp))
                                Column(verticalArrangement = Arrangement.Center) {
                                    Text(
                                        text = "${weatherData.temperatureCelsius}°",
                                        style = TextStyle(
                                            fontFamily = GoogleSansFlexFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = tempSize,
                                            letterSpacing = (-2).sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = Color.White
                                    )
                                    Text(
                                        text = weatherData.condition.labelKo,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // Clean borderless bottom metric pills
                if (weatherData != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WeatherMetricPill(label = "체감", value = "${weatherData.apparentCelsius}°")
                        WeatherMetricPill(label = "습도", value = "${weatherData.humidityPercent}%")
                        WeatherMetricPill(label = "바람", value = "${weatherData.windSpeedKmh} km/h")
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        CutoutSoftMaskOverlay(cutoutInfo = cutoutInfo)
    }
}

@Composable
private fun WeatherMetricPill(
    label: String,
    value: String
) {
    Surface(
        shape = CircleShape,
        color = SurfaceCardDark.copy(alpha = 0.90f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryDark
            )
            Text(
                text = value,
                style = TextStyle(
                    fontFamily = GoogleSansFlexFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = Color.White
            )
        }
    }
}
