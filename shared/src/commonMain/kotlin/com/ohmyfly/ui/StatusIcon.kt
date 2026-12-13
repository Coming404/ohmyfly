// 非交互状态标记共用圆底与符号，普通提示使用点亮的灯泡。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ohmyfly.ui.settings.MirrorIcons
import com.ohmyfly.ui.settings.SettingsIcons
import top.yukonga.miuix.kmp.basic.Icon

internal enum class StatusSemantic { Success, Error, Warning, Info, Pending, Tip }

/** 提示条和全局通知复用同一套浅深色灯泡配色。 */
internal object TipColors {
    // 白色线框需要足够深的琥珀底，避免小尺寸时亮部融在一起。
    val Disc = Color(0xFFCE7300)
    fun background(dark: Boolean) = if (dark) Color(0xFF443317) else Color(0xFFFFF2CD)
    fun foreground(dark: Boolean) = if (dark) Color(0xFFFFE2A3) else Color(0xFF714300)
}

internal object StatusIconMetrics {
    val Inline = 14.dp
    val Notification = 18.dp
    val Empty = 48.dp
    const val SymbolRatio = 0.65f
}

// 实色底保持足够深，白色图标在浅深主题下均有明确对比。
internal fun statusIconColor(semantic: StatusSemantic): Color = when (semantic) {
    StatusSemantic.Success -> Color(0xFF237C45)
    StatusSemantic.Error -> Color(0xFFB3261E)
    StatusSemantic.Warning -> Color(0xFF8A5A00)
    StatusSemantic.Info -> Color(0xFF246A86)
    StatusSemantic.Tip -> TipColors.Disc
    StatusSemantic.Pending -> Color(0xFF5F6368)
}

@Composable
internal fun StatusIcon(
    icon: ImageVector, semantic: StatusSemantic, description: String? = null,
    size: Dp = StatusIconMetrics.Inline,
) {
    Box(Modifier.size(size).background(statusIconColor(semantic), CircleShape),
        contentAlignment = Alignment.Center) {
        // 灯泡轮廓比实心符号窄，单独放大，保留底座与灯体之间的间隙。
        val ratio = if (semantic == StatusSemantic.Tip) 0.85f else StatusIconMetrics.SymbolRatio
        Icon(icon, description, Modifier.size(size * ratio), tint = Color.White)
    }
}

/** 普通提示与需要注意的警告分开处理，业务状态仍可显式传入自己的图标。 */
@Composable
internal fun StatusIcon(semantic: StatusSemantic, description: String? = null, size: Dp = StatusIconMetrics.Inline) {
    val icon = when (semantic) {
        StatusSemantic.Tip -> DriftIcons.Lightbulb
        StatusSemantic.Info -> SettingsIcons.Hint
        StatusSemantic.Success -> DriftIcons.Check
        StatusSemantic.Error, StatusSemantic.Warning -> MirrorIcons.Alert
        StatusSemantic.Pending -> SettingsIcons.Timer
    }
    StatusIcon(icon, semantic, description, size)
}
