package com.example.ui.eyes

import androidx.compose.ui.util.lerp

/**
 * Full parametric rig for a single eye.
 * All offsets are normalized relative to the eye's base radius.
 */
data class SingleEyeParams(
    val openness: Float = 1f,
    val widthScale: Float = 1f,
    val heightScale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val tiltDeg: Float = 0f,
    val upperLidAngleDeg: Float = 0f,
    val lowerLidLift: Float = 0f,
    val browVisible: Float = 0f,
    val browAngleDeg: Float = 0f,
    val browHeightOffset: Float = 0f
)

data class EyePoseParams(
    val left: SingleEyeParams,
    val right: SingleEyeParams,
    val bounceAmplitude: Float = 0f,
    val gazeBiasX: Float = 0f,
    val gazeBiasY: Float = 0f,
    val headTiltDeg: Float = 0f,
    val springStiffness: Float = 140f,
    val springDamping: Float = 0.82f
)

private fun lerpSingleEye(a: SingleEyeParams, b: SingleEyeParams, t: Float): SingleEyeParams {
    val f = t.coerceIn(0f, 1f)
    return SingleEyeParams(
        openness = lerp(a.openness, b.openness, f),
        widthScale = lerp(a.widthScale, b.widthScale, f),
        heightScale = lerp(a.heightScale, b.heightScale, f),
        offsetX = lerp(a.offsetX, b.offsetX, f),
        offsetY = lerp(a.offsetY, b.offsetY, f),
        tiltDeg = lerp(a.tiltDeg, b.tiltDeg, f),
        upperLidAngleDeg = lerp(a.upperLidAngleDeg, b.upperLidAngleDeg, f),
        lowerLidLift = lerp(a.lowerLidLift, b.lowerLidLift, f),
        browVisible = lerp(a.browVisible, b.browVisible, f),
        browAngleDeg = lerp(a.browAngleDeg, b.browAngleDeg, f),
        browHeightOffset = lerp(a.browHeightOffset, b.browHeightOffset, f)
    )
}

private fun lerpPose(a: EyePoseParams, b: EyePoseParams, t: Float): EyePoseParams {
    val f = t.coerceIn(0f, 1f)
    return EyePoseParams(
        left = lerpSingleEye(a.left, b.left, f),
        right = lerpSingleEye(a.right, b.right, f),
        bounceAmplitude = lerp(a.bounceAmplitude, b.bounceAmplitude, f),
        gazeBiasX = lerp(a.gazeBiasX, b.gazeBiasX, f),
        gazeBiasY = lerp(a.gazeBiasY, b.gazeBiasY, f),
        headTiltDeg = lerp(a.headTiltDeg, b.headTiltDeg, f),
        springStiffness = lerp(a.springStiffness, b.springStiffness, f),
        springDamping = lerp(a.springDamping, b.springDamping, f)
    )
}

/**
 * Resolves the target parametric eye pose for a primary emotion + intensity (0..1),
 * optionally blended with a secondary emotion (e.g. curious + happy, worried + sad).
 * Subtle left/right micro-asymmetry is baked into every preset to avoid robotic symmetry.
 */
fun resolveEyePose(
    primary: EyeEmotion,
    intensity: Float = 1f,
    secondary: EyeEmotion? = null,
    secondaryWeight: Float = 0f,
    expressionScale: Float = 0.82f
): EyePoseParams {
    val neutral = presetFor(EyeEmotion.NEUTRAL)
    val cappedIntensity = when (primary) {
        EyeEmotion.ANGRY -> (intensity * expressionScale).coerceIn(0.15f, 0.50f)
        else -> (intensity * expressionScale).coerceIn(0.15f, 1.0f)
    }
    val primaryTarget = if (primary == EyeEmotion.NEUTRAL) {
        neutral
    } else {
        lerpPose(neutral, presetFor(primary), cappedIntensity)
    }

    val blended = if (secondary != null && secondary != primary && secondaryWeight > 0.01f) {
        val secondaryTarget = presetFor(secondary)
        val cappedSecWeight = if (secondary == EyeEmotion.ANGRY) {
            (secondaryWeight * expressionScale).coerceIn(0f, 0.45f)
        } else {
            (secondaryWeight * expressionScale).coerceIn(0f, 0.70f)
        }
        lerpPose(primaryTarget, secondaryTarget, cappedSecWeight)
    } else {
        primaryTarget
    }

    // Hard safety limits so eyes never deform into uncanny or threatening shapes
    return blended.copy(
        left = clampSafeEye(blended.left),
        right = clampSafeEye(blended.right)
    )
}

