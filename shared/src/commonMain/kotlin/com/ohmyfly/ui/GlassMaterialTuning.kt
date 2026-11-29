// 将三个通用预览滑块映射到升级前玻璃引擎的现有参数。
package com.ohmyfly.ui

import com.ohmyfly.settings.GlassMaterialSettings
import com.ohmyfly.ui.glass.GlassPreset
import com.ohmyfly.ui.glass.LiquidGlassParameters

/** 色片透明度控制表面填充，高光透明度控制旧引擎的扩散高光。 */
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
