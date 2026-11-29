// 主导航与独立圆形设置共享布局，连接只绘制两个本体之间的平滑颈部。
package com.ohmyfly.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ohmyfly.settings.MaterialMode
import com.ohmyfly.ui.*
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SplitGlassNavigation(
    destination: AppDestination, onDestination: (AppDestination) -> Unit,
    backdrop: Backdrop, enabled: Boolean, dark: Boolean, mode: MaterialMode,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = LocalAppMotionAllowed.current
    val progress by animateFloatAsState(if (pressed && motion) 1f else 0f,
        spring(MochiRegularParameters.Damping, MochiRegularParameters.PositionOmega * MochiRegularParameters.PositionOmega))
    val scale by animateFloatAsState(if (pressed && motion) MochiRegularParameters.PressScale else 1f,
        spring(MochiRegularParameters.Damping, MochiRegularParameters.SizeOmega * MochiRegularParameters.SizeOmega))
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val diameter = with(LocalDensity.current) {
        maxOf(ChromeMetrics.NavigationHeight,
            (ChromeMetrics.NavigationIconSize.toPx() + ChromeMetrics.NavigationLabelHeight.toPx() +
                (ChromeMetrics.NavigationVerticalInset * 2 + ChromeMetrics.NavigationLabelGap).toPx()).toDp())
    }
    val gap = MochiRegularParameters.SpacingDp.dp
    val preset = rememberAnimatedGlassPreset(mode, dark, enabled, motion)
        .withSettings(LocalChromeAppearance.current.materialSettings, dark)
    val highlight = rememberGlassHighlight(enabled, motion, preset)
    val surface = MiuixTheme.colorScheme.surfaceContainer
    Box(modifier.height(diameter), contentAlignment = Alignment.Center) {
        if (enabled && progress > 0f) {
            Box(Modifier.matchParentSize().drawBackdrop(backdrop, shape = { RectangleShape }, effects = {
                mochiRegular(preset, progress, scale, preset.effectiveSurfaceColor ?: surface, rtl)
            }))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically) {
            GlassNavigationSurface(destination, onDestination, backdrop, enabled, dark, mode, Modifier.weight(1f))
            val selected = destination == AppDestination.Settings
            Box(Modifier.size(diameter).graphicsLayer {
                translationX = (if (rtl) 1f else -1f) * gap.toPx() * progress
                scaleX = scale
                scaleY = scaleX
            }.then(if (enabled) Modifier.glassSurface(backdrop, NavigationBarShape, preset, surface, highlight)
                else Modifier.background(surface, CircleShape))
                .selectable(selected, interactionSource = interaction, indication = null, role = Role.Tab,
                    onClick = hapticClick { onDestination(AppDestination.Settings) }),
                contentAlignment = Alignment.Center) {
                Icon(AppDestination.Settings.icon, "设置", Modifier.size(ChromeMetrics.ToolbarIconSize),
                    tint = if (selected) MiuixTheme.colorScheme.primary else appIconTint())
            }
        }
    }
}
