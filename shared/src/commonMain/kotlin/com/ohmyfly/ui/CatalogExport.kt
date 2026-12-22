// Mihomo YAML 导出提供复制入口；原生桥接返回数据库中已规范化的节点配置。
package com.ohmyfly.ui

import com.ohmyfly.catalog.CatalogExportResult
import com.ohmyfly.catalog.appCatalog
import com.ohmyfly.catalog.exportYaml

internal expect fun copyCatalogText(text: String)
internal expect fun readCatalogText(): String?
// 由系统提供当前时区的公历日期，不依赖原生核心的默认时区。
internal expect fun exportDay(): String
internal expect suspend fun shareCatalogFile(text: String, fileName: String)

internal suspend fun exportCatalogYaml(ids: Set<Long>): CatalogExportResult =
    appCatalog.exportYaml(ids)
