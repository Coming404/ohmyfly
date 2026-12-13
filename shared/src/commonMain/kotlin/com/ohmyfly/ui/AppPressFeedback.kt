// 按钮复用现有点击事件。工具栏只在自身范围替换图标按压反馈。
package com.ohmyfly.ui

import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import top.yukonga.miuix.kmp.utils.SinkFeedback

private val ButtonPress = SinkFeedback(sinkAmount = 0.96f, animationSpec = AppControlSpring)
private val IconPress = SinkFeedback(sinkAmount = 0.90f, animationSpec = AppControlSpring)

/** 小图标需要较大的相对变化，长按钮保持文字可读。 */
@Composable
internal fun appPressIndication(compact: Boolean = false): Indication = when {
    !LocalAppMotionAllowed.current -> LocalIndication.current
    compact -> IconPress
    else -> ButtonPress
}

/** 工具栏的图标按钮从局部主题取得反馈，沿用各自的点击和禁用状态。 */
@Composable
internal fun ToolbarPressFeedback(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIndication provides appPressIndication(compact = true), content = content)
}
