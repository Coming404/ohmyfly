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

/** 镜片使用导航实际高度确定被折射的上下沿。 */
internal fun BackdropEffectScope.selectionLens(press: Float, stretch: Float, dispersion: Float, panelHeight: Float) {
    val p = LiquidGlassParameters
    // 与镜片纵向压缩使用同一个速度比例，停住时同步恢复折射宽度。
    val band = p.pressRefractionHeightDp + (p.dragRefractionHeightDp - p.pressRefractionHeightDp) * stretch
    lens(
        refractionHeight = band.dp.toPx(),
        panelHeight = panelHeight,
        refractionAmount = p.pressRefractionAmountDp.dp.toPx() * press,
        depthEffect = press,
        inwardRefraction = true,
        chromaticAberration = dispersion * p.selectionDispersionGain * press,
    )
}

internal fun BackdropEffectScope.glassEffects(preset: GlassPreset) {
    padding = maxOf(padding, preset.samplingReachDp.dp.toPx())
    colorControls(brightness = preset.brightness, saturation = preset.saturation)
    blur(preset.effectiveBlurDp.dp.toPx())
    if (preset.liquidResponse) {
        // 常态保留背景折射；按压镜片由选中区域单独采样，避免整条导航一起放大。
        lens(
            refractionHeight = LiquidGlassParameters.surfaceRefractionHeightDp.dp.toPx(),
            refractionAmount = LiquidGlassParameters.surfaceRefractionAmountDp.dp.toPx(),
            depthEffect = 1f,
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
    highlight: State<Highlight>?,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = { glassEffects(preset) },
    highlight = { highlight?.value },
    layerBlock = layerBlock,
    onDrawSurface = {
        drawRect((preset.effectiveSurfaceColor ?: surface).copy(alpha = preset.effectiveSurfaceAlpha))
    },
    onDrawFront = {
        if (highlight != null && preset.liquidResponse) {
            drawGlassRim(shape, preset.darkStyle)
        }
    },
)
