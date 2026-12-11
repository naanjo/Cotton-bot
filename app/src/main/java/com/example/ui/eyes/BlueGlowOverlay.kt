package com.example.ui.eyes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AssistantBlueGlow
import com.example.ui.theme.AssistantCyanAccent

/**
 * Triggers a soft radial blue glow from the center of the screen whenever [triggerKey] increments
 * and [shouldPlay] approves it as a fresh answer event.
 */
@Composable
fun BlueGlowOverlay(
    triggerKey: Int,
    shouldPlay: (Int) -> Boolean,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        if (triggerKey > 0 && shouldPlay(triggerKey)) {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing))
            progress.animateTo(0f, animationSpec = tween(durationMillis = 980, easing = FastOutSlowInEasing))
        }
    }

    val glowAlpha = progress.value * 0.28f
    if (glowAlpha <= 0.005f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val origin = Offset(size.width * 0.5f, size.height * 0.5f)
        val maxRadius = size.maxDimension * (0.24f + progress.value * 0.34f)
        drawCircle(
            brush = Brush.radialGradient(
                0f to AssistantBlueGlow.copy(alpha = glowAlpha),
                0.48f to AssistantCyanAccent.copy(alpha = glowAlpha * 0.34f),
                1f to Color.Transparent,
                center = origin,
                radius = maxRadius
            ),
            radius = maxRadius,
            center = origin
        )
    }
}

/**
 * Calm ambient glow sweeping gently left and right along the bottom edge while the assistant is thinking.
 */
@Composable
fun BottomThinkingGlow(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 480, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(durationMillis = 560, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "bottomThinkingGlow")
        val sweep by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bottomGlowSweep"
        )
        val breath by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bottomGlowBreath"
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle wide ambient base along the bottom edge
            val ambientOrigin = Offset(size.width * 0.5f, size.height * 1.06f)
            val ambientRadius = size.maxDimension * 0.48f
            drawCircle(
                brush = Brush.radialGradient(
                    0f to AssistantBlueGlow.copy(alpha = 0.14f),
                    0.55f to AssistantCyanAccent.copy(alpha = 0.06f),
                    1f to Color.Transparent,
                    center = ambientOrigin,
                    radius = ambientRadius
                ),
                radius = ambientRadius,
                center = ambientOrigin
            )

            // Sweeping left-right bottom glow
            val sweepX = size.width * (0.20f + sweep * 0.60f)
            val origin = Offset(sweepX, size.height * 1.02f)
            val baseRadius = size.maxDimension * (0.34f + breath * 0.08f)
            val centerAlpha = 0.28f + breath * 0.14f

            drawCircle(
                brush = Brush.radialGradient(
                    0f to AssistantBlueGlow.copy(alpha = centerAlpha),
                    0.42f to AssistantCyanAccent.copy(alpha = centerAlpha * 0.45f),
                    0.78f to AssistantBlueGlow.copy(alpha = centerAlpha * 0.14f),
                    1f to Color.Transparent,
                    center = origin,
                    radius = baseRadius
                ),
                radius = baseRadius,
                center = origin
            )
        }
    }
}
