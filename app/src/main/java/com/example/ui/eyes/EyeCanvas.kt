package com.example.ui.eyes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.data.settings.EyeStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

private enum class IdleBehavior {
    YAWN,
    LOOK_AROUND_PAUSE,
    ONE_EYE_WINK,
    DOUBLE_TAKE
}

@Composable
fun EyeCanvas(
    emotion: EyeEmotion,
    machineState: EyeMachineState,
    eyeStyle: EyeStyle,
    eyeColor: Color,
    eyeSizeScale: Float,
    eyeSpacingScale: Float,
    modifier: Modifier = Modifier,
    emotionIntensity: Float = 1f,
    secondaryEmotion: EyeEmotion? = null,
    secondaryEmotionWeight: Float = 0f,
    expressionIntensityScale: Float = 0.82f,
    idleLivenessMultiplier: Float = 1.0f,
    eyeContactMultiplier: Float = 1.0f,
    acknowledgeKey: Int = 0,
    miniProgress: Float = 0f,
    isMiniBadge: Boolean = false
) {
    val effectiveMini = if (isMiniBadge) 1f else miniProgress.coerceIn(0f, 1f)
    val isSleeping = machineState == EyeMachineState.SLEEPING

    val resolvedSecondary = when {
        secondaryEmotion != null && secondaryEmotionWeight > 0.01f -> secondaryEmotion
        machineState == EyeMachineState.THINKING && emotion == EyeEmotion.NEUTRAL -> EyeEmotion.THINKING
        else -> null
    }
    val resolvedSecondaryWeight = when {
        secondaryEmotion != null && secondaryEmotionWeight > 0.01f -> secondaryEmotionWeight
        machineState == EyeMachineState.THINKING && emotion == EyeEmotion.NEUTRAL -> 0.85f
        else -> 0f
    }

    val baseTargetPose = remember(
        emotion, emotionIntensity, resolvedSecondary, resolvedSecondaryWeight, expressionIntensityScale, isSleeping
    ) {
        if (isSleeping) {
            val sleepy = resolveEyePose(EyeEmotion.SLEEPY, intensity = 0.85f, expressionScale = 1f)
            sleepy.copy(
                left = sleepy.left.copy(openness = 0.04f, lowerLidLift = 0.05f),
                right = sleepy.right.copy(openness = 0.04f, lowerLidLift = 0.05f),
                springStiffness = 38f,
                springDamping = 0.96f
            )
        } else {
            resolveEyePose(
                primary = emotion,
                intensity = emotionIntensity,
                secondary = resolvedSecondary,
                secondaryWeight = resolvedSecondaryWeight,
                expressionScale = expressionIntensityScale
            )
        }
    }

    val leftAnimated = rememberAnimatedSingleEye(
        target = baseTargetPose.left,
        stiffness = baseTargetPose.springStiffness,
        damping = baseTargetPose.springDamping,
        label = "leftEye"
    )
    val rightAnimated = rememberAnimatedSingleEye(
        target = baseTargetPose.right,
        stiffness = baseTargetPose.springStiffness,
        damping = baseTargetPose.springDamping,
        label = "rightEye"
    )

    val headTiltDeg by animateFloatAsState(
        targetValue = baseTargetPose.headTiltDeg * (1f - effectiveMini),
        animationSpec = spring(dampingRatio = baseTargetPose.springDamping, stiffness = baseTargetPose.springStiffness),
        label = "headTilt"
    )
    val bounceAmplitude by animateFloatAsState(
        targetValue = baseTargetPose.bounceAmplitude * (1f - effectiveMini * 0.65f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 115f),
        label = "bounceAmp"
    )

    // Smooth anticipation impulse (>= 150ms easing so transitions never feel twitchy or reset)
    val anticipationScale = remember { Animatable(1f) }
    val anticipationY = remember { Animatable(0f) }
    var previousEmotion by remember { mutableStateOf(emotion) }

    LaunchedEffect(emotion, isMiniBadge, isSleeping) {
        if (isMiniBadge || isSleeping || emotion == previousEmotion) {
            previousEmotion = emotion
            return@LaunchedEffect
        }
        val energetic = emotion in setOf(
            EyeEmotion.SURPRISED, EyeEmotion.EXCITED, EyeEmotion.LAUGHING, EyeEmotion.CURIOUS, EyeEmotion.WINK
        )
        val drooping = emotion in setOf(
            EyeEmotion.SAD, EyeEmotion.WORRIED, EyeEmotion.SLEEPY, EyeEmotion.BORED
        )
        previousEmotion = emotion
        if (energetic) {
            launch { anticipationScale.animateTo(0.93f, tween(150, easing = FastOutLinearInEasing)) }
            anticipationY.animateTo(0.045f, tween(150, easing = FastOutLinearInEasing))
            launch { anticipationScale.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = 220f)) }
            anticipationY.animateTo(0f, spring(dampingRatio = 0.64f, stiffness = 220f))
        } else if (drooping) {
            launch { anticipationScale.animateTo(1.035f, tween(155, easing = FastOutLinearInEasing)) }
            anticipationY.animateTo(-0.025f, tween(155, easing = FastOutLinearInEasing))
            launch { anticipationScale.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 105f)) }
            anticipationY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 105f))
        }
    }

    // Immediate <=180ms acknowledgment micro-reaction when user finishes speaking/tapping
    val ackPulseScale = remember { Animatable(1f) }
    val ackNodY = remember { Animatable(0f) }
    LaunchedEffect(acknowledgeKey) {
        if (acknowledgeKey > 0 && !isMiniBadge) {
            launch { ackPulseScale.animateTo(1.055f, tween(150, easing = FastOutSlowInEasing)) }
            ackNodY.animateTo(0.036f, tween(150, easing = FastOutSlowInEasing))
            launch { ackPulseScale.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 160f)) }
            ackNodY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 160f))
        }
    }

    // Independent blinking animatables for natural blink + single-eye wink + yawn + blink-on-gaze-shift
    val leftBlink = remember { Animatable(1f) }
    val rightBlink = remember { Animatable(1f) }
    val yawnStretchX = remember { Animatable(1f) }
    val yawnStretchY = remember { Animatable(1f) }
    val doubleTakeZoom = remember { Animatable(1f) }

    var gazeTargetX by remember { mutableFloatStateOf(0f) }
    var gazeTargetY by remember { mutableFloatStateOf(0f) }
    var lastIdleBehavior by remember { mutableStateOf<IdleBehavior?>(null) }
    var isIdleBehaviorRunning by remember { mutableStateOf(false) }

    // Subtle micro-saccades (tiny living twitches, paused while sleeping)
    var saccadeX by remember { mutableFloatStateOf(0f) }
    var saccadeY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isMiniBadge, isSleeping) {
        if (isMiniBadge || isSleeping) {
            saccadeX = 0f
            saccadeY = 0f
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(700L, 1500L))
            saccadeX = (Random.nextFloat() * 2f - 1f) * 0.032f
            saccadeY = (Random.nextFloat() * 2f - 1f) * 0.020f
        }
    }

    // Listening nod (attentive center gaze + gentle occasional downward nod)
    val nodY = remember { Animatable(0f) }
    LaunchedEffect(machineState, isMiniBadge) {
        if (machineState == EyeMachineState.LISTENING && !isMiniBadge) {
            while (true) {
                delay(Random.nextLong(2200L, 3800L))
                nodY.animateTo(0.045f, tween(180, easing = FastOutSlowInEasing))
                nodY.animateTo(0f, spring(dampingRatio = 0.76f, stiffness = 150f))
            }
        } else {
            nodY.animateTo(0f, tween(200))
        }
    }

    // Anti-staring Gaze Controller: limits direct center contact to <=3-4s, blinks softly when breaking gaze
    LaunchedEffect(machineState, emotion, isMiniBadge, eyeContactMultiplier) {
        if (isMiniBadge || isSleeping) {
            gazeTargetX = 0f
            gazeTargetY = 0f
            return@LaunchedEffect
        }
        when (machineState) {
            EyeMachineState.THINKING -> {
                while (true) {
                    gazeTargetX = 0.34f
                    gazeTargetY = -0.25f
                    delay(Random.nextLong(1700L, 2600L))
                    gazeTargetX = -0.22f
                    gazeTargetY = -0.20f
                    delay(Random.nextLong(1500L, 2300L))
                }
            }
            EyeMachineState.LISTENING -> {
                gazeTargetX = 0f
                gazeTargetY = 0f
                while (true) {
                    val holdMs = (3200L * eyeContactMultiplier).roundToLong().coerceIn(2200L, 4800L)
                    delay(holdMs)
                    gazeTargetX = (Random.nextFloat() * 2f - 1f) * 0.14f
                    gazeTargetY = 0.08f
                    delay(900L)
                    gazeTargetX = 0f
                    gazeTargetY = 0f
                }
            }
            EyeMachineState.SPEAKING, EyeMachineState.FOLLOW_UP -> {
                // Direct contact at start of sentence, then break gaze briefly before 3-4s stare limit
                gazeTargetX = 0f
                gazeTargetY = 0f
                while (true) {
                    val contactMs = (Random.nextLong(2200L, 3400L) * eyeContactMultiplier)
                        .roundToLong().coerceIn(1600L, 4200L)
                    delay(contactMs)
                    launch {
                        leftBlink.animateTo(0f, tween(175, easing = FastOutLinearInEasing))
                        leftBlink.animateTo(1f, tween(235, easing = FastOutSlowInEasing))
                    }
                    launch {
                        rightBlink.animateTo(0f, tween(175, easing = FastOutLinearInEasing))
                        rightBlink.animateTo(1f, tween(235, easing = FastOutSlowInEasing))
                    }
                    gazeTargetX = (if (Random.nextBoolean()) 1f else -1f) * (0.18f + Random.nextFloat() * 0.14f)
                    gazeTargetY = 0.10f
                    delay(Random.nextLong(1200L, 2100L))
                    gazeTargetX = 0f
                    gazeTargetY = 0f
                }
            }
            EyeMachineState.IDLE -> {
                // Loose, casual room exploration with brief non-staring center glances
                while (true) {
                    if (!isIdleBehaviorRunning) {
                        val lookAtUserMs = (Random.nextLong(1800L, 3200L) * eyeContactMultiplier)
                            .roundToLong().coerceIn(1200L, 4000L)
                        gazeTargetX = 0f
                        gazeTargetY = 0f
                        delay(lookAtUserMs)

                        // Blink when shifting gaze away
                        launch {
                            leftBlink.animateTo(0f, tween(180, easing = FastOutLinearInEasing))
                            leftBlink.animateTo(1f, tween(250, easing = FastOutSlowInEasing))
                        }
                        launch {
                            rightBlink.animateTo(0f, tween(180, easing = FastOutLinearInEasing))
                            rightBlink.animateTo(1f, tween(250, easing = FastOutSlowInEasing))
                        }
                        val dir = if (Random.nextBoolean()) 1f else -1f
                        gazeTargetX = dir * (0.24f + Random.nextFloat() * 0.22f)
                        gazeTargetY = (Random.nextFloat() * 0.22f - 0.06f)
                        delay(Random.nextLong(2200L, 3900L))
                    } else {
                        delay(500L)
                    }
                }
            }
            else -> {
                gazeTargetX = 0f
                gazeTargetY = 0f
            }
        }
    }

    // Regular calm blinking loop (skipped while sleeping)
    LaunchedEffect(emotion, machineState, isMiniBadge) {
        if (isSleeping) return@LaunchedEffect
        if (emotion == EyeEmotion.SURPRISED) {
            launch { leftBlink.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
            rightBlink.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            delay(1800L)
        }
        while (true) {
            val jitter = 0.85f + Random.nextFloat() * 0.30f // ±15% organic timing variation
            val baseWait = if (emotion == EyeEmotion.SLEEPY || resolvedSecondary == EyeEmotion.SLEEPY) {
                (5200L * jitter).roundToLong()
            } else {
                (4800L * jitter).roundToLong()
            }
            delay(baseWait)

            val closeMs = if (emotion == EyeEmotion.SLEEPY) 320 else 195
            val holdMs = if (emotion == EyeEmotion.SLEEPY) 100L else 60L
            val openMs = if (emotion == EyeEmotion.SLEEPY) 420 else 270

            launch { leftBlink.animateTo(0f, tween(closeMs, easing = FastOutLinearInEasing)) }
            rightBlink.animateTo(0f, tween(closeMs, easing = FastOutLinearInEasing))
            delay(holdMs)
            launch { leftBlink.animateTo(1f, tween(openMs, easing = FastOutSlowInEasing)) }
            rightBlink.animateTo(1f, tween(openMs, easing = FastOutSlowInEasing))
        }
    }

    // Restrained idle liveness behaviors (20-38s interval at NORMAL, never consecutive)
    LaunchedEffect(machineState, emotion, isMiniBadge, idleLivenessMultiplier) {
        if (machineState != EyeMachineState.IDLE || emotion != EyeEmotion.NEUTRAL || isMiniBadge) {
            isIdleBehaviorRunning = false
            yawnStretchX.animateTo(1f, tween(240))
            yawnStretchY.animateTo(1f, tween(240))
            doubleTakeZoom.animateTo(1f, tween(240))
            return@LaunchedEffect
        }
        while (true) {
            val baseDelay = Random.nextLong(20_000L, 36_000L)
            val jitter = 0.85f + Random.nextFloat() * 0.30f
            delay((baseDelay * idleLivenessMultiplier * jitter).roundToLong().coerceAtLeast(10_000L))

            val candidates = IdleBehavior.entries.filter { it != lastIdleBehavior }
            val chosen = candidates.random()
            lastIdleBehavior = chosen
            isIdleBehaviorRunning = true

            when (chosen) {
                IdleBehavior.YAWN -> {
                    launch { yawnStretchX.animateTo(1.09f, tween(520, easing = FastOutSlowInEasing)) }
                    launch { yawnStretchY.animateTo(0.87f, tween(520, easing = FastOutSlowInEasing)) }
                    launch { leftBlink.animateTo(0.06f, tween(540, easing = FastOutSlowInEasing)) }
                    rightBlink.animateTo(0.06f, tween(540, easing = FastOutSlowInEasing))
                    delay(580L)
                    launch { yawnStretchX.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 95f)) }
                    launch { yawnStretchY.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 95f)) }
                    launch { leftBlink.animateTo(1f, tween(680, easing = FastOutSlowInEasing)) }
                    rightBlink.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
                }
                IdleBehavior.LOOK_AROUND_PAUSE -> {
                    val dir = if (Random.nextBoolean()) 1f else -1f
                    gazeTargetX = 0.44f * dir
                    gazeTargetY = -0.05f
                    delay(1250L)
                    gazeTargetX = -0.36f * dir
                    gazeTargetY = 0.06f
                    delay(1400L)
                    gazeTargetX = 0f
                    gazeTargetY = 0f
                }
                IdleBehavior.ONE_EYE_WINK -> {
                    val winkLeft = Random.nextBoolean()
                    val target = if (winkLeft) leftBlink else rightBlink
                    target.animateTo(0.06f, tween(210, easing = FastOutLinearInEasing))
                    delay(170L)
                    target.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 175f))
                }
                IdleBehavior.DOUBLE_TAKE -> {
                    val dir = if (Random.nextBoolean()) 1f else -1f
                    gazeTargetX = 0.34f * dir
                    delay(420L)
                    gazeTargetX = 0f
                    delay(260L)
                    gazeTargetX = 0.42f * dir
                    doubleTakeZoom.animateTo(1.11f, spring(dampingRatio = 0.62f, stiffness = 250f))
                    delay(760L)
                    doubleTakeZoom.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 120f))
                    gazeTargetX = 0f
                }
            }
            isIdleBehaviorRunning = false
        }
    }

    val gazeX by animateFloatAsState(
        targetValue = (gazeTargetX + baseTargetPose.gazeBiasX).coerceIn(-0.62f, 0.62f),
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 60f),
        label = "gazeX"
    )
    val gazeY by animateFloatAsState(
        targetValue = (gazeTargetY + baseTargetPose.gazeBiasY).coerceIn(-0.52f, 0.52f),
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 60f),
        label = "gazeY"
    )
    val microX by animateFloatAsState(
        targetValue = if (isMiniBadge || isSleeping) 0f else saccadeX,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 390f),
        label = "microX"
    )
    val microY by animateFloatAsState(
        targetValue = if (isMiniBadge || isSleeping) 0f else saccadeY,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 390f),
        label = "microY"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "eyeLivingMotion")
    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breathPhase"
    )
    val bouncePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 760, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bouncePhase"
    )

    val breathScale = 1f + sin(breathPhase) * 0.013f * (1f - effectiveMini * 0.7f)
    val breathFloatY = sin(breathPhase * 0.7f) * 0.009f * (1f - effectiveMini)
    val joyBounceY = if (isSleeping) 0f else -abs(sin(bouncePhase)) * bounceAmplitude
    val attentiveScale = if (machineState == EyeMachineState.LISTENING && emotion == EyeEmotion.NEUTRAL) 1.05f else 1f

    Canvas(modifier = modifier.fillMaxSize()) {
        val minDim = min(size.width, size.height)
        val radiusRatio = lerp(0.088f * eyeSizeScale, 0.112f, effectiveMini)
        val baseRadius = minDim * radiusRatio * breathScale *
            anticipationScale.value * ackPulseScale.value * doubleTakeZoom.value * attentiveScale

        // Generous gap between two eyes (1~1.3x diameter separation -> spacingRatio ~2.15f)
        val spacingRatio = lerp(2.15f * eyeSpacingScale, 1.56f, effectiveMini)
        val halfSpacing = baseRadius * spacingRatio

        val maxGazeShiftX = minDim * lerp(0.060f, 0.048f, effectiveMini)
        val maxGazeShiftY = minDim * lerp(0.036f, 0.032f, effectiveMini)

        val globalShiftX = (gazeX + microX) * maxGazeShiftX
        val globalShiftY = (gazeY + microY) * maxGazeShiftY +
            (anticipationY.value + ackNodY.value + nodY.value + breathFloatY + joyBounceY) * minDim * 0.14f

        val stageCenter = Offset(size.width / 2f + globalShiftX, size.height / 2f + globalShiftY)
        val leftCenter = Offset(
            stageCenter.x - halfSpacing + leftAnimated.offsetX * baseRadius,
            stageCenter.y + leftAnimated.offsetY * baseRadius
        )
        val rightCenter = Offset(
            stageCenter.x + halfSpacing + rightAnimated.offsetX * baseRadius,
            stageCenter.y + rightAnimated.offsetY * baseRadius
        )

        val suppressDetailCutout = effectiveMini > 0.65f

        withTransform({
            rotate(degrees = headTiltDeg, pivot = stageCenter)
        }) {
            drawParametricEye(
                center = leftCenter,
                baseRadius = baseRadius,
                params = leftAnimated,
                blinkOpenness = if (isSleeping) 1f else leftBlink.value,
                yawnStretchX = yawnStretchX.value,
                yawnStretchY = yawnStretchY.value,
                style = eyeStyle,
                color = eyeColor,
                suppressDetailCutout = suppressDetailCutout
            )
            drawParametricEye(
                center = rightCenter,
                baseRadius = baseRadius,
                params = rightAnimated,
                blinkOpenness = if (isSleeping) 1f else rightBlink.value,
                yawnStretchX = yawnStretchX.value,
                yawnStretchY = yawnStretchY.value,
                style = eyeStyle,
                color = eyeColor,
                suppressDetailCutout = suppressDetailCutout
            )

            if (leftAnimated.browVisible > 0.03f && !suppressDetailCutout && !isSleeping) {
                drawParametricEyebrow(
                    eyeCenter = leftCenter,
                    radius = baseRadius,
                    params = leftAnimated,
                    color = eyeColor.copy(alpha = leftAnimated.browVisible.coerceIn(0f, 1f))
                )
            }
            if (rightAnimated.browVisible > 0.03f && !suppressDetailCutout && !isSleeping) {
                drawParametricEyebrow(
                    eyeCenter = rightCenter,
                    radius = baseRadius,
                    params = rightAnimated,
                    color = eyeColor.copy(alpha = rightAnimated.browVisible.coerceIn(0f, 1f))
                )
            }
        }
    }
}

