package com.ohmyfly.settings

// 元信息专用 UA 与节点默认候选分别维护。
internal const val SubscriptionMetadataUserAgent = "clash.meta"
internal const val DefaultSubscriptionUserAgents = "mihomo/1.19.33|v2rayN/7.20.4|clash-verge/v2.5.2"

@kotlinx.serialization.Serializable
internal data class SubscriptionSettings(
    // 并发以来源任务和整份正文为单位，不是节点数。
    val towerConcurrency: Int = 4,
    val parseConcurrency: Int = 2,
    val addressLimit: Int = 200,
    val fileLimit: Int = 20,
    val timeoutSeconds: Int = 15,
    val retries: Int = 2,
    val maxMiB: Int = 10,
    // 节点请求默认使用原有三个 UA，元信息专用 UA 不参与节点完整性比较。
    val userAgent: String = DefaultSubscriptionUserAgents,
    val includePattern: String = "",
    val excludePattern: String = "剩余|到期|过期|流量|官网|套餐|expire|traffic",
    val outputDeduplication: com.ohmyfly.catalog.DeduplicationRule = com.ohmyfly.catalog.DeduplicationRule(),
    val protocols: Set<String> = emptySet(),
)
