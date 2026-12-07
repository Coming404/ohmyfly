// 导入方式与编辑区域按原型分栏，切换只改变可见输入，不清空其他来源草稿。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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

// 名称沿用当前业务的 256 字符边界，不引入原型中用于演示的截断规则。
@Composable
internal fun TowerImportName(draft: TowerImportDraft) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.TouchSize)
        .clip(AppCorners.shape(AppCorners.Input)).background(LocalAppSurfaceColors.current.page)
        .padding(TowerImportMetrics.ContentInset), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
        Text("塔台名称", fontSize = TowerImportMetrics.LabelSize, fontWeight = FontWeight.SemiBold)
        BasicTextField(value = draft.name, onValueChange = { draft.name = it; draft.failure = null },
            modifier = Modifier.weight(1f).semantics { contentDescription = "塔台名称，选填" },
            enabled = !draft.reading, singleLine = true, cursorBrush = SolidColor(colors.primary),
            textStyle = catalogInputStyle().copy(color = colors.onSurface),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), decorationBox = { field ->
                Box {
                    if (draft.name.isEmpty()) Text("选填，留空自动命名", fontSize = TowerImportMetrics.LabelSize,
                        color = colors.onSurfaceVariantSummary)
                    field()
                }
            })
    }
}

@Composable
internal fun TowerImportUnavailable() {
    Column(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.EditorHeight)
        .padding(vertical = TowerImportMetrics.ContentInset), verticalArrangement = Arrangement.Center) {
        TowerImportMessage("全网打野暂未开放，请使用链接 / YAML 或本地文件导入")
    }
}
