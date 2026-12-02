// 背景统计、表面适配与字形可读性在 GPU 内完成，无逐帧图像回读。
package com.ohmyfly.ui.glass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect

/** 背景统计只写一个图集像素，所有光学和字形分支复用它。 */
internal fun BackdropEffectScope.mochiEnvironment(frame: MochiSampling, body: Size, inset: Float, radius: Float) {
    runtimeShaderEffect("MochiEnvironment", MOCHI_ENVIRONMENT_SHADER, "content") {
        frame.uniforms(this)
        setFloatUniform("sampleGutter", MochiRegularParameters.SampleGutterPx)
        setFloatUniform("density", 1.dp.toPx())
        setFloatUniform("size", body.width, body.height)
        setFloatUniform("surfaceInset", inset)
        setFloatUniform("environmentRadius", radius)
    }
}

internal object MochiEnvironmentParameters {
    const val MergeDistanceDp = 12f
    const val ShadowOutsetDp = 12f
    const val ShadowRadiusDp = 4f
    const val ShadowOffsetDp = 2f
    const val AppearanceLow = 0.35f
    const val AppearanceHigh = 0.65f
    const val ForegroundHaloDp = 0.6f
}

/** 每个表面使用同一低频统计信号，防止一行字随其下每个像素各自反相。 */
internal const val MOCHI_ENVIRONMENT_FUNCTIONS = """
uniform float adaptive;
uniform float2 appearanceRange;
uniform float environmentRadius;
uniform float surfaceInset;
uniform float contentOpacity;
uniform float contrast;
uniform float shadowRadius;
uniform float shadowOffset;
uniform float haloRadius;
uniform float4 darkFace0;
uniform float4 darkFace1;
uniform float4 darkFace2;
float luminance(float3 c) { return dot(c, float3(0.2126, 0.7152, 0.0722)); }
float3 environmentSignal() {
    float2 uv = foregroundOrigin + float2(foregroundSize.x + 2.5, 0.5);
    return float3(content.eval(uv).rgb);
}
float materialAppearance(float3 signal) {
    float sampledAppearance = smoothstep(appearanceRange.x, appearanceRange.y, 1.0 - signal.x);
    float sampleStrength = adaptive * step(0.5, signal.z);
    return mix(dark, sampledAppearance, sampleStrength);
}
float3 regularFace(float3 c, float appearance) {
    float lumaComp = mix(0.06, clamp(0.4 + (height - 64.0) / 160.0, 0.4, 0.65), appearance);
    float lum = luminance(c);
    float k = clamp(1.0 - lum * lumaComp, 0.0, 1.0);
    float3 x = mix(float3(k * lum), k * c, (1.0 - k) * 0.300048828125 + 1.0);
    float4 m0 = mix(face0, darkFace0, appearance);
    float4 m1 = mix(face1, darkFace1, appearance);
    float4 m2 = mix(face2, darkFace2, appearance);
    return float3(dot(x, m0.xyz), dot(x, m1.xyz), dot(x, m2.xyz)) + float3(m0.w, m1.w, m2.w);
}
float4 glyphAt(float2 local) {
    if (local.x < 0.0 || local.y < 0.0 || local.x >= foregroundSize.x || local.y >= foregroundSize.y) return float4(0.0);
    return float4(content.eval(foregroundOrigin + local));
}
float3 adaptiveGlyph(float3 original, float ink) {
    float hi = max(original.r, max(original.g, original.b));
    float lo = min(original.r, min(original.g, original.b));
    float chroma = smoothstep(0.03, 0.12, hi - lo);
    float3 hue = original / max(hi, 0.001);
    float3 tinted = ink < 0.5 ? hue * 0.42 : mix(hue, float3(1.0), 0.5);
    return mix(float3(ink), tinted, chroma);
}
float4 mochiForeground(float4 surface, float2 local, float3 signal, float appearance, float coverage) {
    if (foregroundSize.x < 0.5) return surface;
    float3 restingFace = regularFace(float3(signal.x), appearance);
    restingFace = mix(restingFace, float3(appearance > 0.5 ? 0.06 : 0.96), max(fillAlpha, contrast * 0.85));
    float3 s = clamp(restingFace, 0.0, 1.0);
    float3 linear = mix(s / 12.92, pow((s + 0.055) / 1.055, float3(2.4)), step(float3(0.04045), s));
    float ink = luminance(linear) < 0.179 ? 1.0 : 0.0;
    float4 glyph = glyphAt(local);
    float3 original = glyph.rgb / max(glyph.a, 0.0001);
    float edge = max(max(glyphAt(local + float2(haloRadius, 0)).a, glyphAt(local - float2(haloRadius, 0)).a),
        max(glyphAt(local + float2(0, haloRadius)).a, glyphAt(local - float2(0, haloRadius)).a));
    // 复杂背景与明暗交界处增加细轮廓，语义颜色和字形本身仍保持一致。
    float glassCoverage = coverage;
    float halo = max(edge - glyph.a, 0.0) * max(signal.y, contrast) * contentOpacity * glassCoverage;
    surface = float4(float3(ink < 0.5 ? 1.0 : 0.0) * halo + surface.rgb * (1.0 - halo),
        halo + surface.a * (1.0 - halo));
    float alpha = glyph.a * contentOpacity;
    float3 glyphColor = mix(original, adaptiveGlyph(original, ink), glassCoverage);
    return float4(mix(surface.rgb, glyphColor, alpha), alpha + surface.a * (1.0 - alpha));
}
"""

// 同一组低通像素提供表面平均明度及局部复杂度，前景不参与统计。
internal const val MOCHI_ENVIRONMENT_SHADER = """
uniform shader content;
uniform float density;
uniform float2 size;
uniform float surfaceInset;
uniform float environmentRadius;
""" + MOCHI_SAMPLE_FUNCTIONS + """
half4 main(float2 coord) {
    float2 metadata = foregroundOrigin + float2(foregroundSize.x + 2.0, 0.0);
    if (coord.x < metadata.x || coord.x >= metadata.x + 1.0 ||
        coord.y < metadata.y || coord.y >= metadata.y + 1.0) return content.eval(coord);
    float sum = 0.0;
    float squares = 0.0;
    float validSamples = 0.0;
    for (int y = 0; y < 3; y++) {
        for (int x = 0; x < 3; x++) {
            float2 uv = sampleInset + surfaceInset + size * (float2(float(x), float(y)) * 0.3 + 0.2);
            float l = dot(sampleGlass(uv, environmentRadius), float3(0.2126, 0.7152, 0.0722));
            sum += l;
            squares += l * l;
            validSamples += step(0.5, content.eval(uv).a);
        }
    }
    float mean = sum / 9.0;
    float detail = clamp(sqrt(max(squares / 9.0 - mean * mean, 0.0)) * 4.0, 0.0, 1.0);
    return half4(half(mean), half(detail), half(validSamples / 9.0), 1.0);
}
"""
