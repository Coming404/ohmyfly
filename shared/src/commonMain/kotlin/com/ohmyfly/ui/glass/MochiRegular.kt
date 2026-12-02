// 标准玻璃的浅深色参数与形状光学共用；跨端采样通过现有运行时着色器执行。
package com.ohmyfly.ui.glass

import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect

internal object MochiRegularParameters {
    const val BlurDp = 8f
    const val BackFaceRadiusDp = 12.79688f
    const val SampleGutterPx = 2f
    const val SampleGuardDp = 2f
    const val PressedScale = 1.01875f
    const val ThicknessGain = 0.12f
    const val PressLight = 0.33f
    val FaceDark = floatArrayOf(1.23633f, -0.2146f, -0.02156f, 0.125f, -0.06378f, 1.08594f, -0.02168f, 0.125f, -0.06384f, -0.21448f, 1.27832f, 0.125f)
    val FaceLight = floatArrayOf(0.86328f, -0.32617f, -0.03284f, 0.52002f, -0.09692f, 0.63379f, -0.03296f, 0.52002f, -0.09698f, -0.32617f, 0.92725f, 0.52002f)
}

/** 深色模式使用独立面色矩阵，不再把灰白填充覆盖在深色背景上。 */
internal fun BackdropEffectScope.mochiRegular(
    preset: GlassPreset, pressProgress: Float, touch: androidx.compose.ui.geometry.Offset,
    packed: MochiBackdrop? = null, reveal: Float = 1f, contentOpacity: Float = 1f,
    highContrast: Boolean = false, lens: MochiLensState? = null, group: MochiGroupState? = null,
) {
    val boundary = shape as? GlassShape ?: error("标准玻璃需要共享轮廓")
    val dark = preset.darkStyle
    val pixelsPerDp = 1.dp.toPx()
    val inset = if (packed == null) 0f else MochiEnvironmentParameters.ShadowOutsetDp.dp.roundToPx().toFloat()
    val bodySize = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
    val bodies = group?.bodies?.values?.toList().orEmpty()
    val height = (group?.targets?.values?.minOfOrNull { minOf(it.width, it.height) }
        ?: bodySize.minDimension) / pixelsPerDp
    val blur = preset.effectiveBlurDp
    val environmentRadius = maxOf(MochiRegularParameters.BackFaceRadiusDp, height * 0.35f)
    val radius = maxOf(blur, environmentRadius)
    val outerReach = maxOf(height * 0.25f, 16f) * (1f + MochiRegularParameters.ThicknessGain)
    val sampling = mochiSampling(radius, outerReach + radius + MochiRegularParameters.SampleGuardDp, packed)
    mochiEnvironment(sampling, bodySize, inset, environmentRadius)
    val face = MochiRegularParameters.FaceLight
    val darkFace = MochiRegularParameters.FaceDark
    runtimeShaderEffect("MochiRegular", MOCHI_REGULAR_SHADER, "content") {
        setFloatUniform("size", bodySize.width, bodySize.height)
        setFloatUniform("offset", -padding - inset, -padding - inset)
        setFloatUniform("surfaceInset", inset)
        setFloatUniform("cornerTile", boundary.tile(size, this@mochiRegular))
        setFloatUniform("edgeAlpha", preset.highlightAlpha)
        setFloatUniform("density", pixelsPerDp)
        setFloatUniform("height", height)
        setFloatUniform("dark", if (dark) 1f else 0f)
        setFloatUniform("blurRadius", blur)
        setFloatUniform("backFaceRadius", MochiRegularParameters.BackFaceRadiusDp)
        setFloatUniform("sampleGutter", MochiRegularParameters.SampleGutterPx)
        setFloatUniform("press", pressProgress.coerceIn(0f, 1f))
        setFloatUniform("touch", touch.x, touch.y)
        setFloatUniform("thicknessGain", MochiRegularParameters.ThicknessGain)
        setFloatUniform("pressLight", MochiRegularParameters.PressLight)
        setFloatUniform("adaptive", if (packed == null) 0f else 1f)
        setFloatUniform("appearanceRange", MochiEnvironmentParameters.AppearanceLow, MochiEnvironmentParameters.AppearanceHigh)
        setFloatUniform("environmentRadius", environmentRadius)
        setFloatUniform("reveal", reveal.coerceIn(0f, 1f))
        setFloatUniform("contentOpacity", contentOpacity.coerceIn(0f, 1f) * reveal.coerceIn(0f, 1f))
        setFloatUniform("contrast", if (highContrast) 1f else 0f)
        setFloatUniform("shadowRadius", MochiEnvironmentParameters.ShadowRadiusDp)
        setFloatUniform("shadowOffset", MochiEnvironmentParameters.ShadowOffsetDp)
        setFloatUniform("haloRadius", MochiEnvironmentParameters.ForegroundHaloDp * pixelsPerDp)
        setFloatUniform("fillAlpha", preset.effectiveSurfaceAlpha)
        setFloatUniform("groupEnabled", if (group == null) 0f else 1f)
        setFloatUniform("groupCount", bodies.size.toFloat())
        setFloatUniform("mergeDistance", MochiEnvironmentParameters.MergeDistanceDp * pixelsPerDp)
        bodies.forEachIndexed { index, rect ->
            val bounds = floatArrayOf(rect.left, rect.top, rect.width, rect.height)
            setFloatUniform("groupBody$index", bounds)
        }
        for (index in bodies.size until 4) setFloatUniform("groupBody$index", floatArrayOf(0f, 0f, 0f, 0f))
        setFloatUniform("lensInset", com.ohmyfly.ui.ChromeMetrics.NavigationSelectionInset.value * pixelsPerDp)
        setFloatUniform("lensState", lens?.center ?: 0.5f, lens?.trailingCenter ?: 0.5f,
            lens?.width ?: 0f, lens?.press ?: 0f)
        sampling.uniforms(this)
        setFloatUniform("darkFace0", darkFace[0], darkFace[1], darkFace[2], darkFace[3])
        setFloatUniform("darkFace1", darkFace[4], darkFace[5], darkFace[6], darkFace[7])
        setFloatUniform("darkFace2", darkFace[8], darkFace[9], darkFace[10], darkFace[11])
        setFloatUniform("face0", face[0], face[1], face[2], face[3])
        setFloatUniform("face1", face[4], face[5], face[6], face[7])
        setFloatUniform("face2", face[8], face[9], face[10], face[11])
    }
}

