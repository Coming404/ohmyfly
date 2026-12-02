// 抽屉使用一个连续位移同时控制高度、下拉退出和弹簧速度。
package com.ohmyfly.ui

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
    private var hidden by mutableFloatStateOf(0f)
    val presence: Float get() = if (initialized && hidden > 0f) (1f - offset.coerceAtLeast(0f) / hidden).coerceIn(0f, 1f) else 0f
    private var animation: Job? = null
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
            animate(0f)
        } else if (!dragging && !closing && backStart == null) {
            animate(if (expanded) -span else 0f)
        }
    }

    // 位移同步写入，手指移动不排队启动协程。
    fun drag(delta: Float): Float {
        if (!initialized || closing) return 0f
        animation?.cancel()
        dragging = true
        val before = offset
        val resistance = if (offset < -span && delta < 0f) TowerImportMetrics.RubberResistance else 1f
        offset = (offset + delta * resistance).coerceAtMost(hidden)
        return offset - before
    }

    // 向上越界只做橡皮筋回弹；正常区域按释放速度预测最近停靠点。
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
        closing = true
        dragging = false
        animate(hidden, velocity, onDismiss)
    }

    private fun animate(target: Float, velocity: Float = 0f, finished: () -> Unit = {}) {
        animation?.cancel()
        animation = scope.launch {
            if (motionAllowed) {
                Animatable(offset).animateTo(target, TowerImportMetrics.spring(), initialVelocity = velocity) {
                    offset = value
                }
            } else offset = target
            finished()
        }
    }
}
