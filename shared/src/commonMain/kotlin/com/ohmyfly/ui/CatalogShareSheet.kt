// 单节点与多节点共享同一个 YAML 导出抽屉，成功反馈保留在抽屉内。
package com.ohmyfly.ui

import com.ohmyfly.catalog.CatalogExportResult
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.settings.MirrorDialog
import com.ohmyfly.ui.settings.MirrorIcons

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ohmyfly.ui.settings.SettingsIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet

@Composable
internal fun CatalogShareSheet(ids: Set<Long>, onClose: () -> Unit, onChecksUpdated: () -> Unit = {}) {
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var pendingExport by remember(ids) { mutableStateOf<CatalogExportResult?>(null) }
    var pendingFile by remember(ids) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val export: (Boolean, CatalogExportResult?) -> Unit = { file, prepared ->
        busy = true
        notice = null
        scope.launch {
            try {
                // 确认只消费此前展示警告的同一份 YAML，不重新读取数据库或加载核心。
                val result = prepared ?: exportCatalogYaml(ids)
                if (prepared == null && result.warnings.isNotEmpty()) {
                    pendingFile = file
                    pendingExport = result
                } else {
                    if (file) shareCatalogFile(result.yaml) else copyCatalogText(result.yaml)
                    failed = false
                    notice = if (file) "已打开系统分享" else "已复制 Mihomo YAML"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                com.ohmyfly.catalog.logCatalogFailure(if (prepared == null) "Mihomo 导出预检" else "导出已确认配置", error)
                failed = true
                notice = "导出失败，请重试"
            } finally {
                busy = false
                if (prepared == null) onChecksUpdated()
            }
        }
    }
    OverlayBottomSheet(show = true, insideMargin = catalogSheetMargin(), title = "分享 ${ids.size} 个航班", onDismissRequest = { if (!busy) onClose() }, cornerRadius = AppCorners.Sheet) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            notice?.let { CatalogNotice(it, if (failed) CatalogNoticeKind.Error else CatalogNoticeKind.Success) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            CatalogAction("导出 YAML 文件", SettingsIcons.Backup, Modifier.fillMaxWidth(), enabled = !busy && ids.isNotEmpty()) { export(true, null) }
            CatalogAction("复制 YAML", SettingsIcons.Backup, Modifier.fillMaxWidth(), enabled = !busy && ids.isNotEmpty()) { export(false, null) }
            CatalogTextButton("完成", enabled = !busy, onClick = hapticClick(onClose))
        }
    }
    MirrorDialog(
        show = pendingExport != null,
        title = "部分航班未通过 Mihomo 检查",
        icon = MirrorIcons.Alert,
        dismissible = !busy,
        onDismiss = { if (!busy) pendingExport = null },
        onDismissFinished = {},
        footer = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                CatalogTextButton("取消", enabled = !busy, onClick = hapticClick { pendingExport = null })
                CatalogAction("仍然导出", SettingsIcons.Backup, enabled = !busy) {
                    pendingExport?.let { result ->
                        pendingExport = null
                        export(pendingFile, result)
                    }
                }
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("以下航班及原因：")
            pendingExport?.warnings.orEmpty().forEach { Text(it, fontSize = 13.sp) }
            Text("确认后仍会导出全部所选航班。", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}
