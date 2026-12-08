// Ported from SubBoost local/src/lib/{source-import,snapshot-comparison}.ts @401534742802e2b1542783197ce66451bad82739 (AGPL-3.0-only).
// Ported from SubBoost packages/core/src/subscription/node-name-filter.ts @401534742802e2b1542783197ce66451bad82739 (AGPL-3.0-only).
package com.ohmyfly.subscription

import com.ohmyfly.logging.logger
import com.ohmyfly.logging.formatElapsed
import com.ohmyfly.logging.newLogId
import com.ohmyfly.logging.catalogExceptionDetails

import com.ohmyfly.nativecore.NativeSubscription
import com.ohmyfly.nativecore.NativeSubscriptionNode
import com.ohmyfly.nativecore.close
import io.ktor.http.parseUrl
import kotlinx.serialization.json.JsonObject
import com.ohmyfly.settings.SubscriptionSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

internal data class SubscriptionNode(
    val name: String, val type: String, val server: String, val port: Int,
    val fields: JsonObject = JsonObject(emptyMap()),
)
internal data class SubscriptionImportResult(
    val nodes: List<SubscriptionNode> = emptyList(), val failure: String? = null,
    val records: List<NativeSubscriptionNode> = emptyList(), val recordCount: Int = records.size,
    val warnings: List<String> = emptyList(), val usage: SubscriptionUsage? = null, val name: String? = null,
)
internal data class ParsedAttempt(
    val parsed: NativeSubscription? = null, val failure: String? = null, val retryable: Boolean = false,
    val usage: SubscriptionUsage? = null, val name: String? = null,
    val body: String? = null,
)

