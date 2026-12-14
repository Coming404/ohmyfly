// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package com.ohmyfly.ui.glass

// Adapted from Kyant0/AndroidLiquidGlass — https://github.com/Kyant0/AndroidLiquidGlass (Apache 2.0).

import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect

/**
 * Smooth-cubic refraction lens (OhMyFly boundary adaptation) with optional chromatic dispersion.
 *
 * @param chromaticAberration Strength of the rim chromatic dispersion. `0` disables the
 *  effect (cheaper non-dispersion shader is used). Typical values: `0.1` for subtle,
 *  `0.2` for Apple-pill-like, `0.3+` for pronounced rainbow halo. The dispersion offset
 *  scales with the refraction depth so it concentrates at the rim band's outer edge.
 */
internal fun BackdropEffectScope.lens(
    refractionHeight: Float,
    refractionAmount: Float,
    depthEffect: Float = 0f,
    chromaticAberration: Float = 0f,
    inwardRefraction: Boolean = false,
) {
    if (!isRuntimeShaderSupported()) return
    if (refractionHeight <= 0f || refractionAmount <= 0f) return

    // 最外侧色通道比基准折射坐标更远，双线性采样还需要留一个纹素。
    val reach = refractionAmount * (1f + chromaticAberration) + downscaleFactor.coerceAtLeast(1)
    padding = maxOf(padding, kotlin.math.ceil(reach))

    val boundary = shape as? GlassShape ?: error("Glass Lens requires the shared GlassShape boundary")

    val dispersionEnabled = chromaticAberration > 0f
    val shaderString =
        if (dispersionEnabled) {
            ROUNDED_RECT_REFRACTION_WITH_DISPERSION_SHADER
        } else {
            ROUNDED_RECT_REFRACTION_SHADER
        }
    val key = if (dispersionEnabled) "LiquidGlassLensDispersion" else "LiquidGlassLens"

    val sf = downscaleFactor.coerceAtLeast(1).toFloat()
    val scaledSizeW = size.width / sf
    val scaledSizeH = size.height / sf
    val scaledPadding = padding / sf
    val scaledRefractionHeight = refractionHeight / sf
    val scaledRefractionAmount = refractionAmount / sf
    val boundaryDensity = this

    runtimeShaderEffect(
        key = key,
        shaderString = shaderString,
        uniformShaderName = "content",
    ) {
        setFloatUniform("size", scaledSizeW, scaledSizeH)
        setFloatUniform("offset", -scaledPadding, -scaledPadding)
        boundary.bindBoundary(this, size, boundaryDensity, sf)
        setFloatUniform("refractionHeight", scaledRefractionHeight)
        setFloatUniform("refractionAmount", if (inwardRefraction) scaledRefractionAmount else -scaledRefractionAmount)
        setFloatUniform("depthEffect", depthEffect)
        if (dispersionEnabled) {
            setFloatUniform("chromaticAberration", chromaticAberration)
        }
    }
}

private const val REFRACTION_BODY = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float cornerTile;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

$GLASS_BOUNDARY_SDF


float circleMap(float x) {
    return 1.0 - sqrt(max(1.0 - x * x, 0.0));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float3 boundary = glassBoundary(centeredCoord, halfSize, cornerTile);
    float sd = boundary.z;
    if (depthEffect <= 0.0 && -sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float depth = -sd;
    float d = circleMap(clamp(1.0 - depth / refractionHeight, 0.0, 1.0)) * refractionAmount;
    float2 centerDir = centeredCoord / max(length(centeredCoord), 0.001);
    float2 normal = boundary.xy + depthEffect * centerDir;
    float2 grad = normal / max(length(normal), 0.001);
    float2 normalized = centeredCoord / max(halfSize, float2(0.001));
    float dome = max(1.0 - dot(normalized, normalized), 0.0);
    float interiorGain = clamp(abs(refractionAmount) / max(min(halfSize.x, halfSize.y), 0.001), 0.0, 0.3);
    float2 interiorOffset = -centeredCoord * (depthEffect * interiorGain * dome * 0.25);

    float2 refractedCoord = coord + d * grad + interiorOffset;
"""

private const val ROUNDED_RECT_REFRACTION_SHADER = """
$REFRACTION_BODY
    return content.eval(refractedCoord);
}
"""

private const val ROUNDED_RECT_REFRACTION_WITH_DISPERSION_SHADER = """
uniform float chromaticAberration;
$REFRACTION_BODY
    // 外壳上下沿经过镜片后向中心收进，越靠近两端越快回到原边缘。
    float2 pos = abs(normalized);
    float shoulder = smoothstep(0.38, 0.72, pos.x) * (1.0 - smoothstep(0.76, 1.0, pos.x));
    float vertical = smoothstep(0.42, 0.88, abs(boundary.y));
    float bend = vertical * (1.0 - smoothstep(0.44, 0.71, pos.x));
    float band = depth / max(refractionHeight, 0.001);
    float lift = smoothstep(0.0, 0.16, band) * (1.0 - smoothstep(0.58, 1.16, band));
    refractedCoord.y += boundary.y * bend * lift * refractionAmount * depthEffect * 0.42;

    // 只有边缘需要分色采样。中心直接保留原有的凸面放大。
    if (band >= 1.2) return content.eval(refractedCoord);
    float dispersionIntensity = chromaticAberration * (1.0 - smoothstep(0.0, 1.0, band));
    float2 dispersedCoord = (d + lift * refractionAmount * 0.55) * grad * dispersionIntensity;

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    // 亮带距外沿约为折射宽度的八成，横拖压低时沿同一曲线收窄。
    float inset = (halfSize.y - abs(centeredCoord.y)) / max(refractionHeight, 0.001);
    float arc = inset - (0.79 - 0.34 * smoothstep(0.43, 0.72, pos.x));
    float inner = bend * depthEffect;
    float glint = 1.0 - smoothstep(0.0, 0.15, abs(arc - 0.035));
    float shade = 1.0 - smoothstep(0.0, 0.40, abs(arc + 0.20));
    float3 rgb = float3(color.rgb) * (1.0 - 0.058 * inner * shade);
    rgb += (float3(color.a) - rgb) * (0.095 * inner * glint);

    // 低对比背景上的反光按法线方向冷暖互换，避免沿轮廓铺满彩色描边。
    float fringe = smoothstep(0.02, 0.18, band) * (1.0 - smoothstep(0.22, 0.66, band));
    float diagonal = clamp(2.0 * boundary.x * boundary.y, -1.0, 1.0);
    float tint = fringe * chromaticAberration * (0.26 * shoulder + 0.18 * abs(diagonal));
    float3 prism = mix(float3(0.48, 0.87, 1.0), float3(1.0, 0.87, 0.50), 0.5 + 0.5 * diagonal);
    rgb = mix(rgb, prism * float(color.a), tint);
    return half4(half3(clamp(rgb, float3(0.0), float3(color.a))), color.a);
}
"""
