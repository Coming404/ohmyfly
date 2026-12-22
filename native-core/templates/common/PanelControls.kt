// 通用面板样式随项目主题变化。选中状态不只依赖颜色，危险动作独立显示。
package com.ohmyfly.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.settings.SettingsIcons
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 只为确实可操作的行设置点击事件，选中标记与摘要分列以容纳长名称。
@Composable
internal fun Entry(
    title: String, summary: String? = null, icon: ImageVector? = null,
    art: (@Composable () -> Unit)? = null,
    chosen: Boolean = false, destructive: Boolean = false, click: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    BasicComponent(
        modifier = Modifier.heightIn(min = 48.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        startAction = if (icon == null && art == null) null else ({
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (art != null) Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { art() }
                if (icon != null) Icon(icon, null, tint = if (destructive) colors.error else colors.primary,
                    modifier = Modifier.size(22.dp))
            }
        }),
        endActions = if (!chosen) null else ({
            Text("已选", color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }),
        onClick = click, onClickLabel = title,
    ) {
        Text(title, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = when { destructive -> colors.error; chosen -> colors.primary; else -> colors.onSurface })
        if (!summary.isNullOrEmpty()) Text(summary, fontSize = 13.sp, maxLines = 3,
            overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariantSummary)
    }
}

// 输入区独立占一行，聚焦时保留标题，输入较长 URL 不挤压标题和旁边的操作。
@Composable
internal fun Field(title: String, value: String, change: (String) -> Unit) {
    val colors = MiuixTheme.colorScheme
    var active by remember { mutableStateOf(false) }
    val tint = if (active) colors.primary else colors.onSurfaceVariantSummary
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(title, color = tint, fontSize = 13.sp, modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
        BasicTextField(value, change, Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .onFocusChanged { active = it.isFocused }.semantics { contentDescription = title }
            .background(tint.copy(alpha = if (active) .10f else .065f), RoundedCornerShape(AppCorners.Control))
            .padding(horizontal = 13.dp, vertical = 13.dp),
            singleLine = true, textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
            cursorBrush = SolidColor(colors.primary))
    }
}

// 底部按钮保留触控热区，主操作与删除确认不共用颜色。
@Composable
internal fun Apply(title: String, enabled: Boolean = true, destructive: Boolean = false, action: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tint = if (destructive) colors.error else colors.primary
    Button(onClick = action, enabled = enabled, minHeight = 48.dp, cornerRadius = AppCorners.Control,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
        colors = ButtonDefaults.buttonColors(color = tint.copy(alpha = .115f), contentColor = tint)) {
        Text(title, fontWeight = FontWeight.SemiBold, color = tint.copy(alpha = if (enabled) 1f else .45f))
    }
}

// 输出文件摘要与跳过原因使用同一批计数，避免把候选数误写为生成数。
@Composable
internal fun ExportSummary(file: ResultFile, desk: Desk) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${file.count} 个航班", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            if (file.file.isNotBlank()) Text(file.file, fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
        }
        if (file.skipped > 0) TextButton(text = "跳过 ${file.skipped} 个", onClick = { desk.open(Panel.Skipped) })
    }
    if (file.structured > 0 && file.structured < file.count) {
        Text("其中 ${file.structured} 个航班仅在客户端请求 AJSON 时包含。", modifier = Modifier.padding(horizontal = 14.dp),
            color = colors.onSurfaceVariantSummary, fontSize = 13.sp)
    }
}
