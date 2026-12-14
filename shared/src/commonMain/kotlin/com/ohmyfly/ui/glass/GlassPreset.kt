// 液态玻璃参数统一在此维护，设置页只覆盖已开放的可调项。
package com.ohmyfly.ui.glass

import androidx.compose.ui.graphics.Color
import com.ohmyfly.settings.MaterialMode
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported

internal data class GlassPreset(
    val blur: Float,
    val saturation: Float,
    val brightness: Float,
    val surfaceAlpha: Float,
    val highlightAlpha: Float,
    val highlightBlur: Float,
    val liquidResponse: Boolean = false,
    val chromaticAberration: Float = LiquidGlassParameters.pressChromaticAberration,
    val samplingReachDp: Float = LiquidGlassParameters.samplingReachDp,
    val blurIsExplicit: Boolean = false,
    val fillColor: Color? = null,
    val lightAngleDegrees: Float? = null,
    val darkStyle: Boolean = false,
    val directLightIntensity: Float = 1f,
    val ambientLightIntensity: Float = LiquidGlassParameters.secondaryLightIntensity,
) {
    val effectiveBlurDp: Float
        get() = if (blurIsExplicit) blur else if (liquidResponse) {
            LiquidGlassParameters.meloxBlurDp
        } else blur

    val effectiveSurfaceAlpha: Float
        get() = surfaceAlpha

    val effectiveSurfaceColor: Color?
        get() = fillColor

    val effectiveChromaticAberration: Float
        get() = chromaticAberration

}

/** 常态与按压配方共用的 Melox 参数。 */
internal object LiquidGlassParameters {
    const val blurRadiusDp = 2f
    const val meloxBlurDp = 2f
    // 静止时保留中性选中底，抬起的镜片在原有底栏上采样。
    const val selectedContentScale = 1.045f
    const val selectionFillAlpha = 0.085f
    val selectionDarkColor = Color(0xFF909090)
    const val selectionDarkFillAlpha = 0.26f
    const val selectionPressedTintAlpha = 0.045f
    const val selectionDarkPressedTintAlpha = 0.075f
    const val selectionWidthGrowthDp = 10f
    const val selectionOverflowDp = 7f
    const val selectionPressedAspectRatio = 1.24f
    const val selectionLiftDp = 3f
    const val selectionLiftBlurDp = 8f
    const val selectionLiftAlpha = 0.13f
    const val panelShadowDp = 8f
    const val panelShadowAlpha = 0.055f
    const val panelDarkShadowAlpha = 0.14f
    const val panelTravelDp = 5f
    const val panelLightTintAlpha = 0.22f
    const val panelDarkTintAlpha = 0.20f
    // 长条的弓高保持亚像素量级，短镜片按压后更饱满，横拖时收平。
    const val shellCrownDp = 0.32f
    const val restCrownDp = 0.72f
    const val liftCrownDp = 1.24f
    const val dragCrownDp = 0.52f
    const val shoulderSpread = 0.30f
    const val liftShoulderShift = 0.24f
    const val dragShoulderShift = 0.04f
    const val rimWidthDp = 0.44f
    const val rimLightAlpha = 0.065f
    const val rimLightEndAlpha = 0.30f
    const val rimDarkAlpha = 0.09f
    const val rimDarkEndAlpha = 0.23f
    const val rimPressedAlphaGain = 1.12f
    const val innerGlintDp = 0.65f
    const val innerGlintAlpha = 0.40f
    const val darkGlintAlpha = 0.16f
    const val restRimStrength = 0.36f
    const val restHighlightGain = 0.28f
    const val restRefractionHeightDp = 3.5f
    const val restRefractionAmountDp = 1.15f
    val lightEdge = Color(0xFF171927)
    val darkEdge = Color(0xFFE2E6EF)
    const val selectionVelocityStretch = 0.15f
    const val selectionVelocityCompression = 0.16f
    const val fullStretchSpansPerSecond = 2.6f
    const val selectionHighlightGain = 0.74f
    const val selectionDispersionGain = 0.44f
    const val selectionLightOffsetDegrees = 90f
    const val surfaceRefractionHeightDp = 12f
    const val surfaceRefractionAmountDp = 18f
    const val pressRefractionHeightDp = 11f
    const val dragRefractionHeightDp = 5.5f
    const val pressRefractionAmountDp = 8f
    const val selectionShadowRadiusDp = 1f
    const val selectionShadowAlpha = 0.03f
    const val topBlurRadiusDp = 6f
    const val saturation = 1.5f
    const val brightness = 0f
    const val fillAlphaLight = 0f
    const val fillAlphaDark = 0f
    const val highlightAlpha = 0.75f
    const val highlightBlurDp = 2f
    const val pressChromaticAberration = 0.5f
    const val samplingReachDp = 40f
    const val highlightWidthDp = 1f
    const val highlightColorAlpha = 0.12f
    const val primaryLightIntensity = 1f
    const val secondaryLightIntensity = 0.4f
    const val primaryLightX = 0.5f
    const val primaryLightY = 0.7f
    const val primaryLightZ = -0.05f
    const val secondaryLightX = 0.5f
    const val secondaryLightY = 0.8f
    const val secondaryLightZ = -0.5f
    const val dualPeakHighlight = true
    const val panelLightOffsetDegrees = -45f
}

internal fun glassPreset(mode: MaterialMode, dark: Boolean): GlassPreset = when (mode) {
    MaterialMode.LiquidGlass -> GlassPreset(
        blur = LiquidGlassParameters.blurRadiusDp,
        saturation = LiquidGlassParameters.saturation,
        brightness = LiquidGlassParameters.brightness,
        surfaceAlpha = if (dark) LiquidGlassParameters.fillAlphaDark else LiquidGlassParameters.fillAlphaLight,
        highlightAlpha = LiquidGlassParameters.highlightAlpha,
        highlightBlur = LiquidGlassParameters.highlightBlurDp,
        liquidResponse = true,
        samplingReachDp = LiquidGlassParameters.samplingReachDp,
    )
    MaterialMode.Expressive -> GlassPreset(
        blur = 4f,
        saturation = 1f,
        brightness = 0f,
        surfaceAlpha = 0f,
        highlightAlpha = 0f,
        highlightBlur = 0f,
    )
}

internal fun glassEffectsEnabled(
    reduceTransparency: Boolean,
    shaderSupported: Boolean,
    systemReduceTransparency: Boolean,
): Boolean = !reduceTransparency && !systemReduceTransparency && shaderSupported

/** No silent unblurred transparency when RuntimeShader is unavailable. */
internal fun glassShaderSupported(): Boolean = isRuntimeShaderSupported()
