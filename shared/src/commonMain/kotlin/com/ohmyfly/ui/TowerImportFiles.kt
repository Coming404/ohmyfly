// 文件选择仍使用现有平台选择器和延迟读取契约，不把选择成功误标成解析完成。
package com.ohmyfly.ui

import androidx.compose.foundation.background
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
    Column(Modifier.fillMaxWidth().clip(AppCorners.shape(AppCorners.Input)).background(LocalAppSurfaceColors.current.page)) {
        Button(onClick = hapticClick {
            scope.launch {
                draft.reading = true
                draft.failure = null
                try {
                    draft.files = draft.files + picker.pick(limit - draft.files.size)
                } catch (e: CancellationException) { throw e
                } catch (e: Exception) { draft.failure = e.message ?: "文件选择失败"
                } finally { draft.reading = false }
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.FileEntryHeight),
            enabled = !draft.reading && draft.files.size < limit, cornerRadius = AppCorners.Input,
            insideMargin = PaddingValues(TowerImportMetrics.ContentInset)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.ContentGap)) {
                Icon(SettingsIcons.File, null, Modifier.size(TowerImportMetrics.IconSize))
                Column(Modifier.weight(1f)) {
                    Text(if (draft.files.isEmpty()) "选择 YAML 文件" else "继续添加 YAML 文件",
                        fontSize = TowerImportMetrics.BodySize, fontWeight = FontWeight.SemiBold)
                    Text(if (replacing) "选择一个 .yaml 或 .yml 文件" else "可多选 .yaml 或 .yml 文件",
                        fontSize = TowerImportMetrics.HintSize, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                Icon(MirrorIcons.Add, null, Modifier.size(TowerImportMetrics.IconSize))
            }
        }
        draft.files.forEachIndexed { index, file ->
            Row(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.TouchSize)
                .padding(start = TowerImportMetrics.ContentInset, end = TowerImportMetrics.CompactGap),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
                Icon(SettingsIcons.File, null, Modifier.size(TowerImportMetrics.IconSize))
                Column(Modifier.weight(1f)) {
                    Text(file.name, maxLines = 1, fontSize = TowerImportMetrics.LabelSize, overflow = TextOverflow.Ellipsis)
                    Text("已选择", fontSize = TowerImportMetrics.HintSize, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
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
