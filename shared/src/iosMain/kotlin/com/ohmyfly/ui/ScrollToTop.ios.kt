// 原生空滚动视图只接收状态栏回顶事件，滚动目标由 Compose 当前页持有。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ohmyfly.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.darwin.NSObject
import platform.UIKit.UIView
import platform.UIKit.UIScrollView
import platform.UIKit.UIScrollViewDelegateProtocol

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
            if (scrollView.contentOffset.useContents { y } <= 0.0) scrollView.setContentOffset(CGPointMake(0.0, 2.0))
        } else {
            scrollView.scrollsToTop = false
            restoreScrollToTop(suppressed)
        }
    }
    val scrollDelegate = remember {
        object : NSObject(), UIScrollViewDelegateProtocol {
            override fun scrollViewShouldScrollToTop(scrollView: UIScrollView): Boolean {
                currentOnTop?.invoke()
                return false
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { restoreScrollToTop(suppressed); receiver.value = null }
    }
    UIKitView(
        factory = {
            UIScrollView(CGRectMake(0.0, 0.0, 2.0, 2.0)).apply {
                delegate = scrollDelegate
                showsVerticalScrollIndicator = false
                showsHorizontalScrollIndicator = false
                setContentSize(CGSizeMake(4.0, 4.0))
                setContentOffset(CGPointMake(0.0, 2.0))
                receiver.value = this
            }
        },
        modifier = Modifier.size(2.dp).onGloballyPositioned { receiver.value?.let(configure) },
        update = { receiver.value = it; configure(it) },
        onRelease = { it.scrollsToTop = false; it.delegate = null; restoreScrollToTop(suppressed) },
        properties = UIKitInteropProperties(interactionMode = null),
    )
}
