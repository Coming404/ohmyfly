// 非交互状态标记共用实色圆底和白色符号，按钮图标继续使用各自的交互样式。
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
import top.yukonga.miuix.kmp.basic.Icon

internal enum class StatusSemantic { Success, Error, Warning, Info, Pending }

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
    StatusSemantic.Pending -> Color(0xFF5F6368)
}

@Composable
internal fun StatusIcon(
    icon: ImageVector, semantic: StatusSemantic, description: String? = null,
    size: Dp = StatusIconMetrics.Inline,
) {
    Box(Modifier.size(size).background(statusIconColor(semantic), CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(size * StatusIconMetrics.SymbolRatio), tint = Color.White)
    }
}
