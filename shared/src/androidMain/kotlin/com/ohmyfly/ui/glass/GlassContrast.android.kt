// Android 14 起公开对比度偏好，Android 13 保持标准配方。
package com.ohmyfly.ui.glass

import android.app.UiModeManager
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberGlassHighContrast(): State<Boolean> {
    val context = LocalContext.current
    val value = remember { mutableStateOf(false) }
    DisposableEffect(context) {
        if (Build.VERSION.SDK_INT >= 34) {
            val manager = requireNotNull(context.getSystemService(UiModeManager::class.java))
            val listener = UiModeManager.ContrastChangeListener { value.value = it > 0f }
            manager.addContrastChangeListener(context.mainExecutor, listener)
            value.value = manager.contrast > 0f
            onDispose { manager.removeContrastChangeListener(listener) }
        } else onDispose { }
    }
    return value
}
