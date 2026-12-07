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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.ohmyfly.settings.MaterialMode
import com.ohmyfly.ui.AppDestination
import com.ohmyfly.ui.LocalAppMotionAllowed
import com.ohmyfly.ui.LocalChromeAppearance
import com.ohmyfly.ui.withSettings
import com.ohmyfly.ui.NavigationBarShape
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
    val response = rememberGlassNavigationGesture(
        selectedIndex = destination.ordinal,
        count = AppDestination.entries.size,
        effectsEnabled = enabled,
        liquid = preset.liquidResponse,
        motionAllowed = motion,
        mochi = preset.convexLensEnabled,
        onSelect = com.ohmyfly.ui.hapticChange { index: Int -> onDestination(AppDestination.entries[index]) },
    )
    if (enabled && preset.convexLensEnabled) {
        MochiNavigationSurface(destination, onDestination, backdrop, preset, response, modifier)
        return
    }
    val highlight = rememberGlassHighlight(enabled, motion, preset)
    val surface = MiuixTheme.colorScheme.surface
    val tint = MiuixTheme.colorScheme.surfaceContainer
    val spot = if (enabled && preset.liquidResponse && motion) response.spot else null
    val tabsBackdrop = rememberLayerBackdrop()
    val selectionBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val recordingPreset = if (preset.liquidResponse) preset.copy(
        blur = LiquidGlassParameters.recordingBlurDp, blurIsExplicit = true,
    ) else preset
    Box(
        modifier = modifier
            .onSizeChanged { response.width = it.width.toFloat() }
            .graphicsLayer { translationX = response.panelOffset }
            .dropShadow(NavigationBarShape, Shadow(radius = 10.dp, color = Color.Black, alpha = if (dark) 0.2f else 0.1f))
            .then(response.drag.modifier)
            .then(spot?.trackingGestureModifier ?: Modifier),
    ) {
        Box(
            Modifier.matchParentSize().then(
                if (enabled) Modifier.glassSurface(
                    backdrop, NavigationBarShape, preset, tint, highlight,
                    pressProgress = { response.drag.pressProgress },
                ) else Modifier.background(surface, NavigationBarShape),
            ).clip(NavigationBarShape).then(spot?.modifier ?: Modifier),
        )
        // Only this row measures the bar. heightIn in the tabs grows naturally with font scale.
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup().padding(horizontal = com.ohmyfly.ui.ChromeMetrics.NavigationSelectionInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassNavigationTabs(
                destination.ordinal, { onDestination(AppDestination.entries[it]) },
                onFocusChange = { index, focused ->
                    if (focused) focusedIndex = index else if (focusedIndex == index) focusedIndex = -1
                },
            )
        }
        if (enabled) {
            GlassNavigationRecording(destination, backdrop, tabsBackdrop, recordingPreset, tint, response)
        }
        GlassNavigationSelection(response, focusedIndex, dark, selectionBackdrop, preset, enabled)
    }
}