@Composable
private fun rememberAnimatedSingleEye(
    target: SingleEyeParams,
    stiffness: Float,
    damping: Float,
    label: String
): SingleEyeParams {
    val spec = spring<Float>(dampingRatio = damping, stiffness = stiffness)
    val openness by animateFloatAsState(target.openness, spec, label = "${label}_open")
    val widthScale by animateFloatAsState(target.widthScale, spec, label = "${label}_w")
    val heightScale by animateFloatAsState(target.heightScale, spec, label = "${label}_h")
    val offsetX by animateFloatAsState(target.offsetX, spec, label = "${label}_ox")
    val offsetY by animateFloatAsState(target.offsetY, spec, label = "${label}_oy")
    val tiltDeg by animateFloatAsState(target.tiltDeg, spec, label = "${label}_tilt")
    val upperLidAngleDeg by animateFloatAsState(target.upperLidAngleDeg, spec, label = "${label}_up")
    val lowerLidLift by animateFloatAsState(target.lowerLidLift, spec, label = "${label}_low")
    val browVisible by animateFloatAsState(target.browVisible, spec, label = "${label}_bv")
    val browAngleDeg by animateFloatAsState(target.browAngleDeg, spec, label = "${label}_ba")
    val browHeightOffset by animateFloatAsState(target.browHeightOffset, spec, label = "${label}_bh")

    return SingleEyeParams(
        openness = openness,
        widthScale = widthScale,
        heightScale = heightScale,
        offsetX = offsetX,
        offsetY = offsetY,
        tiltDeg = tiltDeg,
        upperLidAngleDeg = upperLidAngleDeg,
        lowerLidLift = lowerLidLift,
        browVisible = browVisible,
        browAngleDeg = browAngleDeg,
        browHeightOffset = browHeightOffset
    )
}

