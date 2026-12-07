// 塔台导入专用弹层：复用页面弹层宿主，提供悬浮形态与两档内容高度。
package com.ohmyfly.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import com.ohmyfly.shapes.AppCorners
import kotlinx.coroutines.flow.collect
import top.yukonga.miuix.kmp.nav.gesture.PredictiveBackHandler
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.DialogLayout

@Composable
internal fun TowerImportSheet(
    title: String,
    busy: Boolean,
    hasEditor: Boolean,
    onClose: () -> Unit,
    action: @Composable (close: () -> Unit) -> Unit,
    content: @Composable (motion: TowerImportSheetMotion, toggleExpanded: () -> Unit) -> Unit,
) {
    val visible = remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val motion = remember { TowerImportSheetMotion(scope) }
    val focus = LocalFocusManager.current
    val currentClose by rememberUpdatedState(onClose)
    val dismissed = { focus.clearFocus(); currentClose() }
    val close = { if (!busy) motion.close(dismissed) }
    DialogLayout(visible, enterTransition = EnterTransition.None, exitTransition = ExitTransition.None,
        enableWindowDim = false, enableAutoLargeScreen = false) {
        PredictiveBackHandler(
            enabled = true,
            onProgress = { events -> events.collect { if (!busy) motion.predictBack(it.progress) } },
            onCommit = close,
            onCancel = motion::cancelBack,
        )
        Box(Modifier.fillMaxSize().semantics { paneTitle = title; isTraversalGroup = true }) {
            val dim = MiuixTheme.colorScheme.windowDimming
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = motion.presence
            }.background(dim).pointerInput(Unit) {
                // 遮罩只拦截底层交互，关闭表单必须使用明确的关闭、返回或拖拽操作。
                detectTapGestures { }
            })
            TowerImportSheetFrame(title, busy, hasEditor, motion, close, dismissed, action, content)
        }
    }
}

@Composable
private fun TowerImportSheetFrame(
    title: String, busy: Boolean, hasEditor: Boolean,
    motion: TowerImportSheetMotion, close: () -> Unit, dismissed: () -> Unit,
    action: @Composable (() -> Unit) -> Unit,
    content: @Composable (TowerImportSheetMotion, () -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val allowed = LocalAppMotionAllowed.current
    var headerHeight by remember { mutableIntStateOf(0) }
    var contentHeight by remember { mutableIntStateOf(0) }
    val bottom = maxOf(WindowInsets.ime.getBottom(density), WindowInsets.safeDrawing.getBottom(density))
    // 底部只避让系统安全区，不再额外叠加外边距；顶部对齐既有工具栏上沿。
    val toolbarTopGap = (ChromeMetrics.TopBarHeight - ChromeMetrics.ControlSize) / 2
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))
        .padding(start = TowerImportMetrics.OuterGap, end = TowerImportMetrics.OuterGap, top = toolbarTopGap),
        contentAlignment = Alignment.BottomCenter) {
        val maximumPx = constraints.maxHeight.toFloat()
        val clearancePx = with(density) { TowerImportMetrics.ButtonClearance.toPx() }
        val fitPx = (headerHeight + contentHeight + clearancePx).coerceAtMost(maximumPx)
        LaunchedEffect(fitPx, maximumPx, bottom, allowed) {
            if (headerHeight > 0 && contentHeight > 0) motion.updateBounds(
                fitPx, maximumPx, fitPx + bottom, allowed,
            )
        }
        val nested = rememberImportSheetScroll(motion, !busy, dismissed)
        Column(Modifier.widthIn(max = TowerImportMetrics.MaxWidth).fillMaxWidth()
            .layout { measurable, limits ->
                val shown = if (motion.initialized) fitPx + motion.expansionPx else maximumPx
                val height = shown.toInt().coerceIn(0, limits.maxHeight)
                val placeable = measurable.measure(limits.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            }
            .graphicsLayer {
                translationY = motion.offset.coerceAtLeast(0f)
                alpha = if (motion.initialized) 1f else 0f
            }.shadow(TowerImportMetrics.Shadow, AppCorners.shape(TowerImportMetrics.SheetRadius),
                ambientColor = Color.Black.copy(alpha = TowerImportMetrics.ShadowAlpha),
                spotColor = Color.Black.copy(alpha = TowerImportMetrics.ShadowAlpha))
            .clip(AppCorners.shape(TowerImportMetrics.SheetRadius))
            .background(LocalAppSurfaceColors.current.card)
            .pointerInput(Unit) { detectTapGestures { } }
            .nestedScroll(nested)) {
            TowerImportSheetHeader(title, !busy && !motion.closing, motion, close, dismissed,
                Modifier.onSizeChanged { headerHeight = it.height })
            Box(Modifier.weight(1f)) {
                TowerImportSheetBody(motion, hasEditor, { contentHeight = it }, content)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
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
    motion: TowerImportSheetMotion, hasEditor: Boolean, onMeasured: (Int) -> Unit,
    content: @Composable (TowerImportSheetMotion, () -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val parentSpec = LocalBringIntoViewSpec.current
    val clearance = with(density) { TowerImportMetrics.ButtonClearance.toPx() }
    val visibleSpec = remember(parentSpec, clearance) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                parentSpec.calculateScrollDistance(offset, size, (containerSize - clearance).coerceAtLeast(0f))
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides visibleSpec) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().layout { measurable, limits ->
                val expansion = if (hasEditor) motion.expansionPx.toInt() else 0
                val placeable = measurable.measure(limits)
                // 使用本次测量的同一位移求基准，拖拽不会反复改写停靠点。
                onMeasured(placeable.height - expansion)
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            }.padding(horizontal = TowerImportMetrics.ContentInset),
                verticalArrangement = Arrangement.spacedBy(TowerImportMetrics.ContentGap)) {
                content(motion, motion::toggleExpanded)
            }
            Spacer(Modifier.height(TowerImportMetrics.ButtonClearance))
        }
    }
}

