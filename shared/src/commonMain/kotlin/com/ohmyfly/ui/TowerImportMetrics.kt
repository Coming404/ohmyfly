// 塔台导入表单与悬浮抽屉共用的布局、触控及运动参数。
package com.ohmyfly.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring as springAnimation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.shapes.AppCorners

internal object TowerImportMetrics {
    val OuterGap = 8.dp
    val ContentInset = 16.dp
    val ContentGap = 16.dp
    val CompactGap = 8.dp
    val SheetRadius = AppCorners.Input + ContentInset
    val MaxWidth = 600.dp
    val TouchSize = 48.dp
    val IconSize = 20.dp
    val HandleWidth = 32.dp
    val HandleHeight = 4.dp
    val HandleArea = 20.dp
    val CloseSurfaceSize = 32.dp
    val SmallIconSize = 16.dp
    val HeadingSize = 20.sp
    val ButtonTextSize = 18.sp
    val BodySize = 16.sp
    val LabelSize = 14.sp
    val HintSize = 12.sp
    val LineHeight = 24.sp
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
    val Shadow = 20.dp
    val ButtonShadow = 8.dp
    val Outline = 1.dp
    val Indicator = 2.dp
    const val OpenDurationMillis = 360
    const val CloseDurationMillis = 300
    const val ResizeDurationMillis = 300
    const val ProjectionSeconds = 0.18f
    const val ShadowAlpha = 0.12f
    const val PressedContentAlpha = 0.55f
    const val HandleAlpha = 0.25f
    const val Damping = 1f
    const val Stiffness = 260f
    fun spring() = springAnimation<Float>(dampingRatio = Damping, stiffness = Stiffness)
    fun opening() = tween<Float>(OpenDurationMillis, easing = LinearOutSlowInEasing)
    fun closing() = tween<Float>(CloseDurationMillis, easing = FastOutSlowInEasing)
    fun resizing() = tween<Float>(ResizeDurationMillis, easing = FastOutSlowInEasing)
}