/** Melox 透明度位于录制层之外，图标副本仅供镜片采样。 */
@Composable
private fun BoxScope.GlassNavigationRecording(
    destination: AppDestination, backdrop: Backdrop,
    tabsBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    recordingPreset: GlassPreset, tint: Color, response: GlassNavigationGesture,
) {
    Row(
        modifier = Modifier.matchParentSize().clearAndSetSemantics {}
            .graphicsLayer { alpha = 0f }.layerBackdrop(tabsBackdrop)
            .drawBackdrop(backdrop = backdrop, shape = { NavigationBarShape },
                effects = { glassEffects(recordingPreset) },
                onDrawSurface = {
                    drawRect((recordingPreset.effectiveSurfaceColor ?: tint).copy(alpha = recordingPreset.effectiveSurfaceAlpha))
                })
            .clip(NavigationBarShape).padding(horizontal = com.ohmyfly.ui.ChromeMetrics.NavigationSelectionInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassNavigationTabs(destination.ordinal, {}, recording = true) {
            1f + LiquidGlassParameters.pressMagnification * response.drag.pressProgress
        }
    }
}

/** 镜片按独立宽高鼓起，竖向越过外壳少量距离，不缩放整个导航。 */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.glassSelectionTransform(response: GlassNavigationGesture) {
    val progress = response.drag.pressProgress.coerceIn(0f, 1f)
    val inset = com.ohmyfly.ui.ChromeMetrics.NavigationSelectionInset.toPx()
    val height = size.height + 2f * (inset + LiquidGlassParameters.selectionOverflowDp.dp.toPx())
    val width = maxOf(size.width + LiquidGlassParameters.selectionWidthGrowthDp.dp.toPx(),
        height * LiquidGlassParameters.selectionPressedAspectRatio)
    val velocity = (response.drag.velocity / 10f).coerceIn(-1f, 1f)
    scaleX = (1f + (width / size.width.coerceAtLeast(1f) - 1f) * progress) *
        (1f + kotlin.math.abs(velocity) * LiquidGlassParameters.selectionVelocityStretch * progress)
    scaleY = (1f + (height / size.height.coerceAtLeast(1f) - 1f) * progress) *
        (1f - kotlin.math.abs(velocity) * LiquidGlassParameters.selectionVelocityCompression * progress)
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
    val tabWidth = with(LocalDensity.current) { response.tabWidth.toDp() }
    val melox = preset.liquidResponse && !preset.convexLensEnabled
    val pillHighlight = rememberGlassHighlight(enabled && melox, LocalAppMotionAllowed.current, preset,
        extraDegrees = LiquidGlassParameters.selectionLightOffsetDegrees)
    val indicatorInset = com.ohmyfly.ui.ChromeMetrics.NavigationSelectionInset
    // 四边使用同一内缩量，内外胶囊半径之差才等于边距。
    Box(Modifier.matchParentSize().padding(indicatorInset).clearAndSetSemantics {}) {
        val pillShape = NavigationBarShape
        val selectionFill = if (melox) Color.Black.copy(alpha =
            if (dark) LiquidGlassParameters.selectionDarkFillAlpha else LiquidGlassParameters.selectionFillAlpha)
            else MiuixTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.18f else 0.08f)
        val pill = Modifier.fillMaxHeight().width(tabWidth).graphicsLayer {
            translationX = glassTabOffset(response.drag.value, response.tabWidth, response.ltr)
        }
        val pillModifier = if (enabled) {
            pill.drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                effects = {
                    val progress = if (preset.liquidResponse) response.drag.pressProgress else 0f
                    lens(
                        LiquidGlassParameters.pressRefractionHeightDp.dp.toPx() * progress,
                        LiquidGlassParameters.pressRefractionAmountDp.dp.toPx() * progress,
                        depthEffect = true,
                        chromaticAberration = preset.effectiveChromaticAberration * LiquidGlassParameters.selectionDispersionGain,
                    )
                },
                highlight = {
                    pillHighlight.value.copy(alpha = if (melox)
                        preset.highlightAlpha * response.drag.pressProgress * LiquidGlassParameters.selectionHighlightGain else 0f)
                },
                layerBlock = { glassSelectionTransform(response) },
                onDrawSurface = {
                    val progress = response.drag.pressProgress
                    drawRect(selectionFill.copy(alpha = selectionFill.alpha * (1f - progress)))
                    if (melox) {
                        val alpha = if (dark) LiquidGlassParameters.selectionDarkPressedTintAlpha else LiquidGlassParameters.selectionPressedTintAlpha
                        drawRect(Color.Black.copy(alpha = alpha * progress))
                    }
                },
                onDrawFront = {
                    if (melox) drawMeloxRim(pillShape, dark, response.drag.pressProgress, response.drag.pressProgress)
                },
            ).innerShadow(pillShape) {
                val progress = if (preset.liquidResponse) response.drag.pressProgress else 0f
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
        val focusShape = NavigationBarShape
        Box(Modifier.matchParentSize().padding(indicatorInset).clearAndSetSemantics {}) {
            Box(Modifier.fillMaxHeight().width(tabWidth).graphicsLayer {
                translationX = glassTabOffset(focusedIndex.toFloat(), response.tabWidth, response.ltr)
            }.border(2.dp, MiuixTheme.colorScheme.onSurface, focusShape))
        }
    }
}