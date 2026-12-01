// 共用控件表面按材质选用自适应 Mochi 或既有 Melox，前景与触控布局保持原位。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import com.ohmyfly.settings.GlassMaterialSettings
import com.ohmyfly.settings.MaterialMode
import com.ohmyfly.ui.glass.*
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
internal fun ChromeSurface(
    backdrop: Backdrop, modifier: Modifier = Modifier,
    enabled: Boolean = LocalChromeAppearance.current.enabled,
    dark: Boolean = LocalChromeAppearance.current.dark,
    mode: MaterialMode = LocalChromeAppearance.current.mode,
    settings: GlassMaterialSettings = LocalChromeAppearance.current.materialSettings,
    contentOpacity: () -> Float = { 1f },
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled || mode != MaterialMode.LiquidGlass || !settings.convexLensEnabled) {
        Box(modifier.chromeMaterial(backdrop, enabled, dark, mode, materialSettings = settings), content = content)
        return
    }
    val group = LocalMochiGroup.current
    if (group != null) {
        MochiGroupItem(group, modifier, content)
        return
    }
    val motion = LocalAppMotionAllowed.current
    val scope = rememberCoroutineScope()
    val touch = remember(scope) { InteractiveHighlight(scope) }
    val preset = rememberAnimatedGlassPreset(mode, dark, enabled, motion).withSettings(settings, dark)
    val press = { if (motion) touch.pressProgress else 0f }
    MochiSurface(backdrop, preset, modifier
        .then(if (motion) touch.trackingGestureModifier else Modifier)
        .graphicsLayer {
            val scale = 1f + (MochiRegularParameters.PressedScale - 1f) * press()
            scaleX = scale; scaleY = scale
        }, press = press,
        touch = { if (motion) touch.normalizedPosition else Offset(0.5f, 0.5f) },
        contentOpacity = contentOpacity, content = content)
}
