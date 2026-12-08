// 导航专用连续曲率轮廓，裁剪与光学直接复用同一条路径。
package com.ohmyfly.ui.glass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathIterator
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ohmyfly.shapes.AppCorners
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.blur.RuntimeShader

/** 每个导航表面独立缓存当前光学尺寸，不影响标题胶囊和圆形动作。 */
internal class ContinuousNavigationShape(private val inset: Dp = 0.dp) : GlassShape() {
    private var opticalSize = Size.Unspecified
    private var opticalDensity = 0f
    private val cornerPoints = FloatArray(20)

    override val surface: Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
            RoundedRectangle(with(density) { radius(size, density).toDp() }, RoundedCornerStyle.Continuous)
                .createOutline(size, layoutDirection, density)
    }

    // 正值选择连续曲率距离场，半径与内层裁剪保持一致。
    override fun tile(size: Size, density: Density): Float = radius(size, density)

    /** 内层半径由外层比例减去实际边距，保持静态嵌套的圆角层级。 */
    private fun radius(size: Size, density: Density): Float {
        val spacing = with(density) { inset.toPx() }
        return ((size.minDimension + spacing * 2f) * AppCorners.NavigationCornerFraction - spacing)
            .coerceAtLeast(0f)
    }

    /** 按效果实际采样尺寸绑定控制点，缩采样时不混用屏幕坐标。 */
    override fun bindBoundary(shader: RuntimeShader, size: Size, density: Density, scale: Float) {
        if (size.minDimension <= 0f || radius(size, density) == 0f) {
            super.bindBoundary(shader, size, density, scale)
            return
        }
        val sampledSize = Size(size.width / scale, size.height / scale)
        val sampledDensity = Density(density.density / scale)
        val outline = surface.createOutline(sampledSize, LayoutDirection.Ltr, sampledDensity)
        if (outline !is Outline.Generic || !updateCorner(outline, sampledSize)) {
            shader.setFloatUniform("cornerTile", -sampledSize.minDimension * 0.5f)
            shader.setFloatUniform("glassCorner", EmptyGlassCorner)
            return
        }
        opticalSize = sampledSize
        opticalDensity = sampledDensity.density
        shader.setFloatUniform("cornerTile", tile(size, density) / scale)
        shader.setFloatUniform("glassCorner", cornerPoints)
    }

    /** 对称轮廓只需右上角三段曲线；控制点来自实际库路径，不维护另一套圆角公式。 */
    private fun updateCorner(outline: Outline.Generic, size: Size): Boolean {
        cornerPoints.fill(0f)
        val iterator = PathIterator(outline.path)
        val points = FloatArray(8)
        if (iterator.next(points) != PathSegment.Type.Move) return false
        repeat(3) { segment ->
            if (iterator.next(points) != PathSegment.Type.Cubic) return false
            for (point in 0..3) {
                val index = (segment * 3 + point) * 2
                cornerPoints[index] = points[point * 2] - size.width * 0.5f
                cornerPoints[index + 1] = size.height * 0.5f - points[point * 2 + 1]
            }
        }
        return true
    }
}
