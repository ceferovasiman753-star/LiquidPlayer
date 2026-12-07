package com.liquid.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawOutline
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * Layered Liquid Glass surface inspired by the iOS material language:
 * tinted translucent body, broad specular reflection, subtle lower refraction,
 * and a double optical rim. It deliberately avoids per-frame blur effects so
 * the surface stays light enough for mid-range Android devices.
 */
fun Modifier.glass(
    shape: Shape,
    tint: Color = Color.White,
    strength: Float = 1f,
    base: Color = Color.Transparent,
    rainbowEdge: Boolean = false,
): Modifier {
    val power = strength.coerceIn(0.25f, 2.2f)
    val edge = if (rainbowEdge) {
        Brush.sweepGradient(
            listOf(
                Color(0xFF8DEBFF).copy(alpha = 0.78f),
                Color.White.copy(alpha = 0.98f),
                Color(0xFFFFA0E9).copy(alpha = 0.70f),
                Color(0xFFB8B5FF).copy(alpha = 0.46f),
                Color(0xFF8DEBFF).copy(alpha = 0.78f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.76f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.30f),
            )
        )
    }

    return this
        .clip(shape)
        .background(base)
        // The material has a cool top tint and a darker, denser lower half.
        .background(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = (0.105f * power).coerceAtMost(0.22f)),
                0.16f to tint.copy(alpha = (0.18f * power).coerceAtMost(0.38f)),
                0.58f to tint.copy(alpha = (0.075f * power).coerceAtMost(0.18f)),
                1f to Color.Black.copy(alpha = 0.16f),
            )
        )
        .drawBehind {
            // Large soft reflection, like light bending across a curved lens.
            drawRect(
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (0.28f * power).coerceAtMost(0.46f)),
                        Color.White.copy(alpha = (0.075f * power).coerceAtMost(0.14f)),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.18f, -size.height * 0.12f),
                    radius = size.maxDimension * 1.02f,
                )
            )
            // A narrow glossy band across the upper edge.
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = (0.30f * power).coerceAtMost(0.48f)),
                    0.10f to Color.White.copy(alpha = (0.075f * power).coerceAtMost(0.14f)),
                    0.34f to Color.Transparent,
                    startY = 0f,
                    endY = size.height * 0.42f,
                )
            )
            // Low-intensity coloured dispersion near the bottom edge.
            if (rainbowEdge) {
                drawRect(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF69DFFF).copy(alpha = 0.12f),
                            Color.Transparent,
                            Color(0xFFFF8AE2).copy(alpha = 0.12f),
                        ),
                        startX = 0f,
                        endX = size.width,
                    )
                )
            }
            // Inner hairline gives the surface a glass thickness / bevel cue.
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                color = Color.White.copy(alpha = (0.17f * power).coerceAtMost(0.30f)),
                style = Stroke(width = 0.65.dp.toPx()),
            )
        }
        // Outer rim + a very fine secondary edge, rather than a flat white border.
        .border(1.dp, edge, shape)
}

fun Color.hueShift(deg: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(this.toArgb(), hsv)
    hsv[0] = (hsv[0] + deg + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
