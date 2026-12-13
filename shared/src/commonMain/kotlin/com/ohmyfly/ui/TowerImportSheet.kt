// 塔台导入专用弹层：复用页面弹层宿主，提供悬浮形态与两档内容高度。
package com.ohmyfly.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import com.ohmyfly.shapes.AppCorners
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    // 空白点击只收起键盘，输入和滑动由各自的子控件优先处理。
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val bottomInset = maxOf(with(density) { WindowInsets.ime.getBottom(this).toDp() }, navigationBottomInset())
    val bottom = with(density) { bottomInset.toPx() }
    val toolbarTopGap = (ChromeMetrics.TopBarHeight - ChromeMetrics.ControlSize) / 2
    BoxWithConstraints(Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .padding(start = TowerImportMetrics.OuterGap, end = TowerImportMetrics.OuterGap,
            top = toolbarTopGap, bottom = bottomInset),
        contentAlignment = Alignment.BottomCenter) {
        val maximumPx = constraints.maxHeight.toFloat()
        val clearancePx = with(density) { TowerImportMetrics.ButtonClearance.toPx() }
        val fitPx = (headerHeight + contentHeight + clearancePx).coerceAtMost(maximumPx)
        LaunchedEffect(fitPx, maximumPx, bottom, allowed) {
            if (headerHeight > 0 && contentHeight > 0) motion.updateBounds(
                fitPx, maximumPx, fitPx + bottom, allowed,
            )
        }
        val nested = rememberSheetScroll(motion, !busy && !motion.closing, dismissed)
        Column(Modifier.widthIn(max = TowerImportMetrics.MaxWidth).fillMaxWidth()
            .layout { measurable, limits ->
                val shown = if (motion.initialized) fitPx + motion.expansionPx else maximumPx
                val height = shown.toInt().coerceIn(0, limits.maxHeight)
                val placeable = measurable.measure(limits.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            }
            .sheetPosition(motion, bottom)
            .shadow(TowerImportMetrics.Shadow, AppCorners.shape(TowerImportMetrics.SheetRadius),
                ambientColor = Color.Black.copy(alpha = TowerImportMetrics.ShadowAlpha),
                spotColor = Color.Black.copy(alpha = TowerImportMetrics.ShadowAlpha))
            .clip(AppCorners.shape(TowerImportMetrics.SheetRadius))
            .background(LocalAppSurfaceColors.current.card)
            .pointerInput(focus, keyboard) {
                // 子控件已消费的点按或拖动不会触发父级的单击回调。
                detectTapGestures {
                    focus.clearFocus()
                    keyboard?.hide()
                }
            }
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
    motion: AppSheetMotion, hasEditor: Boolean, onMeasured: (Int) -> Unit,
    content: @Composable (AppSheetMotion, () -> Unit) -> Unit,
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

@Composable
private fun TowerImportSheetHeader(
    title: String, enabled: Boolean, motion: AppSheetMotion, close: () -> Unit, dismissed: () -> Unit, modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().sheetDrag(motion, enabled, dismissed)) {
        // 点击中央手柄切换停靠高度，两侧空白仍交给抽屉收键盘。
        val adjustable = motion.span > 0f
        val toggle = if (adjustable) Modifier.clickable(
            interactionSource = null, indication = null, enabled = enabled,
            role = Role.Button, onClickLabel = if (motion.expanded) "收起" else "展开",
            onClick = hapticClick(motion::toggleExpanded),
        ).semantics {
            contentDescription = "调整抽屉高度"
            stateDescription = if (motion.expanded) "已展开" else "内容高度"
        } else Modifier
        Box(Modifier.align(Alignment.CenterHorizontally)
            .size(TowerImportMetrics.TouchSize, TowerImportMetrics.HandleArea).then(toggle),
            contentAlignment = Alignment.Center) {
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