// 面色、内外折射、背面柔化与边光顺序保持一致；采样在共享背景纹理上完成。
private const val MOCHI_REGULAR_SHADER = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float cornerTile;
uniform float density;
uniform float height;
uniform float dark;
uniform float blurRadius;
uniform float backFaceRadius;
uniform float4 face0;
uniform float4 face1;
uniform float4 face2;
uniform float reveal;
uniform float fillAlpha;
""" + GLASS_BOUNDARY_SDF + MOCHI_LIGHTING_UNIFORMS + MOCHI_LIGHTING_FUNCTIONS + MOCHI_SAMPLE_FUNCTIONS + MOCHI_ENVIRONMENT_FUNCTIONS + MOCHI_LENS_FUNCTIONS + MOCHI_GROUP_FUNCTIONS + """
float ramp(float x, float a, float b) {
    return a == b ? step(a, x) : clamp((x-a)/(b-a), 0.0, 1.0);
}
float blurAt(float d) {
    float a = clamp((height-64.0)/120.0, 0.0, 0.8);
    return a - (a*0.5*ramp(d,-height*0.5,-1.0)
        +(a*0.5-0.5)*ramp(d,-1.0,0.0)-0.5*step(0.0,d));
}
half4 main(float2 coord) {
    float2 p = coord + offset - size * 0.5;
    float3 boundary = materialBoundary(p);
    float d = boundary.z / density;
    float2 normal = boundary.xy;
    float3 signal = environmentSignal();
    float appearance = materialAppearance(signal);
    float2 uv = coord + offset + surfaceInset + sampleInset;
    float3 lens = lensState.z > 0.0 ? lensBoundary(p) : float3(0.0, 0.0, 1e5);
    float2 lensOffset = lens.z < 0.0 ? lensDisplacement(lens) : float2(0.0);
    uv += lensOffset;
    float gain = (1.0 + thicknessGain * press) * reveal;
    float displacement = mochiBevel(-min(height*0.5,60.0)*gain,1.0/min(20.0,height*0.25),d);
    float3 c = sampleGlass(uv + displacement * normal * density, blurRadius * blurAt(displacement+d));
    float off = log2(backFaceRadius) * 0.25 * density;
    float3 bf = (sampleGlass(uv + float2(off),backFaceRadius)+sampleGlass(uv-float2(off),backFaceRadius))*0.5;
    float3 softened = mix(c, mix(max(c,bf), min(c,bf), appearance),0.8999);
    c = mix(softened,bf,0.5);
    if (d > -1.0) {
        float outer = mochiBevel(max(height*0.25,16.0)*gain,1.0/max(height*0.2,16.0),d);
        c = mix(c,sampleGlass(uv+outer*normal*density,blurRadius*blurAt(outer+d)),ramp(d,-1.0,0.0)*0.6);
    }
    c = regularFace(c, appearance);
    c = mix(c, float3(appearance > 0.5 ? 0.06 : 0.96), max(fillAlpha, contrast * 0.85));
    float fw = max((abs(normal.x)+abs(normal.y))/density,0.0001);
    float cov = clamp(0.5-d/fw,0.0,1.0);
    float edge = (1.0-cov)*clamp((0.5-d)/fw+0.5,0.0,1.0);
    float spread = mix(-0.27563, 0.25879, appearance);
    float2 light = clamp((float2(normal.x,-normal.x)-spread)/(1.0-spread),0.0,1.0)*edge;
    light /= 1.0+0.5*(1.0-light);
    c *= 1.0-0.25*(light.x+light.y)*edgeAlpha*(3.0-2.0*c);
    c = mochiPressLight(c, p);
    c = mochiLight(c, groupEnabled > 0.5 ? normal : p, normal, d, reveal,
        groupEnabled > 0.5 ? float2(1.0) : size);
    if (lens.z < 0.5) {
        float lensCoverage = clamp(0.5 - lens.z * density, 0.0, 1.0);
        c = mix(c, float3(appearance > 0.5 ? 1.0 : 0.0), lensCoverage * 0.08 * (1.0 - lensState.w));
        c = mochiLight(c, p - float2((lensState.x - 0.5) * size.x, 0.0), lens.xy, lens.z, lensState.w,
            float2(size.x * lensState.z, size.y - 2.0 * lensInset));
    }
    float shifted = groupDistance(p - float2(0.0, shadowOffset * density)) / density;
    float shadow = exp(-0.5 * pow(max(shifted, 0.0) / shadowRadius, 2.0)) *
        (0.08 + 0.22 * signal.y + 0.08 * (1.0 - signal.x)) * reveal;
    float coverage = adaptive > 0.5 ? cov : 1.0;
    float4 surface = float4(clamp(c, 0.0, 1.0) * coverage, coverage + shadow * (1.0 - coverage));
    surface = mix(float4(0.0), surface, reveal);
    if (coverage > 0.0 || groupEnabled > 0.5) surface = mochiForeground(surface, coord + offset + surfaceInset + lensOffset, signal, appearance, coverage);
    return half4(surface);
}
"""
