// 导航专用连续曲率轮廓，裁剪与光学直接复用同一条路径。
package com.ohmyfly.ui.glass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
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

/** 单个表面缓存同一组几何数据。圆形按钮和空尺寸直接使用库提供的轮廓。 */
internal class ContinuousNavigationShape(
    private val inset: Dp = 0.dp,
    private val crown: Dp = LiquidGlassParameters.shellCrownDp.dp,
    private val shoulderShift: Float = 0f,
) : GlassShape() {
    private var opticalSize = Size.Unspecified
    private var opticalDensity = 0f
    private val cornerPoints = FloatArray(20)
    private var outline: Outline? = null
    private var hasCurve = false

    override val surface: Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
            contour(size, density)
    }

    /** 着色器缩采样只缩放最终坐标，不重新计算弓高和圆角。 */
    private fun contour(size: Size, density: Density): Outline {
        if (opticalSize == size && opticalDensity == density.density) return checkNotNull(outline)
        val radiusDp = with(density) { radius(size, density).toDp() }
        val base = RoundedRectangle(radiusDp, RoundedCornerStyle.Continuous)
            .createOutline(size, LayoutDirection.Ltr, density)
        hasCurve = base is Outline.Generic && updateCorner(base, size)
        val result = if (hasCurve && size.width > size.height && crown > 0.dp) {
            val span = (size.width - size.height) / size.height
            val weight = (span / LiquidGlassParameters.shoulderSpread).coerceIn(0f, 1f)
            val sag = with(density) { crown.toPx() } * weight
            // 以端点为锚横向收窄圆角，保持角段间的切向连续和外接尺寸。
            if (shoulderShift > 0f) {
                for (i in cornerPoints.indices step 2) {
                    cornerPoints[i] += (size.width * 0.5f - cornerPoints[i]) * shoulderShift
                }
            }
            curveShoulder(size.height * 0.5f, sag)
            Outline.Generic(crownedPath(size))
        } else base
        opticalSize = size
        opticalDensity = density.density
        outline = result
        return result
    }

    /** 长边抛物线与首段贝塞尔在接点匹配斜率和曲率，下一接点保持共切线。 */
    private fun curveShoulder(halfHeight: Float, sag: Float) {
        val p = cornerPoints
        val x = p[0]
        val dx = p[2] - x
        val end = p[4]
        val drop = minOf(sag, (halfHeight - p[7]) * 0.5f)
        val bow = drop / (x * (2f * end - x) + 3f * dx * dx)
        p[1] = halfHeight - bow * x * x
        p[3] = p[1] - 2f * bow * x * dx
        p[5] = halfHeight - drop
        p[7] = p[5] + (p[9] - p[5]) * (p[6] - end) / (p[8] - end)
    }

    /** 在本地坐标镜像三个角段，长边二次曲线的控制点位于两条端点切线的交点。 */
    private fun crownedPath(size: Size): Path = Path().apply {
        val p = cornerPoints
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        fun corner(sx: Float, sy: Float, reverse: Boolean) {
            fun x(i: Int) = cx + sx * p[if (reverse) 18 - i else i]
            fun y(i: Int) = cy + sy * p[if (reverse) 19 - i else i + 1]
            for (i in 2..14 step 6) cubicTo(x(i), y(i), x(i + 2), y(i + 2), x(i + 4), y(i + 4))
        }
        moveTo(cx + p[0], cy - p[1])
        corner(1f, -1f, false)
        lineTo(cx + p[18], cy + p[19])
        corner(1f, 1f, true)
        quadraticTo(cx, size.height + cy - p[1], cx - p[0], cy + p[1])
        corner(-1f, 1f, false)
        lineTo(cx - p[18], cy - p[19])
        corner(-1f, -1f, true)
        quadraticTo(cx, p[1] - cy, cx + p[0], cy - p[1])
        close()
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
        contour(size, density)
        shader.setFloatUniform("bottomTile", -size.minDimension * 0.5f / scale)
        if (!hasCurve) {
            shader.setFloatUniform("cornerTile", -size.minDimension * 0.5f / scale)
            shader.setFloatUniform("glassCorner", EmptyGlassCorner)
            return
        }
        shader.setFloatUniform("cornerTile", tile(size, density) / scale)
        shader.setFloatUniform("glassCorner", if (scale == 1f) cornerPoints
            else FloatArray(cornerPoints.size) { cornerPoints[it] / scale })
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
