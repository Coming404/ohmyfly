// 原生空滚动视图只接收状态栏回顶事件，滚动目标由 Compose 当前页持有。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ohmyfly.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import platform.UIKit.UIScrollViewContentInsetAdjustmentBehavior.UIScrollViewContentInsetAdjustmentNever
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.darwin.NSObject
import platform.UIKit.UIView
import platform.UIKit.UIScrollView
import platform.UIKit.UIScrollViewDelegateProtocol

private const val ScrollReceiverOffset = 100.0
private const val ScrollReceiverContentHeight = 10000.0

private fun UIView.suppressScrollToTopExcept(
    receiver: UIScrollView, previous: MutableMap<UIScrollView, Boolean>,
) {
    if (this is UIScrollView && this !== receiver && this.scrollsToTop) {
        previous[this] = true
        this.scrollsToTop = false
    }
    subviews.filterIsInstance<UIView>().forEach { it.suppressScrollToTopExcept(receiver, previous) }
}

private fun restoreScrollToTop(previous: MutableMap<UIScrollView, Boolean>) {
    previous.forEach { (view, enabled) -> view.scrollsToTop = enabled }
    previous.clear()
}

@Composable
internal actual fun NativeStatusBarScrollToTop(onTop: (() -> Unit)?) {
    val currentOnTop by rememberUpdatedState(onTop)
    val receiver = remember { mutableStateOf<UIScrollView?>(null) }
    val suppressed = remember { linkedMapOf<UIScrollView, Boolean>() }
    val configure: (UIScrollView) -> Unit = { scrollView ->
        if (currentOnTop != null) {
            scrollView.window?.rootViewController?.view?.suppressScrollToTopExcept(scrollView, suppressed)
            scrollView.scrollsToTop = true
            if (scrollView.contentOffset.useContents { y } <= 0.0)
                scrollView.setContentOffset(CGPointMake(0.0, ScrollReceiverOffset))
        } else {
            scrollView.scrollsToTop = false
            restoreScrollToTop(suppressed)
        }
    }
    val scrollDelegate = remember {
        object : NSObject(), UIScrollViewDelegateProtocol {
            override fun scrollViewShouldScrollToTop(scrollView: UIScrollView): Boolean {
                currentOnTop?.invoke()
                return currentOnTop != null
            }

            // 原生回顶完成后重新置为非零偏移，下一次状态栏轻点仍可触发。
            override fun scrollViewDidScrollToTop(scrollView: UIScrollView) {
                scrollView.setContentOffset(CGPointMake(0.0, ScrollReceiverOffset))
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { restoreScrollToTop(suppressed); receiver.value = null }
    }
    UIKitView(
        factory = {
            object : UIScrollView(CGRectMake(0.0, 0.0, 100.0, 1.0)) {
                // UIKit 插入窗口后再排除其他回顶候选，避免首次布局早于原生挂载。
                override fun didMoveToWindow() {
                    super.didMoveToWindow()
                    configure(this)
                }
            }.apply {
                delegate = scrollDelegate
                contentInsetAdjustmentBehavior = UIScrollViewContentInsetAdjustmentNever
                showsVerticalScrollIndicator = false
                showsHorizontalScrollIndicator = false
                setContentSize(CGSizeMake(100.0, ScrollReceiverContentHeight))
                setContentOffset(CGPointMake(0.0, ScrollReceiverOffset))
                receiver.value = this
            }
        },
        modifier = Modifier.fillMaxWidth().height(1.dp).onGloballyPositioned { receiver.value?.let(configure) },
        update = { receiver.value = it; configure(it) },
        onRelease = { it.scrollsToTop = false; it.delegate = null; restoreScrollToTop(suppressed) },
    )
}
