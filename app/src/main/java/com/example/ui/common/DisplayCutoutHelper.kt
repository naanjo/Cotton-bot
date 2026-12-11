package com.example.ui.common

import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.max

data class CutoutSafeInfo(
    val safePadding: PaddingValues = PaddingValues(0.dp),
    val boundingRectsPx: List<Rect> = emptyList(),
    val safeInsetTopPx: Int = 0,
    val safeInsetBottomPx: Int = 0,
    val safeInsetLeftPx: Int = 0,
    val safeInsetRightPx: Int = 0
)

@Composable
fun rememberDisplayCutoutInfo(): CutoutSafeInfo {
    val view = LocalView.current
    val density = LocalDensity.current
    var info by remember { mutableStateOf(CutoutSafeInfo()) }

    DisposableEffect(view, density) {
        fun updateFromInsets(insetsCompat: WindowInsetsCompat?) {
            val cutout = insetsCompat?.displayCutout
            if (cutout != null) {
                val rects = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    cutout.boundingRects
                } else {
                    emptyList()
                }
                with(density) {
                    info = CutoutSafeInfo(
                        safePadding = PaddingValues(
                            start = cutout.safeInsetLeft.toDp(),
                            top = cutout.safeInsetTop.toDp(),
                            end = cutout.safeInsetRight.toDp(),
                            bottom = cutout.safeInsetBottom.toDp()
                        ),
                        boundingRectsPx = rects,
                        safeInsetTopPx = cutout.safeInsetTop,
                        safeInsetBottomPx = cutout.safeInsetBottom,
                        safeInsetLeftPx = cutout.safeInsetLeft,
                        safeInsetRightPx = cutout.safeInsetRight
                    )
                }
            } else {
                info = CutoutSafeInfo()
            }
        }

        val initialInsets = ViewCompat.getRootWindowInsets(view)
        updateFromInsets(initialInsets)

        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            updateFromInsets(insets)
            insets
        }

        onDispose {
            ViewCompat.setOnApplyWindowInsetsListener(view, null)
        }
    }

    return info
}

/**
 * On non-black backgrounds (such as the Weather gradient screen), draws soft-edged pure-black
 * circles over every DisplayCutout bounding rect so the camera punch-hole blends naturally.
 */
@Composable
fun CutoutSoftMaskOverlay(
    cutoutInfo: CutoutSafeInfo,
    modifier: Modifier = Modifier
) {
    if (cutoutInfo.boundingRectsPx.isEmpty()) return
    Canvas(modifier = modifier.fillMaxSize()) {
        cutoutInfo.boundingRectsPx.forEach { rect ->
            val cx = rect.exactCenterX()
            val cy = rect.exactCenterY()
            val radius = max(rect.width(), rect.height()) * 0.85f
            if (radius > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color.Black,
                        0.68f to Color.Black,
                        1.0f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )
            }
        }
    }
}