internal class SubscriptionImporter(
    private val fetcher: SubscriptionFetcher,
    private val parse: suspend (String) -> NativeSubscription,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val phase: (String) -> Unit = {},
    private val progress: (Int, Int) -> Unit = { _, _ -> },
    val queue: () -> ProviderQueue = ::MemoryProviderQueue,
) {
    suspend fun importSubscription(
        url: String, settings: SubscriptionSettings, resolveName: Boolean = true,
        mirrors: SubscriptionMirrorSettings = SubscriptionMirrorSettings(),
        accept: (suspend (NativeSubscriptionNode) -> Unit)? = null,
        displayName: String? = null,
        resolvedName: (String) -> Unit = {},
    ): SubscriptionImportResult {
        val operation = newLogId().take(8)
        val started = timeSource.markNow()
        val label = displayName?.takeIf(String::isNotBlank) ?: parseUrl(url)?.host ?: "订阅"
        logger.debug { "[订阅 $operation] 正在获取订阅：$label" }
        logger.debug { "[订阅 $operation] 每次请求最多等待 ${formatElapsed(settings.timeoutSeconds * 1000L)}，每个 UA 候选最多重试 ${settings.retries} 次，单次下载上限为 ${settings.maxMiB} MiB；整次导入共用 ${formatElapsed(minOf(settings.timeoutSeconds * 4000L, 60_000L))}时间预算" }
        return try {
            importContent(url, settings, operation, resolveName, mirrors, accept, resolvedName).also { result ->
                val resultName = displayName?.takeIf(String::isNotBlank) ?: result.name?.takeIf(String::isNotBlank)
                    ?: parseUrl(url)?.host ?: "订阅"
                val status = result.failure?.let { "获取失败：${subscriptionFailureDescription(it)}" }
                    ?: "获取完成，共处理 ${result.recordCount} 条节点记录"
                logger.debug { "[订阅 $operation] 塔台“$resultName”$status；${result.warnings.size} 条提示，耗时 ${formatElapsed(started.elapsedNow().inWholeMilliseconds)}" }
            }
        } catch (cancelled: CancellationException) {
            logger.debug { "[订阅] “$label”同步已取消" }
            throw cancelled
        }
    }

    suspend fun importBody(
        content: String, settings: SubscriptionSettings,
        accept: suspend (NativeSubscriptionNode) -> Unit,
    ): SubscriptionImportResult {
        val filter = SubscriptionFilter(settings)
        val parsed = try {
            parse(content)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            return SubscriptionImportResult(failure = subscriptionParseFailure(error))
        }
        try {
            val warnings = subscriptionParseWarnings(parsed.skipped, parsed.skippedByReason).toMutableList()
            if (!hasUsableSubscriptionSnapshot(parsed)) {
                return SubscriptionImportResult(
                    failure = warnings.firstOrNull() ?: "未解析到有效节点；本地正文不会自动抓取外部 provider",
                    warnings = warnings,
                )
            }
            val excluded = IntArray(4)
            progress(0, parsed.nodes.size)
            for ((index, node) in parsed.nodes.withIndex()) {
                val reason = filter.reason(node.name, node.server, node.type)
                if (reason >= 0) excluded[reason]++
                accept(node.copy(eligible = reason < 0))
                if ((index + 1) % 100 == 0 || index + 1 == parsed.nodes.size) progress(index + 1, parsed.nodes.size)
            }
            logger.debug { "[订阅] 本地正文共解析 ${parsed.nodes.size} 个航班，过滤 ${excluded.sum()} 个（本机 ${excluded[0]}，未匹配包含 ${excluded[1]}，命中排除 ${excluded[2]}，协议 ${excluded[3]}），过滤后 ${parsed.nodes.size - excluded.sum()} 个" }
            if (parsed.proxyProviders.isNotEmpty()) warnings += "本地正文中的外部 provider 未抓取，请单独添加订阅链接"
            return SubscriptionImportResult(recordCount = parsed.nodes.size, warnings = warnings)
        } finally { parsed.close() }
    }

    private suspend fun importContent(
        url: String, settings: SubscriptionSettings, operation: String, resolveName: Boolean,
        mirrors: SubscriptionMirrorSettings,
        accept: (suspend (NativeSubscriptionNode) -> Unit)?,
        resolvedName: (String) -> Unit,
    ): SubscriptionImportResult {
        validateSubscriptionUrl(url)?.let { return SubscriptionImportResult(failure = it) }
        val target = url.trim()
        val budgetMillis = minOf(settings.timeoutSeconds * 4000L, 60_000L).coerceAtLeast(1)
        val started = timeSource.markNow()
        fun remaining() = budgetMillis - started.elapsedNow().inWholeMilliseconds
        phase("元信息")
        // 元信息查询保留正文请求预算；完成后独立获取节点候选。
        val metadata = fetcher.fetchMetadata(target, settings, resolveName,
            remaining = { remaining() - minOf(settings.timeoutSeconds * 1000L, budgetMillis / 2) }, operation = operation)
        val fetched = fetchSnapshot(target, settings, emptyMap(), ::remaining, operation, resolveName, mirrors)
        val parsed = fetched.parsed
            ?: return SubscriptionImportResult(failure = fetched.failure ?: "获取 url 失败")
        try {
            val initial = fetched.copy(
                usage = resolveSubscriptionUsage(metadata.usage ?: fetched.usage, parsed, fetched.body, operation),
                name = metadata.name ?: fetched.name,
            )
            logger.debug { "[订阅 $operation] 名称解析：${if (!resolveName) "保留已有名称" else initial.name?.let { "已获取名称“${it.take(256).replace('\n', ' ')}”" } ?: "未获取有效名称，保留空值等待后续补齐"}" }
            initial.name?.takeIf(String::isNotBlank)?.let(resolvedName)
            if (accept != null) return streamContent(target, initial, settings, operation, ::remaining, mirrors, accept)
            val resolved = resolveSubscriptionProviders(target, parsed, parse, ::remaining, operation, queue = queue()) { providerUrl, headers ->
                fetchSnapshot(providerUrl, settings, headers, ::remaining, operation, resolveName = false, mirrors = mirrors)
            }
            val merged = parsed.copy(nodes = resolved.nodes)
            if (!hasUsableSubscriptionSnapshot(merged)) {
                val failure = if (looksLikeClientUpdatePlaceholderNodes(merged.nodes)) {
                    "订阅服务返回了客户端更新提示占位内容，未导入该结果"
                } else resolved.warnings.firstOrNull() ?: "未解析到有效节点"
                return SubscriptionImportResult(failure = failure, warnings = resolved.warnings)
            }
            return filterNodes(merged, settings, operation).copy(
                warnings = resolved.warnings, usage = initial.usage, name = initial.name,
            )
        } finally { parsed.close() }
    }

    private suspend fun streamContent(
        target: String, initial: ParsedAttempt, settings: SubscriptionSettings, operation: String,
        remaining: () -> Long, mirrors: SubscriptionMirrorSettings,
        accept: suspend (NativeSubscriptionNode) -> Unit,
    ): SubscriptionImportResult {
        val filter = try { SubscriptionFilter(settings) } catch (e: IllegalArgumentException) {
            return SubscriptionImportResult(failure = e.message)
        }
        val parsed = initial.parsed!!
        var count = 0
        val excluded = IntArray(4)
        var usable = false
        var firstPlaceholder = false
        val total = if (parsed.proxyProviders.isEmpty()) parsed.nodes.size else 0
        progress(0, total)
        val resolved = resolveSubscriptionProviders(target, parsed, parse, remaining, operation, queue = queue(), accept = { node ->
            count++
            val single = parsed.copy(nodes = listOf(node))
            if (count == 1) firstPlaceholder = looksLikeClientUpdatePlaceholderNodes(single.nodes)
            usable = usable || isUsableSubscriptionNodeName(node.name)
            val reason = filter.reason(node.name, node.server, node.type)
            if (reason >= 0) excluded[reason]++
            accept(node.copy(eligible = reason < 0))
            if (count % 100 == 0 || count == total) progress(count, total)
        }) { providerUrl, headers ->
            fetchSnapshot(providerUrl, settings, headers, remaining, operation, resolveName = false, mirrors = mirrors)
        }
        val failure = when {
            count == 1 && firstPlaceholder -> "订阅服务返回了客户端更新提示占位内容，未导入该结果"
            !usable -> resolved.warnings.firstOrNull() ?: "未解析到有效节点"
            else -> null
        }
        logger.debug { "[订阅 $operation] 获取 1 个塔台来源，共 $count 个航班；过滤 ${excluded.sum()} 个（本机 ${excluded[0]}，未匹配包含 ${excluded[1]}，命中排除 ${excluded[2]}，协议 ${excluded[3]}），过滤后 ${count - excluded.sum()} 个" }
        return SubscriptionImportResult(failure = failure, recordCount = count,
            warnings = resolved.warnings, usage = initial.usage, name = initial.name)
    }

    private suspend fun fetchSnapshot(
        url: String, settings: SubscriptionSettings, headers: Map<String, List<String>>,
        remainingBudget: () -> Long, operation: String, resolveName: Boolean,
        mirrors: SubscriptionMirrorSettings,
    ): ParsedAttempt {
        val providerAgent = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
        val agents = if (providerAgent != null) listOf(providerAgent.value.first())
            else subscriptionUserAgents(url, settings.userAgent)
        val urls = subscriptionRequestUrls(url, headers, mirrors)
        val candidates = SubscriptionCandidates(agents.size) { download, previous ->
            parseDownload(download, operation, previous).also { phase("比较") }
        }
        var selected: ParsedAttempt? = null
        try {
            phase("下载")
            coroutineScope {
                var launchOffset = 0L
                val workers = agents.mapIndexed { index, agent ->
                    if (index > 0) launchOffset += kotlin.random.Random.nextLong(
                        SubscriptionUserAgentDelayMinMillis, SubscriptionUserAgentDelayMaxMillis + 1,
                    )
                    val waitMillis = launchOffset
                    async {
                        if (remainingBudget() <= waitMillis) return@async
                        delay(waitMillis)
                        fetchAgent(url, urls, agent, index, agents.size, settings, headers,
                            remainingBudget, operation, resolveName, mirrors, candidates)
                    }
                }
                workers.forEach { it.await() }
            }
            selected = candidates.best()
            return selected ?: ParsedAttempt(failure = "订阅导入已达到总超时")
        } finally {
            // 作用域结束时所有下载已结束或取消，只有获选会话交给后续导入持有。
            candidates.closeExcept(selected)
        }
    }

    // 每个UA独立完成自己的重试与镜像回退，不等待其他UA的失败处理。
    private suspend fun fetchAgent(
        url: String, urls: List<String>, userAgent: String?, index: Int, count: Int,
        settings: SubscriptionSettings, headers: Map<String, List<String>>,
        remainingBudget: () -> Long, operation: String, resolveName: Boolean,
        mirrors: SubscriptionMirrorSettings, candidates: SubscriptionCandidates,
    ) {
        val timeoutMillis = (settings.timeoutSeconds * 1000L).coerceAtLeast(1)
        var failure: DownloadedAttempt? = null
        routes@ for (requestUrl in urls) {
            var retries = 0
            while (true) {
                val remaining = minOf(timeoutMillis, remainingBudget())
                if (remaining <= 0) break@routes
                logger.debug { "[订阅 $operation] 尝试第 ${index + 1} 个 UA 候选（共 $count 个）：${subscriptionUserAgentDescription(userAgent)}；线路：${subscriptionRouteDescription(url, requestUrl, mirrors)}；这是该线路的第 ${retries + 1} 次请求，最多等待 ${formatElapsed(remaining)}" }
                val download = fetchContent(requestUrl, settings, userAgent, remaining, headers,
                    operation, resolveName, publicMirror = requestUrl != url)
                val (usable, retryable) = if (download.response == null) {
                    if (failure == null) failure = download
                    false to requireNotNull(download.failure).retryable
                } else candidates.accept(index, download)
                logger.debug { "[订阅 $operation] 第 ${index + 1} 个 UA 候选已处理；${if (usable) "有效结果已纳入完整择优" else "当前线路尚无可用结果"}" }
                if (usable) return
                if (!retryable) break
                if (retries >= settings.retries) {
                    logger.debug { "[订阅 $operation] 第 ${index + 1} 个 UA 候选当前线路已用完 ${settings.retries} 次重试机会" }
                    break
                }
                retries++
                logger.debug { "[订阅 $operation] 第 ${index + 1} 个 UA 候选将以相同 UA 进行第 $retries 次重试" }
            }
        }
        failure?.let { candidates.accept(index, it) }
    }

    private suspend fun fetchContent(
        url: String, settings: SubscriptionSettings, userAgent: String?, timeoutMillis: Long,
        headers: Map<String, List<String>>, operation: String, resolveName: Boolean, publicMirror: Boolean,
    ): DownloadedAttempt {
        return try {
            DownloadedAttempt(response = fetcher.fetch(url, settings, userAgent, timeoutMillis, headers, operation, resolveName, publicMirror))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SubscriptionFetchException) {
            logger.debug { "[订阅 $operation] 请求失败：${subscriptionFailureDescription(e.message.orEmpty())}；${if (e.retryable) "该错误允许在剩余预算内重试" else "该错误不再重试"}" }
            DownloadedAttempt(failure = ParsedAttempt(failure = e.message, retryable = e.retryable))
        } catch (error: Exception) {
            logger.error { "[订阅 $operation] 网络请求失败：${catalogExceptionDetails(error)}" }
            DownloadedAttempt(failure = ParsedAttempt(failure = subscriptionRequestFailure(error)))
        }
    }

    private suspend fun parseDownload(
        download: DownloadedAttempt, operation: String, previous: ParsedAttempt?,
    ): ParsedAttempt {
        val content = download.response ?: return requireNotNull(download.failure)
        // 保留全部 UA 请求与择优；正文完全一致时复用已解析会话，不重复展开节点。
        if (previous?.parsed != null && previous.body == content.body) {
            logger.debug { "[订阅 $operation] 正文与当前候选一致，复用 ${previous.parsed.parsed} 个节点的解析结果" }
            return previous.copy(usage = content.usage, name = content.name)
        }
        return try {
            val started = timeSource.markNow()
            logger.debug { "[订阅 $operation] 开始 Go 解析，输入 ${content.body.length} 字符" }
            val parsed = parse(content.body)
            logger.debug { "[订阅 $operation] 解析完成：检查了 ${parsed.candidates} 条候选，成功解析 ${parsed.parsed} 个节点，跳过 ${parsed.skipped} 次，耗时 ${formatElapsed(started.elapsedNow().inWholeMilliseconds)}" }
            logger.debug {
                val formats = buildList {
                    if (parsed.yaml > 0) add("识别到 ${parsed.yaml} 份 YAML 内容")
                    if (parsed.links > 0) add("识别到 ${parsed.links} 份链接文本")
                    if (parsed.base64 > 0) add("尝试了 ${parsed.base64} 次 Base64 解码，共 ${parsed.base64Layers} 层")
                    if (parsed.proxyProviders.isNotEmpty()) add("发现 ${parsed.proxyProviders.size} 个子订阅引用")
                }
                "[订阅 $operation] 解析过程：${formats.joinToString("；").ifEmpty { "未识别出可处理的内容" }}"
            }
            if (parsed.skippedByReason.isNotEmpty()) logger.debug {
                "[订阅 $operation] 跳过原因：" + parsed.skippedByReason.entries.joinToString("；") { (reason, count) ->
                    "${subscriptionSkipDescription(reason)}，共 $count 次"
                }
            }
            ParsedAttempt(parsed = parsed, usage = content.usage, name = content.name, body = content.body)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            logger.error { "[订阅 $operation] 解析失败：${catalogExceptionDetails(error)}" }
            ParsedAttempt(failure = subscriptionParseFailure(error))
        }
    }
}

