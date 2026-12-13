// 普通贴底抽屉和悬浮导入抽屉共用遮罩、返回、下拉和退场时机。
package com.ohmyfly.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Velocity
import top.yukonga.miuix.kmp.nav.gesture.PredictiveBackHandler
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.DialogLayout

/** 由调用方决定忙碌时机和遮罩关闭规则。只在退出完成后清理表单。 */
@Composable
internal fun AppSheetHost(
    title: String, motion: AppSheetMotion, busy: Boolean, onClose: () -> Unit,
    dismissOnOutside: Boolean,
    content: @Composable (close: () -> Unit, dismissed: () -> Unit) -> Unit,
) {
    val visible = remember { mutableStateOf(true) }
    val focus = LocalFocusManager.current
    val currentClose by rememberUpdatedState(onClose)
    val dismissed = { focus.clearFocus(); currentClose() }
    val enabled = !busy && !motion.closing
    val close = { if (enabled) motion.close(dismissed) }
    DialogLayout(visible, enterTransition = EnterTransition.None, exitTransition = ExitTransition.None,
        enableWindowDim = false, enableAutoLargeScreen = false) {
        PredictiveBackHandler(
            enabled = true,
            onProgress = { events -> events.collect { if (enabled) motion.predictBack(it.progress) } },
            onCommit = close,
            onCancel = motion::cancelBack,
        )
        Box(Modifier.fillMaxSize().semantics { paneTitle = title; isTraversalGroup = true }) {
            val dim = MiuixTheme.colorScheme.windowDimming
            val outside = dismissOnOutside && enabled
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = motion.presence }.background(dim)
                .pointerInput(outside) { detectTapGestures { if (outside) close() } }
                .semantics { if (outside) dismiss { close(); true } })
            content(close, dismissed)
            // 退场期间拦住后续点按，防止重复提交或触发底层操作。
            if (motion.closing) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
        }
    }
}

/** 标题和手柄沿用相同的纵向拖动和速度预测。 */
@Composable
internal fun Modifier.sheetDrag(motion: AppSheetMotion, enabled: Boolean, dismissed: () -> Unit): Modifier =
    draggable(
        state = rememberDraggableState { motion.drag(it) }, orientation = Orientation.Vertical,
        enabled = enabled, onDragStopped = { motion.settle(it, dismissed) },
    )

// 正文优先消费滚动；到达顶部后的下拉余量才交还抽屉，展开由手柄或按钮驱动。
@Composable
internal fun rememberSheetScroll(
    motion: AppSheetMotion, enabled: Boolean, close: () -> Unit,
): NestedScrollConnection {
    val currentClose by rememberUpdatedState(close)
    return remember(motion, enabled) {
        object : NestedScrollConnection {
            // 反向拖回时先收回向下的偏移量，剩余手势继续交给列表。
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!enabled || !motion.dragging || source != NestedScrollSource.UserInput ||
                    available.y >= 0f || motion.offset <= 0f) return Offset.Zero
                return Offset(0f, motion.drag(available.y.coerceAtLeast(-motion.offset)))
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!enabled || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                return Offset(0f, motion.drag(available.y))
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!enabled || !motion.dragging) return Velocity.Zero
                motion.settle(available.y) { currentClose() }
                return available
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!enabled || !motion.dragging) return Velocity.Zero
                motion.settle(available.y) { currentClose() }
                return available
            }
        }
    }
}
