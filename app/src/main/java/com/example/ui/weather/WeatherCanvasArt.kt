package com.example.ui.weather

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.weather.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun WeatherAnimatedIcon(
    condition: WeatherCondition,
    isDay: Boolean,
    size: Dp = 116.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "weatherIconAnim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "weatherIconPhase"
    )
    val bob by transition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "weatherIconBob"
    )

    val sunCoreColor = Color(0xFFFFD66B)
    val sunGlowColor = Color(0xFFFFB74D)
    val moonColor = Color(0xFFF6E7B2)
    val rainColor = Color(0xFF7CD4FF)
    val boltColor = Color(0xFFFFDF73)

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f + bob)

        when (condition) {
            WeatherCondition.CLEAR -> {
                if (isDay) {
                    val r = w * 0.21f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to sunGlowColor.copy(alpha = 0.42f),
                            0.55f to sunCoreColor.copy(alpha = 0.14f),
                            1f to Color.Transparent,
                            center = c,
                            radius = w * 0.48f
                        ),
                        radius = w * 0.48f,
                        center = c
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to Color(0xFFFFF3B8),
                            1f to sunCoreColor,
                            center = Offset(c.x - r * 0.2f, c.y - r * 0.2f),
                            radius = r * 1.4f
                        ),
                        radius = r,
                        center = c
                    )
                    for (i in 0 until 8) {
                        val angle = (i * 45.0 + phase * 360.0) * PI / 180.0
                        val inner = r * 1.32f
                        val outer = r * 1.68f
                        drawLine(
                            color = sunCoreColor.copy(alpha = 0.90f),
                            start = Offset(
                                c.x + (inner * cos(angle)).toFloat(),
                                c.y + (inner * sin(angle)).toFloat()
                            ),
                            end = Offset(
                                c.x + (outer * cos(angle)).toFloat(),
                                c.y + (outer * sin(angle)).toFloat()
                            ),
                            strokeWidth = w * 0.042f,
                            cap = StrokeCap.Round
                        )
                    }
                } else {
                    val moonR = w * 0.25f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to moonColor.copy(alpha = 0.26f),
                            1f to Color.Transparent,
                            center = c,
                            radius = w * 0.46f
                        ),
                        radius = w * 0.46f,
                        center = c
                    )
                    val outerMoon = Path().apply {
                        addOval(Rect(c.x - moonR, c.y - moonR, c.x + moonR, c.y + moonR))
                    }
                    val cutoutCenter = Offset(c.x + moonR * 0.44f, c.y - moonR * 0.28f)
                    val cutoutR = moonR * 0.84f
                    val cutout = Path().apply {
                        addOval(
                            Rect(
                                cutoutCenter.x - cutoutR,
                                cutoutCenter.y - cutoutR,
                                cutoutCenter.x + cutoutR,
                                cutoutCenter.y + cutoutR
                            )
                        )
                    }
                    val crescent = Path.combine(PathOperation.Difference, outerMoon, cutout)
                    drawPath(path = crescent, color = moonColor)

                    val twinkle1 = 0.45f + 0.55f * ((sin(phase * 6 * PI) + 1.0) / 2.0).toFloat()
                    val twinkle2 = 0.45f + 0.55f * ((sin((phase * 6 + 0.35) * PI) + 1.0) / 2.0).toFloat()
                    drawCircle(
                        color = Color.White.copy(alpha = twinkle1 * 0.85f),
                        radius = w * 0.022f,
                        center = Offset(c.x + moonR * 0.85f, c.y - moonR * 0.58f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = twinkle2 * 0.65f),
                        radius = w * 0.016f,
                        center = Offset(c.x + moonR * 1.15f, c.y + moonR * 0.08f)
                    )
                }
            }
            WeatherCondition.CLOUDY -> {
                if (isDay) {
                    val sunCenter = Offset(c.x - w * 0.14f, c.y - h * 0.14f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to sunCoreColor.copy(alpha = 0.92f),
                            0.65f to sunGlowColor.copy(alpha = 0.25f),
                            1f to Color.Transparent,
                            center = sunCenter,
                            radius = w * 0.24f
                        ),
                        radius = w * 0.24f,
                        center = sunCenter
                    )
                    drawCircle(color = sunCoreColor, radius = w * 0.13f, center = sunCenter)
                }
                drawSeamlessCloud(
                    center = Offset(c.x + w * 0.03f, c.y + h * 0.05f),
                    scale = w * 0.30f
                )
            }
            WeatherCondition.FOG -> {
                drawSeamlessCloud(
                    center = Offset(c.x, c.y - h * 0.09f),
                    scale = w * 0.26f,
                    alpha = 0.88f
                )
                for (row in 0..2) {
                    val y = c.y + h * (0.14f + row * 0.105f)
                    val shift = sin((phase * 3f + row * 0.33f) * 2 * PI).toFloat() * w * 0.045f
                    drawLine(
                        color = Color.White.copy(alpha = 0.68f - row * 0.14f),
                        start = Offset(w * 0.24f + shift, y),
                        end = Offset(w * 0.76f + shift, y),
                        strokeWidth = w * 0.038f,
                        cap = StrokeCap.Round
                    )
                }
            }
            WeatherCondition.RAIN -> {
                drawSeamlessCloud(
                    center = Offset(c.x, c.y - h * 0.10f),
                    scale = w * 0.29f
                )
                for (i in 0..2) {
                    val dropProgress = (phase * 6f + i * 0.33f) % 1f
                    val x = w * (0.34f + i * 0.16f)
                    val yStart = h * 0.56f + dropProgress * h * 0.20f
                    val dropAlpha = sin(dropProgress * PI).toFloat().coerceIn(0f, 1f)
                    drawLine(
                        color = rainColor.copy(alpha = dropAlpha * 0.92f),
                        start = Offset(x, yStart),
                        end = Offset(x - w * 0.025f, yStart + h * 0.09f),
                        strokeWidth = w * 0.038f,
                        cap = StrokeCap.Round
                    )
                }
            }
            WeatherCondition.SNOW -> {
                drawSeamlessCloud(
                    center = Offset(c.x, c.y - h * 0.10f),
                    scale = w * 0.29f
                )
                for (i in 0..3) {
                    val p = (phase * 4.5f + i * 0.25f) % 1f
                    val x = w * (0.31f + i * 0.125f) + sin(p * 2 * PI).toFloat() * w * 0.025f
                    val y = h * 0.56f + p * h * 0.23f
                    val flakeAlpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
                    drawCircle(
                        color = Color.White.copy(alpha = flakeAlpha * 0.90f),
                        radius = w * 0.030f,
                        center = Offset(x, y)
                    )
                }
            }
            WeatherCondition.THUNDERSTORM -> {
                drawSeamlessCloud(
                    center = Offset(c.x, c.y - h * 0.12f),
                    scale = w * 0.29f
                )
                val bolt = Path().apply {
                    moveTo(w * 0.52f, h * 0.49f)
                    lineTo(w * 0.42f, h * 0.67f)
                    lineTo(w * 0.51f, h * 0.67f)
                    lineTo(w * 0.45f, h * 0.85f)
                    lineTo(w * 0.61f, h * 0.61f)
                    lineTo(w * 0.51f, h * 0.61f)
                    close()
                }
                val flashAlpha = 0.72f + 0.28f * ((sin(phase * 10.0 * PI) + 1.0) / 2.0).toFloat()
                drawPath(path = bolt, color = boltColor.copy(alpha = flashAlpha))
            }
        }
    }
}