private fun clampSafeEye(eye: SingleEyeParams): SingleEyeParams = eye.copy(
    openness = eye.openness.coerceIn(0f, 1f),
    widthScale = eye.widthScale.coerceIn(0.88f, 1.20f),
    heightScale = eye.heightScale.coerceIn(0.84f, 1.22f),
    offsetX = eye.offsetX.coerceIn(-0.22f, 0.22f),
    offsetY = eye.offsetY.coerceIn(-0.24f, 0.24f),
    tiltDeg = eye.tiltDeg.coerceIn(-12f, 12f),
    upperLidAngleDeg = eye.upperLidAngleDeg.coerceIn(-18f, 18f),
    lowerLidLift = eye.lowerLidLift.coerceIn(0f, 0.94f),
    browAngleDeg = eye.browAngleDeg.coerceIn(-18f, 18f)
)

private fun presetFor(emotion: EyeEmotion): EyePoseParams {
    return when (emotion) {
        EyeEmotion.NEUTRAL -> EyePoseParams(
            left = SingleEyeParams(
                openness = 1f,
                widthScale = 0.992f,
                heightScale = 1.005f,
                offsetX = 0f,
                offsetY = 0.012f,
                tiltDeg = -0.8f
            ),
            right = SingleEyeParams(
                openness = 1f,
                widthScale = 1.010f,
                heightScale = 0.994f,
                offsetX = 0.015f,
                offsetY = -0.010f,
                tiltDeg = 0.9f
            ),
            springStiffness = 135f,
            springDamping = 0.84f
        )

        EyeEmotion.HAPPY -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.96f,
                widthScale = 1.07f,
                heightScale = 0.94f,
                offsetY = -0.04f,
                tiltDeg = -2.0f,
                lowerLidLift = 0.68f
            ),
            right = SingleEyeParams(
                openness = 0.94f,
                widthScale = 1.09f,
                heightScale = 0.96f,
                offsetY = -0.06f,
                tiltDeg = 2.4f,
                lowerLidLift = 0.71f
            ),
            bounceAmplitude = 0.055f,
            springStiffness = 195f,
            springDamping = 0.68f
        )

        EyeEmotion.LAUGHING -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.84f,
                widthScale = 1.18f,
                heightScale = 0.84f,
                offsetY = -0.10f,
                tiltDeg = -4.5f,
                lowerLidLift = 0.94f
            ),
            right = SingleEyeParams(
                openness = 0.82f,
                widthScale = 1.20f,
                heightScale = 0.86f,
                offsetY = -0.12f,
                tiltDeg = 5.0f,
                lowerLidLift = 0.96f
            ),
            bounceAmplitude = 0.115f,
            springStiffness = 240f,
            springDamping = 0.58f
        )

        EyeEmotion.CURIOUS -> EyePoseParams(
            left = SingleEyeParams(
                openness = 1.0f,
                widthScale = 0.95f,
                heightScale = 0.99f,
                offsetY = 0.05f,
                tiltDeg = -4.0f,
                upperLidAngleDeg = -3f,
                browVisible = 0.35f,
                browAngleDeg = -6f,
                browHeightOffset = 0.05f
            ),
            right = SingleEyeParams(
                openness = 1.0f,
                widthScale = 1.10f,
                heightScale = 1.13f,
                offsetY = -0.10f,
                tiltDeg = -7.0f,
                upperLidAngleDeg = 4f,
                browVisible = 0.55f,
                browAngleDeg = -11f,
                browHeightOffset = 0.18f
            ),
            headTiltDeg = -5.5f,
            gazeBiasX = 0.14f,
            gazeBiasY = -0.08f,
            springStiffness = 185f,
            springDamping = 0.68f
        )

        EyeEmotion.SURPRISED -> EyePoseParams(
            left = SingleEyeParams(
                openness = 1.0f,
                widthScale = 1.12f,
                heightScale = 1.21f,
                offsetY = -0.08f,
                tiltDeg = -1.5f,
                browVisible = 0.45f,
                browAngleDeg = -8f,
                browHeightOffset = 0.24f
            ),
            right = SingleEyeParams(
                openness = 1.0f,
                widthScale = 1.15f,
                heightScale = 1.24f,
                offsetY = -0.10f,
                tiltDeg = 2.0f,
                browVisible = 0.45f,
                browAngleDeg = 9f,
                browHeightOffset = 0.26f
            ),
            bounceAmplitude = 0.04f,
            springStiffness = 330f,
            springDamping = 0.60f
        )

        EyeEmotion.WORRIED -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.84f,
                widthScale = 0.98f,
                heightScale = 0.94f,
                offsetY = 0.05f,
                tiltDeg = -5f,
                upperLidAngleDeg = -13f,
                lowerLidLift = 0.16f,
                browVisible = 0.95f,
                browAngleDeg = -14f,
                browHeightOffset = 0.06f
            ),
            right = SingleEyeParams(
                openness = 0.82f,
                widthScale = 1.00f,
                heightScale = 0.92f,
                offsetY = 0.07f,
                tiltDeg = 5.5f,
                upperLidAngleDeg = 14f,
                lowerLidLift = 0.18f,
                browVisible = 0.95f,
                browAngleDeg = 15f,
                browHeightOffset = 0.08f
            ),
            gazeBiasX = -0.10f,
            gazeBiasY = 0.12f,
            springStiffness = 85f,
            springDamping = 0.88f
        )

        EyeEmotion.SAD -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.66f,
                widthScale = 0.95f,
                heightScale = 0.88f,
                offsetY = 0.16f,
                tiltDeg = -7f,
                upperLidAngleDeg = -17f,
                lowerLidLift = 0.10f,
                browVisible = 0.90f,
                browAngleDeg = -17f,
                browHeightOffset = 0.02f
            ),
            right = SingleEyeParams(
                openness = 0.64f,
                widthScale = 0.97f,
                heightScale = 0.86f,
                offsetY = 0.18f,
                tiltDeg = 7.5f,
                upperLidAngleDeg = 18f,
                lowerLidLift = 0.12f,
                browVisible = 0.90f,
                browAngleDeg = 18f,
                browHeightOffset = 0.04f
            ),
            gazeBiasY = 0.28f,
            springStiffness = 62f,
            springDamping = 0.92f
        )

        EyeEmotion.SHY -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.84f,
                widthScale = 0.95f,
                heightScale = 0.90f,
                offsetX = -0.06f,
                offsetY = 0.10f,
                tiltDeg = -3.5f,
                lowerLidLift = 0.56f
            ),
            right = SingleEyeParams(
                openness = 0.80f,
                widthScale = 0.97f,
                heightScale = 0.88f,
                offsetX = -0.04f,
                offsetY = 0.12f,
                tiltDeg = 4.0f,
                lowerLidLift = 0.60f
            ),
            gazeBiasX = -0.42f,
            gazeBiasY = 0.26f,
            springStiffness = 95f,
            springDamping = 0.86f
        )

        EyeEmotion.PROUD -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.88f,
                widthScale = 1.06f,
                heightScale = 0.92f,
                offsetY = -0.08f,
                tiltDeg = -2.5f,
                upperLidAngleDeg = 5f,
                lowerLidLift = 0.64f,
                browVisible = 0.45f,
                browAngleDeg = -6f,
                browHeightOffset = 0.12f
            ),
            right = SingleEyeParams(
                openness = 0.86f,
                widthScale = 1.08f,
                heightScale = 0.94f,
                offsetY = -0.10f,
                tiltDeg = 3.0f,
                upperLidAngleDeg = -4f,
                lowerLidLift = 0.66f,
                browVisible = 0.45f,
                browAngleDeg = 7f,
                browHeightOffset = 0.15f
            ),
            headTiltDeg = 2.5f,
            gazeBiasY = -0.14f,
            bounceAmplitude = 0.03f,
            springStiffness = 165f,
            springDamping = 0.74f
        )

        EyeEmotion.EXCITED -> EyePoseParams(
            left = SingleEyeParams(
                openness = 1.0f,
                widthScale = 1.12f,
                heightScale = 1.18f,
                offsetY = -0.10f,
                tiltDeg = -2.5f,
                lowerLidLift = 0.40f
            ),
            right = SingleEyeParams(
                openness = 1.0f,
                widthScale = 1.15f,
                heightScale = 1.20f,
                offsetY = -0.12f,
                tiltDeg = 2.8f,
                lowerLidLift = 0.44f
            ),
            bounceAmplitude = 0.11f,
            springStiffness = 285f,
            springDamping = 0.58f
        )

        EyeEmotion.BORED -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.54f,
                widthScale = 1.04f,
                heightScale = 0.94f,
                offsetY = 0.08f,
                tiltDeg = 0f,
                upperLidAngleDeg = 1.5f
            ),
            right = SingleEyeParams(
                openness = 0.52f,
                widthScale = 1.06f,
                heightScale = 0.92f,
                offsetY = 0.10f,
                tiltDeg = -1.2f,
                upperLidAngleDeg = -1.5f
            ),
            gazeBiasX = 0.24f,
            gazeBiasY = 0.10f,
            springStiffness = 70f,
            springDamping = 0.92f
        )

        EyeEmotion.SLEEPY -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.40f,
                widthScale = 1.02f,
                heightScale = 0.88f,
                offsetY = 0.14f,
                tiltDeg = -3f,
                upperLidAngleDeg = -4f
            ),
            right = SingleEyeParams(
                openness = 0.37f,
                widthScale = 1.04f,
                heightScale = 0.86f,
                offsetY = 0.16f,
                tiltDeg = 3.5f,
                upperLidAngleDeg = 4f
            ),
            gazeBiasY = 0.22f,
            springStiffness = 46f,
            springDamping = 0.95f
        )

        EyeEmotion.THINKING -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.88f,
                widthScale = 0.98f,
                heightScale = 0.96f,
                offsetY = -0.12f,
                tiltDeg = 2.5f,
                browVisible = 0.40f,
                browAngleDeg = -7f,
                browHeightOffset = 0.10f
            ),
            right = SingleEyeParams(
                openness = 0.96f,
                widthScale = 1.03f,
                heightScale = 1.03f,
                offsetY = -0.16f,
                tiltDeg = 3.5f,
                browVisible = 0.40f,
                browAngleDeg = 5f,
                browHeightOffset = 0.16f
            ),
            headTiltDeg = 3.0f,
            gazeBiasX = 0.42f,
            gazeBiasY = -0.32f,
            springStiffness = 115f,
            springDamping = 0.84f
        )

        EyeEmotion.ANGRY -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.85f,
                widthScale = 0.97f,
                heightScale = 0.94f,
                offsetY = 0.02f,
                tiltDeg = 4.0f,
                upperLidAngleDeg = 12f,
                browVisible = 1f,
                browAngleDeg = 13f,
                browHeightOffset = 0.01f
            ),
            right = SingleEyeParams(
                openness = 0.84f,
                widthScale = 0.99f,
                heightScale = 0.92f,
                offsetY = 0.04f,
                tiltDeg = -4.5f,
                upperLidAngleDeg = -13f,
                browVisible = 1f,
                browAngleDeg = -14f,
                browHeightOffset = 0.03f
            ),
            springStiffness = 165f,
            springDamping = 0.78f
        )

        EyeEmotion.SULKY -> EyePoseParams(
            left = SingleEyeParams(
                openness = 0.64f,
                widthScale = 0.95f,
                heightScale = 0.90f,
                offsetX = 0.08f,
                offsetY = 0.10f,
                tiltDeg = 3.5f,
                upperLidAngleDeg = 10f,
                browVisible = 0.95f,
                browAngleDeg = 12f,
                browHeightOffset = 0.02f
            ),
            right = SingleEyeParams(
                openness = 0.61f,
                widthScale = 0.97f,
                heightScale = 0.88f,
                offsetX = 0.10f,
                offsetY = 0.12f,
                tiltDeg = -4.0f,
                upperLidAngleDeg = -11f,
                browVisible = 0.95f,
                browAngleDeg = -13f,
                browHeightOffset = 0.04f
            ),
            gazeBiasX = 0.48f,
            gazeBiasY = 0.14f,
            springStiffness = 105f,
            springDamping = 0.86f
        )

        EyeEmotion.WINK -> EyePoseParams(
            left = SingleEyeParams(
                openness = 1.0f,
                widthScale = 1.04f,
                heightScale = 1.06f,
                offsetY = -0.02f,
                tiltDeg = -2.0f,
                lowerLidLift = 0.25f
            ),
            right = SingleEyeParams(
                openness = 0.08f,
                widthScale = 1.14f,
                heightScale = 0.84f,
                offsetY = 0.02f,
                tiltDeg = 4.0f,
                lowerLidLift = 0.90f
            ),
            bounceAmplitude = 0.045f,
            springStiffness = 260f,
            springDamping = 0.64f
        )
    }
}
