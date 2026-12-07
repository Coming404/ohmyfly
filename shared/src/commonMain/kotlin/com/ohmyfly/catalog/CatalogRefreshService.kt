package com.ohmyfly.catalog

import com.ohmyfly.settings.SubscriptionSettings
import com.ohmyfly.logging.logger
import com.ohmyfly.logging.formatElapsed
import com.ohmyfly.subscription.*
import io.ktor.http.parseUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal typealias CatalogRequest = (String, JsonObjectBuilder.() -> Unit) -> JsonObject

// 同一刷新契约由真实目录与既有仓储行为测试使用，事实只写入 repository。
internal class CatalogRefreshService(
    private val importer: SubscriptionImporter,
    private val request: CatalogRequest = ::catalogCall,
    private val failed: (String) -> Unit = {},
    private val committing: () -> Unit = {},
) {
    suspend fun add(address: String, settings: SubscriptionSettings, name: String = "",
        mirrors: SubscriptionMirrorSettings = SubscriptionMirrorSettings()): String? {
        validateSubscriptionUrl(address)?.let { return it }
        val id = request("add") { put("address", address.trim()); put("name", name.takeUnless { it.isBlank() } ?: "") }.getValue("id").jsonPrimitive.long
        refresh(id, settings, mirrors)
        return null
    }

    private fun commit(ticket: RefreshTicket, block: JsonObjectBuilder.() -> Unit) {
        try {
            logger.debug { "[Mihomo 检查] 塔台 ${ticket.id} 开始配置加载检查与入库" }
            val response = request("commit", block)
            logger.debug { "[Mihomo 检查] 塔台 ${ticket.id} 配置检查与入库完成，检查状态和原因已保存" }
            response["timingsMs"]?.jsonObject?.let { timings ->
                if (timings.isNotEmpty()) logger.debug {
                    "[塔台航班] Go 提交阶段耗时：" + timings.entries.joinToString("，") { (name, value) ->
                        "$name=${formatElapsed(value.jsonPrimitive.long)}"
                    }
                }
            }
        } catch (error: Exception) {
            logger.debug { "[Mihomo 检查] 塔台 ${ticket.id} 检查或提交未返回成功，正在确认提交状态" }
            val status = request("status") { put("id", ticket.id) }
            if (status.getValue("committed").jsonPrimitive.long == ticket.generation) return
            if (!status.getValue("exists").jsonPrimitive.boolean ||
                status.getValue("generation").jsonPrimitive.long != ticket.generation) throw CatalogStaleException()
            throw error
        }
    }

    suspend fun importBody(body: SubscriptionBody, settings: SubscriptionSettings, replaceId: Long? = null) {
        validateSubscriptionBody(body.content, settings.maxMiB)
        val id = replaceId ?: request("add") {
            put("address", newBodyAddress(body.kind)); put("name", body.name)
        }.getValue("id").jsonPrimitive.long
        val ticket = catalogJson.decodeFromJsonElement<RefreshTicket>(request("begin") { put("id", id) })
        val writer = CatalogRecordWriter(ticket, request)
        try {
            require(ticket.address.startsWith("local:")) { "只能重新导入本地塔台" }
            val result = importer.importBody(body.content, settings, writer::append)
            result.failure?.let { failure ->
                request("fail") { put("id", id); put("generation", ticket.generation); put("failure", failure); put("name", body.name) }
                throw IllegalArgumentException(failure)
            }
            committing()
            writer.flush()
            currentCoroutineContext().ensureActive()
            commit(ticket) {
                put("refresh", buildJsonObject {
                    put("id", id); put("generation", ticket.generation); put("count", result.recordCount)
                    put("name", body.name); put("usage", JsonNull)
                    put("warnings", JsonArray(result.warnings.map(::JsonPrimitive)))
                })
            }
        } catch (error: Exception) {
            withContext(NonCancellable) {
                try { request("abort") { put("id", id); put("generation", ticket.generation) } }
                catch (cleanup: Exception) { error.addSuppressed(cleanup) }
            }
            throw error
        }
    }

    suspend fun refresh(id: Long, settings: SubscriptionSettings, mirrors: SubscriptionMirrorSettings): Boolean {
        val ticket = catalogJson.decodeFromJsonElement<RefreshTicket>(request("begin") { put("id", id) })
        val effective = settings
        val writer = CatalogRecordWriter(ticket, request)
        try {
            require(!ticket.address.startsWith("local:")) { "本地塔台请重新选择文件或粘贴正文" }
            val result = importer.importSubscription(ticket.address, effective, ticket.name.isBlank(), mirrors,
                writer::append, displayName = ticket.name, resolvedName = { name ->
                    request("resolveName") { put("id", id); put("generation", ticket.generation); put("name", name) }
                })
            if (result.failure != null) {
                val name = ticket.name.ifBlank { parseUrl(ticket.address)!!.host }
                val reason = subscriptionFailureDescription(result.failure)
                failed(if (result.failure.startsWith("HTTP ")) "塔台请求失败：$reason" else reason)
                logCatalogFailure("同步“$name”", IllegalArgumentException(reason))
                request("fail") { put("id", id); put("generation", ticket.generation)
                    put("failure", reason); put("name", ticket.name) }
                return false
            }

            committing()
            writer.flush()
            currentCoroutineContext().ensureActive()
            // 域名只由卡片临时显示，不落库成正式名称，以便下次响应补齐标题。
            val resolvedName = ticket.name.ifBlank { result.name.orEmpty() }
            commit(ticket) {
                put("refresh", buildJsonObject {
                    put("id", id); put("generation", ticket.generation); put("count", result.recordCount)
                    put("name", resolvedName)
                    put("usage", result.usage?.let { catalogJson.encodeToJsonElement(SubscriptionUsage.serializer(), it) } ?: JsonNull)
                    put("warnings", JsonArray(result.warnings.map(::JsonPrimitive)))
                })
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                try { request("abort") { put("id", id); put("generation", ticket.generation) } }
                catch (cleanup: Exception) { e.addSuppressed(cleanup) }
            }
            throw e
        } catch (_: CatalogStaleException) {
            // 删除或新刷新代际已先完成，旧结果不再写入。
        } catch (error: Exception) {
            request("abort") { put("id", id); put("generation", ticket.generation) }
            throw error
        }
        return true
    }
}
