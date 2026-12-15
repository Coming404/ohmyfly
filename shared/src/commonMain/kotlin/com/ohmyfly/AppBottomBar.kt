// 底部材质与操作切换集中管理，选择业务仍由原宿主负责。
package com.ohmyfly

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.ohmyfly.settings.AppSettings
import com.ohmyfly.ui.*
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
internal fun SelectionFloatingToolbar(
    mode: CatalogSelectionMode?, towerId: Long, selectedIds: Set<String>, towerIds: Set<Long>,
    settings: AppSettings, backdrop: Backdrop, enabled: Boolean, dark: Boolean, onDone: () -> Unit,
) {
    if (mode == null) return
    key(mode, towerId) {
        CatalogSelectionHost(mode, selectedIds.mapNotNull { it.toLongOrNull() }.toSet(), towerIds, settings,
            toolbarModifier = Modifier.offset(y = -ChromeMetrics.BottomToolbarLift)
                .chromeMaterial(backdrop, enabled, dark, settings.materialMode, NavigationBarShape), onDone = onDone)
    }
}

@Composable
internal fun AppBottomBar(
    destination: AppDestination, onDestination: (AppDestination) -> Unit,
    mode: CatalogSelectionMode?, settings: AppSettings, backdrop: Backdrop, enabled: Boolean, dark: Boolean,
    settingsChild: Boolean,
) {
    if (settingsChild || mode != null) return
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val bottom = navigationBottomInset()
    val threshold = with(density) { (bottom + ChromeMetrics.NavigationHeight).roundToPx() }
    // 键盘露出导航所在区域时就开始进场，避免等待键盘完全消失后才插入底栏。
    val visible by remember(ime, density, threshold) {
        derivedStateOf { ime.getBottom(density) < threshold }
    }
    val motion = LocalAppMotionAllowed.current
    // 底栏留在布局树中。键盘收起时无需重新测量标签和创建玻璃层。
    val reveal by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (motion) tween(AppTransitionDurationMillis) else snap(),
    )
    val semantics = if (visible) Modifier else Modifier.clearAndSetSemantics { }
    Box(semantics.graphicsLayer {
        translationY = size.height * (1f - reveal)
        alpha = reveal
    }) {
        DriftNavigationBar(destination, onDestination, backdrop, enabled, dark, settings.materialMode)
    }
}
