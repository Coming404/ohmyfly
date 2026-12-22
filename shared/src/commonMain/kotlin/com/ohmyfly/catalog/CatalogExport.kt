// 导出跨批汇总检查结果与 YAML 快照，交由界面确认后输出。
package com.ohmyfly.catalog

import com.ohmyfly.logging.logger
import com.ohmyfly.logging.formatElapsed
import kotlin.time.TimeSource
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal suspend fun CatalogStore.exportYaml(ids: Set<Long>): CatalogExportResult = withContext(worker) {
    require(ids.isNotEmpty()) { "请先选择航班" }
    val started = TimeSource.Monotonic.markNow()
    logger.debug { "[Mihomo 检查] 开始导出预检：${ids.size} 个航班，批内并发加载" }
    val warnings = mutableListOf<String>()
    // 预检警告不会移除节点；跨批结果使用同一天和完整的去重数量。
    val day = com.ohmyfly.ui.exportDay()
    var file = ""
    val yaml = buildString {
        append("proxies:\n")
        // 与原生导出接口保持每批一百条，避免一次跨桥接传输所有配置。
        ids.sorted().chunked(100).forEach { batch ->
            val response = call("exportYAML") {
                put("day", day)
                put("exportCount", ids.size)
                put("nodeIds", JsonArray(batch.map { JsonPrimitive(it) }))
            }
            file = response.getValue("file").jsonPrimitive.content
            val batchWarnings = response.getValue("warnings").jsonArray.map { it.jsonPrimitive.content }
            warnings.addAll(batchWarnings)
            append(response.getValue("yaml").jsonPrimitive.content.removePrefix("proxies:\n"))
        }
    }
    logger.debug { "[Mihomo 检查] 导出预检完成：${ids.size - warnings.size} 个支持，${warnings.size} 个需确认，耗时 ${formatElapsed(started.elapsedNow().inWholeMilliseconds)}；确认后复用本次配置" }
    CatalogExportResult(yaml, warnings, file)
}
