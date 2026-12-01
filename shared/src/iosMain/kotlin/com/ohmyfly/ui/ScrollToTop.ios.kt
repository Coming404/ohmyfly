// 原生空滚动视图只接收状态栏回顶事件，滚动目标由 Compose 当前页持有。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ohmyfly.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSObject
import platform.UIKit.UIScrollView
import platform.UIKit.UIScrollViewDelegateProtocol

@Composable
internal actual fun NativeStatusBarScrollToTop(onTop: (() -> Unit)?) {
    val currentOnTop by rememberUpdatedState(onTop)
    val scrollDelegate = remember {
        object : NSObject(), UIScrollViewDelegateProtocol {
            override fun scrollViewShouldScrollToTop(scrollView: UIScrollView): Boolean {
                currentOnTop?.invoke()
                // 保持原生视图非零偏移，使后续状态栏点击仍能触发回顶。
                return false
            }
        }
    }
    UIKitView(
        factory = {
            UIScrollView(CGRectMake(0.0, 0.0, 1.0, 1.0)).apply {
                this.delegate = scrollDelegate
                showsVerticalScrollIndicator = false
                showsHorizontalScrollIndicator = false
                setContentSize(CGSizeMake(1.0, 2.0))
                setContentOffset(CGPointMake(0.0, 1.0))
            }
        },
        modifier = Modifier.size(1.dp),
        update = { it.scrollsToTop = onTop != null },
        onRelease = { it.scrollsToTop = false; it.delegate = null },
        // 不使用 hidden 或 alpha=0，保证原生视图仍是有效的回顶候选。
        properties = UIKitInteropProperties(interactionMode = null),
    )
}
