package com.example.ui.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

data class BurnInShiftState(
    val offsetX: Dp,
    val offsetY: Dp,
    val contentAlpha: Float
)

/**
 * Periodically shifts UI by subtle pixel-level Dp offsets (every ~2.5 minutes) and applies
 * inactivity dimming so static OLED elements never burn in.
 */
@Composable
fun rememberBurnInProtection(
    isIdle: Boolean,
    lastInteractionTimestamp: Long
): BurnInShiftState {
    var stepIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(150_000L) // 2.5 minutes
            stepIndex = (stepIndex + 1) % 8
        }
    }

    val targetPositions = remember {
        listOf(
            0f to 0f,
            3f to 2f,
            4f to -2f,
            2f to -4f,
            -2f to -3f,
            -4f to 1f,
            -3f to 3f,
            1f to 4f
        )
    }

    val (rawX, rawY) = targetPositions[stepIndex]
    val offsetX by animateDpAsState(
        targetValue = rawX.dp,
        animationSpec = tween(durationMillis = 3000),
        label = "burnInShiftX"
    )
    val offsetY by animateDpAsState(
        targetValue = rawY.dp,
        animationSpec = tween(durationMillis = 3000),
        label = "burnInShiftY"
    )

    var dimmedForInactivity by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(lastInteractionTimestamp, isIdle) {
        dimmedForInactivity = false
        if (isIdle) {
            delay(45_000L)
            dimmedForInactivity = true
        }
    }

    val targetAlpha = if (dimmedForInactivity) 0.65f else 1.0f
    val contentAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 2000),
        label = "burnInDimAlpha"
    )

    return BurnInShiftState(
        offsetX = offsetX,
        offsetY = offsetY,
        contentAlpha = contentAlpha
    )
}
