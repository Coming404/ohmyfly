// 仅让同一个顶栏中的玻璃共享轮廓，不改变内容层和底部导航。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import com.ohmyfly.settings.MaterialMode
import com.ohmyfly.ui.glass.MochiGroup
import com.ohmyfly.ui.glass.rememberAnimatedGlassPreset
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
internal fun ChromeGroup(backdrop: Backdrop, content: @Composable BoxScope.() -> Unit) {
    val style = LocalChromeAppearance.current
    if (!style.enabled || style.mode != MaterialMode.LiquidGlass || !style.materialSettings.convexLensEnabled) {
        Box(content = content)
        return
    }
    val preset = rememberAnimatedGlassPreset(style.mode, style.dark, true, LocalAppMotionAllowed.current)
        .withSettings(style.materialSettings, style.dark)
    MochiGroup(backdrop, preset, content = content)
}
