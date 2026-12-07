// 原控件保持正常绘制，同时录制前景副本供同一宿主的材质采样。
package com.ohmyfly.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.blur.Backdrop

internal class MochiForeground(private val layer: GraphicsLayer) : Backdrop {
    private var origin: LayoutCoordinates? = null
    override val isCoordinatesDependent = true
    val modifier = Modifier.onGloballyPositioned { origin = it }.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawContent()
    }

    /** 消费者只在同一宿主中重放原尺寸字形，扩展画布的偏移由布局坐标决定。 */
    override fun DrawScope.drawBackdrop(
        density: Density, coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?, downscaleFactor: Int,
    ) {
        val source = origin ?: return
        val target = coordinates ?: return
        val offset = source.localPositionOf(target)
        translate(-offset.x, -offset.y) { drawLayer(layer) }
    }
}

@Composable
internal fun rememberMochiForeground(): MochiForeground {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MochiForeground(layer) }
}
