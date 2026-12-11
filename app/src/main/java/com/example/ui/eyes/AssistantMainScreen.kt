package com.example.ui.eyes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.state.AssistantUiState
import com.example.state.FullscreenInteractionMode
import com.example.state.SampleDialogueItem
import com.example.timer.MiniTimerBadgeIcon
import com.example.timer.TimerFinishedControls
import com.example.timer.TimerPhase
import com.example.timer.TimerSplitPane
import com.example.ui.calendar.CalendarConfirmOverlay
import com.example.ui.clock.ClockScreen
import com.example.ui.common.CutoutSafeInfo
import com.example.ui.common.rememberBurnInProtection
import com.example.ui.theme.SurfaceCardDark
import com.example.ui.theme.SurfaceElevatedDark
import com.example.ui.theme.TrueBlack
import com.example.ui.weather.WeatherScreen

private enum class StageLayoutMode {
    NORMAL,
    TIMER_SPLIT,
    TIMER_FINISHED,
    CLOCK,
    WEATHER
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantMainScreen(
    uiState: AssistantUiState,
    cutoutInfo: CutoutSafeInfo,
    isSampleTestMode: Boolean,
    sampleDialogues: List<SampleDialogueItem>,
    shouldPlayBlueGlow: (Int) -> Boolean,
    onTriggerSample: (SampleDialogueItem) -> Unit,
    onTapStage: () -> Unit,
    onConfirmTimerReplace: () -> Unit,
    onCancelTimerReplace: () -> Unit,
    onDismissFinishedTimer: () -> Unit,
    onRestartFinishedTimer: () -> Unit,
    onConfirmCalendar: () -> Unit,
    onCancelCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIdle = uiState.eyeMachineState == EyeMachineState.IDLE
    val burnIn = rememberBurnInProtection(
        isIdle = isIdle,
        lastInteractionTimestamp = uiState.lastInteractionMillis
    )
    var showSampleMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TrueBlack)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (showSampleMenu) showSampleMenu = false
                    onTapStage()
                }
            )
            .testTag("assistant_main_stage")
    ) {
        val stageMode = when {
            uiState.fullscreenMode == FullscreenInteractionMode.CLOCK -> StageLayoutMode.CLOCK
            uiState.fullscreenMode == FullscreenInteractionMode.WEATHER -> StageLayoutMode.WEATHER
            uiState.timerState.phase == TimerPhase.FINISHED -> StageLayoutMode.TIMER_FINISHED
            uiState.isTimerSplitActive -> StageLayoutMode.TIMER_SPLIT
            else -> StageLayoutMode.NORMAL
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = burnIn.offsetX, y = burnIn.offsetY)
                .alpha(burnIn.contentAlpha)
        ) {
            // Smooth Crossfade across all stage modes (Normal, Timer Split, Timer Finished, Clock, Weather)
            Crossfade(
                targetState = stageMode,
                animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
                label = "stageLayoutCrossfade"
            ) { mode ->
                when (mode) {
                    StageLayoutMode.CLOCK,
                    StageLayoutMode.WEATHER -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (mode == StageLayoutMode.CLOCK) {
                                ClockScreen(cutoutInfo = cutoutInfo)
                            } else {
                                WeatherScreen(
                                    weatherData = uiState.weatherData,
                                    isLoading = uiState.weatherLoading,
                                    errorMessage = uiState.weatherError,
                                    cutoutInfo = cutoutInfo
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(cutoutInfo.safePadding)
                                    .padding(top = 16.dp, end = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (uiState.showMiniTimerBadge) {
                                    MiniTimerBadgeIcon(
                                        progress = uiState.timerState.progress,
                                        size = 38.dp
                                    )
                                }
                                TopRightEyeBadge(
                                    emotion = uiState.emotion,
                                    emotionIntensity = uiState.emotionIntensity,
                                    secondaryEmotion = uiState.secondaryEmotion,
                                    secondaryEmotionWeight = uiState.secondaryEmotionWeight,
                                    expressionIntensityScale = uiState.settings.expressionIntensity.scale,
                                    eyeStyle = uiState.settings.eyeStyle,
                                    eyeColor = uiState.settings.eyeColorPreset.color,
                                    showFollowUpMark = uiState.eyeMachineState == EyeMachineState.FOLLOW_UP,
                                    badgeSize = 60.dp
                                )
                            }
                        }
                    }

                    // Timer Split Mode (Left = Timer, Right = Eyes / Answers / Calendar)
                    StageLayoutMode.TIMER_SPLIT -> {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(cutoutInfo.safePadding)
                        ) {
                            TimerSplitPane(
                                timerState = uiState.timerState,
                                onConfirmReplace = onConfirmTimerReplace,
                                onCancelReplace = onCancelTimerReplace,
                                modifier = Modifier
                                    .weight(0.48f)
                                    .fillMaxHeight()
                            )

                            RightAssistantStage(
                                uiState = uiState,
                                onConfirmCalendar = onConfirmCalendar,
                                onCancelCalendar = onCancelCalendar,
                                modifier = Modifier
                                    .weight(0.52f)
                                    .fillMaxHeight()
                            )
                        }
                    }

                    // Dedicated smooth Timer Finished stage with calm eyes above and breathing completion badge below
                    StageLayoutMode.TIMER_FINISHED -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(cutoutInfo.safePadding)
                                .padding(bottom = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                EyeCanvas(
                                    emotion = EyeEmotion.NEUTRAL,
                                    machineState = EyeMachineState.TIMER_FINISHED,
                                    eyeStyle = uiState.settings.eyeStyle,
                                    eyeColor = uiState.settings.eyeColorPreset.color,
                                    eyeSizeScale = uiState.settings.eyeSizeScale,
                                    eyeSpacingScale = uiState.settings.eyeSpacingScale
                                )
                            }

                            TimerFinishedControls(
                                label = uiState.timerState.label,
                                onDismiss = onDismissFinishedTimer,
                                onRestart = onRestartFinishedTimer
                            )
                        }
                    }

                    // Standard Fullscreen Assistant Stage
                    StageLayoutMode.NORMAL -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(cutoutInfo.safePadding)
                        ) {
                            RightAssistantStage(
                                uiState = uiState,
                                onConfirmCalendar = onConfirmCalendar,
                                onCancelCalendar = onCancelCalendar,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (uiState.showMiniTimerBadge) {
                                MiniTimerBadgeIcon(
                                    progress = uiState.timerState.progress,
                                    size = 38.dp,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 24.dp, end = 104.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Ambient glow sweeping gently left and right along the bottom edge while thinking (never on Clock/Weather)
        BottomThinkingGlow(
            visible = uiState.eyeMachineState == EyeMachineState.THINKING &&
                uiState.fullscreenMode == FullscreenInteractionMode.NONE
        )

        // Center radial glow when the assistant delivers an answer (consumed once per answer)
        BlueGlowOverlay(
            triggerKey = uiState.blueGlowTriggerKey,
            shouldPlay = shouldPlayBlueGlow
        )

        // Emulation Sample Dialogue launcher (only visible in 20-tap Sample Test Mode)
        if (isSampleTestMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(cutoutInfo.safePadding)
                    .padding(top = 16.dp, start = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { showSampleMenu = !showSampleMenu },
                    shape = CircleShape,
                    color = SurfaceElevatedDark.copy(alpha = 0.9f),
                    modifier = Modifier.testTag("sample_dialogue_toggle_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "샘플 대사 열기",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (showSampleMenu) "샘플 닫기" else "샘플 대사",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showSampleMenu,
                    enter = fadeIn(tween(260, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(200, easing = FastOutSlowInEasing))
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SurfaceCardDark.copy(alpha = 0.94f),
                        modifier = Modifier.widthIn(max = 360.dp)
                    ) {
                        FlowRow(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sampleDialogues.forEach { sample ->
                                Surface(
                                    onClick = {
                                        showSampleMenu = false
                                        onTriggerSample(sample)
                                    },
                                    shape = CircleShape,
                                    color = SurfaceElevatedDark,
                                    modifier = Modifier.testTag("sample_chip_${sample.id}")
                                ) {
                                    Text(
                                        text = sample.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RightAssistantStage(
    uiState: AssistantUiState,
    onConfirmCalendar: () -> Unit,
    onCancelCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSpeakingOrFollowUp =
        uiState.eyeMachineState == EyeMachineState.SPEAKING ||
            uiState.eyeMachineState == EyeMachineState.FOLLOW_UP

    val miniProgress by animateFloatAsState(
        targetValue = if (isSpeakingOrFollowUp) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "eyeShrinkToTopRight"
    )

    BoxWithConstraints(modifier = modifier) {
        val stageMaxWidth = maxWidth
        val targetCircleSize = 64.dp
        val topMargin = 16.dp
        val endMargin = 20.dp

        val eyeBoxW = lerp(maxWidth, targetCircleSize, miniProgress)
        val eyeBoxH = lerp(maxHeight, targetCircleSize, miniProgress)
        val eyeOffsetX = lerp(0.dp, (maxWidth - endMargin - targetCircleSize).coerceAtLeast(0.dp), miniProgress)
        val eyeOffsetY = lerp(0.dp, topMargin, miniProgress)

        // Centered white answer text fades in as the eyes shrink into the top-right circle
        AnimatedVisibility(
            visible = isSpeakingOrFollowUp && uiState.responseText.isNotEmpty(),
            enter = fadeIn(tween(durationMillis = 360, delayMillis = 120, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 42.dp, vertical = 32.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val visibleText = uiState.responseText.take(uiState.revealedLength)
                val fontSize = when {
                    uiState.responseText.length > 90 -> 24.sp
                    uiState.responseText.length > 48 -> 30.sp
                    stageMaxWidth < 460.dp -> 28.sp
                    else -> 38.sp
                }
                Text(
                    text = visibleText,
                    color = Color.White,
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.32f,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("assistant_answer_text")
                )
            }
        }

        // Single unified EyeCanvas that smoothly shrinks into the top-right circle
        // During FOLLOW_UP, the ? mark appears cleanly inside the circle (not on the eye pupils or floating beside)
        val showQuestionInCircle = uiState.eyeMachineState == EyeMachineState.FOLLOW_UP && miniProgress > 0.78f
        val cornerRadius = lerp(0.dp, targetCircleSize / 2, miniProgress)
        Box(
            modifier = Modifier
                .offset(x = eyeOffsetX, y = eyeOffsetY)
                .size(width = eyeBoxW, height = eyeBoxH)
                .then(
                    if (miniProgress > 0.15f) {
                        Modifier
                            .clip(RoundedCornerShape(cornerRadius))
                            .background(Color(0xFF1A1A1E).copy(alpha = miniProgress))
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = showQuestionInCircle,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                label = "topRightCircleQuestionCrossfade"
            ) { showQuestion ->
                if (showQuestion) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "?",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("followup_question_circle_text")
                        )
                    }
                } else {
                    EyeCanvas(
                        emotion = uiState.emotion,
                        emotionIntensity = uiState.emotionIntensity,
                        secondaryEmotion = uiState.secondaryEmotion,
                        secondaryEmotionWeight = uiState.secondaryEmotionWeight,
                        expressionIntensityScale = uiState.settings.expressionIntensity.scale,
                        idleLivenessMultiplier = uiState.settings.idleLiveness.intervalMultiplier,
                        eyeContactMultiplier = uiState.settings.eyeContactLevel.gazeDurationMultiplier,
                        acknowledgeKey = uiState.acknowledgeTriggerKey,
                        machineState = uiState.eyeMachineState,
                        eyeStyle = uiState.settings.eyeStyle,
                        eyeColor = uiState.settings.eyeColorPreset.color,
                        eyeSizeScale = uiState.settings.eyeSizeScale,
                        eyeSpacingScale = uiState.settings.eyeSpacingScale,
                        miniProgress = miniProgress
                    )
                }
            }
        }

        // Calendar confirmation dialog overlay
        val pendingCal = uiState.pendingCalendarEvent
        if (pendingCal != null) {
            CalendarConfirmOverlay(
                pendingEvent = pendingCal,
                onConfirm = onConfirmCalendar,
                onCancel = onCancelCalendar,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
