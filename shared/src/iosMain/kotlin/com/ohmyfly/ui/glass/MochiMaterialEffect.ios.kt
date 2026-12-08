// iOS 以完整图集作为独立 Shader 输入，避免可见表面裁掉跨区域采样。
package com.ohmyfly.ui.glass

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.skiaImageFilter
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.impl.use
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.RuntimeShader
import top.yukonga.miuix.kmp.blur.asBrush
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect

internal actual fun BackdropEffectScope.mochiMaterialEffect(
    backdrop: MochiBackdrop?,
    shaderString: String,
    uniforms: RuntimeShader.() -> Unit,
) {
    if (backdrop == null) {
        runtimeShaderEffect("MochiRegular", shaderString, "content", uniforms)
        return
    }
    // 每个宿主持有自己的可变着色器，不能捕获上游跨表面复用的缓存实例。
    val shader = backdrop.materialShader ?: RuntimeShader(shaderString).also { backdrop.materialShader = it }
    shader.uniforms()
    backdrop.materialRenderer = MochiPictureRenderer(renderEffect, shader)
    renderEffect = null
}

private class MochiPictureRenderer(
    private val atlasEffect: RenderEffect?,
    private val material: RuntimeShader,
) : MochiMaterialRenderer {
    override fun DrawScope.drawMaterial(drawAtlas: DrawScope.() -> Unit) {
        val bounds = Rect.makeWH(size.width, size.height)
        PictureRecorder().use { recorder ->
            val canvas = recorder.beginRecording(bounds)
            Paint().use { paint ->
                paint.imageFilter = atlasEffect?.skiaImageFilter
                canvas.saveLayer(bounds, paint)
                draw(this, layoutDirection, canvas.asComposeCanvas(), size, drawContext.graphicsLayer, drawAtlas)
                canvas.restore()
            }
            recorder.finishRecordingAsPicture().use { picture ->
                // PictureShader 先生成完整图集；最终 shader 的可见边界不再裁掉低通层和统计像素。
                picture.makeShader(FilterTileMode.DECAL, FilterTileMode.DECAL, FilterMode.LINEAR,
                    tileRect = bounds).use { atlas ->
                    material.setInputShader("content", atlas.asComposeShader())
                    drawRect(material.asBrush())
                }
            }
        }
    }
}
