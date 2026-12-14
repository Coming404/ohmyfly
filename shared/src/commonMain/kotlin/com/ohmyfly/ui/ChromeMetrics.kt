// 导航与独立控件共用尺寸，避免普通态和选择态出现不同的点击区域。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.utils.Platform
import top.yukonga.miuix.kmp.utils.platform
import androidx.compose.ui.unit.sp

internal object ChromeMetrics {
    val TowerCardInset = 14.dp
    val TowerFlightsHorizontalInset = TowerCardInset
    val TowerFlightsBottomInset = 12.dp
    val ControlSize = 44.dp
    val CompactActionHeight = 28.dp
    val CompactActionInset = 8.dp
    val CompactActionLabel = 11.sp
    val LogBodySize = 12.sp
    val LogLineHeight = 18.sp
    val LogRecordGap = 0.dp
    val LogCopyIconSize = 14.dp
    val LogRefreshIconSize = LogCopyIconSize
    val LogSectionHeight = 24.dp
    val SettingsArrowWidth = 10.dp
    val ToolbarButtonSize = 44.dp
    val TowerActionSize = 48.dp
    val ToolbarIconSize = 20.dp
    val ToolbarLabelSize = 13.sp
    val TitleSize = 16.sp
    val ActionGap = 6.dp
    val TitleInset = 14.dp
    val TopBarHeight = 54.dp
    val TitleCapsuleHeight = ControlSize
    val NavigationHeight = 62.dp
    val NavigationIconSize = 26.dp
    val NavigationLabelSize = 10.sp
    val NavigationLabelHeight = 14.sp
    val NavigationOuterInset = 32.dp
    val NavigationMaxWidth = 420.dp
    val NavigationInnerInset = 4.dp
    val NavigationVerticalInset = 8.dp
    val NavigationLabelGap = 2.dp
    val NavigationBottomInset = 28.dp
    val AndroidNavigationBottomInset = 8.dp
    // 选中底色单独收紧，导航和批量操作的触控高度保持不变。
    val NavigationSelectionInset = 4.dp
    val NavigationTabInset = 12.dp
    val NavigationIndicatorHeight = 56.dp
    val NavigationIndicatorInset = 3.dp
    val BottomToolbarLift = 8.dp
    val OutlineWidth = 0.5.dp
    const val OutlineAlpha = 0.10f
}

// 导航外壳与悬浮抽屉共用相对窗口底边的距离，避免重复叠加安全区。
@Composable
internal fun navigationBottomInset(): Dp {
    if (platform() == Platform.IOS) return ChromeMetrics.NavigationBottomInset
    val density = LocalDensity.current
    return with(density) { WindowInsets.safeDrawing.getBottom(this).toDp() } + ChromeMetrics.AndroidNavigationBottomInset
}
