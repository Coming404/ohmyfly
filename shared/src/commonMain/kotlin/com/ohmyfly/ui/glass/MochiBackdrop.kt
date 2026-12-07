// 同一纹理中分离背景和前景，避免前景参与背景统计或被重复折射。
package com.ohmyfly.ui.glass

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.RuntimeShader

internal class MochiBackdrop(val source: Backdrop, val foreground: Backdrop) : Backdrop {
    override val isCoordinatesDependent = true
    var sampling: MochiSampling? = null
    var materialShader: RuntimeShader? = null
    var materialRenderer: MochiMaterialRenderer? = null

    /** 采样布局由同一绘制节点先计算，随后按其坐标重放两个独立图层。 */
    override fun DrawScope.drawBackdrop(
        density: Density, coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?, downscaleFactor: Int,
    ) {
        val frame = sampling ?: return
        val scope = density as BackdropEffectScope
        val atlas: DrawScope.() -> Unit = {
            clipRect(0f, 0f, frame.extent.width, frame.extent.height) {
                translate(frame.inset.width, frame.inset.height) {
                    with(source) { drawBackdrop(density, coordinates, layerBlock, 1) }
                }
            }
            val origin = frame.foregroundOrigin
            clipRect(origin.width, origin.height,
                origin.width + frame.foregroundSize.width, origin.height + frame.foregroundSize.height) {
                translate(origin.width, origin.height) {
                    with(foreground) { drawBackdrop(density, coordinates, layerBlock, 1) }
                }
            }
        }
        // Miuix 已平移 padding；图集和最终材质都使用离屏纹理的零原点。
        translate(-scope.padding, -scope.padding) {
            val renderer = materialRenderer
            if (renderer == null) atlas() else with(renderer) { drawMaterial(atlas) }
        }
    }
}
