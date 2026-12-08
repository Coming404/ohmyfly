// 将设置滑块映射到现有表面填充、高光和背景过滤参数。
package com.ohmyfly.ui

import com.ohmyfly.settings.GlassMaterialSettings
import com.ohmyfly.ui.glass.GlassPreset
import com.ohmyfly.ui.glass.LiquidGlassParameters

/** 用户显式设置的值优先，未设置时保留当前材质配方。 */
internal fun GlassPreset.withSettings(settings: GlassMaterialSettings, dark: Boolean): GlassPreset = copy(
    darkStyle = dark,
    surfaceAlpha = settings.secondLayerAlpha ?: surfaceAlpha,
    highlightAlpha = settings.thirdLayerAlpha ?: highlightAlpha,
    blur = settings.blurRadiusDp ?: blur,
    blurIsExplicit = settings.blurRadiusDp != null,
    fillColor = null,
    lightAngleDegrees = null,
    directLightIntensity = LiquidGlassParameters.primaryLightIntensity,
    ambientLightIntensity = LiquidGlassParameters.secondaryLightIntensity,
)
