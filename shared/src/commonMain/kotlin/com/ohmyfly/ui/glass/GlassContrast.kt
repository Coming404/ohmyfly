// 仅把系统可访问性偏好输入共用材质，不保存为应用设置。
package com.ohmyfly.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State

@Composable
internal expect fun rememberGlassHighContrast(): State<Boolean>
