// 抽屉只有两个连续行程，展开改变内容高度，关闭只平移整个外壳。
package com.ohmyfly.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ProjectionSeconds = 0.16f
private const val EnterMillis = 340
private const val ExitMillis = 250
private const val SettleMillis = 300
private const val MinTravelMillis = 100

/** 开合期间只更新合成层，正文和输入框保持当前高度。 */
internal fun Modifier.sheetPosition(motion: AppSheetMotion): Modifier = graphicsLayer {
    translationY = motion.translationPx
    alpha = if (motion.initialized) 1f else 0f
}

/** 退出组合时取消当前抽屉的动画。 */
@Composable
internal fun rememberSheetMotion(): AppSheetMotion {
    val scope = rememberCoroutineScope()
    return remember(scope) { AppSheetMotion(scope) }
}

@Stable
internal class AppSheetMotion(private val scope: CoroutineScope) {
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
    var maximumPx by mutableIntStateOf(0)
        private set

    // 高度和滑出分别存进度。输入法改变锚点时直接按新行程换算，动画时钟不重启。
    private var hidden by mutableFloatStateOf(0f)
    private var expansion by mutableFloatStateOf(0f)
    private var slide by mutableFloatStateOf(1f)
    val expansionPx by derivedStateOf { (span * expansion).roundToInt() }
    // 可见高度和顶部裁剪量互补，始终使用同一个整数行程。
    val clippedTopPx by derivedStateOf { span.roundToInt() - expansionPx }
    val presence: Float get() = 1f - slide
    val translationPx: Float get() = if (slide == 0f) 0f else slide * (hidden + expansionPx)
    val offset: Float get() = translationPx - expansion * span
    private var backStart: Float? = null
    private var motionAllowed = true
    private var animation: Job? = null
    private var currentVelocity = 0f
    private var moved = false
    var settling by mutableStateOf(false)
        private set

    /** 首次拿到可用高度才入场，之后的尺寸更新不重新发起停靠。 */
    fun updateBounds(fit: Float, maximum: Float, hiddenOffset: Float, motion: Boolean) {
        if (closing) return
        span = (maximum - fit).coerceAtLeast(0f)
        maximumPx = maximum.roundToInt()
        hidden = hiddenOffset
        motionAllowed = motion
        if (!initialized) {
            initialized = true
            settleTo(0f, 0f, EnterMillis)
        } else if (!motion && !dragging && backStart == null) {
            stop()
            slide = 0f
            expansion = if (expanded) 1f else 0f
        }
    }

    /** 拖动接管时立即停下旧动画，不等下一次位移才中断。 */
    fun takeOver() {
        if (!initialized || closing || backStart != null || dragging) return
        stop()
        moved = false
        dragging = true
    }

    /** 手势按像素跟手，跨过紧凑高度时将剩余位移交给另一段行程。 */
    fun drag(delta: Float): Float {
        if (!initialized || closing || backStart != null) return 0f
        val before = offset
        val next = (before + delta).coerceIn(-span, hidden)
        if (before == next) return 0f
        takeOver()
        moved = true
        moveTo(next)
        return next - before
    }

    private fun moveTo(pixels: Float) {
        expansion = if (pixels < 0f && span > 0f) (-pixels / span).coerceAtMost(1f) else 0f
        slide = if (pixels > 0f) (pixels / hidden).coerceAtMost(1f) else 0f
    }

    /** 展开档先经过紧凑档，只有实际向下拉出紧凑档才允许关闭。 */
    fun settle(velocity: Float, onDismiss: () -> Unit) {
        if (closing || !dragging) return
        dragging = false
        // 仅按住手柄暂停入场时，松手后接续原目标，不能把尚未入场的距离当成下拉。
        if (!moved) {
            settleTo(if (expanded) 1f else 0f, 0f)
            return
        }
        val projected = offset + velocity * ProjectionSeconds
        if (offset >= 0f && projected > hidden / 2f) {
            close(onDismiss, velocity)
            return
        }
        expanded = span > 0f && projected < -span / 2f
        settleTo(if (expanded) 1f else 0f, velocity)
    }

    fun toggleExpanded() = requestExpansion(!expanded)

    fun expand() = requestExpansion(true)

    /** 按钮与输入焦点使用同一个停靠目标。 */
    private fun requestExpansion(value: Boolean) {
        if (closing || value == expanded || backStart != null) return
        dragging = false
        expanded = value
        settleTo(if (value) 1f else 0f, currentVelocity)
    }

    /** 系统返回只带动整张抽屉平移，取消时回到原高度。 */
    fun predictBack(progress: Float) {
        if (!initialized || closing) return
        if (backStart == null) {
            stop()
            dragging = false
            backStart = slide
        }
        val start = checkNotNull(backStart)
        slide = start + (1f - start) * progress.coerceIn(0f, 1f)
    }

    fun cancelBack() {
        if (backStart == null || closing) return
        backStart = null
        settleTo(if (expanded) 1f else 0f, 0f)
    }

    /** 展开状态直接整张滑出，退场完成才释放表单。 */
    fun close(onDismiss: () -> Unit, velocity: Float = 0f) {
        if (closing) return
        closing = true
        dragging = false
        val start = slide
        val travel = 1f - start
        transition(travel * (hidden + expansionPx), travel, velocity, ExitMillis, onDismiss) { progress ->
            slide = start + travel * progress
        }
    }

    /** 每帧使用当前停靠点；跨档时按剩余像素分配两段位移。 */
    private fun settleTo(target: Float, velocity: Float, duration: Int = SettleMillis) {
        val startExpansion = expansion
        val startSlide = slide
        val distance = -target * span - offset
        val fraction = maxOf(startSlide, abs(target - startExpansion))
        transition(distance, fraction, velocity, duration) { progress ->
            val remaining = 1f - progress
            if (startSlide > 0f && startExpansion == 0f && target > 0f) {
                moveTo(startSlide * hidden * remaining - target * span * progress)
            } else {
                slide = startSlide * remaining
                expansion = startExpansion * remaining + target * progress
            }
        }
    }

    private fun stop() {
        animation?.cancel()
        animation = null
        settling = false
        currentVelocity = 0f
    }

    /** 贝塞尔起点斜率接续同向手速，终点斜率为零；短行程按距离缩短。 */
    private fun transition(
        distance: Float, fraction: Float, velocity: Float, duration: Int,
        finished: () -> Unit = {}, move: (Float) -> Unit,
    ) {
        stop()
        if (!motionAllowed || abs(distance) < 1f) {
            move(1f)
            finished()
            return
        }
        val startX = if (closing) 0.32f else 0.24f
        val endX = if (closing) 0.54f else 0.26f
        // 高速滑动优先缩短余程，起点切线仍与手速相接，避免抬手后突然变慢。
        val rate = (velocity / distance).coerceAtLeast(0f)
        val travelMillis = duration * sqrt(fraction)
        val speedMillis = if (rate > 0f) 1000f / (startX * rate) else travelMillis
        val millis = minOf(travelMillis, speedMillis).roundToInt().coerceAtLeast(MinTravelMillis)
        val startY = (startX * millis * rate / 1000f).coerceAtMost(1f)
        val curve = CubicBezierEasing(startX, startY, endX, 1f)
        settling = true
        animation = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            animate(0f, 1f, animationSpec = tween(millis, easing = curve)) { progress, speed ->
                move(progress)
                currentVelocity = speed * distance
            }
            currentVelocity = 0f
            settling = false
            finished()
        }
    }
}
