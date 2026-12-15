// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0
package com.ohmyfly.ui.glass

// Sampling and capsule adapted from Melox LiquidGlassNavigationBar.kt, 49ee06a.
// See third-party/Melox-NOTICE.md. No second navigation state or platform host is imported.
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Offset
import com.ohmyfly.ui.ChromeMetrics
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.ohmyfly.settings.MaterialMode
import com.ohmyfly.ui.AppDestination
import com.ohmyfly.ui.LocalAppMotionAllowed
import com.ohmyfly.ui.LocalChromeAppearance
import com.ohmyfly.ui.withSettings
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun GlassNavigationSurface(
    destination: AppDestination,
    onDestination: (AppDestination) -> Unit,
    backdrop: Backdrop,
    enabled: Boolean,
    dark: Boolean,
    materialMode: MaterialMode,
    modifier: Modifier = Modifier,
) {
    var focusedIndex by remember { mutableIntStateOf(-1) }
    val motion = LocalAppMotionAllowed.current
    val preset = rememberAnimatedGlassPreset(materialMode, dark, enabled, motion)
        .withSettings(LocalChromeAppearance.current.materialSettings, dark)
    val panel = if (LocalChromeAppearance.current.materialSettings.secondLayerAlpha != null) preset else
        preset.copy(surfaceAlpha = if (dark) LiquidGlassParameters.panelDarkTintAlpha else LiquidGlassParameters.panelLightTintAlpha)
    val response = rememberGlassNavigationGesture(
        selectedIndex = destination.ordinal,
        count = AppDestination.entries.size,
        effectsEnabled = enabled,
        liquid = preset.liquidResponse,
        motionAllowed = motion,
        onSelect = com.ohmyfly.ui.hapticChange { index: Int -> onDestination(AppDestination.entries[index]) },
    )
    val preview = AppDestination.entries[response.previewIndex]
    val navigationShape = remember { ContinuousNavigationShape() }
    val highlight = rememberGlassHighlight(enabled, motion, preset)
    val surface = MiuixTheme.colorScheme.surface
    val tint = glassTint(MiuixTheme.colorScheme.surfaceContainer, dark)
    val spot = if (enabled && preset.liquidResponse && motion) response.spot else null
    val tabsBackdrop = rememberLayerBackdrop()
    val selectionBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    Box(
        modifier = modifier
            .onSizeChanged {
                response.width = it.width.toFloat()
                response.height = it.height.toFloat()
            }
            .graphicsLayer { translationX = response.panelOffset }
            .dropShadow(navigationShape, Shadow(radius = LiquidGlassParameters.panelShadowDp.dp,
                color = Color.Black, alpha = if (dark) LiquidGlassParameters.panelDarkShadowAlpha
                else LiquidGlassParameters.panelShadowAlpha))
            .then(response.drag.modifier)
            .then(spot?.trackingGestureModifier ?: Modifier),
    ) {
        Box(
            Modifier.matchParentSize().then(
                if (enabled) Modifier.glassSurface(
                    backdrop, navigationShape, panel, tint, highlight,
                ) else Modifier.background(surface, navigationShape),
            ).clip(navigationShape).then(spot?.modifier ?: Modifier),
        )
        // Only this row measures the bar. heightIn in the tabs grows naturally with font scale.
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup().padding(horizontal = ChromeMetrics.NavigationTabInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassNavigationTabs(
                destination.ordinal, { onDestination(AppDestination.entries[it]) },
                response = response, visualSelectedIndex = preview.ordinal,
                onFocusChange = { index, focused ->
                    if (focused) focusedIndex = index else if (focusedIndex == index) focusedIndex = -1
                },
            )
        }
        if (enabled) {
            GlassNavigationRecording(preview, response, backdrop, tabsBackdrop, navigationShape, panel, tint)
        }
        GlassNavigationSelection(response, focusedIndex, dark, selectionBackdrop, preset, enabled)
    }
}

/** 录制材质和图文，排除装饰描边与高光，避免首尾圆头被镜片再次放大。 */
@Composable
private fun BoxScope.GlassNavigationRecording(
    destination: AppDestination, response: GlassNavigationGesture, backdrop: Backdrop,
    tabsBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop, navigationShape: GlassShape,
    recordingPreset: GlassPreset, tint: Color,
) {
    Row(
        modifier = Modifier.matchParentSize().clearAndSetSemantics {}
            .graphicsLayer { alpha = 0f }.layerBackdrop(tabsBackdrop)
            .glassSurface(backdrop, navigationShape, recordingPreset, tint, highlight = null)
            .clip(navigationShape).padding(horizontal = ChromeMetrics.NavigationTabInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassNavigationTabs(destination.ordinal, {}, response, recording = true)
    }
}

/** 标签避让与实际绘制共用按压宽度，随导航实测高度适配字号。 */
internal fun Density.pressedLensWidth(response: GlassNavigationGesture): Float {
    val restWidth = response.tabWidth + (ChromeMetrics.NavigationTabInset - ChromeMetrics.NavigationSelectionInset).toPx() * 2f
    val height = response.height + LiquidGlassParameters.selectionOverflowDp.dp.toPx() * 2f
    return maxOf(restWidth + LiquidGlassParameters.selectionWidthGrowthDp.dp.toPx(),
        height * LiquidGlassParameters.selectionPressedAspectRatio)
}

/** 实际测量镜片轮廓，采样、边缘和高光共享尺寸，按压不会拉粗描边。 */
private fun Modifier.glassSelectionSize(response: GlassNavigationGesture): Modifier = layout { measurable, constraints ->
    val progress = response.drag.sizeProgress
    val inset = ChromeMetrics.NavigationSelectionInset.toPx()
    val height = constraints.maxHeight.toFloat()
    val width = constraints.maxWidth.toFloat()
    val targetHeight = height + 2f * (inset + LiquidGlassParameters.selectionOverflowDp.dp.toPx())
    val targetWidth = pressedLensWidth(response)
    val velocity = response.stretch
    val lensWidth = ((width + (targetWidth - width) * progress) *
        (1f + velocity * LiquidGlassParameters.selectionVelocityStretch * progress)).roundToInt()
    val lensHeight = ((height + (targetHeight - height) * progress) *
        (1f - velocity * LiquidGlassParameters.selectionVelocityCompression * progress)).roundToInt()
    val placeable = measurable.measure(Constraints.fixed(lensWidth, lensHeight))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place((constraints.maxWidth - lensWidth) / 2, (constraints.maxHeight - lensHeight) / 2)
    }
}

