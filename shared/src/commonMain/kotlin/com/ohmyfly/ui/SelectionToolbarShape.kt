// 选择工具栏使用统一 G2 外形，背景材质继续复用现有玻璃管线。
package com.ohmyfly.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.glass.GlassShape

internal object SelectionToolbarShape : GlassShape() {
    override val surface = AppCorners.shape(AppCorners.SelectionToolbar)

    // 光学采样采用相同半径，外轮廓的连续曲率由统一形状模块裁剪。
    override fun tile(size: Size, density: Density): Float =
        -minOf(with(density) { AppCorners.SelectionToolbar.toPx() }, size.minDimension / 2f)
}