private fun DrawScope.drawSeamlessCloud(
    center: Offset,
    scale: Float,
    alpha: Float = 1f
) {
    val leftPuff = Path().apply {
        val r = scale * 0.54f
        val cx = center.x - scale * 0.48f
        val cy = center.y + scale * 0.14f
        addOval(Rect(cx - r, cy - r, cx + r, cy + r))
    }
    val topPuff = Path().apply {
        val r = scale * 0.72f
        val cx = center.x - scale * 0.04f
        val cy = center.y - scale * 0.18f
        addOval(Rect(cx - r, cy - r, cx + r, cy + r))
    }
    val rightPuff = Path().apply {
        val r = scale * 0.50f
        val cx = center.x + scale * 0.54f
        val cy = center.y + scale * 0.18f
        addOval(Rect(cx - r, cy - r, cx + r, cy + r))
    }
    val baseBar = Path().apply {
        val left = center.x - scale * 1.02f
        val top = center.y + scale * 0.02f
        val right = center.x + scale * 1.04f
        val bottom = center.y + scale * 0.68f
        val cr = (bottom - top) / 2f
        addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(cr, cr)))
    }

    val merged1 = Path.combine(PathOperation.Union, leftPuff, topPuff)
    val merged2 = Path.combine(PathOperation.Union, merged1, rightPuff)
    val cloudPath = Path.combine(PathOperation.Union, merged2, baseBar)

    drawPath(
        path = cloudPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha),
                Color(0xFFD6E0EE).copy(alpha = alpha)
            ),
            startY = center.y - scale * 0.90f,
            endY = center.y + scale * 0.70f
        )
    )
}

