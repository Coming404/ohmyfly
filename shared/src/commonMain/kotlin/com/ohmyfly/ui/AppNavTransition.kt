// 设置页在滑退时跟随手势，释放后连续减速并停在目标页。
package com.ohmyfly.ui

import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

// 子页沿用一级页面的弹簧，交互返回时由导航栈接续手指速度。
private val appNavSettleSpec = NavSettleSpec.Spring(
    dampingRatio = AppPageSpring.dampingRatio,
    stiffness = AppPageSpring.stiffness,
    clampOvershoot = true,
)

private val appNavMotion = NavMotion(
    commit = appNavSettleSpec,
    cancel = appNavSettleSpec,
    programmatic = appNavSettleSpec,
)

// 各层始终以一页宽为间距，进退和 RTL 都使用同一连续坐标。
internal fun appNavTranslationX(relativeDepth: Float, width: Int, rtl: Boolean): Float =
    (if (rtl) 1f else -1f) * relativeDepth * width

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
