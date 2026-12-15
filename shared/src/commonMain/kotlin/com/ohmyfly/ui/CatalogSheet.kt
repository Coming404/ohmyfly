// 目录抽屉共用悬浮外壳，保留每个表单自己的保存与关闭流程。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** 短表单保持内容高度，筛选面板用可见视口的两档高度。 */
@Composable
internal fun CatalogSheet(
    title: String,
    onClose: () -> Unit,
    busy: Boolean = false,
    startAction: @Composable (() -> Unit)? = null,
    heights: ClosedFloatingPointRange<Float>? = null,
    content: @Composable AppSheetMotion.(dismiss: () -> Unit) -> Unit,
) {
    val motion = rememberSheetMotion()
    val allowed = LocalAppMotionAllowed.current
    AppSheetHost(title, motion, busy, onClose, dismissOnOutside = true) { dismiss, dismissed ->
        val enabled = !busy && !motion.closing
        SheetViewport(motion, enabled, dismissed) { shell, viewport, bottom ->
            val density = LocalDensity.current
            var measured by remember { mutableIntStateOf(0) }
            val available = with(density) { viewport.toPx() }
            val minimum = with(density) { SheetMetrics.minFilterHeight.toPx() }.coerceAtMost(available)
            val fit = if (heights == null) measured.toFloat() else maxOf(minimum, available * heights.start)
            val max = if (heights == null) fit else maxOf(fit, available * heights.endInclusive)
            // 输入法改变可用高度时同步更新锚点，无需逐帧启动协程。
            SideEffect {
                if (fit > 0f) motion.updateBounds(fit, max, fit + bottom, allowed)
            }
            val size = if (heights == null) Modifier.onSizeChanged { measured = it.height }
                else Modifier.layout { measurable, limits ->
                    val height = (fit + motion.expansionPx).toInt().coerceIn(0, limits.maxHeight)
                    val child = measurable.measure(limits.copy(minHeight = height, maxHeight = height))
                    layout(child.width, child.height) { child.placeRelative(0, 0) }
                }
            Column(shell.then(size).padding(horizontal = SheetMetrics.contentInset).padding(bottom = 12.dp)) {
                SheetHeader(title, enabled, motion, dismissed, startAction = startAction,
                    close = if (heights != null) dismiss else null)
                motion.content(dismiss)
            }
        }
    }
}
