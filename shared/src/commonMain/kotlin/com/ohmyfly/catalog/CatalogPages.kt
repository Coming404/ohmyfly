package com.ohmyfly.catalog

/** 所有列表共享预算，状态只引用缓存中的当前页，不累加 ID 或节点。 */
private const val CatalogCacheBudgetBytes = 50 * 1024 * 1024

internal class CatalogPages {
    private data class Key(val kind: String, val index: Int)
    private data class Entry(val page: CatalogPage, val bytes: Int)
    private val entries = linkedMapOf<Key, Entry>()
    private var bytes = 0
    private var visible: Key? = null

    fun window(kind: String): Map<Int, CatalogPage> = entries.filterKeys { it.kind == kind }
        .mapKeys { it.key.index }.mapValues { it.value.page }

    fun show(kind: String, index: Int) { visible = Key(kind, index) }

    fun get(kind: String, index: Int): CatalogPage? {
        val key = Key(kind, index)
        val entry = entries.remove(key) ?: return null
        entries[key] = entry
        return entry.page
    }

    fun put(kind: String, index: Int, page: CatalogPage) {
        val key = Key(kind, index)
        val size = 256 + page.towers.sumOf { 256 + 2 * (it.name.length + it.failure.length + it.warnings.toString().length) } +
            page.flights.sumOf { 192 + 2 * (it.name.length + it.server.length + it.type.length) + measurementBytes(it.measurements) }
        entries.remove(key)?.let { bytes -= it.bytes }
        if (size > CatalogCacheBudgetBytes) return
        entries[key] = Entry(page, size)
        bytes += size
        // 航班只缓存当前批。塔台列表继续保留原有的五批窗口。
        val maxPages = if (kind == "flights") 1 else 5
        while (true) {
            val sameList = entries.keys.count { it.kind == kind } > maxPages
            if (!sameList && bytes <= CatalogCacheBudgetBytes) break
            val victim = entries.keys.first { it != visible && (!sameList || it.kind == kind) }
            bytes -= entries.remove(victim)!!.bytes
        }
    }

    fun trim() {
        val retained = visible?.let { key -> entries[key]?.let { key to it } }
        clear()
        retained?.let { (key, entry) -> entries[key] = entry; bytes = entry.bytes; visible = key }
    }

    fun invalidateMeasurements(version: Long) {
        entries.keys.filter { it.kind == "flights" && entries.getValue(it).page.metricsRevision < version }
            .forEach { bytes -= entries.remove(it)!!.bytes }
    }

    private fun measurementBytes(value: CatalogMeasurements): Int =
        256 + (value.latestRun?.let { 192 + it.reason.length * 2 } ?: 0) +
            value.metrics.values.sumOf { metric ->
                listOfNotNull(metric.latest, metric.valid).sumOf { 160 + 2 * (it.reason.length + it.status.length + it.kind.length) }
            } + value.platforms.sumOf { 128 + 2 * (it.platform.length + it.status.length + it.region.length) }

    // 筛选只使对应列表失效，切换标签时继续复用另一列表的有界窗口。
    fun clear(kind: String? = null) {
        entries.keys.filter { kind == null || it.kind == kind }.forEach {
            bytes -= entries.remove(it)!!.bytes
        }
        if (kind == null || visible?.kind == kind) visible = null
    }
}
