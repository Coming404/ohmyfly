// 塔台导入专用弹层：复用页面弹层宿主，提供悬浮形态与两档内容高度。
package com.ohmyfly.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity

@Composable
internal fun TowerImportSheet(
    title: String,
    busy: Boolean,
    hasEditor: Boolean,
    onClose: () -> Unit,
    action: @Composable (close: () -> Unit) -> Unit,
    content: @Composable (motion: AppSheetMotion, toggleExpanded: () -> Unit) -> Unit,
) {
    val motion = rememberSheetMotion()
    AppSheetHost(title, motion, busy, onClose, dismissOnOutside = false) { close, dismissed ->
        TowerImportSheetFrame(title, busy, hasEditor, motion, close, dismissed, action, content)
    }
}

@Composable
private fun TowerImportSheetFrame(
    title: String, busy: Boolean, hasEditor: Boolean,
    motion: AppSheetMotion, close: () -> Unit, dismissed: () -> Unit,
    action: @Composable (() -> Unit) -> Unit,
    content: @Composable (AppSheetMotion, () -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val allowed = LocalAppMotionAllowed.current
    var headerHeight by remember { mutableIntStateOf(0) }
    var contentHeight by remember { mutableIntStateOf(0) }
    var actionHeight by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val enabled = !busy && !motion.closing
    SheetViewport(motion, enabled, dismissed) { shell, viewport, bottom ->
        val maximumPx = with(density) { viewport.toPx() }
        val clearancePx = maxOf(actionHeight.toFloat(), with(density) { TowerImportMetrics.ButtonClearance.toPx() })
        val fitPx = (headerHeight + contentHeight + clearancePx).coerceAtMost(maximumPx)
        SideEffect {
            if (headerHeight > 0 && contentHeight > 0 && fitPx > 0f) {
                motion.updateBounds(fitPx, maximumPx, fitPx + bottom, allowed)
            }
        }
        Column(shell.layout { measurable, limits ->
            // 首次量出正文后即按紧凑高度布局，省去入场前的第二次全高测量。
            val shown = if (headerHeight > 0 && contentHeight > 0) fitPx + motion.expansionPx else maximumPx
            val height = shown.toInt().coerceIn(0, limits.maxHeight)
            val placeable = measurable.measure(limits.copy(minHeight = height, maxHeight = height))
            layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
        }) {
            SheetHeader(title, enabled, motion, dismissed,
                modifier = Modifier.onSizeChanged { headerHeight = it.height }.padding(horizontal = SheetMetrics.contentInset),
                close = close)
            Box(Modifier.weight(1f)) {
                TowerImportSheetBody(motion, hasEditor, scroll, with(density) { clearancePx.toDp() },
                    { contentHeight = it }, content)
                // 渐变仅覆盖按钮附近，正文末尾仍能完整滚到操作区上方。
                val surface = LocalAppSurfaceColors.current.card
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .onSizeChanged { actionHeight = it.height }
                    .then(if (scroll.canScrollForward) Modifier.background(Brush.verticalGradient(
                        0f to surface.copy(alpha = 0f), 0.42f to surface, 1f to surface,
                    )) else Modifier)
                    .padding(horizontal = TowerImportMetrics.ButtonInset, vertical = TowerImportMetrics.ContentInset)) {
                    action(close)
                }
            }
        }
    }
}

// 悬浮按钮不占用固定底栏，焦点滚动仅扣除它遮住的可见区域。
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TowerImportSheetBody(
    motion: AppSheetMotion, hasEditor: Boolean, scroll: androidx.compose.foundation.ScrollState,
    actionClearance: Dp, onMeasured: (Int) -> Unit,
    content: @Composable (AppSheetMotion, () -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val parentSpec = LocalBringIntoViewSpec.current
    val clearance = with(density) { actionClearance.toPx() }
    val visibleSpec = remember(parentSpec, clearance) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                parentSpec.calculateScrollDistance(offset, size, (containerSize - clearance).coerceAtLeast(0f))
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides visibleSpec) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll)) {
            Column(Modifier.fillMaxWidth().layout { measurable, limits ->
                val expansion = if (hasEditor) motion.expansionPx else 0
                val placeable = measurable.measure(limits)
                // 使用本次测量的同一位移求基准，拖拽不会反复改写停靠点。
                onMeasured(placeable.height - expansion)
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            }.padding(horizontal = TowerImportMetrics.ContentInset),
                verticalArrangement = Arrangement.spacedBy(TowerImportMetrics.ContentGap)) {
                content(motion, motion::toggleExpanded)
            }
            Spacer(Modifier.height(actionClearance))
        }
    }
}
