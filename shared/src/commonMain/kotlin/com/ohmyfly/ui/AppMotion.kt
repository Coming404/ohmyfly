// 屏幕与面板停在目标位置，按压反馈保留独立的弹性。
package com.ohmyfly.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale

internal const val AppTransitionDurationMillis = 180
// 临界阻尼承接拖动速度，页面不再越过目标，控制反馈单独调节。
internal val AppPageSpring = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 560f, visibilityThreshold = 0.0025f)
internal val AppControlSpring = spring(dampingRatio = 0.68f, stiffness = 760f, visibilityThreshold = 0.001f)
internal val SearchOpenSpec = tween<IntSize>(220, easing = FastOutSlowInEasing)
internal val SearchCloseSpec = tween<IntSize>(AppTransitionDurationMillis, easing = FastOutSlowInEasing)
internal val LocalAppMotionAllowed = staticCompositionLocalOf { true }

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
