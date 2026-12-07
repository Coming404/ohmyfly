// Android 使用现有运行时滤镜绑定，避免引入逐帧位图复制。
package com.ohmyfly.ui.glass

import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.RuntimeShader
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect

internal actual fun BackdropEffectScope.mochiMaterialEffect(
    backdrop: MochiBackdrop?,
    shaderString: String,
    uniforms: RuntimeShader.() -> Unit,
) {
    runtimeShaderEffect("MochiRegular", shaderString, "content", uniforms)
}
