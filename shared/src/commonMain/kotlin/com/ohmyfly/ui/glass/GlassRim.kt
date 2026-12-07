// Melox 的中性细轮廓独立于白色高光，浅深色都保留端部较重的边缘。
package com.ohmyfly.ui.glass

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.dp

// 使用材质本身的轮廓并内缩半个线宽，避免裁剪切掉细线或改变端部圆心。
internal fun DrawScope.drawMeloxRim(shape: GlassShape, dark: Boolean, press: Float = 0f, alpha: Float = 1f) {
    val progress = press.coerceIn(0f, 1f)
    val parameters = LiquidGlassParameters
    val ink = if (dark) Color.White else Color.Black
    val center = if (dark) parameters.rimDarkAlpha else parameters.rimLightAlpha
    val end = if (dark) parameters.rimDarkEndAlpha else parameters.rimLightEndAlpha
    val opacity = alpha * (1f + (parameters.rimPressedAlphaGain - 1f) * progress)
    val width = parameters.rimWidthDp.dp.toPx()
    inset(width / 2f) {
        val brush = Brush.horizontalGradient(
            0f to ink.copy(alpha = end * opacity),
            0.25f to ink.copy(alpha = center * opacity),
            0.75f to ink.copy(alpha = center * opacity),
            1f to ink.copy(alpha = end * opacity),
            startX = 0f, endX = size.width,
        )
        drawOutline(shape.createOutline(size, layoutDirection, this), brush = brush, style = Stroke(width))
    }
    if (progress > 0f) {
        val innerAlpha = if (dark) parameters.rimInnerDarkAlpha else parameters.rimInnerLightAlpha
        inset(parameters.rimInnerInsetDp.dp.toPx()) {
            drawOutline(shape.createOutline(size, layoutDirection, this),
                color = Color.White.copy(alpha = innerAlpha * progress * alpha), style = Stroke(width))
        }
    }
}