// 先展开面板再滚动正文；正文回到顶部后，下拉位移交还抽屉。
@Composable
private fun rememberImportSheetScroll(
    motion: TowerImportSheetMotion, enabled: Boolean, close: () -> Unit,
): NestedScrollConnection {
    val currentClose by rememberUpdatedState(close)
    return remember(motion, enabled) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!enabled || source != NestedScrollSource.UserInput || motion.closing) return Offset.Zero
                if (available.y < 0f && motion.offset > -motion.span) {
                    val delta = available.y.coerceAtLeast(-motion.span - motion.offset)
                    return Offset(0f, motion.drag(delta))
                }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!enabled || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                return Offset(0f, motion.drag(available.y))
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!motion.dragging) return Velocity.Zero
                motion.settle(available.y) { currentClose() }
                return available
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!motion.dragging) return Velocity.Zero
                motion.settle(available.y) { currentClose() }
                return available
            }
        }
    }
}

@Composable
private fun TowerImportSheetHeader(
    title: String, enabled: Boolean, motion: TowerImportSheetMotion, close: () -> Unit, dismissed: () -> Unit, modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().draggable(
        state = rememberDraggableState { motion.drag(it) }, orientation = Orientation.Vertical,
        enabled = enabled, onDragStopped = { motion.settle(it, dismissed) },
    )) {
        Box(Modifier.fillMaxWidth().height(TowerImportMetrics.HandleArea).semantics {
            contentDescription = "调整抽屉高度"
            stateDescription = if (motion.expanded) "已展开" else "内容高度"
            if (enabled) onClick(label = if (motion.expanded) "收起" else "展开") { motion.toggleExpanded(); true }
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(TowerImportMetrics.HandleWidth, TowerImportMetrics.HandleHeight)
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = TowerImportMetrics.HandleAlpha), AppCorners.Capsule))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = TowerImportMetrics.ContentInset),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, fontSize = TowerImportMetrics.HeadingSize,
                fontWeight = FontWeight.SemiBold)
            IconButton(onClick = hapticClick(close), enabled = enabled,
                modifier = Modifier.size(TowerImportMetrics.TouchSize), cornerRadius = AppCorners.Toolbar,
                backgroundColor = Color.Transparent) {
                Box(Modifier.size(TowerImportMetrics.CloseSurfaceSize)
                    .background(LocalAppSurfaceColors.current.page, AppCorners.Circle), contentAlignment = Alignment.Center) {
                    Icon(DriftIcons.Clear, "关闭", Modifier.size(TowerImportMetrics.SmallIconSize))
                }
            }
        }
        Spacer(Modifier.height(TowerImportMetrics.CompactGap))
    }
}
