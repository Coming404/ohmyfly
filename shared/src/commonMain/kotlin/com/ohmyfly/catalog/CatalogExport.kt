// 导出跨批汇总检查结果与 YAML 快照，交由界面确认后输出。
package com.ohmyfly.catalog

import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal suspend fun CatalogStore.exportYaml(ids: Set<Long>): CatalogExportResult = withContext(worker) {
    require(ids.isNotEmpty()) { "请先选择航班" }
    val warnings = mutableListOf<String>()
    val yaml = buildString {
        append("proxies:\n")
        // 与原生导出接口保持每批一百条，避免一次跨桥接传输所有配置。
        ids.sorted().chunked(100).forEach { batch ->
            val response = call("exportYAML") {
                put("nodeIds", JsonArray(batch.map { JsonPrimitive(it) }))
            }
            val batchWarnings = response.getValue("warnings").jsonArray.map { it.jsonPrimitive.content }
            warnings.addAll(batchWarnings)
            append(response.getValue("yaml").jsonPrimitive.content.removePrefix("proxies:\n"))
        }
    }
    CatalogExportResult(yaml, warnings)
}
