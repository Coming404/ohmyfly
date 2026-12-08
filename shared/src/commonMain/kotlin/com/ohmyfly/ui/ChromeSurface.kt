// 共用控件使用同一套材质，前景与触控布局保持原位。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.ohmyfly.settings.GlassMaterialSettings
import com.ohmyfly.settings.MaterialMode
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
internal fun ChromeSurface(
    backdrop: Backdrop, modifier: Modifier = Modifier,
    enabled: Boolean = LocalChromeAppearance.current.enabled,
    dark: Boolean = LocalChromeAppearance.current.dark,
    mode: MaterialMode = LocalChromeAppearance.current.mode,
    settings: GlassMaterialSettings = LocalChromeAppearance.current.materialSettings,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.chromeMaterial(backdrop, enabled, dark, mode, materialSettings = settings), content = content)
}
