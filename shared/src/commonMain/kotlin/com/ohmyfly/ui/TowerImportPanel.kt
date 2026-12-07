// 塔台导入保持既有后台队列契约，表单和抽屉退出分别管理各自状态。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalFocusManager
import com.ohmyfly.catalog.CatalogImportSource
import com.ohmyfly.catalog.CatalogTower
import com.ohmyfly.settings.SubscriptionSettings
import com.ohmyfly.shapes.AppCorners
import kotlinx.coroutines.Deferred
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Import
import androidx.compose.ui.text.font.FontWeight

@Composable
internal fun TowerImportPanel(
    ready: Boolean, settings: SubscriptionSettings, target: CatalogTower?,
    onSubmit: (List<CatalogImportSource>, String, Boolean, Long?) -> Deferred<Unit>, onClose: () -> Unit,
) {
    val draft = remember(target?.id) { TowerImportDraft(target) }
    val focus = LocalFocusManager.current
    val messages = LocalAppMessages.current
    var submitted by remember { mutableStateOf(false) }
    TowerImportSheet(title = if (target == null) "塔台导入" else "重新导入", busy = draft.reading,
        hasEditor = draft.mode == "url" || draft.mode == "text",
        onClose = onClose,
        action = { close ->
            Button(onClick = hapticClick {
                try {
                    onSubmit(draft.inputs(settings, target), draft.name.trim(), draft.merge && target == null, target?.id)
                    submitted = true
                    focus.clearFocus()
                    messages.show(AppMessageKind.Success,
                        if (target == null) "已添加塔台并开始同步" else "已加入重新导入队列")
                    close()
                } catch (e: Exception) { draft.failure = e.message ?: "导入未开始，请检查来源" }
            }, enabled = ready && !draft.reading && !submitted && draft.hasInput,
                modifier = Modifier.fillMaxWidth().shadow(TowerImportMetrics.ButtonShadow, AppCorners.Capsule),
                minHeight = TowerImportMetrics.ButtonHeight, cornerRadius = AppCorners.Toolbar,
                colors = ButtonDefaults.buttonColorsPrimary()) {
                Icon(MiuixIcons.Import, null, Modifier.size(TowerImportMetrics.IconSize))
                Spacer(Modifier.width(TowerImportMetrics.CompactGap))
                Text(if (submitted) "已加入队列" else "导入", fontSize = TowerImportMetrics.ButtonTextSize,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        },
    ) { motion, toggleExpanded ->
        if (target == null) TowerImportTabs(draft)
        TowerImportName(draft)
        when (draft.mode) {
            "file" -> TowerImportFiles(draft, settings, replacing = target != null)
            "crawl" -> TowerImportUnavailable()
            else -> TowerImportEditor(draft, motion, toggleExpanded)
        }
        if (target == null && draft.hasInput) Row(Modifier.fillMaxWidth().heightIn(min = TowerImportMetrics.TouchSize),
            verticalAlignment = Alignment.CenterVertically) {
            Text("合并为一个塔台", Modifier.weight(1f), style = catalogInputStyle())
            Switch(checked = draft.merge, onCheckedChange = { draft.merge = it }, enabled = !draft.reading && !submitted)
        }
        val sourceKinds = listOf(draft.urls.isNotBlank() || draft.text.isNotBlank(), draft.files.isNotEmpty()).count { it }
        if (sourceKinds > 1) TowerImportMessage("已填写 $sourceKinds 种来源，将一起导入")
        if (draft.reading) TowerImportMessage("正在选择文件…", StatusSemantic.Pending)
        if (!ready) TowerImportMessage("目录正在准备，完成后可导入", StatusSemantic.Pending)
        draft.failure?.let { CatalogNotice(it) }
    }
}
