// 底部材质与操作切换集中管理，选择业务仍由原宿主负责。
package com.ohmyfly

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.ohmyfly.settings.AppSettings
import com.ohmyfly.settings.MaterialMode
import com.ohmyfly.ui.*
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
internal fun SelectionFloatingToolbar(
    mode: CatalogSelectionMode?, towerId: Long, selectedIds: Set<String>, towerIds: Set<Long>,
    settings: AppSettings, backdrop: Backdrop, enabled: Boolean, dark: Boolean, onDone: () -> Unit,
) {
    val adaptive = enabled && settings.materialMode == MaterialMode.LiquidGlass && settings.glassMaterial.convexLensEnabled
    if (adaptive || mode == null) return
    key(mode, towerId) {
        CatalogSelectionHost(mode, selectedIds.mapNotNull { it.toLongOrNull() }.toSet(), towerIds, settings,
            toolbarModifier = Modifier.offset(y = -ChromeMetrics.BottomToolbarLift)
                .chromeMaterial(backdrop, enabled, dark, settings.materialMode, NavigationBarShape), onDone = onDone)
    }
}

@Composable
internal fun AppBottomBar(
    destination: AppDestination, onDestination: (AppDestination) -> Unit,
    mode: CatalogSelectionMode?, towerId: Long, selectedIds: Set<String>, towerIds: Set<Long>,
    settings: AppSettings, backdrop: Backdrop, enabled: Boolean, dark: Boolean,
    settingsChild: Boolean, imeVisible: Boolean, onDone: () -> Unit,
) {
    if (settingsChild || imeVisible) return
    if (enabled && settings.materialMode == MaterialMode.LiquidGlass && settings.glassMaterial.convexLensEnabled) {
        MochiBottomBar(destination, onDestination, backdrop, settings, dark, mode, towerId,
            selectedIds.mapNotNull { it.toLongOrNull() }.toSet(), towerIds, onDone)
    } else if (mode == null) {
        DriftNavigationBar(destination, onDestination, backdrop, enabled, dark, settings.materialMode)
    }
}