@Composable
private fun BoxScope.GlassNavigationSelection(
    response: GlassNavigationGesture,
    focusedIndex: Int,
    dark: Boolean,
    backdrop: Backdrop,
    preset: GlassPreset,
    enabled: Boolean,
) {
    if (response.tabWidth <= 0f) return
    // 镜片两端比单个标签多出相同余量，首尾与外壳保持等距。
    val indicatorInset = ChromeMetrics.NavigationSelectionInset
    val pillWidth = with(LocalDensity.current) { response.tabWidth.toDp() } +
        (ChromeMetrics.NavigationTabInset - indicatorInset) * 2
    val melox = preset.liquidResponse
    val crown = if (enabled && melox) response.crown.dp else 0.dp
    val shoulder = with(LiquidGlassParameters) {
        response.drag.pressProgress * (liftShoulderShift + (dragShoulderShift - liftShoulderShift) * response.stretch)
    }
    val pillShape = remember(indicatorInset, crown, shoulder) {
        ContinuousNavigationShape(indicatorInset, crown, shoulder)
    }
    // 手势与键盘焦点仍按标签中心定位。
    Box(Modifier.matchParentSize().padding(indicatorInset).clearAndSetSemantics {}) {
        val selectionFill = if (melox) (if (dark) LiquidGlassParameters.selectionDarkColor else Color.Black).copy(alpha =
            if (dark) LiquidGlassParameters.selectionDarkFillAlpha else LiquidGlassParameters.selectionFillAlpha)
            else MiuixTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.18f else 0.08f)
        val pill = Modifier.fillMaxHeight().width(pillWidth).graphicsLayer {
            translationX = glassTabOffset(response.drag.value, response.tabWidth, response.ltr)
        }
        // 静止时直接覆盖选中色，不重复采样、描边或叠加高光。
        val pillModifier = if (enabled && melox && response.drag.pressProgress > 0f) {
            pill.glassSelectionSize(response).dropShadow(pillShape) {
                val lift = response.drag.pressProgress
                radius = LiquidGlassParameters.selectionLiftBlurDp.dp.toPx()
                offset = Offset(0f, LiquidGlassParameters.selectionLiftDp.dp.toPx() * lift)
                color = Color.Black
                alpha = LiquidGlassParameters.selectionLiftAlpha * lift
            }.drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                effects = {
                    selectionLens(response.drag.pressProgress, response.stretch,
                        preset.effectiveChromaticAberration, response.height)
                },
                highlight = null,
                onDrawSurface = {
                    val progress = response.drag.pressProgress
                    drawRect(selectionFill.copy(alpha = selectionFill.alpha * (1f - progress)))
                    val alpha = if (dark) LiquidGlassParameters.selectionDarkPressedTintAlpha else LiquidGlassParameters.selectionPressedTintAlpha
                    drawRect((if (dark) LiquidGlassParameters.selectionDarkColor else Color.White).copy(alpha = alpha * progress))
                },
                onDrawFront = { drawLensEdge(pillShape, dark, response.drag.pressProgress) },
            ).innerShadow(pillShape) {
                val progress = response.drag.pressProgress
                if (progress > 0f) InnerShadow(
                    radius = LiquidGlassParameters.selectionShadowRadiusDp.dp * progress,
                    color = Color.Black.copy(alpha = LiquidGlassParameters.selectionShadowAlpha),
                    alpha = progress,
                ) else null
            }
        } else {
            pill.background(selectionFill, pillShape)
        }
        Box(pillModifier)
    }
    if (focusedIndex in AppDestination.entries.indices) {
        Box(Modifier.matchParentSize().padding(indicatorInset).clearAndSetSemantics {}) {
            Box(Modifier.fillMaxHeight().width(pillWidth).graphicsLayer {
                translationX = glassTabOffset(focusedIndex.toFloat(), response.tabWidth, response.ltr)
            }.border(2.dp, MiuixTheme.colorScheme.onSurface, pillShape))
        }
    }
}