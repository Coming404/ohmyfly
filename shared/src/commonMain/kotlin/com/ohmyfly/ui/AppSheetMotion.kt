// 共用抽屉位移和释放速度，导入和筛选支持两个停靠点。
package com.ohmyfly.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ProjectionSeconds = 0.16f
// 把释放速度换算成每秒可跨越的剩余行程，限制短距离下的异常过冲。
private const val MaxReleaseRate = 12f

private val SheetEnter = tween<Float>(320, easing = CubicBezierEasing(0.22f, 0.82f, 0.24f, 1f))
private val SheetExit = tween<Float>(240, easing = CubicBezierEasing(0.36f, 0f, 0.78f, 0.52f))

/** 开合只移动合成层，拖动切档才改变实际内容高度。 */
internal fun Modifier.sheetPosition(motion: AppSheetMotion): Modifier = graphicsLayer {
    val shift = motion.offset
    // 隐藏距离已包含底部留白，交接到退场时沿用当前位移。
    translationY = shift.coerceAtLeast(0f)
    alpha = if (motion.initialized) 1f else 0f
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
    // 进出场只改位移，避免每帧把相同的零展开量通知给表单测量器。
    val expansionPx by derivedStateOf {
        if (closing) closingExpansion else -offset.coerceIn(-span, 0f)
    }
    private var hidden by mutableFloatStateOf(0f)
    val presence: Float get() = if (initialized && hidden > 0f)
        (1f - offset.coerceAtLeast(0f) / (hidden + closingExpansion)).coerceIn(0f, 1f) else 0f
    private var animation: Job? = null
    private var animationTarget = 0f
    private var currentVelocity = 0f
    private var motionAllowed = true
    private var backStart: Float? = null

    // 高度由实际内容和可见视口决定；键盘改变视口时保留当前停靠档。
    fun updateBounds(fit: Float, maximum: Float, hiddenOffset: Float, motion: Boolean) {
        if (closing) return
        val nextSpan = (maximum - fit).coerceAtLeast(0f)
        // 键盘和旋转会连续更新上界，已经贴顶时跟随新上界，避免反复重启弹簧。
        val followTop = initialized && expanded && offset == -span && !dragging && backStart == null
        val previousSpan = span
        span = nextSpan
        if (followTop) offset = -span
        // 输入法收放时不能把上一帧的高度差误当成越界拉伸。
        if (dragging || nextSpan != previousSpan) offset = offset.coerceIn(-span, hiddenOffset)
        hidden = hiddenOffset
        motionAllowed = motion
        val opening = !initialized
        if (opening) {
            offset = hidden
            initialized = true
        }
        if (!dragging && backStart == null) animate(if (expanded) -span else 0f, currentVelocity, opening)
    }

    // 位移同步写入，手指移动不排队启动协程。
    fun drag(delta: Float): Float {
        if (!initialized || closing) return 0f
        animation?.cancel()
        animation = null
        currentVelocity = 0f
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
        // 从展开档向下快扫，必须实际越过紧凑档才允许直接关闭。
        val target = when {
            offset >= 0f && projected > hidden / 2f -> hidden
            projected < -span / 2f -> -span
            else -> 0f
        }
        if (target == hidden) close(onDismiss, velocity)
        else {
            expanded = target < 0f
            animate(target, velocity)
        }
    }

    fun toggleExpanded() = requestExpansion(!expanded)

    fun expand() = requestExpansion(true)

    // 输入聚焦、标题手柄和高度按钮共用同一目标。
    private fun requestExpansion(value: Boolean) {
        if (closing || value == expanded) return
        dragging = false
        expanded = value
        animate(if (expanded) -span else 0f, currentVelocity)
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
        animate(hidden + closingExpansion, velocity.coerceAtLeast(0f), finished = onDismiss)
    }

    // 以当前行程归一化位移和速度，使不同屏幕密度、键盘高度下的收稳时间一致。
    private fun animate(target: Float, velocity: Float = 0f, opening: Boolean = false, finished: () -> Unit = {}) {
        if (motionAllowed && animation?.isActive == true && animationTarget == target && !closing) return
        animation?.cancel()
        animationTarget = target
        val start = offset
        val distance = target - start
        currentVelocity = 0f
        if (!motionAllowed || distance == 0f) {
            offset = target
            finished()
            return
        }
        animation = scope.launch {
            val progress = Animatable(0f)
            // 达到目标位置即收稳，无法因高速松手越过边界。
            progress.updateBounds(upperBound = 1f)
            val rate = (velocity / distance).coerceIn(-MaxReleaseRate, MaxReleaseRate)
            // 首帧即移动，避免长行程开场出现等待感。拖动释放仍延续手指速度。
            val spec = when {
                opening -> SheetEnter
                closing && velocity == 0f -> SheetExit
                else -> AppPageSpring
            }
            progress.animateTo(1f, spec, initialVelocity = rate) {
                offset = start + distance * value
                currentVelocity = this.velocity * distance
            }
            currentVelocity = 0f
            offset = target
            finished()
        }
    }
}