@Composable
fun WeatherBackgroundEffects(
    condition: WeatherCondition,
    isDay: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "weatherBgFx")
    val tick by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 20000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "weatherBgTick"
    )

    val seeds = remember {
        List(28) {
            Triple(Random.nextFloat(), Random.nextFloat(), 0.45f + Random.nextFloat() * 0.75f)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Soft radial atmospheric accent on TrueBlack OLED background
        val glowColor = when (condition) {
            WeatherCondition.CLEAR -> if (isDay) Color(0xFFFFC15E) else Color(0xFF5D8BFF)
            WeatherCondition.CLOUDY, WeatherCondition.FOG -> Color(0xFF9AB2D4)
            WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM -> Color(0xFF4CA8FF)
            WeatherCondition.SNOW -> Color(0xFFCDE6FF)
        }
        val glowCenter = Offset(size.width * 0.50f, size.height * 0.46f)
        val glowRadius = size.maxDimension * 0.56f
        drawCircle(
            brush = Brush.radialGradient(
                0f to glowColor.copy(alpha = 0.16f),
                0.55f to glowColor.copy(alpha = 0.05f),
                1f to Color.Transparent,
                center = glowCenter,
                radius = glowRadius
            ),
            radius = glowRadius,
            center = glowCenter
        )

        when (condition) {
            WeatherCondition.CLEAR -> {
                if (!isDay) {
                    seeds.forEachIndexed { idx, (nx, ny, speed) ->
                        val alpha = 0.10f + 0.34f * ((sin((tick * speed + idx * 0.19f) * 2 * PI) + 1.0) / 2.0).toFloat()
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = 1.8f * speed,
                            center = Offset(nx * size.width, ny * size.height * 0.85f)
                        )
                    }
                }
            }
            WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM -> {
                seeds.forEach { (nx, ny, speed) ->
                    val y = ((ny + tick * speed * 2.8f) % 1f) * size.height
                    val x = nx * size.width
                    drawLine(
                        color = Color(0xFF8CD9FF).copy(alpha = 0.18f),
                        start = Offset(x, y),
                        end = Offset(x - 8f, y + 22f * speed),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                }
            }
            WeatherCondition.SNOW -> {
                seeds.forEachIndexed { idx, (nx, ny, speed) ->
                    val y = ((ny + tick * speed * 1.2f) % 1f) * size.height
                    val x = nx * size.width + sin((tick * 2f + idx) * 2 * PI).toFloat() * 16f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.28f),
                        radius = 3.2f * speed,
                        center = Offset(x, y)
                    )
                }
            }
            WeatherCondition.CLOUDY, WeatherCondition.FOG -> {
                for (i in 0..2) {
                    val drift = sin((tick + i * 0.28f) * 2 * PI).toFloat() * size.width * 0.06f
                    val center = Offset(size.width * (0.28f + i * 0.22f) + drift, size.height * (0.36f + i * 0.14f))
                    val r = size.minDimension * 0.32f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to Color.White.copy(alpha = 0.055f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center
                    )
                }
            }
        }
    }
}
