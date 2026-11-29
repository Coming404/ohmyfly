// 标准玻璃的浅深色参数与形状光学共用；跨端采样通过现有运行时着色器执行。
package com.ohmyfly.ui.glass

import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.colorControls
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect

internal object MochiRegularParameters {
    const val BlurDp = 8f
    const val SamplingReachDp = 64f
    const val SpacingDp = 8f
    const val PositionOmega = 12.9f
    const val SizeOmega = 11.9f
    const val Damping = 0.7f
    const val PressScale = 1.01875f
    val FaceDark = floatArrayOf(1.23633f, -0.2146f, -0.02156f, 0.125f, -0.06378f, 1.08594f, -0.02168f, 0.125f, -0.06384f, -0.21448f, 1.27832f, 0.125f)
    val FaceLight = floatArrayOf(0.86328f, -0.32617f, -0.03284f, 0.52002f, -0.09692f, 0.63379f, -0.03296f, 0.52002f, -0.09698f, -0.32617f, 0.92725f, 0.52002f)
}

/** 深色模式使用独立面色矩阵，不再把灰白填充覆盖在深色背景上。 */
internal fun BackdropEffectScope.mochiRegular(
    preset: GlassPreset, bridgeProgress: Float = -1f, bridgeScale: Float = 1f,
    bridgeTint: Color = Color.Transparent, rtl: Boolean = false,
) {
    val boundary = if (bridgeProgress < 0f) shape as? GlassShape
        ?: error("标准玻璃需要共享轮廓") else null
    val dark = preset.darkStyle
    padding = maxOf(padding, preset.effectSamplingReachDp.dp.toPx())
    if (!preset.convexLensEnabled) {
        colorControls(brightness = preset.brightness, saturation = preset.saturation)
        blur(preset.effectiveBlurDp.dp.toPx())
    }
    val scale = downscaleFactor.coerceAtLeast(1).toFloat()
    val pixelsPerDp = 1.dp.toPx() / scale
    val height = size.minDimension / 1.dp.toPx()
    val face = if (dark) MochiRegularParameters.FaceDark else MochiRegularParameters.FaceLight
    runtimeShaderEffect("MochiRegular", MOCHI_REGULAR_SHADER, "content") {
        setFloatUniform("size", size.width / scale, size.height / scale)
        setFloatUniform("offset", -padding / scale, -padding / scale)
        setFloatUniform("cornerTile", (boundary?.tile(size, this@mochiRegular) ?: -size.height / 2f) / scale)
        setFloatUniform("bridgeProgress", bridgeProgress)
        setFloatUniform("bridgeScale", bridgeScale)
        setFloatUniform("gap", MochiRegularParameters.SpacingDp * pixelsPerDp)
        setFloatUniform("rtl", if (rtl) 1f else 0f)
        setFloatUniform("regular", if (preset.convexLensEnabled) 1f else 0f)
        setFloatUniform("edgeAlpha", preset.highlightAlpha)
        val fill = if (preset.convexLensEnabled && !preset.surfaceAlphaIsExplicit) 0f else preset.effectiveSurfaceAlpha
        setFloatUniform("tint", bridgeTint.red, bridgeTint.green, bridgeTint.blue, fill)
        setFloatUniform("density", pixelsPerDp)
        setFloatUniform("height", height)
        setFloatUniform("dark", if (dark) 1f else 0f)
        setFloatUniform("blurRadius", preset.effectiveBlurDp)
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
uniform float4 face0;
uniform float4 face1;
uniform float4 face2;
""" + GLASS_BOUNDARY_SDF + NAVIGATION_BRIDGE_SDF + """
float ramp(float x, float a, float b) {
    return a == b ? step(a, x) : clamp((x-a)/(b-a), 0.0, 1.0);
}
float bevel(float amount, float inverseHeight, float d) {
    float t = clamp(inverseHeight * -d, 0.0, 1.0);
    return amount - clamp(sqrt((2.0-t)*t),0.0,1.0)*amount;
}
float3 sampleGlass(float2 uv, float radius) {
    float r = max(radius * density, 0.0);
    float4 c = float4(content.eval(uv)) * 0.25;
    c += (float4(content.eval(uv + float2(r,0))) + float4(content.eval(uv - float2(r,0)))
        + float4(content.eval(uv + float2(0,r))) + float4(content.eval(uv - float2(0,r)))) * 0.125;
    float q = r * 0.70710678;
    c += (float4(content.eval(uv + float2(q,q))) + float4(content.eval(uv + float2(q,-q)))
        + float4(content.eval(uv + float2(-q,q))) + float4(content.eval(uv - float2(q,q)))) * 0.0625;
    return c.rgb / max(c.a, 0.0001);
}
float blurAt(float d) {
    float a = clamp((height-64.0)/120.0, 0.0, 0.8);
    return a - (a*0.5*ramp(d,-height*0.5,-1.0)
        +(a*0.5-0.5)*ramp(d,-1.0,0.0)-0.5*step(0.0,d));
}
half4 main(float2 coord) {
    float2 p = coord + offset;
    float3 boundary = navigationBoundary(p);
    float coverage = bridgeCoverage(p,boundary.z);
    if (coverage <= 0.0) return half4(0.0);
    float d = boundary.z / density;
    float2 normal = boundary.xy;
    if (regular < 0.5) {
        float displacement = bevel(24.0,1.0/24.0,d)*density;
        float3 c = float3(content.eval(coord+displacement*normal).rgb);
        c = mix(c,tint.rgb,tint.a);
        return half4(half3(c*coverage),half(coverage));
    }
    float displacement = bevel(-min(height*0.5,60.0),1.0/min(20.0,height*0.25),d);
    float3 c = sampleGlass(coord + displacement * normal * density, blurRadius * blurAt(displacement+d));
    float bfRadius = 12.79688;
    float off = log2(bfRadius) * 0.25 * density;
    float3 bf = (sampleGlass(coord + float2(off),bfRadius)+sampleGlass(coord-float2(off),bfRadius))*0.5;
    float3 softened = mix(c, dark > 0.5 ? min(c,bf) : max(c,bf),0.8999);
    c = mix(softened,bf,0.5);
    if (d > -1.0) {
        float outer = bevel(max(height*0.25,16.0),1.0/max(height*0.2,16.0),d);
        c = mix(c,sampleGlass(coord+outer*normal*density,blurRadius*blurAt(outer+d)),ramp(d,-1.0,0.0)*0.6);
    }
    float lumaComp = dark > 0.5 ? clamp(0.4+(height-64.0)/160.0,0.4,0.65) : 0.06;
    float lum = dot(c,float3(0.212646484375,0.71533203125,0.07220458984375));
    float k = clamp(1.0-lum*lumaComp,0.0,1.0);
    float3 x = mix(float3(k*lum),k*c,(1.0-k)*0.300048828125+1.0);
    c = float3(dot(x,face0.xyz),dot(x,face1.xyz),dot(x,face2.xyz))+float3(face0.w,face1.w,face2.w);
    float fw = max((abs(normal.x)+abs(normal.y))/density,0.0001);
    float cov = clamp(0.5-d/fw,0.0,1.0);
    float edge = (1.0-cov)*clamp((0.5-d)/fw+0.5,0.0,1.0);
    float spread = dark > 0.5 ? 0.25879 : -0.27563;
    float2 light = clamp((float2(normal.x,-normal.x)-spread)/(1.0-spread),0.0,1.0)*edge;
    light /= 1.0+0.5*(1.0-light);
    c *= 1.0-0.25*(light.x+light.y)*edgeAlpha*(3.0-2.0*c);
    if (bridgeProgress >= 0.0) c = mix(c,tint.rgb,tint.a);
    return half4(half3(clamp(c,0.0,dark > 0.5 ? 1.12993 : 1.03106)*coverage),half(coverage));
}
"""
