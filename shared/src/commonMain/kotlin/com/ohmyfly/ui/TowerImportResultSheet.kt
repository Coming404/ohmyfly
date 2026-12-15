package com.ohmyfly.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.serialization.json.jsonPrimitive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.catalog.CatalogTower
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TowerImportResultSheet(tower: CatalogTower, onClose: () -> Unit) {
    val result = tower.importResult
    CatalogSheet("导入结果", onClose) { dismiss ->
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ImportCount(result.added, "新增", Modifier.weight(1f))
                ImportCount(result.updated, "更新", Modifier.weight(1f))
                ImportCount(result.removed, "移除", Modifier.weight(1f))
                ImportCount(result.failed, "失败", Modifier.weight(1f))
            }
            // 合并相同的解析告警，长列表可在结果内滚动查看。
            val details = (result.details + tower.warnings.map { it.jsonPrimitive.content }).distinct()
            if (details.isNotEmpty()) {
                HorizontalDivider()
                details.forEach { detail -> CatalogNotice(detail, CatalogNoticeKind.Warning) }
            }
            if (tower.failure.isNotBlank()) CatalogNotice(com.ohmyfly.subscription.subscriptionFailureDescription(tower.failure))
            CatalogTextButton("完成", onClick = hapticClick(dismiss), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ImportCount(count: Long, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(count.toString(), style = MiuixTheme.textStyles.main.copy(fontSize = 20.sp))
        Text(label, style = catalogInputStyle(), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}
