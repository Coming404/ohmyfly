// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0
package com.ohmyfly.ui.glass

// Adapted from Melox LiquidGlassNavigationBar.kt, 49ee06a; see third-party/Melox-NOTICE.md.
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.launch

/** Only a visual/gesture preview. The App's destination is the sole committed selection. */
internal class GlassNavigationGesture(
    val drag: DampedDragAnimation,
    val spot: InteractiveHighlight?,
    val ltr: Boolean,
    private val inset: Float,
    private val count: Int,
    measuredWidth: MutableFloatState,
    measuredHeight: MutableFloatState,
    private val panelTranslation: () -> Float,
) {
    // 镜片越过两个标签的中线才切换预览，不把动画目标提前显示为选中。
    val previewIndex by derivedStateOf { drag.value.roundToInt().coerceIn(0, count - 1) }
    var width by measuredWidth
    var height by measuredHeight
    val tabWidth: Float get() = glassTabWidth(width, inset, count)
    val panelOffset: Float get() = panelTranslation()

    // 直径与边缘弧度共享同一帧的归一化速度，反向拖动时也能连续过渡。
    val stretch: Float get() = (abs(drag.velocity) / LiquidGlassParameters.fullStretchSpansPerSecond).coerceAtMost(1f)
    val crown: Float get() = with(LiquidGlassParameters) {
        val lifted = liftCrownDp + (dragCrownDp - liftCrownDp) * stretch
        restCrownDp + (lifted - restCrownDp) * drag.pressProgress
    }
}

@Composable
internal fun rememberGlassNavigationGesture(
    selectedIndex: Int,
    count: Int,
    effectsEnabled: Boolean,
    liquid: Boolean,
    motionAllowed: Boolean,
    onSelect: (Int) -> Unit,
): GlassNavigationGesture {
    val density = LocalDensity.current
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val inset = with(density) { com.ohmyfly.ui.ChromeMetrics.NavigationTabInset.toPx() }
    val panelTravel = with(density) { LiquidGlassParameters.panelTravelDp.dp.toPx() }
    val measuredWidth = remember { mutableFloatStateOf(0f) }
    val measuredHeight = remember { mutableFloatStateOf(0f) }
    // Replacing only the gesture owner cancels old springs/spot jobs, not pages or selection.
    return key(motionAllowed, effectsEnabled, liquid, count, inset, ltr) {
        val scope = rememberCoroutineScope()
        val selected by rememberUpdatedState(selectedIndex)
        val select by rememberUpdatedState(onSelect)
        val moving = motionAllowed
        // 双端共用按压形变与连续轮廓反馈。
        val deforming = effectsEnabled && liquid && motionAllowed
        val response = remember(scope, count, inset, ltr, panelTravel) {
            val offset = Animatable(0f)
            lateinit var response: GlassNavigationGesture
            fun returnPanel() {
                scope.launch {
                    if (deforming) offset.animateTo(0f, spring(1f, 300f, 0.5f))
                    else offset.snapTo(0f)
                }
            }
            val drag = DampedDragAnimation(
                animationScope = scope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(count - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                // 镜片尺寸由统一按压进度推导，不增加独立尺度弹簧。
                pressedScale = 1f,
                motionAllowed = { moving },
                deformationAllowed = { deforming },
                canDrag = { it.x in 0f..response.width },
                onDragStarted = { position ->
                    updateValue(glassTabAt(position.x, response.width, inset, count, ltr).toFloat())
                },
                onDragStopped = {
                    val index = targetValue.roundToInt().coerceIn(0, count - 1)
                    if (selected != index) select(index)
                    updateValue(index.toFloat(), settle = true)
                    returnPanel()
                },
                onDragCancelled = {
                    updateValue(selected.toFloat())
                    returnPanel()
                },
                onDrag = { _, delta ->
                    if (response.tabWidth > 0f && delta.x != 0f) {
                        updateValue(targetValue + delta.x / response.tabWidth * if (ltr) 1f else -1f)
                        if (deforming) scope.launch { offset.snapTo(offset.value + delta.x) }
                    }
                },
            )
            val spot = if (deforming) InteractiveHighlight(
                animationScope = scope,
                highlightAlpha = { drag.pressProgress * LiquidGlassParameters.selectionHighlightGain },
                position = { size, _ ->
                    val center = inset + (drag.value + 0.5f) * response.tabWidth
                    Offset(if (ltr) center else size.width - center, size.height / 2f)
                },
            ) else null
            response = GlassNavigationGesture(drag, spot, ltr, inset, count, measuredWidth, measuredHeight) {
                if (!deforming || response.width <= 0f) 0f else {
                    val fraction = (offset.value / response.width).coerceIn(-1f, 1f)
                    panelTravel * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
            response
        }
        LaunchedEffect(selectedIndex, response, motionAllowed, effectsEnabled, liquid) {
            if (!motionAllowed || !effectsEnabled) {
                response.drag.snapToValue(selectedIndex.toFloat())
            } else if (response.drag.targetValue != selectedIndex.toFloat()) {
                // Initial composition and mode switches are not synthetic presses.
                response.drag.animateToValue(selectedIndex.toFloat())
            }
        }
        response
    }
}