private fun DrawScope.drawParametricEye(
    center: Offset,
    baseRadius: Float,
    params: SingleEyeParams,
    blinkOpenness: Float,
    yawnStretchX: Float,
    yawnStretchY: Float,
    style: EyeStyle,
    color: Color,
    suppressDetailCutout: Boolean
) {
    val effectiveOpen = (params.openness * blinkOpenness).coerceIn(0f, 1f)

    // Squash & stretch coupled to closing/widening with strict safety caps
    val closeAmount = (1f - effectiveOpen).coerceIn(0f, 1f)
    val stretchAmount = (params.heightScale - 1f).coerceAtLeast(0f)
    val squashX = ((1f + closeAmount * 0.11f - stretchAmount * 0.09f) * yawnStretchX).coerceIn(0.90f, 1.16f)
    val squashY = ((1f - closeAmount * 0.05f + stretchAmount * 0.06f) * yawnStretchY).coerceIn(0.86f, 1.14f)

    val rx = baseRadius * params.widthScale * squashX
    val ry = baseRadius * params.heightScale * squashY

    withTransform({
        rotate(degrees = params.tiltDeg, pivot = center)
    }) {
        if (effectiveOpen <= 0.14f) {
            val strokeW = (baseRadius * 0.22f).coerceAtLeast(2.6f)
            val halfW = rx * 0.92f
            val smileLift = params.lowerLidLift.coerceIn(0f, 1f)
            val closedY = center.y + ry * lerp(0.14f, 0.22f, smileLift)
            val ctrlY = if (smileLift > 0.30f) {
                closedY - ry * 0.72f * smileLift
            } else {
                closedY + ry * 0.05f
            }
            val closedPath = Path().apply {
                moveTo(center.x - halfW, closedY)
                quadraticTo(center.x, ctrlY, center.x + halfW, closedY)
            }
            drawPath(
                path = closedPath,
                color = color,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            return@withTransform
        }

        val basePath = buildStyledEyePath(
            center = center,
            rx = rx,
            ry = ry,
            style = style,
            suppressDetailCutout = suppressDetailCutout
        )

        var sculpted = basePath

        if (effectiveOpen < 0.99f || abs(params.upperLidAngleDeg) > 0.5f) {
            val extentY = ry * 1.15f + 2f
            val topY = center.y - extentY
            val bottomY = center.y + extentY
            val restY = center.y + extentY * 0.45f
            val upperMidY = lerp(topY, restY, 1f - effectiveOpen)
            val spanHalfW = rx * 1.35f + 10f
            val slopeDy = tan(params.upperLidAngleDeg * PI / 180.0).toFloat() * spanHalfW

            val openingPoly = Path().apply {
                moveTo(center.x - spanHalfW, upperMidY - slopeDy)
                lineTo(center.x + spanHalfW, upperMidY + slopeDy)
                lineTo(center.x + spanHalfW, bottomY + 8f)
                lineTo(center.x - spanHalfW, bottomY + 8f)
                close()
            }
            sculpted = Path.combine(PathOperation.Intersect, sculpted, openingPoly)
        }

        val lift = params.lowerLidLift.coerceIn(0f, 0.94f)
        if (lift > 0.02f) {
            val cheekPeakY = lerp(center.y + ry * 1.12f, center.y - ry * 0.14f, lift)
            val cheekArchW = rx * 1.36f
            val cheekArchH = ry * (1.28f + lift * 0.35f)
            val cheekMask = Path().apply {
                addOval(
                    Rect(
                        left = center.x - cheekArchW,
                        top = cheekPeakY,
                        right = center.x + cheekArchW,
                        bottom = cheekPeakY + cheekArchH * 2f
                    )
                )
            }
            sculpted = Path.combine(PathOperation.Difference, sculpted, cheekMask)
        }

        drawPath(path = sculpted, color = color)
    }
}

private fun buildStyledEyePath(
    center: Offset,
    rx: Float,
    ry: Float,
    style: EyeStyle,
    suppressDetailCutout: Boolean
): Path {
    val path = Path()
    when (style) {
        EyeStyle.DOT -> {
            path.addOval(Rect(center.x - rx, center.y - ry, center.x + rx, center.y + ry))
        }
        EyeStyle.CAPSULE -> {
            val cw = rx * 1.72f
            val ch = ry * 2.18f
            path.addRoundRect(
                RoundRect(
                    left = center.x - cw / 2f,
                    top = center.y - ch / 2f,
                    right = center.x + cw / 2f,
                    bottom = center.y + ch / 2f,
                    cornerRadius = CornerRadius(cw / 2f, cw / 2f)
                )
            )
        }
        EyeStyle.SPARKLE -> {
            val solid = Path().apply {
                addOval(Rect(center.x - rx, center.y - ry, center.x + rx, center.y + ry))
            }
            if (!suppressDetailCutout) {
                val glintR = min(rx, ry) * 0.24f
                val glintCenter = Offset(center.x - rx * 0.30f, center.y - ry * 0.28f)
                val cutout = Path().apply {
                    addOval(
                        Rect(
                            glintCenter.x - glintR,
                            glintCenter.y - glintR,
                            glintCenter.x + glintR,
                            glintCenter.y + glintR
                        )
                    )
                }
                path.op(solid, cutout, PathOperation.Difference)
            } else {
                path.addPath(solid)
            }
        }
        EyeStyle.PIXEL -> {
            val corner = min(rx, ry) * 0.28f
            path.addRoundRect(
                RoundRect(
                    left = center.x - rx,
                    top = center.y - ry,
                    right = center.x + rx,
                    bottom = center.y + ry,
                    cornerRadius = CornerRadius(corner, corner)
                )
            )
        }
    }
    return path
}

private fun DrawScope.drawParametricEyebrow(
    eyeCenter: Offset,
    radius: Float,
    params: SingleEyeParams,
    color: Color
) {
    val strokeW = (radius * 0.20f).coerceAtLeast(2.2f)
    val browY = eyeCenter.y - radius * (1.26f + params.browHeightOffset)
    val halfSpan = radius * 0.85f
    val dy = tan(params.browAngleDeg * PI / 180.0).toFloat() * halfSpan

    val path = Path().apply {
        moveTo(eyeCenter.x - halfSpan, browY - dy)
        lineTo(eyeCenter.x + halfSpan, browY + dy)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )
}

@Composable
fun TopRightEyeBadge(
    emotion: EyeEmotion,
    eyeStyle: EyeStyle,
    eyeColor: Color,
    showFollowUpMark: Boolean,
    emotionIntensity: Float = 1f,
    secondaryEmotion: EyeEmotion? = null,
    secondaryEmotionWeight: Float = 0f,
    expressionIntensityScale: Float = 0.82f,
    badgeSize: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color(0xFF1A1A1E)),
        contentAlignment = Alignment.Center
    ) {
        if (showFollowUpMark) {
            Text(
                text = "?",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
        } else {
            EyeCanvas(
                emotion = emotion,
                emotionIntensity = emotionIntensity,
                secondaryEmotion = secondaryEmotion,
                secondaryEmotionWeight = secondaryEmotionWeight,
                expressionIntensityScale = expressionIntensityScale,
                machineState = EyeMachineState.SPEAKING,
                eyeStyle = eyeStyle,
                eyeColor = eyeColor,
                eyeSizeScale = 1f,
                eyeSpacingScale = 1f,
                miniProgress = 1f,
                isMiniBadge = true
            )
        }
    }
}
