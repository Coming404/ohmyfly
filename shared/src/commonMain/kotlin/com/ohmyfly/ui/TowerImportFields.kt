// 导入方式与编辑区域按原型分栏，切换只改变可见输入，不清空其他来源草稿。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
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

@Composable
internal fun TowerImportEditor(draft: TowerImportDraft, motion: TowerImportSheetMotion, toggleExpanded: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val value = if (draft.mode == "text") draft.text else draft.urls
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Box(Modifier.fillMaxWidth().layout { measurable, limits ->
        val height = TowerImportMetrics.EditorHeight.roundToPx() + motion.expansionPx.toInt()
        val placeable = measurable.measure(limits.copy(minHeight = height, maxHeight = height))
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }.clip(AppCorners.shape(AppCorners.Input)).background(LocalAppSurfaceColors.current.page)
        .border(TowerImportMetrics.Outline, if (focused) colors.primary else colors.dividerLine, AppCorners.shape(AppCorners.Input))) {
        BasicTextField(value = value, onValueChange = {
            if (draft.mode == "text") draft.text = it else draft.urls = it
            draft.failure = null
        }, enabled = !draft.reading, modifier = Modifier.fillMaxSize()
            .padding(start = TowerImportMetrics.ContentInset, top = TowerImportMetrics.ContentInset,
                end = TowerImportMetrics.ContentInset, bottom = TowerImportMetrics.TouchSize)
            .focusRequester(focusRequester).onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = "订阅地址、协议链接或 YAML 正文" },
            textStyle = catalogInputStyle().copy(color = colors.onSurface, fontSize = TowerImportMetrics.BodySize,
                lineHeight = TowerImportMetrics.LineHeight), cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Default))
        if (value.isEmpty() && !focused) TowerImportExamples(Modifier.fillMaxSize()
            .padding(bottom = TowerImportMetrics.TouchSize).verticalScroll(rememberScrollState())
            .clickable(interactionSource = null, indication = null, enabled = !draft.reading) {
                focusRequester.requestFocus(); keyboard?.show()
            }.padding(TowerImportMetrics.ContentInset))
        IconButton(onClick = hapticClick(toggleExpanded), enabled = !draft.reading,
            modifier = Modifier.align(Alignment.BottomEnd).size(TowerImportMetrics.TouchSize),
            cornerRadius = AppCorners.Toolbar, backgroundColor = Color.Transparent) {
            Icon(if (motion.expanded) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                if (motion.expanded) "收起输入框" else "展开输入框", Modifier.size(TowerImportMetrics.SmallIconSize),
                tint = colors.onSurfaceVariantSummary)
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
