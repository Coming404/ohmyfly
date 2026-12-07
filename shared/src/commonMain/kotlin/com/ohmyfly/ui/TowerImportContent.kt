// 输入分类、提交清理和计数共享同一边界，YAML 使用既有核心解析而非正则猜节点数。
package com.ohmyfly.ui

import com.ohmyfly.nativecore.close
import com.ohmyfly.nativecore.parseSubscriptionContent
import com.ohmyfly.subscription.validateSubscriptionUrl
import io.ktor.http.parseUrl

private val nodeLink = Regex("[A-Za-z][A-Za-z0-9+.-]*://.+")
internal enum class TowerLinkKind { Subscription, Node, UnsupportedTelegram, Invalid }

// 统计和提交使用同一分流规则，Telegram 代理不能被当作订阅网页下载。
internal fun towerLinkKind(value: String): TowerLinkKind {
    if (!nodeLink.matches(value) || value.substringBefore('#').any(Char::isWhitespace)) return TowerLinkKind.Invalid
    val scheme = value.substringBefore("://").lowercase()
    val http = scheme == "http" || scheme == "https"
    if (http && validateSubscriptionUrl(value) != null) return TowerLinkKind.Invalid
    val url = if (http || scheme == "tg") parseUrl(value) else null
    val telegramKind = when {
        scheme == "tg" -> url?.host?.lowercase()
        http && url?.host.equals("t.me", true) -> url?.encodedPath?.trimStart('/')?.substringBefore('/')?.lowercase()
        else -> null
    }
    return when {
        telegramKind == "proxy" -> TowerLinkKind.UnsupportedTelegram
        http && telegramKind !in listOf("socks", "http", "https") -> TowerLinkKind.Subscription
        else -> TowerLinkKind.Node
    }
}

private val yamlRoot = Regex("(?m)^\\s*(proxies|proxy-providers)\\s*:")

internal fun isTowerYaml(value: String): Boolean = yamlRoot.containsMatchIn(value) ||
    value.trimStart().let { it.startsWith("{") || it.startsWith("[") }

// 链接逐行去首尾空白与空行；YAML 的缩进和块标量内空行属于数据，保持不变。
internal fun cleanTowerInput(value: String): String = if (isTowerYaml(value)) {
    value.lineSequence().dropWhile(String::isBlank).toList().dropLastWhile(String::isBlank).joinToString("\n")
} else value.lineSequence().map(String::trim).filter(String::isNotEmpty).joinToString("\n")

internal data class TowerInputCount(val links: Int = 0, val protocols: Int = 0, val yamlNodes: Int = 0, val error: String? = null)

// 统计只解析本地正文，不请求订阅或 provider，不执行 Mihomo 加载检查。
internal fun countTowerInput(value: String): TowerInputCount {
    if (value.isBlank()) return TowerInputCount()
    if (isTowerYaml(value)) {
        val parsed = parseSubscriptionContent(value)
        return try {
            TowerInputCount(yamlNodes = parsed.parsed,
                error = if (parsed.skipped > 0) "有 ${parsed.skipped} 项无法解析" else null)
        } finally { parsed.close() }
    }
    val lines = value.lineSequence().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
    var links = 0
    var protocols = 0
    var invalid = 0
    lines.forEach { line ->
        when (towerLinkKind(line)) {
            TowerLinkKind.Subscription -> links++
            TowerLinkKind.Node -> protocols++
            else -> invalid++
        }
    }
    return TowerInputCount(links, protocols, error = if (invalid > 0) "$invalid 行不是完整地址或协议链接" else null)
}
