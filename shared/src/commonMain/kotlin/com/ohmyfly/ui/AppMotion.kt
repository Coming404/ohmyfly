// 导航和小控件使用相同的回弹节奏，短行程更快收稳。
package com.ohmyfly.ui

import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale

internal const val AppTransitionDurationMillis = 180
// 同一阻尼比决定回弹幅度。页面以页为单位，控件以归一化进度为单位。
internal val AppPageSpring = spring(dampingRatio = 0.68f, stiffness = 400f, visibilityThreshold = 0.0025f)
internal val AppControlSpring = spring(dampingRatio = AppPageSpring.dampingRatio, stiffness = 760f, visibilityThreshold = 0.001f)
// 抽屉与搜索框复用同一组弹簧，尺寸动画按像素收稳。
internal val AppControlSizeSpring = spring(
    dampingRatio = AppControlSpring.dampingRatio,
    stiffness = AppControlSpring.stiffness,
    visibilityThreshold = androidx.compose.ui.unit.IntSize(1, 1),
)
internal val LocalAppMotionAllowed = staticCompositionLocalOf { true }

// 用有限的横向拉伸消化过冲，跨多页和高速松手也只拉伸至多 3%。
private const val PageStretchLimit = 0.03f
internal fun pageStretch(overshoot: Float): Float = (overshoot * 0.5f).coerceIn(0f, PageStretchLimit)

internal fun appMotionAllowed(reduceMotion: Boolean, systemScale: Float): Boolean =
    !reduceMotion && systemScale > 0f

/** App-owned animations only; Miuix internals still use the platform's coroutine scale. */
@Composable
internal fun AppMotion(reduceMotion: Boolean, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val systemScale = scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    CompositionLocalProvider(
        LocalAppMotionAllowed provides appMotionAllowed(reduceMotion, systemScale),
        content = content,
    )
}
