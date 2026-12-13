// 主页面和设置子页使用同一套到位回弹。导航栈仍负责滑退期间的位置和速度。
package com.ohmyfly.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

// 子页沿用一级页面的弹簧，交互返回时由导航栈接续手指速度。
private val appNavSettleSpec = NavSettleSpec.Spring(
    dampingRatio = AppPageSpring.dampingRatio,
    stiffness = AppPageSpring.stiffness,
    clampOvershoot = false,
)

private val appNavMotion = NavMotion(
    commit = appNavSettleSpec,
    cancel = appNavSettleSpec,
    programmatic = appNavSettleSpec,
)

// 各层始终以一页宽为间距，进退和 RTL 都使用同一连续坐标。
internal fun appNavTranslationX(relativeDepth: Float, width: Int, rtl: Boolean): Float =
    (if (rtl) 1f else -1f) * relativeDepth * width

/** 设置栈只有首页和一层子页。越过两端后，抵消外层多走的距离并转为横向形变。 */
internal fun Modifier.settingsRebound(scope: NavTransitionScope, home: Boolean): Modifier = graphicsLayer {
    val excess = if (home) scope.relativeDepth.coerceAtMost(0f) else scope.relativeDepth.coerceAtLeast(0f)
    translationX = -appNavTranslationX(excess, scope.layoutSize.width, scope.layoutDirection == LayoutDirection.Rtl)
    scaleX = 1f + pageStretch(kotlin.math.abs(excess))
}

/** 触摸期间完全跟随导航栈，松手后由原有转场驱动器接续速度。 */
internal val AppNavTransition: NavTransition = navGraphicsTransition(
    motion = appNavMotion,
) { scope ->
    alpha = 1f
    translationX = appNavTranslationX(
        relativeDepth = scope.relativeDepth,
        width = scope.layoutSize.width,
        rtl = scope.layoutDirection == LayoutDirection.Rtl,
    )
}
