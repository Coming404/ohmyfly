// 融球边界同时用于覆盖率和折射法线，本体交界不重复绘制。
package com.ohmyfly.ui.glass

internal const val NAVIGATION_BRIDGE_SDF = """
uniform float bridgeProgress;
uniform float bridgeScale;
uniform float gap;
uniform float rtl;
uniform float regular;
uniform float edgeAlpha;
uniform float4 tint;
float2 bridgeParts(float2 p) {
    float radius = size.y * 0.5;
    float width = size.x-size.y-gap;
    float x = rtl > 0.5 ? size.x-p.x : p.x;
    float2 q = float2(x,p.y);
    float da = glassBoundary(q-float2(width*0.5,radius),float2(width*0.5,radius),-radius).z;
    float db = length(q-float2(size.x-radius-gap*bridgeProgress,radius))-radius*bridgeScale;
    return float2(da,db);
}
float bridgeDistance(float2 p) {
    float2 parts = bridgeParts(p);
    float separation = max(gap*(1.0-bridgeProgress)-size.y*0.5*(bridgeScale-1.0),0.0);
    float proximity = 1.0-smoothstep(0.0,gap,separation);
    float k = max(gap*proximity,0.0001);
    float h = max(k-abs(parts.x-parts.y),0.0)/k;
    return min(parts.x,parts.y)-h*h*k*0.25;
}
float3 navigationBoundary(float2 p) {
    if (bridgeProgress < 0.0) return glassBoundary(p-size*0.5,size*0.5,cornerTile);
    float e = max(density*0.25,0.001);
    float2 n = float2(bridgeDistance(p+float2(e,0))-bridgeDistance(p-float2(e,0)),
        bridgeDistance(p+float2(0,e))-bridgeDistance(p-float2(0,e)));
    return float3(n/max(length(n),0.0001),bridgeDistance(p));
}
float bridgeCoverage(float2 p, float d) {
    if (bridgeProgress < 0.0) return 1.0;
    float2 parts = bridgeParts(p);
    float bodies = clamp(0.5-min(parts.x,parts.y),0.0,1.0);
    float merged = clamp(0.5-d,0.0,1.0);
    return clamp((merged-bodies)/max(1.0-bodies,0.0001),0.0,1.0);
}
"""
