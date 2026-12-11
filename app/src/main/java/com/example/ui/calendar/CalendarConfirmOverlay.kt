package com.example.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.calendar.PendingCalendarEvent
import com.example.ui.theme.AssistantBlueAccent
import com.example.ui.theme.SurfaceCardDark
import com.example.ui.theme.SurfaceElevatedDark
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.TrueBlack

@Composable
fun CalendarConfirmOverlay(
    pendingEvent: PendingCalendarEvent,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.padding(16.dp),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCardDark.copy(alpha = 0.96f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "이 일정을 캘린더에 등록할까요?",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = pendingEvent.formattedSummary(),
                style = MaterialTheme.typography.bodyLarge,
                color = AssistantBlueAccent,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Text(
                text = "10초 동안 응답이 없으면 자동으로 취소됩니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryDark
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onConfirm,
                    shape = CircleShape,
                    modifier = Modifier.testTag("calendar_confirm_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = TrueBlack
                    )
                ) {
                    Text("등록", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onCancel,
                    shape = CircleShape,
                    modifier = Modifier.testTag("calendar_cancel_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceElevatedDark,
                        contentColor = Color.White
                    )
                ) {
                    Text("취소")
                }
            }
        }
    }
}
