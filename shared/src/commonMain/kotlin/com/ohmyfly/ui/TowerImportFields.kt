// 导入方式与编辑区域按原型分栏，切换只改变可见输入，不清空其他来源草稿。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.settings.MirrorIcons
import com.ohmyfly.ui.settings.SettingsIcons
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TowerImportTabs(draft: TowerImportDraft) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        listOf(Triple("url", "链接 / YAML", MirrorIcons.Link), Triple("file", "本地文件", SettingsIcons.File),
            Triple("crawl", "全网打野", MirrorIcons.Globe)).forEach { (id, label, icon) ->
            val selected = draft.mode == id
            val tint = if (selected) colors.primary else colors.onSurfaceVariantSummary
            Column(Modifier.weight(1f).selectable(selected = selected, enabled = !draft.reading,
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

@Composable
internal fun TowerImportEditor(draft: TowerImportDraft, expanded: Boolean, toggleExpanded: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val value = if (draft.mode == "text") draft.text else draft.urls
    var focused by remember { mutableStateOf(false) }
    val update: (String) -> Unit = {
        if (draft.mode == "text") draft.text = it else draft.urls = it
        draft.failure = null
    }
    Column(Modifier.fillMaxWidth().clip(AppCorners.shape(AppCorners.Input))
        .background(LocalAppSurfaceColors.current.page)
        .border(TowerImportMetrics.Outline, if (focused) colors.primary else colors.dividerLine, AppCorners.shape(AppCorners.Input))) {
        BasicTextField(value = value, onValueChange = update, enabled = !draft.reading,
            modifier = Modifier.fillMaxWidth()
                .height(if (expanded) TowerImportMetrics.ExpandedEditorHeight else TowerImportMetrics.EditorHeight)
                .padding(TowerImportMetrics.ContentInset).onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "订阅地址、节点链接或 YAML 正文" },
            textStyle = catalogInputStyle().copy(color = colors.onSurface, fontSize = TowerImportMetrics.BodySize,
                lineHeight = TowerImportMetrics.LineHeight), cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Default),
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) Text("订阅地址、节点链接或 YAML 正文", fontSize = TowerImportMetrics.BodySize,
                        color = colors.onSurfaceVariantSummary)
                    field()
                }
            })
        Row(Modifier.fillMaxWidth().padding(start = TowerImportMetrics.ContentInset, end = TowerImportMetrics.CompactGap),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("地址或链接每行一条\nYAML 正文单独导入，保留缩进", fontSize = TowerImportMetrics.HintSize,
                    color = colors.onSurfaceVariantSummary)
                if (value.isNotEmpty()) Text("${value.lineSequence().count()} 行  ${value.length} 字符",
                    fontSize = TowerImportMetrics.HintSize, color = colors.onSurfaceVariantSummary)
            }
            TextButton(text = "粘贴", onClick = hapticClick {
                readCatalogText()?.let { update(listOf(value, it).filter(String::isNotBlank).joinToString("\n")) }
            }, enabled = !draft.reading, minWidth = TowerImportMetrics.TouchSize, minHeight = TowerImportMetrics.TouchSize,
                insideMargin = PaddingValues(TowerImportMetrics.CompactGap), textStyle = catalogInputStyle().copy(fontSize = TowerImportMetrics.LabelSize))
            Spacer(Modifier.width(TowerImportMetrics.CompactGap))
            IconButton(onClick = hapticClick(toggleExpanded), enabled = !draft.reading,
                modifier = Modifier.align(Alignment.Bottom).size(TowerImportMetrics.TouchSize), cornerRadius = AppCorners.Toolbar,
                backgroundColor = colors.surfaceContainer) {
                Icon(if (expanded) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                    if (expanded) "收起输入框" else "展开输入框", Modifier.size(TowerImportMetrics.IconSize),
                    tint = if (expanded) colors.primary else colors.onSurfaceVariantSummary)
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
        .clip(AppCorners.shape(AppCorners.Input)).background(LocalAppSurfaceColors.current.page)
        .padding(TowerImportMetrics.ContentInset), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(MirrorIcons.Globe, null, Modifier.size(TowerImportMetrics.TouchSize))
        Spacer(Modifier.height(TowerImportMetrics.CompactGap))
        Text("暂未开放", fontSize = TowerImportMetrics.LabelSize, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}
