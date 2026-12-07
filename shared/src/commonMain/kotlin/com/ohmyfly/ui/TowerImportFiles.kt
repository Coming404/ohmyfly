// 文件选择仍使用现有平台选择器和延迟读取契约，不把选择成功误标成解析完成。
package com.ohmyfly.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import com.ohmyfly.subscription.SubscriptionFileTypes
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.ohmyfly.settings.SubscriptionSettings
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.subscription.LocalSubscriptionFilePicker
import com.ohmyfly.ui.settings.MirrorIcons
import com.ohmyfly.ui.settings.SettingsIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TowerImportFiles(draft: TowerImportDraft, settings: SubscriptionSettings, replacing: Boolean) {
    val picker = LocalSubscriptionFilePicker.current
    val scope = rememberCoroutineScope()
    val limit = if (replacing) 1 else settings.fileLimit
    val enabled = !draft.reading && draft.files.size < limit
    val colors = MiuixTheme.colorScheme
    val outlineColor = if (enabled) colors.outline else colors.disabledOnSurface
    val shape = AppCorners.shape(AppCorners.Input)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
        Column(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.FileEntryHeight).clip(shape)
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val stroke = Stroke(TowerImportMetrics.Outline.toPx(), pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(TowerImportMetrics.DashLength.toPx(), TowerImportMetrics.DashGap.toPx())))
                onDrawBehind { drawOutline(outline, outlineColor, style = stroke) }
            }.clickable(enabled = enabled, role = Role.Button, onClick = hapticClick {
                scope.launch {
                    draft.reading = true
                    draft.failure = null
                    try {
                        draft.files = draft.files + picker.pick(limit - draft.files.size)
                    } catch (e: CancellationException) { throw e
                    } catch (e: Exception) { draft.failure = e.message ?: "文件选择失败"
                    } finally { draft.reading = false }
                }
            }).padding(TowerImportMetrics.ContentInset), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap, Alignment.CenterVertically)) {
            Icon(SettingsIcons.File, null, Modifier.size(TowerImportMetrics.CloseSurfaceSize),
                tint = if (enabled) colors.primary else colors.disabledOnSurface)
            Text(if (draft.files.isEmpty()) "选择文件" else "继续添加文件", fontSize = TowerImportMetrics.BodySize,
                fontWeight = FontWeight.SemiBold, color = if (enabled) colors.onSurface else colors.disabledOnSurface)
            Text(SubscriptionFileTypes.description, fontSize = TowerImportMetrics.LabelSize, color = colors.onSurfaceVariantSummary)
        }
        TowerImportMessage("每批最多 $limit 个文件，每个不超过 ${settings.maxMiB} MiB；导入后开始读取解析")
        draft.files.forEachIndexed { index, file ->
            Row(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.TouchSize)
                .padding(start = TowerImportMetrics.ContentInset, end = TowerImportMetrics.CompactGap),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
                Icon(SettingsIcons.File, null, Modifier.size(TowerImportMetrics.IconSize))
                Column(Modifier.weight(1f)) {
                    Text(file.name, maxLines = 1, fontSize = TowerImportMetrics.LabelSize, overflow = TextOverflow.Ellipsis)
                    TowerImportMessage("已选择", StatusSemantic.Success)
                }
                IconButton(onClick = hapticClick {
                    draft.files = draft.files.filterIndexed { i, _ -> i != index }
                    draft.failure = null
                }, enabled = !draft.reading, modifier = Modifier.size(TowerImportMetrics.TouchSize), cornerRadius = AppCorners.Toolbar) {
                    Icon(MirrorIcons.Trash, "移除 ${file.name}", Modifier.size(TowerImportMetrics.IconSize), tint = MiuixTheme.colorScheme.error)
                }
            }
        }
    }
}
