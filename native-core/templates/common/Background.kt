// 双端系统调度只传时间和结果。实际下载、过期判断、停止和落盘由同一目录负责。
package com.ohmyfly.templates

import com.ohmyfly.catalog.catalogCall
import com.ohmyfly.catalog.decodeCatalog
import com.ohmyfly.catalog.openNativeCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*

// 控制系统任务的启停。0 表示没有自动更新的资源。
public interface TemplateScheduler {
    public fun configure(hours: Int)
}

public object TemplateBackground {
    public var scheduler: TemplateScheduler? = null
    internal val changes = MutableStateFlow(0L)
    private val operation = MutableStateFlow(0L)

    // 仅由后台线程调用。冷启动与前台共享同一路径和同一目录实例。
    public fun perform(): Boolean {
        return try {
            decodeCatalog(openNativeCatalog())
            refresh()
        } catch (_: Exception) { false }
    }

    // 操作 ID 让系统到期时可取消原生请求；并发调度只执行一轮。
    internal fun refresh(): Boolean {
        val id = catalogCall("operationBegin").getValue("id").jsonPrimitive.long
        try {
            if (!operation.compareAndSet(0L, id)) return true
            val result = catalogCall("templateRefresh") { put("operationId", id) }
            if (result.getValue("updated").jsonPrimitive.int > 0) changes.update { it + 1L }
            return result.getValue("failed").jsonPrimitive.int == 0
        } finally {
            operation.compareAndSet(id, 0L)
            catalogCall("operationEnd") { put("id", id) }
        }
    }

    // 系统过期回调可能晚于任务完成，此时无需向目录发送取消请求。
    public fun cancel() {
        val id = operation.value
        if (id != 0L) catalogCall("operationCancel") { put("id", id) }
    }
}
