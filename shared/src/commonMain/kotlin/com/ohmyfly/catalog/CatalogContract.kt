package com.ohmyfly.catalog

import com.ohmyfly.nativecore.NativeCoreException
import com.ohmyfly.subscription.SubscriptionUsage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

internal expect fun openNativeCatalog(): String
internal expect fun nativeCatalog(request: String): String

// 与目录游标单次读取上限一致，窗口淘汰只影响已展开范围内的回读。
internal const val CatalogPageSize = 100

internal val catalogJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun catalogCall(action: String, block: JsonObjectBuilder.() -> Unit = {}): JsonObject {
    val request = buildJsonObject { put("action", action); block() }
    return decodeCatalog(nativeCatalog(request.toString()))
}

internal fun decodeCatalog(raw: String): JsonObject {
    val result = catalogJson.parseToJsonElement(raw).jsonObject
    result["error"]?.let {
        if (result["stale"]?.jsonPrimitive?.booleanOrNull == true) throw CatalogStaleException()
        throw NativeCoreException(it.jsonPrimitive.content)
    }
    return result
}

internal class CatalogStaleException : Exception("塔台与航班数据已更新，请刷新")

@Serializable
internal data class CatalogSummary(val revision: Long = 0, val towers: Long = 0, val flights: Long = 0,
    val metricsRevision: Long = 0, val availableFlights: Long = 0,
    val failedTowers: Long = 0, val usedTrafficBytes: Long = 0,
    val syncableTowers: Long = 0, val fuelReported: Boolean = false,
    val trend: List<CatalogDay> = emptyList())

@Serializable
internal data class CatalogDay(val day: String, val flights: Long? = null, val fuelBytes: Long? = null)

@Serializable
internal data class CatalogImportResult(
    val added: Long = 0, val updated: Long = 0, val removed: Long = 0,
    val failed: Long = 0, val details: List<String> = emptyList(),
)

internal data class CatalogExportResult(val yaml: String, val warnings: List<String>)

@Serializable
internal data class CatalogTower(
    val id: Long, val name: String, val nodeCount: Long, val failure: String,
    val sourceKind: String = "http", val sourceCount: Int = 1,
    val usage: SubscriptionUsage? = null,
    val warnings: JsonArray = JsonArray(emptyList()), val lastAttemptAt: Long? = null, val lastSuccessAt: Long? = null,
    val address: String = "", val availableNodeCount: Long = 0,
    val importResult: CatalogImportResult = CatalogImportResult(),
) {
    // 旧版本没有记录名称是否自动生成，只给旧默认值增加显示标识，保留原始名称。
    val displayName: String get() {
        if (sourceKind == "merged" && (name.isBlank() || name == "合并塔台")) return "合并塔台 #$id"
        return name.ifBlank {
            io.ktor.http.parseUrl(address)?.takeIf { sourceKind == "http" }?.host
                ?: if (sourceKind == "file") "配置文件" else "粘贴内容"
        }
    }
}

@Serializable
internal data class CatalogFlight(val id: Long, val name: String, val type: String, val server: String, val port: Int,
    val measurements: CatalogMeasurements = CatalogMeasurements(id),
    // 地区文字与国旗代码分离，CloudFlare 和未知地区没有国旗。
    val region: String = "未知", val regionCode: String = "", val enabled: Boolean = true)

@Serializable
internal data class CatalogPage(
    val revision: Long, val filterToken: Long = 0, val matchCount: Long = 0,
    val metricsRevision: Long = 0,
    val towers: List<CatalogTower> = emptyList(), val flights: List<CatalogFlight> = emptyList(),
)

// 去重规则只在 Go 提交事务内读取，刷新票据不重复传输规则集合。
@Serializable
internal data class RefreshTicket(val id: Long, val generation: Long, val address: String, val name: String)

internal data class CatalogSyncResult(val total: Int, val failed: Int, val messages: List<String>)

// 合并塔台的所有来源共用起点，避免较早完成的来源移除后计时倒退。
internal data class CatalogTaskProgress(
    val completed: Int = 0, val total: Int = 0,
    val startedAt: kotlin.time.TimeMark = kotlin.time.TimeSource.Monotonic.markNow(),
    val elapsedMillis: Long = 0,
)

internal data class CatalogState(
    val summary: CatalogSummary = CatalogSummary(), val towers: List<CatalogTower> = emptyList(),
    val flights: List<CatalogFlight> = emptyList(), val towerPage: Int = 0, val flightPage: Int = 0,
    val towerWindow: Map<Int, List<CatalogTower>> = emptyMap(),
    val flightWindow: Map<Int, List<CatalogFlight>> = emptyMap(),
    val flightVisibleCount: Int = 0, val flightAppendError: String? = null,
    val ready: Boolean = false, val failure: String? = null, val busy: Boolean = false,
    val towerSearch: String = "", val towerMatchCount: Long? = null, val towerLoading: Boolean = true,
    val sourceTasks: Map<Long, CatalogSourceTask> = emptyMap(),
    val towerTaskProgress: Map<Long, CatalogTaskProgress> = emptyMap(),
    val taskTotal: Int = 0, val taskCompleted: Int = 0, val taskFailed: Int = 0,
    val taskMessages: List<String> = emptyList(),
    val operationFailure: String? = null,
    val queuedBatches: Int = 0, val stopping: Boolean = false, val stopped: Boolean = false,
    val pendingRemoval: Set<Long> = emptySet(),
    val groups: CatalogGroups = CatalogGroups(),
    val flightFilter: FlightFilter = FlightFilter(), val filterError: String? = null,
    val appliedFilter: FlightFilter = FlightFilter(), val filterRevision: Long = 0,
    val filterToken: Long = 0, val matchCount: Long? = null,
    // 首批、回读和追加共用一个请求，只有读取下一页时才显示尾部进度。
    val flightLoadingPage: Int? = null,
    val protocols: Set<String> = emptySet(),
    val measurementsPending: Boolean = false, val measurementsFailure: String? = null,
) {
    val flightLoading: Boolean get() = flightLoadingPage != null
    val nextFlightPage: Int get() = if (flightVisibleCount == 0) 0 else (flightVisibleCount - 1) / CatalogPageSize + 1
}
