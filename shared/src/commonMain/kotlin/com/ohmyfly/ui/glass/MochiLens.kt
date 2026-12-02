// 导航选中透镜的两瓣共享距离场，拖动时连续融合，释放后收敛为单胶囊。
package com.ohmyfly.ui.glass

internal data class MochiLensState(
    val center: Float, val trailingCenter: Float, val width: Float, val press: Float,
)

internal const val MOCHI_LENS_FUNCTIONS = """
uniform float4 lensState;
uniform float lensInset;
float lensDistance(float2 p) {
    float width = size.x * lensState.z;
    float radius = (size.y - 2.0 * lensInset) * 0.5;
    float2 halfLens = float2(width * 0.5, radius);
    float center = (lensState.x - 0.5) * size.x;
    float tail = (lensState.y - 0.5) * size.x;
    float separation = abs(center - tail);
    float a = glassBoundary(p - float2(center, 0.0), halfLens, -min(radius, halfLens.x)).z;
    float b = glassBoundary(p - float2(tail, 0.0), halfLens, -min(radius, halfLens.x)).z;
    float k = min(separation, 8.0 * density) * lensState.w;
    if (k < 0.001) return a;
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}
float3 lensBoundary(float2 p) {
    float d = lensDistance(p);
    float e = max(density * 0.25, 0.5);
    float2 n = float2(lensDistance(p + float2(e, 0.0)) - lensDistance(p - float2(e, 0.0)),
        lensDistance(p + float2(0.0, e)) - lensDistance(p - float2(0.0, e)));
    return float3(n / max(length(n), 0.001), d / density);
}
float2 lensDisplacement(float3 boundary) {
    float depth = min(height * 0.25, 16.0);
    return mochiBevel(-depth * lensState.w, 1.0 / depth, boundary.z) * boundary.xy * density;
}
"""
