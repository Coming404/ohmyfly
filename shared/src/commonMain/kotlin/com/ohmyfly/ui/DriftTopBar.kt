// 顶栏控件沿用系统安全区，滚动内容不再被整条状态栏遮罩覆盖。
package com.ohmyfly.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.settings.MaterialMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val LocalHeaderBackdrop = staticCompositionLocalOf<Backdrop> { error("顶栏背景尚未初始化") }

@Composable
internal fun DriftTopBar(
    title: String,
    backdrop: Backdrop,
    glassEnabled: Boolean,
    dark: Boolean,
    materialMode: MaterialMode,
    titleCount: Long? = null,
    titleCapsule: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val onTop = LocalScrollToTop.current
    val canTapToTop = onTop != null && top.yukonga.miuix.kmp.utils.platform() != top.yukonga.miuix.kmp.utils.Platform.IOS
    val tapToTop = if (canTapToTop) {
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClickLabel = "回到顶部", onClick = onTop)
    } else Modifier
    val safeArea = Modifier.windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    )
    // Android 留出应用内回顶热区；iOS 无标题时仍只保留系统安全区。
    if (title.isEmpty() && onBack == null && actions == null) {
        Spacer(Modifier.fillMaxWidth().then(safeArea).then(tapToTop)
            .heightIn(min = if (canTapToTop) ChromeMetrics.ControlSize else 0.dp))
        return
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    CompositionLocalProvider(LocalHeaderBackdrop provides backdrop) {
        Row(
            // 安全区只用于控件定位，顶部左右两侧不绘制额外遮挡。
            modifier = Modifier.fillMaxWidth().then(safeArea)
                .padding(horizontal = 16.dp, vertical = 5.dp)
                .heightIn(min = ChromeMetrics.ControlSize),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onBack != null) {
                HeaderAction(
                    label = "返回",
                    icon = MiuixIcons.Basic.ArrowRight,
                    onClick = onBack,
                    iconModifier = Modifier.graphicsLayer { scaleX = if (rtl) 1f else -1f },
                )
            }
            // 回顶仅覆盖标题和留白，返回与操作按钮（包括禁用态）保持独立。
            if (title.isNotEmpty()) Box(Modifier.weight(1f).heightIn(min = ChromeMetrics.ControlSize).then(tapToTop),
                contentAlignment = Alignment.CenterStart) {
                if (titleCapsule || titleCount != null) ChromeSurface(backdrop, enabled = glassEnabled,
                    dark = dark, mode = materialMode) {
                    Row(Modifier.heightIn(min = ChromeMetrics.TitleCapsuleHeight)
                        .padding(horizontal = ChromeMetrics.TitleInset).semantics { heading() },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, Modifier.weight(1f, fill = false), fontSize = ChromeMetrics.TitleSize,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        titleCount?.let { Text(it.toString(), fontSize = ChromeMetrics.TitleSize,
                            fontWeight = FontWeight.Bold, maxLines = 1) }
                    }
                } else Text(title, modifier = Modifier.semantics { heading() }, fontSize = ChromeMetrics.TitleSize,
                    fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else Spacer(Modifier.weight(1f).heightIn(min = ChromeMetrics.ControlSize).then(tapToTop))
            if (actions != null) {
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}

@Composable
internal fun HeaderAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    iconModifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val backdrop = LocalHeaderBackdrop.current
    val iconTint = tint ?: appIconTint()
    val interaction = remember { MutableInteractionSource() }
    TooltipBox(text = label) {
        // 可见玻璃面与点击区一致，独立按钮不再套用更小的内圆。
        Box(
            Modifier.defaultMinSize(minWidth = ChromeMetrics.ControlSize, minHeight = ChromeMetrics.ControlSize).clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = hapticClick(onClick),
            ),
            contentAlignment = Alignment.Center,
        ) {
            ChromeSurface(backdrop, Modifier.size(ChromeMetrics.ToolbarButtonSize)) {
                Box(Modifier.size(ChromeMetrics.ToolbarButtonSize).indication(interaction, LocalIndication.current),
                    contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = label,
                        tint = if (enabled) iconTint else iconTint.copy(alpha = 0.38f),
                        modifier = Modifier.size(ChromeMetrics.ToolbarIconSize).then(iconModifier),
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeaderTextAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MiuixTheme.colorScheme.primary,
) {
    val backdrop = LocalHeaderBackdrop.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled,
                role = Role.Button, onClick = hapticClick(onClick)),
        contentAlignment = Alignment.Center,
    ) {
        ChromeSurface(backdrop) {
        Row(Modifier.heightIn(min = ChromeMetrics.ToolbarButtonSize).indication(interaction, LocalIndication.current)
            .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChromeMetrics.ActionGap)) {
            Icon(icon, label, Modifier.size(ChromeMetrics.ToolbarIconSize), tint = if (enabled) tint else tint.copy(alpha = 0.38f))
            Text(label, color = if (enabled) tint else tint.copy(alpha = 0.38f),
                fontWeight = FontWeight.SemiBold, fontSize = ChromeMetrics.ToolbarLabelSize,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
    }
}
