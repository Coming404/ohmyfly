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
    panelHeight: Float = 0f,
    clippedTop: Float = 0f,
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
    // 抽屉采样层向上延伸，折射只覆盖底部可见的部分。
    val visibleSize = if (clippedTop > 0f) size.copy(height = size.height - clippedTop) else size
    val scaledSizeH = visibleSize.height / sf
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
        setFloatUniform("offset", -scaledPadding, -scaledPadding - clippedTop / sf)
        boundary.bindBoundary(this, visibleSize, boundaryDensity, sf)
        setFloatUniform("refractionHeight", scaledRefractionHeight)
        setFloatUniform("refractionAmount", if (inwardRefraction) scaledRefractionAmount else -scaledRefractionAmount)
        setFloatUniform("depthEffect", depthEffect)
        if (dispersionEnabled) {
            setFloatUniform("chromaticAberration", chromaticAberration)
            setFloatUniform("panelHeight", panelHeight / sf)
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
uniform float panelHeight;
$REFRACTION_BODY
    // 从镜片外缘向内量取折射带。上下内沿中段约在带宽的八成处，转角逐渐接回外壳。
    float band = depth / max(refractionHeight, 0.001);
    if (band >= 1.35) return content.eval(refractedCoord);
    float2 pos = abs(normalized);
    float shoulder = smoothstep(0.46, 0.70, pos.x);
    float vertical = smoothstep(0.38, 0.90, abs(boundary.y));
    float gap = halfSize.y - panelHeight * 0.5;
    float bend = vertical * smoothstep(0.0, 0.12, gap / refractionHeight) * depthEffect;
    float shift = max(0.0, refractionHeight * 0.80 - gap) * (1.0 - shoulder);
    float inset = halfSize.y - abs(centeredCoord.y);
    float arc = (inset - gap - shift) / refractionHeight;
    float lift = 1.0 - smoothstep(0.0, 0.52, max(arc, 0.0));
    float target = coord.y + sign(centeredCoord.y) * shift * lift + interiorOffset.y * (1.0 - lift);
    refractedCoord.y = mix(refractedCoord.y, target, bend);

    // 两侧贴近相邻图标，采样位移在外轮廓收敛到零，使跨越镜片的笔画保持连贯。
    float side = 1.0 - smoothstep(0.36, 0.77, pos.y);
    float join = smoothstep(0.0, 0.72, band);
    refractedCoord = mix(refractedCoord, coord + interiorOffset * join, side);
    float diagonal = clamp(2.0 * boundary.x * boundary.y, -1.0, 1.0);
    float fringe = smoothstep(0.04, 0.18, band) * (1.0 - smoothstep(0.24, 0.64, band));
    float prismWeight = fringe * abs(diagonal) * (1.0 - side);
    half4 color = content.eval(refractedCoord);
    if (prismWeight > 0.001) {
        float2 split = grad * refractionAmount * chromaticAberration * prismWeight;
        color.r = content.eval(refractedCoord + split).r;
        color.b = content.eval(refractedCoord - split).b;
    }

    // 用有宽度的明暗过渡表现弧面，内沿的反光向两端淡出，不再复制底栏轮廓。
    float3 rgb = float3(color.rgb);
    float inner = bend * (1.0 - shoulder);
    float glint = 1.0 - smoothstep(0.0, 0.15, abs(arc - 0.035));
    float shade = 1.0 - smoothstep(0.0, 0.37, abs(arc + 0.16));
    float roll = (1.0 - smoothstep(0.0, 0.64, band)) * depthEffect;
    rgb *= 1.0 - 0.075 * inner * shade - 0.042 * depthEffect * fringe;
    rgb += (float3(color.a) - rgb) * (0.12 * inner * glint + 0.13 * roll);
    float tint = prismWeight * chromaticAberration * 0.72;
    float3 prism = mix(float3(0.48, 0.87, 1.0), float3(1.0, 0.87, 0.50), 0.5 + 0.5 * diagonal);
    rgb = mix(rgb, prism * float(color.a), tint);
    return half4(half3(clamp(rgb, float3(0.0), float3(color.a))), color.a);
}
"""
