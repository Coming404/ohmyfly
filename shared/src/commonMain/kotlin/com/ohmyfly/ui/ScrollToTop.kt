// 当前页共享回顶入口，设置子页只在可见时接管目标列表。
package com.ohmyfly.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val LocalScrollToTop = staticCompositionLocalOf<(() -> Unit)?> { null }
private val LocalSettingsScrollTarget = staticCompositionLocalOf<MutableState<LazyListState?>?> { null }
internal val LocalScrollPageActive = staticCompositionLocalOf { false }

@Composable
internal fun AppScrollToTop(
    destination: AppDestination,
    states: List<LazyListState>,
    content: @Composable () -> Unit,
) {
    val childTarget = remember { mutableStateOf<LazyListState?>(null) }
    val state = if (destination == AppDestination.Settings) childTarget.value else states[destination.ordinal]
    val scope = rememberCoroutineScope()
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    val motionAllowed = LocalAppMotionAllowed.current
    val onTop: (() -> Unit)? = state?.let { target ->
        {
            scrollJob?.cancel()
            scrollJob = scope.launch {
                if (motionAllowed) target.animateScrollToItem(0) else target.scrollToItem(0)
            }
        }
    }
    // 切页停止旧列表的回顶动画，不改变其他页面保存的位置。
    DisposableEffect(state) { onDispose { scrollJob?.cancel() } }
    CompositionLocalProvider(
        LocalScrollToTop provides onTop,
        LocalSettingsScrollTarget provides childTarget,
        LocalScrollPageActive provides (destination == AppDestination.Settings),
    ) {
        androidx.compose.foundation.layout.Box {
            content()
            NativeStatusBarScrollToTop(onTop)
        }
    }
}

@Composable
internal fun RegisterSettingsScrollTarget(state: LazyListState) {
    val target = LocalSettingsScrollTarget.current
    val active = LocalScrollPageActive.current
    DisposableEffect(target, state, active) {
        if (active) target?.value = state
        onDispose { if (active && target != null && target.value === state) target.value = null }
    }
}

@Composable
internal expect fun NativeStatusBarScrollToTop(onTop: (() -> Unit)?)
