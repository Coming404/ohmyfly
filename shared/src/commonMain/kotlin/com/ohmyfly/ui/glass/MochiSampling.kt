// 在同一离屏区域内构造低通金字塔，原始层与各级模糊由共用光学着色器选择。
package com.ohmyfly.ui.glass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.pow
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.RuntimeShader
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect

/** 每级尺寸按二次幂对齐，避免奇数尺寸在滚动时改变采样中心。 */
internal data class MochiSampling(
    val extent: Size, val inset: Size, val levels: Int,
    val foregroundOrigin: Size, val foregroundSize: Size,
) {
    fun uniforms(shader: RuntimeShader) {
        shader.setFloatUniform("sampleExtent", extent.width, extent.height)
        shader.setFloatUniform("sampleInset", inset.width, inset.height)
        shader.setFloatUniform("maxLod", levels.toFloat())
        shader.setFloatUniform("foregroundOrigin", foregroundOrigin.width, foregroundOrigin.height)
        shader.setFloatUniform("foregroundSize", foregroundSize.width, foregroundSize.height)
    }
}

/** 首级直接从背景构造，后续逐级低通；每个效果拥有独立缓存键和输入图像。 */
internal fun BackdropEffectScope.mochiSampling(
    radiusDp: Float, reachDp: Float, packed: MochiBackdrop? = null,
): MochiSampling {
    val pixelsPerDp = 1.dp.toPx()
    val levels = ceil(log2((radiusDp * pixelsPerDp).coerceAtLeast(2f))).toInt()
    val alignment = 2f.pow(levels)
    val reach = reachDp * pixelsPerDp
    val extent = Size(
        ceil((size.width + reach * 2f) / alignment) * alignment,
        ceil((size.height + reach * 2f) / alignment) * alignment,
    )
    val inset = Size((extent.width - size.width) / 2f, (extent.height - size.height) / 2f)
    val gutter = MochiRegularParameters.SampleGutterPx
    val rowWidth = extent.width * (1f - 2f.pow(-levels)) + gutter * (levels - 1)
    val atlasWidth = maxOf(extent.width, rowWidth)
    val foregroundOrigin = Size(0f, extent.height * 1.5f + gutter)
    val foregroundSize = if (packed == null) Size.Zero else size
    val atlasHeight = foregroundOrigin.height + maxOf(foregroundSize.height, 1f)
    padding = ceil(maxOf(padding, inset.width, inset.height,
        (atlasWidth - size.width) / 2f, (atlasHeight - size.height) / 2f))
    val frame = MochiSampling(extent, inset, levels, foregroundOrigin, foregroundSize)
    packed?.sampling = frame
    // 不降采样原始层；低频分支从图集获取，字形和折射细节仍保持设备像素精度。
    downscaleFactor = 1
    for (level in 1..levels) {
        // 打包分支已把背景摆进图集；首级直接读图集零原点，不能重复叠加内边距。
        val sourceOrigin = if (packed == null) Size(padding - inset.width, padding - inset.height) else Size.Zero
        runtimeShaderEffect("MochiPyramid$level", MOCHI_DOWNSAMPLE_SHADER, "content") {
            setFloatUniform("sampleExtent", extent.width, extent.height)
            setFloatUniform("sampleGutter", gutter)
            setFloatUniform("sourceOrigin", sourceOrigin.width, sourceOrigin.height)
            setFloatUniform("foregroundOrigin", foregroundOrigin.width, foregroundOrigin.height)
            setFloatUniform("foregroundSize", foregroundSize.width, foregroundSize.height)
            setFloatUniform("level", level.toFloat())
        }
    }
    return frame
}

/** 图集首行保留原图，第二行从左到右排列逐次减半的层级。 */
internal const val MOCHI_LEVEL_GEOMETRY = """
uniform float2 sampleExtent;
uniform float sampleGutter;
uniform float2 foregroundOrigin;
uniform float2 foregroundSize;
float4 mipRect(float lod) {
    float scale = exp2(-lod);
    float2 origin = lod < 0.5 ? float2(0.0) :
        float2(sampleExtent.x * (1.0 - 2.0 * scale) + sampleGutter * (lod - 1.0),
               sampleExtent.y + sampleGutter);
    return float4(origin, sampleExtent * scale);
}
float2 mipClamp(float2 uv, float4 bounds) {
    return bounds.xy + clamp(uv, float2(0.5), bounds.zw - 0.5);
}
"""

// 各级使用完整的二乘二覆盖低通，不把远处孤立样点冒充模糊。
private const val MOCHI_DOWNSAMPLE_SHADER = """
uniform shader content;
uniform float2 sourceOrigin;
uniform float level;
""" + MOCHI_LEVEL_GEOMETRY + """
half4 main(float2 coord) {
    float4 target = mipRect(level);
    float2 local = coord - target.xy;
    if (local.x >= 0.0 && local.y >= 0.0 && local.x < target.z && local.y < target.w) {
        float4 previous = mipRect(level - 1.0);
        if (level < 1.5) previous.xy = sourceOrigin;
        float2 center = local * 2.0;
        return (content.eval(mipClamp(center + float2(-0.5, -0.5), previous))
            + content.eval(mipClamp(center + float2(0.5, -0.5), previous))
            + content.eval(mipClamp(center + float2(-0.5, 0.5), previous))
            + content.eval(mipClamp(center + float2(0.5, 0.5), previous))) * 0.25;
    }
    if (level < 1.5) {
        float2 glyph = coord - foregroundOrigin;
        if (glyph.x >= 0.0 && glyph.y >= 0.0 && glyph.x < foregroundSize.x && glyph.y < foregroundSize.y) {
            return content.eval(coord);
        }
        if (coord.x < sampleExtent.x && coord.y < sampleExtent.y) {
            return content.eval(sourceOrigin + coord);
        }
        return half4(0.0);
    }
    return content.eval(coord);
}
"""

/** 按真实过滤尺度插值相邻层级，所有距离先由 dp 换算到原始纹理像素。 */
internal const val MOCHI_SAMPLE_FUNCTIONS = MOCHI_LEVEL_GEOMETRY + """
uniform float2 sampleInset;
uniform float maxLod;
float3 sampleGlass(float2 uv, float radius) {
    float r = max(radius * density, 0.0);
    float lod = clamp(log2(r < 2.0 ? r * 0.5 + 1.0 : r), 0.0, maxLod);
    float lo = floor(lod);
    float hi = min(lo + 1.0, maxLod);
    float4 a = float4(content.eval(mipClamp(uv * exp2(-lo), mipRect(lo))));
    float4 c = a;
    if (lod > lo) {
        float4 b = float4(content.eval(mipClamp(uv * exp2(-hi), mipRect(hi))));
        c = mix(a, b, lod - lo);
    }
    return c.rgb / max(c.a, 0.0001);
}
"""
