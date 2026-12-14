// 抽屉标题与操作区分开命中，避免长标题或大字号挤压关闭按钮。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.shapes.AppCorners
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 只有存在两个可达高度时才提供点按操作，手柄始终允许拖动。 */
@Composable
internal fun SheetHeader(
    title: String, enabled: Boolean, motion: AppSheetMotion, dismissed: () -> Unit,
    modifier: Modifier = Modifier, startAction: @Composable (() -> Unit)? = null,
    close: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxWidth().sheetDrag(motion, enabled, dismissed)) {
        val toggle = if (motion.span > 0f) Modifier.clickable(
            interactionSource = null, indication = null, enabled = enabled,
            role = Role.Button, onClickLabel = if (motion.expanded) "收起" else "展开",
            onClick = hapticClick(motion::toggleExpanded),
        ).semantics {
            contentDescription = "调整抽屉高度"
            stateDescription = if (motion.expanded) "已展开" else "内容高度"
        } else Modifier
        Box(Modifier.align(Alignment.TopCenter)
            .size(ChromeMetrics.ControlSize * 2, ChromeMetrics.ControlSize).then(toggle),
            contentAlignment = Alignment.TopCenter) {
            Box(Modifier.padding(top = (SheetMetrics.handleArea - SheetMetrics.handleHeight) / 2)
                .size(SheetMetrics.handleWidth, SheetMetrics.handleHeight)
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = SheetMetrics.handleAlpha), AppCorners.Capsule))
        }
        Row(Modifier.fillMaxWidth().padding(top = SheetMetrics.handleArea, bottom = AppCorners.Compact)
            .heightIn(min = ChromeMetrics.ControlSize),
            verticalAlignment = Alignment.CenterVertically) {
            val balanced = startAction != null || close != null
            if (balanced) Box(Modifier.weight(1.5f), contentAlignment = Alignment.CenterStart) { startAction?.invoke() }
            Text(title, Modifier.weight(3f).semantics { heading() }, fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (balanced) Box(Modifier.weight(1.5f), contentAlignment = Alignment.CenterEnd) {
                if (close != null) IconButton(onClick = hapticClick(close), enabled = enabled,
                    modifier = Modifier.size(ChromeMetrics.ControlSize), cornerRadius = AppCorners.Toolbar,
                    backgroundColor = Color.Transparent) {
                    Box(Modifier.size(32.dp).background(LocalAppSurfaceColors.current.page, AppCorners.Circle),
                        contentAlignment = Alignment.Center) {
                        Icon(DriftIcons.Clear, "关闭", Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
