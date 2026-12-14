// 导航页签不响应输入焦点的横向滚动，页面内列表仍保留自动避让能力。
package com.ohmyfly.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds

@OptIn(ExperimentalFoundationApi::class)
private object NavigationBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CatalogPager(
    state: PagerState,
    targetPage: Int,
    modifier: Modifier = Modifier,
    pageContent: @Composable PagerScope.(Int) -> Unit,
) {
    val motionAllowed = LocalAppMotionAllowed.current
    LaunchedEffect(state, targetPage, motionAllowed) {
        // 反向点回原页时，已停稳的页码可能没变，画面却仍在两页之间。
        if (state.currentPage == targetPage && state.currentPageOffsetFraction == 0f) return@LaunchedEffect
        if (motionAllowed) state.animatePage(targetPage)
        else state.scrollToPage(targetPage)
    }
    val pageBringIntoViewSpec = LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides NavigationBringIntoViewSpec) {
        HorizontalPager(
            state = state,
            modifier = modifier.clipToBounds(),
            userScrollEnabled = false,
        ) { page ->
            // 只限制分页器，垂直列表继续使用原来的输入法避让策略。
            CompositionLocalProvider(LocalBringIntoViewSpec provides pageBringIntoViewSpec) {
                pageContent(page)
            }
        }
    }
}

/** 从当前分页偏移接续，最后校正整数像素，快速反向也不跳回起点。 */
private suspend fun PagerState.animatePage(target: Int) {
    scroll(MutatePriority.UserInput) {
        val distance = target - currentPage - currentPageOffsetFraction
        val stride = layoutInfo.pageSize + layoutInfo.pageSpacing
        updateTargetPage(target)
        var consumed = 0f
        if (stride > 0) {
            animate(0f, 1f, animationSpec = AppPageSpring) { progress, _ ->
                consumed += scrollBy(distance * stride * progress - consumed)
            }
        }
        // 取消时由新手势接管，只有完整走完的动画可以校正最后的像素误差。
        updateCurrentPage(target)
    }
}
