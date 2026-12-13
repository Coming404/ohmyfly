// 状态式正文编辑器独立管理滚动；统计在后台防抖执行，不参与抽屉逐帧测量。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.settings.SettingsIcons
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TowerImportEditor(draft: TowerImportDraft, motion: AppSheetMotion, maxMiB: Int, toggleExpanded: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val state = if (draft.mode == "text") draft.textEditor else draft.urlEditor
    val empty by remember(state) { derivedStateOf { state.text.isEmpty() } }
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scroll = rememberScrollState()
    val counts = rememberTowerInputCount(state, maxMiB, draft)
    Column(verticalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
        Box(Modifier.fillMaxWidth().layout { measurable, limits ->
            val height = TowerImportMetrics.EditorHeight.roundToPx() + motion.expansionPx.toInt()
            val placeable = measurable.measure(limits.copy(minHeight = height, maxHeight = height))
            layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
        }.clip(AppCorners.shape(AppCorners.Input)).background(LocalAppSurfaceColors.current.page)
            .border(TowerImportMetrics.Outline, if (focused) colors.primary else colors.dividerLine, AppCorners.shape(AppCorners.Input))) {
            BasicTextField(state = state, enabled = !draft.reading, scrollState = scroll,
                modifier = Modifier.fillMaxSize().padding(start = TowerImportMetrics.ContentInset, top = TowerImportMetrics.ContentInset,
                    end = TowerImportMetrics.TouchSize, bottom = TowerImportMetrics.ContentInset)
                    .focusRequester(focusRequester).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = "订阅地址、协议链接或 YAML 正文" },
                textStyle = catalogInputStyle().copy(color = colors.onSurface, fontSize = TowerImportMetrics.BodySize,
                    lineHeight = TowerImportMetrics.LineHeight), cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Default))
            Box(Modifier.matchParentSize().padding(top = TowerImportMetrics.ContentInset, end = TowerImportMetrics.ScrollbarInset,
                bottom = TowerImportMetrics.TouchSize).drawWithContent {
                if (scroll.maxValue > 0) {
                    val visible = size.height
                    val thumb = (visible * visible / (visible + scroll.maxValue)).coerceAtLeast(TowerImportMetrics.ScrollbarMinHeight.toPx()).coerceAtMost(visible)
                    val y = (visible - thumb) * scroll.value.toFloat() / scroll.maxValue
                    val width = TowerImportMetrics.ScrollbarWidth.toPx()
                    drawRoundRect(colors.onSurfaceVariantSummary, Offset(size.width - width, y), Size(width, thumb), CornerRadius(width))
                }
            })
            if (empty && !focused) TowerImportExamples(Modifier.fillMaxSize()
                .padding(end = TowerImportMetrics.TouchSize).verticalScroll(rememberScrollState())
                .clickable(interactionSource = null, indication = null, enabled = !draft.reading) {
                    focusRequester.requestFocus(); keyboard?.show()
                }.padding(start = TowerImportMetrics.ContentInset, top = TowerImportMetrics.ContentInset,
                    bottom = TowerImportMetrics.ContentInset))
            // 按钮只占右侧触控区，正文最后一行和光标可以使用完整高度。
            IconButton(onClick = hapticClick(toggleExpanded), enabled = !draft.reading && motion.span > 0f,
                modifier = Modifier.align(Alignment.BottomEnd).size(TowerImportMetrics.TouchSize),
                cornerRadius = AppCorners.Toolbar, backgroundColor = Color.Transparent) {
                Box(Modifier.size(TowerImportMetrics.CloseSurfaceSize)
                    .background(LocalAppSurfaceColors.current.card, AppCorners.Circle), contentAlignment = Alignment.Center) {
                    Icon(if (motion.expanded) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                        if (motion.expanded) "收起输入框" else "展开输入框",
                        Modifier.size(TowerImportMetrics.IconSize), tint = colors.onSurface)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
            Icon(SettingsIcons.File, null, Modifier.size(TowerImportMetrics.SmallIconSize), tint = colors.onSurfaceVariantSummary)
            Text("${counts.links} 个订阅地址，${counts.protocols} 个协议链接，${counts.yamlNodes} 个 YAML 节点",
                fontSize = TowerImportMetrics.HintSize, color = colors.onSurfaceVariantSummary)
        }
        counts.error?.let { CatalogNotice(it) }
    }
}

// 只发布最新输入的解析结果；共享解析器返回的会话由计数函数及时释放。
@Composable
private fun rememberTowerInputCount(state: androidx.compose.foundation.text.input.TextFieldState, maxMiB: Int, draft: TowerImportDraft): TowerInputCount {
    var counts by remember(state) { mutableStateOf(TowerInputCount()) }
    LaunchedEffect(state, maxMiB) {
        snapshotFlow { state.text.toString() }.collectLatest { value ->
            draft.failure = null
            delay(TowerImportMetrics.CountDelayMillis)
            counts = withContext(Dispatchers.Default) {
                try {
                    if (value.isBlank()) return@withContext TowerInputCount()
                    com.ohmyfly.subscription.validateSubscriptionBody(value, maxMiB)
                    countTowerInput(value)
                } catch (error: CancellationException) { throw error
                } catch (_: Exception) { TowerInputCount(error = "正文无法解析或超过 $maxMiB MiB，请检查内容") }
            }
        }
    }
    return counts
}
