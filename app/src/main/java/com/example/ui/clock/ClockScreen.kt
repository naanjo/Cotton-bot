package com.example.ui.clock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.common.CutoutSafeInfo
import com.example.ui.theme.GoogleSansFlexFontFamily
import com.example.ui.theme.TrueBlack
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ClockScreen(
    cutoutInfo: CutoutSafeInfo,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(500L)
        }
    }

    val timeStr = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val secStr = remember(nowMillis) {
        SimpleDateFormat("ss", Locale.getDefault()).format(Date(nowMillis))
    }
    val amPmStr = remember(nowMillis) {
        SimpleDateFormat("a", Locale.KOREAN).format(Date(nowMillis))
    }
    val dateStr = remember(nowMillis) {
        SimpleDateFormat("yyyy년 M월 d일 EEEE", Locale.KOREAN).format(Date(nowMillis))
    }

    val mainColor = Color.White
    val subColor = Color.White.copy(alpha = 0.78f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TrueBlack)
            .padding(cutoutInfo.safePadding)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = dateStr,
                style = MaterialTheme.typography.headlineMedium,
                color = subColor
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = amPmStr,
                    fontFamily = GoogleSansFlexFontFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Medium,
                    color = subColor,
                    modifier = Modifier.padding(bottom = 18.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = timeStr,
                    style = TextStyle(
                        fontFamily = GoogleSansFlexFontFamily,
                        fontSize = 118.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-2).sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = mainColor
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = secStr,
                    style = TextStyle(
                        fontFamily = GoogleSansFlexFontFamily,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = subColor,
                    modifier = Modifier.padding(bottom = 18.dp)
                )
            }
        }
    }
}
