// Derived from Melox GlassContainerBlur.kt (no per-file license header),
// Melox 49ee06aa1f01a67eb5ea1d5cc7307ddfd571a534, GPL-3.0; see third-party/Melox-NOTICE.md.
package com.ohmyfly.ui.glass

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.colorControls
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.highlight.Highlight

internal fun BackdropEffectScope.glassEffects(
    preset: GlassPreset, pressProgress: Float = 0f,
    touch: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
) {
    if (preset.convexLensEnabled) {
        mochiRegular(preset, pressProgress, touch)
        return
    }
    padding = maxOf(padding, preset.samplingReachDp.dp.toPx())
    colorControls(brightness = preset.brightness, saturation = preset.saturation)
    blur(preset.effectiveBlurDp.dp.toPx())
    if (preset.liquidResponse) {
        // 常态保留背景折射；按压镜片由选中区域单独采样，避免整条导航一起放大。
        lens(
            refractionHeight = LiquidGlassParameters.restingRefractionDp.dp.toPx(),
            refractionAmount = LiquidGlassParameters.restingRefractionDp.dp.toPx(),
        )
    }
}

/** Light glass is tinted white so it can only lift content; Miuix light surface (F7F7F7) grays white cards. */
internal fun glassTint(surface: Color, dark: Boolean): Color = if (dark) surface else Color.White

internal fun Modifier.glassSurface(
    backdrop: Backdrop,
    shape: GlassShape,
    preset: GlassPreset,
    surface: Color,
    highlight: State<Highlight>,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    pressProgress: () -> Float = { 0f },
    touch: () -> androidx.compose.ui.geometry.Offset = { androidx.compose.ui.geometry.Offset(0.5f, 0.5f) },
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = { glassEffects(preset, pressProgress(), touch()) },
    highlight = { if (preset.convexLensEnabled) highlight.value.copy(alpha = 0f) else highlight.value },
    layerBlock = layerBlock,
    onDrawSurface = {
        if (!preset.convexLensEnabled || preset.surfaceAlphaIsExplicit) {
            drawRect((preset.effectiveSurfaceColor ?: surface).copy(alpha = preset.effectiveSurfaceAlpha))
        }
    },
    onDrawFront = {
        if (preset.liquidResponse && !preset.convexLensEnabled) {
            drawMeloxRim(shape, preset.darkStyle)
        }
    },
)
