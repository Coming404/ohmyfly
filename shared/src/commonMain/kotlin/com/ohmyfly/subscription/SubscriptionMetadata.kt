// 元信息只查询主订阅地址，先 HEAD 再 GET；响应正文不进入节点比较和解析。
package com.ohmyfly.subscription

import com.ohmyfly.logging.logger
import com.ohmyfly.settings.SubscriptionMetadataUserAgent
import com.ohmyfly.settings.SubscriptionSettings
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException

internal data class SubscriptionMetadata(
    val usage: SubscriptionUsage?,
    val name: String?,
)

/** 按优先级补齐同一主订阅的元信息，不读取 provider 的名称或额度。 */
internal suspend fun SubscriptionFetcher.fetchMetadata(
    url: String, settings: SubscriptionSettings, resolveName: Boolean,
    remaining: () -> Long, operation: String,
): SubscriptionMetadata {
    val agents = (listOf(SubscriptionMetadataUserAgent) + configuredSubscriptionUserAgents(settings.userAgent)).distinct()
    var usage: SubscriptionUsage? = null
    var name: String? = null
    candidates@ for (agent in agents) {
        for (method in listOf(HttpMethod.Head, HttpMethod.Get)) {
            val timeout = minOf(settings.timeoutSeconds * 1000L, remaining())
            if (timeout <= 0) break@candidates
            val response = try {
                fetch(url, settings, agent, timeout, operation = operation, resolveName = resolveName, method = method)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logger.debug { "[订阅 $operation] 元信息 ${method.value}（${subscriptionUserAgentDescription(agent)}）失败：${subscriptionRequestFailure(error)}，继续下一候选" }
                continue
            }
            usage = usage ?: response.usage
            name = name ?: response.name
            logger.debug { "[订阅 $operation] 元信息 ${method.value}（${subscriptionUserAgentDescription(agent)}）：流量${if (response.usage == null) "缺失" else "已获取"}，名称${if (response.name == null) "缺失" else "已获取"}" }
            if (usage != null && (!resolveName || name != null)) break@candidates
        }
    }
    return SubscriptionMetadata(usage, name)
}
