// 玻璃表面与光学共用边界，导航使用连续曲率，圆形动作保留真圆。
package com.ohmyfly.ui.glass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import com.ohmyfly.shapes.continuousCorners

/** 表面路径与光学参数由同一形状提供。 */
internal abstract class GlassShape : Shape {
    abstract val surface: Shape
    abstract fun tile(size: Size, density: Density): Float

    // 对称玻璃上下沿半径相同，抽屉贴底时独立收起下沿。
    open fun bottomTile(size: Size, density: Density): Float = tile(size, density)

    /** 圆形控件复用原来的解析距离场，不进入导航曲线求解。 */
    open fun bindBoundary(
        shader: top.yukonga.miuix.kmp.blur.RuntimeShader,
        size: Size, density: Density, scale: Float = 1f,
    ) {
        shader.setFloatUniform("cornerTile", tile(size, density) / scale)
        shader.setFloatUniform("bottomTile", bottomTile(size, density) / scale)
        shader.setFloatUniform("glassCorner", EmptyGlassCorner)
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        surface.createOutline(size, layoutDirection, density)
}

/** 抽屉由连续圆角裁剪，窄带折射以对应位置的圆角半径估算法线。 */
internal class SheetGlassShape(private val top: Dp, private val bottom: Dp) : GlassShape() {
    override val surface = continuousCorners(top, top, bottom, bottom)
    override fun tile(size: Size, density: Density) = -with(density) { top.toPx() }.coerceAtMost(size.minDimension / 2f)
    override fun bottomTile(size: Size, density: Density) = -with(density) { bottom.toPx() }.coerceAtMost(size.minDimension / 2f)
}

internal val EmptyGlassCorner = FloatArray(20)

/** 高光和折射按形状选择同源连续轮廓或原有胶囊距离场。 */
internal const val GLASS_BOUNDARY_SDF = """
$CONTINUOUS_GLASS_BOUNDARY
uniform float bottomTile;
float3 glassBoundary(float2 p, float2 halfSize, float tile) {
    if (tile > 0.0) return continuousGlassBoundary(p, halfSize);
    float radius = p.y > 0.0 ? -bottomTile : -tile;
    float2 extent = halfSize - radius;
    float2 delta = p - clamp(p, -extent, extent);
    float d = length(delta);
    return float3(delta / max(d, 0.001), d - radius);
}
"""
