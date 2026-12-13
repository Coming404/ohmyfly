// 导入方式与编辑区域按原型分栏，切换只改变可见输入，不清空其他来源草稿。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.settings.MirrorIcons
import com.ohmyfly.ui.settings.SettingsIcons
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TowerImportTabs(draft: TowerImportDraft) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        listOf(Triple("url", "链接 / YAML", MirrorIcons.Link), Triple("file", "本地文件", SettingsIcons.File),
            Triple("crawl", "全网打野", MirrorIcons.Globe)).forEach { (id, label, icon) ->
            val selected = draft.mode == id
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val tint = if (pressed) colors.onSurfaceVariantSummary.copy(alpha = TowerImportMetrics.PressedContentAlpha)
                else if (selected) colors.primary else colors.onSurfaceVariantSummary
            Column(Modifier.weight(1f).selectable(selected = selected, enabled = !draft.reading,
                interactionSource = interaction, indication = null,
                role = Role.Tab, onClick = hapticClick { draft.mode = id }), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.heightIn(min = TowerImportMetrics.TouchSize), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
                    Icon(icon, null, Modifier.size(TowerImportMetrics.IconSize), tint = tint)
                    Text(label, autoSize = CatalogTextSizing.CompactButton, maxLines = 1, color = tint,
                        fontWeight = FontWeight.SemiBold, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.fillMaxWidth().height(TowerImportMetrics.Indicator).background(colors.dividerLine)) {
                    if (selected) Box(Modifier.align(Alignment.Center).fillMaxWidth(0.5f).fillMaxHeight()
                        .background(colors.primary, AppCorners.Capsule))
                }
            }
        }
    }
}

// 按分类重建输入法编辑会话，避免上一栏的组合文字写入切换后的名称。
@Composable
internal fun TowerImportName(draft: TowerImportDraft, canMerge: Boolean, enabled: Boolean) {
    val colors = MiuixTheme.colorScheme
    val nameKey = draft.nameKey
    val label = if (draft.merge) "合并后名称" else "塔台名称"
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap),
        verticalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
        key(nameKey) {
            BasicTextField(
                value = draft.name,
                onValueChange = { draft.updateName(nameKey, it) },
                modifier = Modifier.weight(1f).widthIn(min = TowerImportMetrics.NameFieldMinWidth)
                    .clip(AppCorners.shape(AppCorners.Input)).background(LocalAppSurfaceColors.current.page)
                    .semantics { contentDescription = "$label，选填" },
                enabled = enabled, singleLine = true, cursorBrush = SolidColor(colors.primary),
                textStyle = catalogInputStyle().copy(color = colors.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.TouchSize)
                        .padding(horizontal = TowerImportMetrics.ContentInset, vertical = TowerImportMetrics.CompactGap),
                        contentAlignment = Alignment.CenterStart) {
                        if (draft.name.isEmpty()) Text("$label（选填）", fontSize = TowerImportMetrics.LabelSize,
                            color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                },
            )
        }
        if (canMerge) {
            Row(Modifier.heightIn(min = TowerImportMetrics.TouchSize)
                .toggleable(draft.merge, enabled = enabled, role = Role.Switch,
                    onValueChange = hapticChange { draft.merge = it; draft.failure = null }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
                Text("合并塔台", fontSize = TowerImportMetrics.LabelSize, fontWeight = FontWeight.Medium)
                Switch(checked = draft.merge, onCheckedChange = null, enabled = enabled,
                    modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}

@Composable
internal fun TowerImportUnavailable() {
    Column(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.EditorHeight)
        .padding(vertical = TowerImportMetrics.ContentInset), verticalArrangement = Arrangement.Center) {
        TowerImportMessage("全网打野暂未开放，请使用链接 / YAML 或本地文件导入")
    }
}
