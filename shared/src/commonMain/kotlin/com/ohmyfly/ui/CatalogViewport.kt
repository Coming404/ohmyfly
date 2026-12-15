// 航班列表尾部的追加动作和已浏览页面的按需回读分开处理。
package com.ohmyfly.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Velocity
import com.ohmyfly.catalog.CatalogFlight
import com.ohmyfly.catalog.CatalogState
import com.ohmyfly.catalog.FlightPageSize
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text

/** 列表索引是滚动锚点；数据库只以相邻 100 条游标回读，不保存全量 ID。 */
@Composable
internal fun CatalogViewport(
    list: LazyListState,
    headerCount: Int,
    currentPage: Int,
    loaded: Set<Int>,
    count: Long,
    failed: Boolean,
    onPage: (Int) -> Unit,
) {
    val request by rememberUpdatedState(onPage)
    LaunchedEffect(list, headerCount, currentPage, loaded, count, failed) {
        if (failed || count == 0L) return@LaunchedEffect
        // 只发布缺失的页码，滚动每帧不再创建可见索引和页码列表。
        snapshotFlow {
            for (item in list.layoutInfo.visibleItemsInfo) {
                val index = item.index - headerCount
                if (index < 0 || index.toLong() >= count) continue
                val page = index / 100
                if (page !in loaded) return@snapshotFlow page
            }
            null
        }.collect { missing -> if (missing != null) request(missing) }
    }
}

/** 航班采用单页缓存。仅保留跨页仍在屏幕上的行，离开视口即释放。 */
@Composable
internal fun visibleFlights(
    list: LazyListState, catalog: CatalogState, onPage: (Int) -> Unit,
): Map<Int, CatalogFlight> {
    val rows = remember(list, catalog.filterToken, catalog.summary.metricsRevision) {
        mutableStateMapOf<Int, CatalogFlight>()
    }
    val request by rememberUpdatedState(onPage)
    val count = catalog.flightVisibleCount
    val page = catalog.flightPage
    val batch = catalog.flights
    val blocked = catalog.failure != null || catalog.flightLoading || catalog.filterToken == 0L
    LaunchedEffect(list, catalog.filterToken, catalog.summary.metricsRevision, page, batch, count, blocked) {
        // 直接按航班项的整数键取范围，不把搜索、分组和底部提示计入偏移。
        snapshotFlow {
            val items = list.layoutInfo.visibleItemsInfo
            val first = items.firstNotNullOfOrNull { it.key as? Int } ?: return@snapshotFlow IntRange.EMPTY
            val last = items.last { it.key is Int }.key as Int
            first..minOf(last, count - 1)
        }.collect { range ->
            if (range.isEmpty()) {
                rows.clear()
                return@collect
            }
            rows.keys.removeAll { it !in range }
            var missing: Int? = null
            for (index in range) {
                val item = batch.getOrNull(index - page * FlightPageSize)
                if (item != null) rows[index] = item
                else if (index !in rows && missing == null) missing = index / FlightPageSize
            }
            if (!blocked) missing?.let(request)
        }
    }
    return rows
}

/** 到达底部后继续上拉超过系统手势阈值才加载，惯性和布局变化不触发。 */
@Composable
internal fun Modifier.flightPullToLoad(list: LazyListState, enabled: Boolean, onLoad: () -> Unit): Modifier {
    val threshold = LocalViewConfiguration.current.touchSlop
    val load by rememberUpdatedState(onLoad)
    val canLoad by rememberUpdatedState(enabled)
    val connection = remember(list, threshold) {
        object : NestedScrollConnection {
            private var pull = 0f
            private var triggered = false

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || triggered) return Offset.Zero
                if (!canLoad || list.canScrollForward || available.y > 0f || consumed.y > 0f) {
                    pull = 0f
                } else if (available.y < 0f) {
                    pull -= available.y
                    if (pull >= threshold) {
                        triggered = true
                        load()
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pull = 0f
                triggered = false
                return Velocity.Zero
            }
        }
    }
    return nestedScroll(connection)
}

/** 让读屏、键盘和短列表也能显式加载，所有状态保持相同的行高。 */
@Composable
internal fun FlightLoadFooter(loading: Boolean, failure: String?, onLoad: () -> Unit) {
    val label = when {
        loading -> "正在获取航班"
        failure != null -> "获取失败，点按重试"
        else -> "向下滚动继续获取"
    }
    Row(Modifier.fillMaxWidth().heightIn(min = ChromeMetrics.TowerActionSize)
        .clickable(enabled = !loading, role = Role.Button, onClick = onLoad).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        if (loading && LocalAppMotionAllowed.current) CircularProgressIndicator(size = 16.dp)
        Text(label, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}
