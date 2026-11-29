// 每个UA独立推进重试和镜像；候选解析与句柄释放集中管理，避免并发重复解析或提前关闭。
package com.ohmyfly.subscription

import com.ohmyfly.nativecore.close
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class DownloadedAttempt(
    val response: SubscriptionResponse? = null,
    val failure: ParsedAttempt? = null,
)

internal class SubscriptionCandidates(
    count: Int,
    private val parse: suspend (DownloadedAttempt, ParsedAttempt?) -> ParsedAttempt,
) {
    private val mutex = Mutex()
    private val slots = arrayOfNulls<ParsedAttempt>(count)

    // 同一来源只保留每个UA当前最优候选；不同来源仍由既有解析并发设置调度。
    suspend fun accept(index: Int, download: DownloadedAttempt): Pair<Boolean, Boolean> = mutex.withLock {
        val previous = download.response?.let { response ->
            slots.firstOrNull { it?.parsed != null && it.body == response.body }
        }
        val attempt = parse(download, previous)
        val old = slots[index]
        try {
            val usable = attempt.parsed?.let {
                hasUsableSubscriptionSnapshot(it) || it.proxyProviders.isNotEmpty()
            } == true
            slots[index] = pickBetterAttempt(old, attempt)
            usable to attempt.retryable
        } finally {
            // 相同正文可被多个UA引用，只有最后一个持有者放弃时才释放原生会话。
            closeUnowned(old)
            if (attempt.parsed !== old?.parsed) closeUnowned(attempt)
        }
    }

    fun best(): ParsedAttempt? {
        var result: ParsedAttempt? = null
        // 按配置顺序合并，网络完成顺序不会改变平局时的UA优先级。
        for (attempt in slots) if (attempt != null) result = pickBetterAttempt(result, attempt)
        return result
    }

    fun closeExcept(selected: ParsedAttempt?) {
        for (index in slots.indices) {
            val attempt = slots[index]
            slots[index] = null
            if (attempt?.parsed !== selected?.parsed) closeUnowned(attempt)
        }
    }

    private fun closeUnowned(attempt: ParsedAttempt?) {
        val parsed = attempt?.parsed ?: return
        if (slots.none { it?.parsed === parsed }) parsed.close()
    }
}
