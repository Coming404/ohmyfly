// 塔台导入表单与悬浮抽屉共用的布局、触控及运动参数。
package com.ohmyfly.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object TowerImportMetrics {
    val ContentInset = SheetMetrics.contentInset
    val ContentGap = 16.dp
    val CompactGap = 8.dp
    val TouchSize = 48.dp
    val IconSize = 20.dp
    val CloseSurfaceSize = 32.dp
    val SmallIconSize = 16.dp
    val ButtonTextSize = 18.sp
    val BodySize = 16.sp
    val LabelSize = 14.sp
    val HintSize = 12.sp
    val EditorTextSize = 14.sp
    val EditorLineHeight = 21.sp
    // 名称和合并选项在可用宽度不足时分两行排列。
    val NameFieldMinWidth = 180.dp
    val EditorHeight = 176.dp
    val ScrollbarWidth = 3.dp
    val ScrollbarInset = 4.dp
    val ScrollbarMinHeight = 24.dp
    const val CountDelayMillis = 350L
    val FileEntryHeight = 144.dp
    val DashLength = 6.dp
    val DashGap = 4.dp
    val ButtonHeight = 56.dp
    val ButtonInset = 20.dp
    val ButtonClearance = ButtonHeight + ContentInset * 2
    val ButtonShadow = 8.dp
    val Outline = 1.dp
    val Indicator = 2.dp
    const val PressedContentAlpha = 0.55f
}
