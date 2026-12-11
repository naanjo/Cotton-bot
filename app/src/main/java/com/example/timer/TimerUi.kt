package com.example.timer

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AssistantBlueAccent
import com.example.ui.theme.GoogleSansFlexFontFamily
import com.example.ui.theme.SurfaceCardDark
import com.example.ui.theme.SurfaceElevatedDark
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.TrueBlack

@Composable
fun TimerSplitPane(
    timerState: TimerUiState,
    onConfirmReplace: () -> Unit,
    onCancelReplace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = timerState.progress,
        animationSpec = tween(durationMillis = 950, easing = LinearEasing),
        label = "timerRingProgress"
    )

    val ringColor = AssistantBlueAccent
    val trackColor = Color.White.copy(alpha = 0.12f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TrueBlack)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(210.dp)) {
                val strokeWidth = 14.dp.toPx()
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!timerState.label.isNullOrBlank()) {
                    Text(
                        text = timerState.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextSecondaryDark
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = formatDurationClock(timerState.remainingSeconds),
                    style = TextStyle(
                        fontFamily = GoogleSansFlexFontFamily,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White
                )
            }
        }

        val proposal = timerState.pendingProposal
        if (proposal != null) {
            Surface(
                modifier = Modifier.padding(12.dp),
                shape = RoundedCornerShape(22.dp),
                color = SurfaceCardDark.copy(alpha = 0.96f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "새로운 타이머를 시작할까요?",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = buildString {
                            if (!proposal.label.isNullOrBlank()) append("${proposal.label} · ")
                            append(formatDurationKorean(proposal.durationSeconds))
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = ringColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "현재 타이머(${formatDurationClock(timerState.remainingSeconds)})는 계속 동작 중",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryDark
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onConfirmReplace,
                            shape = CircleShape,
                            modifier = Modifier.testTag("timer_replace_start_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = TrueBlack
                            )
                        ) {
                            Text("시작", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onCancelReplace,
                            shape = CircleShape,
                            modifier = Modifier.testTag("timer_replace_cancel_button"),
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
    }
}

@Composable
fun MiniTimerBadgeIcon(
    progress: Float,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val ringColor = AssistantBlueAccent
    val trackColor = Color.White.copy(alpha = 0.2f)

    Canvas(modifier = modifier.size(size)) {
        val stroke = 4.dp.toPx()
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke)
        )
        drawArc(
            color = ringColor,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun TimerFinishedControls(
    label: String?,
    onDismiss: () -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "timerFinishedPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "timerFinishedGlowPulse"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = AssistantBlueAccent.copy(alpha = 0.14f + pulse * 0.12f)
        ) {
            Text(
                text = "00:00",
                style = TextStyle(
                    fontFamily = GoogleSansFlexFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = AssistantBlueAccent.copy(alpha = 0.85f + pulse * 0.15f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }

        Text(
            text = "${label?.takeIf { it.isNotBlank() } ?: "타이머"}가 종료되었어요",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .height(50.dp)
                    .width(124.dp)
                    .testTag("timer_finished_stop_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = TrueBlack
                )
            ) {
                Text("종료", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onRestart,
                shape = CircleShape,
                modifier = Modifier
                    .height(50.dp)
                    .width(136.dp)
                    .testTag("timer_finished_restart_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceElevatedDark,
                    contentColor = Color.White
                )
            ) {
                Text("다시 시작", fontWeight = FontWeight.Bold)
            }
        }
    }
}
