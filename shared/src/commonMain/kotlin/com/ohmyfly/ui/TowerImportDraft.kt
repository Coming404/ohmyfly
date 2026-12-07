package com.ohmyfly.ui

import androidx.compose.runtime.*
import com.ohmyfly.catalog.CatalogImportSource
import com.ohmyfly.catalog.CatalogTower
import com.ohmyfly.settings.SubscriptionSettings
import com.ohmyfly.subscription.*
import io.ktor.http.parseUrl

// 输入模式切换保留各来源草稿；提交后捕获值，后台不再依赖抽屉生命周期。
@Stable
internal class TowerImportDraft(target: CatalogTower?) {
    var mode by mutableStateOf(if (target?.sourceKind == "text") "text" else if (target != null) "file" else "url")
    var urls by mutableStateOf("")
    var text by mutableStateOf("")
    var name by mutableStateOf(target?.name.orEmpty())
    var merge by mutableStateOf(false)
    var files by mutableStateOf<List<SubscriptionFileSelection>>(emptyList())
    var reading by mutableStateOf(false)
    var failure by mutableStateOf<String?>(null)
    val hasInput: Boolean get() = urls.isNotBlank() || text.isNotBlank() || files.isNotEmpty()

    fun inputs(settings: SubscriptionSettings, target: CatalogTower?): List<CatalogImportSource> {
        val result = mutableListOf<CatalogImportSource>()
        val title = name.trim()
        require(title.length <= 256) { "名称最多 256 字符" }
        if (urls.isNotBlank()) {
            val lines = urls.lineSequence().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }.distinct().toList()
            // 组合输入只在边界区分正文与地址，正文原样交给现有 Go 解析器。
            val yaml = Regex("(?m)^\\s*(proxies|proxy-providers)\\s*:").containsMatchIn(urls) ||
                urls.trimStart().startsWith("{") || urls.trimStart().startsWith("[")
            if (yaml) {
                val content = urls
                validateSubscriptionBody(content, settings.maxMiB)
                result += CatalogImportSource(newBodyAddress("text"), "YAML 配置") { SubscriptionBody("YAML 配置", content, "text") }
            }
            require(yaml || lines.size <= settings.addressLimit) { "每批最多 ${settings.addressLimit} 个地址" }
            val (subscriptions, links) = (if (yaml) emptyList() else lines).partition { line ->
                val http = line.startsWith("https://", ignoreCase = true) || line.startsWith("http://", ignoreCase = true)
                if (!http && !line.startsWith("tg://", ignoreCase = true)) return@partition false
                val url = parseUrl(line)
                // Telegram 分享地址必须先按主机和路径分流，避免下载网页或误建 t.me 节点。
                val kind = when {
                    !http -> url?.host?.lowercase()
                    url?.host.equals("t.me", ignoreCase = true) ->
                        url?.encodedPath?.trimStart('/')?.substringBefore('/')?.lowercase()
                    else -> null
                }
                require(kind != "proxy") { "不支持 Telegram MTProxy，请使用 SOCKS5 等受支持代理" }
                http && kind !in listOf("socks", "http", "https")
            }
            if (subscriptions.isNotEmpty()) subscriptionAddresses(subscriptions.joinToString("\n"), settings.addressLimit).forEach {
                result += CatalogImportSource(it, "")
            }
            if (links.isNotEmpty()) {
                require(links.all { "://" in it }) { "请输入完整订阅地址或节点协议链接" }
                val content = links.joinToString("\n")
                validateSubscriptionBody(content, settings.maxMiB)
                result += CatalogImportSource(newBodyAddress("text"), "节点链接") { SubscriptionBody("节点链接", content, "text") }
            }
        }
        require(files.size <= if (target == null) settings.fileLimit else 1) { "所选文件超过数量上限" }
        files.forEach { file ->
            result += CatalogImportSource(newBodyAddress("file"), file.name) {
                val loaded = file.read(settings.maxMiB * 1024 * 1024)
                SubscriptionBody(loaded.name, loaded.content, "file")
            }
        }
        if (text.isNotBlank()) {
            val content = text
            validateSubscriptionBody(content, settings.maxMiB)
            result += CatalogImportSource(newBodyAddress("text"), "文本导入") { SubscriptionBody("文本导入", content, "text") }
        }
        require(result.isNotEmpty()) { "请添加来源" }
        require(target == null || result.size == 1) { "重新导入需选择一个对应来源" }
        if (title.isEmpty() || merge && target == null) return result
        return result.mapIndexed { index, source ->
            val sourceName = if (result.size == 1) title else "$title ${index + 1}"
            val read = source.read
            if (read == null) source.copy(name = sourceName)
            else source.copy(name = sourceName, read = { read().copy(name = sourceName) })
        }
    }
}
