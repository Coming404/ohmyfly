// iOS 系统提高对比度随通知更新，材质仍由共用 Compose 绘制。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.ohmyfly.ui.glass

import androidx.compose.runtime.*
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIAccessibilityDarkerSystemColorsEnabled
import platform.UIKit.UIAccessibilityDarkerSystemColorsStatusDidChangeNotification

@Composable
internal actual fun rememberGlassHighContrast(): State<Boolean> {
    val value = remember { mutableStateOf(UIAccessibilityDarkerSystemColorsEnabled()) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val token = center.addObserverForName(UIAccessibilityDarkerSystemColorsStatusDidChangeNotification,
            null, NSOperationQueue.mainQueue) { value.value = UIAccessibilityDarkerSystemColorsEnabled() }
        value.value = UIAccessibilityDarkerSystemColorsEnabled()
        onDispose { center.removeObserver(token) }
    }
    return value
}
