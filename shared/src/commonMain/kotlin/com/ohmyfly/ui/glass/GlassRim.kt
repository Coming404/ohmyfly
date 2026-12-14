// 共用玻璃边缘由外侧细线、内侧反光组成，始终跟随实际裁剪轮廓。
package com.ohmyfly.ui.glass

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** 前景层已按外壳裁剪，线宽按两倍内侧可见尺寸绘制，避免独立缩放圆角。 */
internal fun DrawScope.drawGlassRim(shape: Shape, dark: Boolean, press: Float = 0f, alpha: Float = 1f) {
    if (alpha <= 0f || size.minDimension <= 0f) return
    val p = LiquidGlassParameters
    val ink = if (dark) p.darkEdge else p.lightEdge
    val center = if (dark) p.rimDarkAlpha else p.rimLightAlpha
    val end = if (dark) p.rimDarkEndAlpha else p.rimLightEndAlpha
    val opacity = alpha * (1f + (p.rimPressedAlphaGain - 1f) * press.coerceIn(0f, 1f))
    val width = p.rimWidthDp.dp.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    val edge = ink.copy(alpha = end * opacity)
    val face = ink.copy(alpha = center * opacity)
    val line = Brush.horizontalGradient(0f to edge, 0.24f to face, 0.76f to face, 1f to edge, endX = size.width)
    val shine = Color.White.copy(alpha = (if (dark) p.darkGlintAlpha else p.innerGlintAlpha) * opacity)
    val glint = Brush.verticalGradient(0f to shine, 0.48f to Color.Transparent, 1f to shine, endY = size.height)
    drawOutline(outline, brush = glint, style = Stroke(2f * (width + p.innerGlintDp.dp.toPx())))
    drawOutline(outline, brush = line, style = Stroke(2f * width))
}
