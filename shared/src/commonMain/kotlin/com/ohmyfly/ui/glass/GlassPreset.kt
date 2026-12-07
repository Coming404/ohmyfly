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
    val convexLensEnabled: Boolean = false,
    val blurIsExplicit: Boolean = false,
    val surfaceAlphaIsExplicit: Boolean = false,
    val fillColor: Color? = null,
    val lightAngleDegrees: Float? = null,
    val darkStyle: Boolean = false,
    val directLightIntensity: Float = 1f,
    val ambientLightIntensity: Float = LiquidGlassParameters.secondaryLightIntensity,
) {
    val effectiveBlurDp: Float
        get() = if (blurIsExplicit) blur else if (liquidResponse) {
            if (convexLensEnabled) MochiRegularParameters.BlurDp else LiquidGlassParameters.meloxBlurDp
        } else blur

    val effectiveSurfaceAlpha: Float
        get() = if (surfaceAlphaIsExplicit) surfaceAlpha else if (convexLensEnabled) 0f else surfaceAlpha

    val effectiveSurfaceColor: Color?
        get() = fillColor

    val effectiveChromaticAberration: Float
        get() = chromaticAberration

}

/** 常态与按压配方共用的 Melox 参数。 */
internal object LiquidGlassParameters {
    const val blurRadiusDp = 2f
    const val meloxBlurDp = 2f
    const val recordingBlurDp = 4f
    const val selectionFillAlpha = 0.08f
    const val selectionDarkFillAlpha = 0.38f
    const val selectionPressedTintAlpha = 0.015f
    const val selectionDarkPressedTintAlpha = 0.06f
    const val selectionWidthGrowthDp = 24f
    const val selectionOverflowDp = 4f
    const val selectionPressedAspectRatio = 1.55f
    const val rimWidthDp = 0.6f
    const val rimLightAlpha = 0.10f
    const val rimLightEndAlpha = 0.27f
    const val rimDarkAlpha = 0.07f
    const val rimDarkEndAlpha = 0.18f
    const val rimPressedAlphaGain = 1.2f
    const val rimInnerInsetDp = 1.2f
    const val rimInnerLightAlpha = 0.45f
    const val rimInnerDarkAlpha = 0.16f
    const val selectionVelocityStretch = 0.08f
    const val selectionVelocityCompression = 0.04f
    const val selectionHighlightGain = 0.55f
    const val selectionDispersionGain = 0.44f
    const val selectionLightOffsetDegrees = 90f
    const val restingRefractionDp = 24f
    const val pressRefractionHeightDp = 7f
    const val pressRefractionAmountDp = 10f
    const val pressMagnification = 0.1f
    const val selectionShadowRadiusDp = 4f
    const val selectionShadowAlpha = 0.10f
    const val topBlurRadiusDp = 6f
    const val saturation = 1.5f
    const val brightness = 0f
    const val fillAlphaLight = 0.4f
    const val fillAlphaDark = 0.4f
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
