// 共用抽屉位移和释放速度，导入页额外支持内容高度与最大高度两个停靠点。
package com.ohmyfly.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val ProjectionSeconds = 0.18f

/** 尺寸过冲只拉伸可见层，底边固定。表单的实际高度和编辑区仍由同一偏移决定。 */
internal fun Modifier.sheetPosition(motion: AppSheetMotion, bottomPx: Float): Modifier = graphicsLayer {
    val shift = motion.offset
    // 退场途中筛选高度和键盘仍可能变化，按当前布局将已走完的比例换回像素。
    translationY = if (motion.closing) (size.height + bottomPx) * (1f - motion.presence)
        else shift.coerceAtLeast(0f)
    alpha = if (motion.initialized) 1f else 0f
    transformOrigin = TransformOrigin(0.5f, 1f)
    scaleY = 1f + pageStretch((-shift - motion.span) / size.height.coerceAtLeast(1f))
}

/** 动画随抽屉退出组合而取消。 */
@Composable
internal fun rememberSheetMotion(): AppSheetMotion {
    val scope = rememberCoroutineScope()
    return remember(scope) { AppSheetMotion(scope) }
}

@Stable
internal class AppSheetMotion(private val scope: CoroutineScope) {
    var offset by mutableFloatStateOf(0f)
        private set
    var expanded by mutableStateOf(false)
        private set
    var dragging by mutableStateOf(false)
        private set
    var closing by mutableStateOf(false)
        private set
    var initialized by mutableStateOf(false)
        private set
    var span by mutableFloatStateOf(0f)
        private set
    // 布局阶段直接读取同一展开量，输入框和外壳逐帧同步，不另起高度动画。
    private var closingExpansion by mutableFloatStateOf(0f)
    val expansionPx: Float get() = if (closing) closingExpansion else -offset.coerceIn(-span, 0f)
    private var hidden by mutableFloatStateOf(0f)
    val presence: Float get() = if (initialized && hidden > 0f)
        (1f - offset.coerceAtLeast(0f) / (hidden + closingExpansion)).coerceIn(0f, 1f) else 0f
    private var animation: Job? = null
    private var animationTarget = 0f
    private var motionAllowed = true
    private var backStart: Float? = null

    // 高度由实际内容和可见视口决定；键盘改变视口时保留当前停靠档。
    fun updateBounds(fit: Float, maximum: Float, hiddenOffset: Float, motion: Boolean) {
        if (closing) return
        span = (maximum - fit).coerceAtLeast(0f)
        hidden = hiddenOffset
        motionAllowed = motion
        if (!initialized) {
            offset = hidden
            initialized = true
        }
        if (!dragging && backStart == null) animate(if (expanded) -span else 0f)
    }

    // 位移同步写入，手指移动不排队启动协程。
    fun drag(delta: Float): Float {
        if (!initialized || closing) return 0f
        animation?.cancel()
        animation = null
        dragging = true
        val before = offset
        offset = (offset + delta).coerceIn(-span, hidden)
        return offset - before
    }

    // 松手后按释放速度预测最近停靠点，拖动过程不运行补间动画。
    fun settle(velocity: Float, onDismiss: () -> Unit) {
        if (closing || !dragging) return
        dragging = false
        val projected = offset + velocity * ProjectionSeconds
        val target = listOf(-span, 0f, hidden).minBy { abs(it - projected) }
        if (target == hidden) close(onDismiss, velocity)
        else {
            expanded = target < 0f
            animate(target, velocity)
        }
    }

    fun toggleExpanded() {
        if (closing) return
        dragging = false
        expanded = !expanded
        animate(if (expanded) -span else 0f)
    }

    // 预测返回与抽屉拖拽共享位移，取消时回到原停靠档。
    fun predictBack(progress: Float) {
        if (!initialized || closing) return
        animation?.cancel()
        val start = backStart ?: offset.also { backStart = it }
        offset = start + (hidden - start) * progress
    }

    fun cancelBack() {
        if (backStart == null || closing) return
        backStart = null
        animate(if (expanded) -span else 0f)
    }

    // 请求关闭与移除组合分离，保证关闭按钮、提交和手势都完整播放退出。
    fun close(onDismiss: () -> Unit, velocity: Float = 0f) {
        if (closing) return
        closingExpansion = expansionPx
        offset = offset.coerceAtLeast(0f)
        closing = true
        dragging = false
        animate(hidden + closingExpansion, velocity.coerceAtLeast(0f), onDismiss)
    }

    // 以当前行程归一化位移和速度，使不同屏幕密度、键盘高度下的收稳时间一致。
    private fun animate(target: Float, velocity: Float = 0f, finished: () -> Unit = {}) {
        if (motionAllowed && animation?.isActive == true && animationTarget == target && !closing) return
        animation?.cancel()
        animationTarget = target
        val start = offset
        val distance = target - start
        if (!motionAllowed || distance == 0f) {
            offset = target
            finished()
            return
        }
        animation = scope.launch {
            val progress = Animatable(0f)
            // 退场第一次触及屏外就结束，避免遮罩和底边再次闪回。
            if (closing) progress.updateBounds(upperBound = 1f)
            progress.animateTo(1f, AppPageSpring, initialVelocity = velocity / distance) {
                offset = start + distance * value
            }
            offset = target
            finished()
        }
    }
}
