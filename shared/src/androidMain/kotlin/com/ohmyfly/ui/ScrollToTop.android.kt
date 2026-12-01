// Android 通过应用顶栏回顶，系统状态栏由系统处理。
package com.ohmyfly.ui

import androidx.compose.runtime.Composable

@Composable
internal actual fun NativeStatusBarScrollToTop(onTop: (() -> Unit)?) = Unit