internal fun pickBetterAttempt(current: ParsedAttempt?, next: ParsedAttempt): ParsedAttempt {
    if (current == null || current === next) return next
    val currentParsed = current.parsed
    val nextParsed = next.parsed
    // 相同正文共享解析句柄，但不同 UA 可能附带不同完整度的响应元信息。
    if (currentParsed != null && currentParsed === nextParsed) {
        fun metadataFields(attempt: ParsedAttempt): Int = listOf(
            attempt.name?.takeIf(String::isNotBlank), attempt.usage?.upload, attempt.usage?.download,
            attempt.usage?.total, attempt.usage?.expireEpochSeconds,
        ).count { it != null }
        return if (metadataFields(next) > metadataFields(current)) next else current
    }
    val currentUsable = currentParsed != null && hasUsableSubscriptionSnapshot(currentParsed)
    val nextUsable = nextParsed != null && hasUsableSubscriptionSnapshot(nextParsed)
    if (currentUsable != nextUsable) return if (nextUsable) next else current
    if ((currentParsed != null) != (nextParsed != null)) return if (nextParsed != null) next else current
    if (currentParsed == null || nextParsed == null) return current
    if (!currentUsable && currentParsed.proxyProviders.isEmpty() != nextParsed.proxyProviders.isEmpty()) {
        return if (nextParsed.proxyProviders.isNotEmpty()) next else current
    }
    return if (isBetterSubscriptionSnapshot(currentParsed, nextParsed)) next else current
}

private fun filterNodes(parsed: NativeSubscription, settings: SubscriptionSettings, operation: String): SubscriptionImportResult {
    val filter = try { SubscriptionFilter(settings) } catch (e: IllegalArgumentException) {
        return SubscriptionImportResult(failure = e.message)
    }
    // shortcut: 不移植 SubBoost safeRegex，仅限制为 512 字符；接入可用的跨平台安全正则后再检查复杂度。
    val counts = IntArray(4)
    val records = ArrayList<NativeSubscriptionNode>(parsed.nodes.size)
    val nodes = parsed.nodes.mapNotNull { node ->
        val reason = filter.reason(node.name, node.server, node.type)
        records += node.copy(eligible = reason == -1)
        if (reason >= 0) { counts[reason]++; null }
        else SubscriptionNode(node.name, node.type, node.server, node.port, node.fields)
    }
    logger.debug { "[订阅 $operation] 对 ${parsed.nodes.size} 个节点进行过滤：排除 ${counts[0]} 个本机地址、${counts[1]} 个未匹配包含规则的节点、${counts[2]} 个匹配排除规则的节点、${counts[3]} 个协议未被选中的节点，最终保留 ${nodes.size} 个节点" }
    return SubscriptionImportResult(nodes = nodes, records = records)
}
