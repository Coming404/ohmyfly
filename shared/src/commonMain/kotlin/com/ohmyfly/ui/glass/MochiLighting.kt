// Regular 的几何边光和按压照明共用同一法线与进度，外壳和薄镜片不再各用一套光源。
package com.ohmyfly.ui.glass

internal const val MOCHI_LIGHTING_UNIFORMS = """
uniform float press;
uniform float2 touch;
uniform float edgeAlpha;
uniform float thicknessGain;
uniform float pressLight;
"""

/** 窄峰定义边缘，宽漫反射带定义厚度；椭圆混合法线让长边到圆端连续过渡。 */
internal const val MOCHI_LIGHTING_FUNCTIONS = """
float3 mochiLight(float3 color, float2 p, float2 normal, float distanceDp, float strength, float2 lightSize) {
    float2 oval = float2(p.x, lightSize.x * p.y / max(lightSize.y, 0.001));
    float2 ovalNormal = oval / max(length(oval), 0.001);
    float2 n = normal + ovalNormal;
    n /= max(length(n), 0.001);
    float depth = -distanceDp;
    float fw = max((abs(n.x) + abs(n.y)) / density, 0.0001);
    float coverage = clamp(depth / fw + 0.5, 0.0, 1.0);
    float peakRamp = clamp(depth, 0.0, 1.0);
    float diffuseWidth = 8.0 * (1.0 + thicknessGain * press);
    float diffuseRamp = clamp(depth / diffuseWidth, 0.0, 1.0);
    float peak = coverage * ((peakRamp < 1.0 ? 0.25 : 0.0) + 0.75 * (1.0 - peakRamp))
        * clamp((1.0 - depth) / fw + 0.5, 0.0, 1.0);
    float diffuse = coverage * (1.0 - diffuseRamp)
        * clamp((diffuseWidth - depth) / fw + 0.5, 0.0, 1.0);
    float key = peak * clamp((n.y - 0.13049) / 0.86951, 0.0, 1.0);
    float fill = peak * clamp((-n.y - 0.13049) / 0.86951, 0.0, 1.0);
    float dk = diffuse * clamp((n.y - 0.59326) / 0.40674, 0.0, 1.0);
    float df = diffuse * clamp((-n.y - 0.59326) / 0.40674, 0.0, 1.0);
    float amount = (key + fill + dk / (1.0 + 11.336 * (1.0 - dk))
        + df / (1.0 + 11.336 * (1.0 - df))) * strength * edgeAlpha;
    float3 lit = clamp(1.0864 * (float3(
        dot(color, float3(1.1201, -0.18945, -0.018997)),
        dot(color, float3(-0.056305, 0.9873, -0.019104)),
        dot(color, float3(-0.056305, -0.18933, 1.1572))) + 0.14709), -0.75, 1.0859375);
    return clamp(mix(color, lit, amount), 0.0, 1.0);
}
float3 mochiPressLight(float3 color, float2 p) {
    float2 delta = (p - (touch - 0.5) * size) / max(size.y, 1.0);
    float glow = pressLight * press * edgeAlpha * exp(-0.5 * dot(delta, delta));
    return mix(color, float3(1.0), glow);
}
float mochiBevel(float amount, float inverseHeight, float distanceDp) {
    float t = clamp(inverseHeight * -distanceDp, 0.0, 1.0);
    return amount * (1.0 - sqrt((2.0 - t) * t));
}
"""
