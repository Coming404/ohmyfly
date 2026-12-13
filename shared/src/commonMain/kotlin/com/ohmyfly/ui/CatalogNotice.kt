// 塔台与航班的就地反馈胶囊；长信息可换行，容器不固定高度。
package com.ohmyfly.ui

import com.ohmyfly.shapes.AppCorners

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class CatalogNoticeKind(val semantic: StatusSemantic, val description: String) {
    Error(StatusSemantic.Error, "错误"),
    Warning(StatusSemantic.Warning, "警告"),
    Success(StatusSemantic.Success, "成功"),
    Info(StatusSemantic.Tip, "提示"),
}

// 多行反馈使用明确的红、琥珀、绿语义配色，浅深色均保留可见对比。
@Composable
internal fun CatalogNotice(text: String, kind: CatalogNoticeKind = CatalogNoticeKind.Error) {
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val foreground = when (kind) {
        CatalogNoticeKind.Error -> if (dark) Color(0xFFFF8A8A) else Color(0xFFC62828)
        CatalogNoticeKind.Warning -> if (dark) Color(0xFFFFD54F) else Color(0xFF8A5A00)
        CatalogNoticeKind.Info -> TipColors.foreground(dark)
        CatalogNoticeKind.Success -> if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
    }
    val background = when (kind) {
        CatalogNoticeKind.Info -> TipColors.background(dark)
        CatalogNoticeKind.Error -> if (dark) Color(0xFF54272B) else Color(0xFFFFE2E2)
        else -> foreground.copy(alpha = 0.12f)
    }
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        .background(background, AppCorners.shape(AppCorners.Card)).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(kind.semantic, description = kind.description)
        Text(text, modifier = Modifier.weight(1f), color = foreground,
            fontSize = CatalogTextSizing.Notice, lineHeight = 18.sp,
            softWrap = true, maxLines = Int.MAX_VALUE, overflow = androidx.compose.ui.text.style.TextOverflow.Clip)
    }
}
