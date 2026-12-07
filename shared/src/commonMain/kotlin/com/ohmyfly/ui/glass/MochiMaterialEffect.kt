// 材质平台桥接约束图集输入与最终可见表面之间的采样边界。
package com.ohmyfly.ui.glass

import androidx.compose.ui.graphics.drawscope.DrawScope
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.RuntimeShader

/** 平台在需要时将完整图集绑定为独立输入，不让最终表面裁剪截断采样。 */
internal fun interface MochiMaterialRenderer {
    fun DrawScope.drawMaterial(drawAtlas: DrawScope.() -> Unit)
}

internal expect fun BackdropEffectScope.mochiMaterialEffect(
    backdrop: MochiBackdrop?,
    shaderString: String,
    uniforms: RuntimeShader.() -> Unit,
)
