// 将预览滑块映射到两种配方的表面填充、高光和背景过滤参数。
package com.ohmyfly.ui

import com.ohmyfly.settings.GlassMaterialSettings
import com.ohmyfly.ui.glass.GlassPreset
import com.ohmyfly.ui.glass.LiquidGlassParameters

/** 显式覆盖值按用户设置保留；Mochi 高光同时驱动边缘、漫反射和触点照明。 */
internal fun GlassPreset.withSettings(settings: GlassMaterialSettings, dark: Boolean): GlassPreset {
    val convex = settings.convexLensEnabled && liquidResponse
    return copy(
        darkStyle = dark,
        surfaceAlpha = settings.secondLayerAlpha ?: if (convex) 0f else surfaceAlpha,
        highlightAlpha = settings.thirdLayerAlpha ?: if (convex) 1f else highlightAlpha,
        blur = settings.blurRadiusDp ?: if (convex) com.ohmyfly.ui.glass.MochiRegularParameters.BlurDp else blur,

        convexLensEnabled = convex,
        blurIsExplicit = settings.blurRadiusDp != null,
        surfaceAlphaIsExplicit = settings.secondLayerAlpha != null,
        fillColor = null,
        lightAngleDegrees = null,
        directLightIntensity = LiquidGlassParameters.primaryLightIntensity,
        ambientLightIntensity = LiquidGlassParameters.secondaryLightIntensity,
    )
}
