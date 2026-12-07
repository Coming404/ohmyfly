// 抽屉使用一个连续位移控制高度；开合采用定时曲线，手势释放保留速度。
package com.ohmyfly.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

@Stable
internal class TowerImportSheetMotion(private val scope: CoroutineScope) {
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
        span = (maximum - fit).coerceAtLeast(0f)
        hidden = hiddenOffset
        motionAllowed = motion
        if (!initialized) {
            offset = hidden
            initialized = true
            animate(0f, specification = TowerImportMetrics.opening())
        } else if (!dragging && !closing && backStart == null) {
            animate(if (expanded) -span else 0f, specification = TowerImportMetrics.resizing())
        }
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
        val projected = offset + velocity * TowerImportMetrics.ProjectionSeconds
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
        animate(if (expanded) -span else 0f, specification = TowerImportMetrics.resizing())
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
        animate(hidden + closingExpansion, velocity, TowerImportMetrics.closing(), onDismiss)
    }

    private fun animate(
        target: Float, velocity: Float = 0f,
        specification: AnimationSpec<Float> = TowerImportMetrics.spring(), finished: () -> Unit = {},
    ) {
        // 内容测量与键盘布局可能重复报告同一停靠点，继续现有动画而不重置速度。
        if (animation?.isActive == true && animationTarget == target) return
        animation?.cancel()
        animationTarget = target
        if (offset == target) {
            finished()
            return
        }
        animation = scope.launch {
            if (motionAllowed) {
                Animatable(offset).animateTo(target, specification, initialVelocity = velocity) {
                    offset = value
                }
            } else offset = target
            finished()
        }
    }
}
