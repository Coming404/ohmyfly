// 搜索和调整顺序使用原始规则索引；分组后的显示顺序不参与匹配。
package com.ohmyfly.templates

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import com.ohmyfly.catalog.catalogJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

// 直接打开原规则的出口抽屉，不在结果中另建可写副本。
@Composable
internal fun SearchRules(desk: Desk) {
    var query by remember { mutableStateOf("") }
    val p = desk.plan
    val rows = remember(query, p) {
        val key = query.trim()
        p.rules.withIndex().filter { (_, rule) ->
            rule.matches(key) || p.exitName(rule.route).contains(key, ignoreCase = true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Field("名称、域名、规则集或出口", query) { query = it }
        if (rows.isEmpty()) {
            if (query.isNotBlank()) Entry("没有匹配的分流", "清除搜索") { query = "" }
            else Entry("添加第一条分流") { desk.open(Panel.Rule) }
        }
        LazyColumn {
            items(rows, key = { it.value.id }) { (index, rule) ->
                Entry(rule.name, "${index + 1}　${p.exitName(rule.route)}") { desk.open(Panel.Target, index) }
            }
        }
    }
}

// 内置资源名称与用户保存的域名都可检索。
internal fun Rule.matches(key: String): Boolean = name.contains(key, true) || domain.contains(key, true) ||
    sets.any { it.contains(key, true) }

// 仅显示两个首命中出口实际不同的样例，不把所有交叉规则都当成冲突。
@Serializable
private data class RouteChange(val before: String, val after: String, val example: String)

@Serializable
private data class ImpactReport(val changes: List<RouteChange>, val limited: Boolean)

@Composable
private fun ColumnScope.OrderReport(desk: Desk, rows: List<Rule>, dragging: Boolean) {
    val plan = desk.plan
    val changed = rows != plan.rules
    var report by remember(rows) { mutableStateOf<ImpactReport?>(null) }
    var failure by remember(rows) { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(rows, dragging) {
        if (!changed || dragging) return@LaunchedEffect
        delay(200)
        try {
            val result = desk.call("impact") { put("order", catalogJson.encodeToJsonElement(rows.map { it.id })) }
            report = catalogJson.decodeFromJsonElement<ImpactReport>(result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failure = error.message ?: "无法比较匹配结果"
        }
    }
    val result = report
    if (changed && !dragging) {
        val changes = result?.changes.orEmpty()
        when {
            failure != null -> Text(failure.orEmpty(), color = MiuixTheme.colorScheme.error)
            result == null -> Text("正在比较匹配结果…")
            changes.isEmpty() -> Text(if (result.limited) "抽样未发现出口变化" else "未发现出口变化")
            else -> {
                Entry(if (result.limited) "已发现 ${changes.size} 组出口变化" else "${changes.size} 组出口发生变化", if (expanded) "收起详情" else "查看命中样例") { expanded = !expanded }
                if (expanded) {
                    val byId = remember(plan) { plan.rules.associateBy { it.id } }
                    LazyColumn(Modifier.heightIn(max = 148.dp)) {
                        items(changes) { change ->
                            val a = byId.getValue(change.before)
                            val b = byId.getValue(change.after)
                            BasicComponent(title = change.example,
                                summary = "${a.name}（${plan.exitName(a.route)}） → ${b.name}（${plan.exitName(b.route)}）")
                        }
                    }
                }
            }
        }
    }
    Apply("保存匹配顺序", !desk.busy && !dragging && changed && (result != null || failure != null)) {
        desk.save(plan.copy(rules = rows))
    }
}

// 拖动预览与无障碍按钮共用同一移动操作；只有点保存才会写入目录。
@Composable
internal fun Sort(desk: Desk) {
    val p = desk.plan
    var rows by remember { mutableStateOf(p.rules) }
    val height = 56.dp
    val step = with(LocalDensity.current) { height.toPx() }
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    fun move(from: Int, to: Int) {
        rows = rows.toMutableList().apply { add(to, removeAt(from)) }
    }
    fun finish() { dragged = null; offset = 0f }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
                val active = dragged == item.id
                Row(Modifier.height(height).fillMaxWidth().zIndex(if (active) 1f else 0f)
                    .graphicsLayer { translationY = if (active) offset else 0f }
                    .pointerInput(item.id, step) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragged = item.id }, onDragCancel = { finish() }, onDragEnd = { finish() },
                        ) { change, delta ->
                            change.consume()
                            val from = rows.indexOfFirst { it.id == item.id }
                            if (from >= 0) {
                                offset += delta.y
                                val to = (from + (offset / step).roundToInt()).coerceIn(rows.indices)
                                if (to != from) { move(from, to); offset -= (to - from) * step }
                            }
                        }
                    }, verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}　${item.name}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Button({ move(index, index - 1) }, enabled = index > 0 && dragged == null, minWidth = 54.dp) { Text("上移") }
                    Button({ move(index, index + 1) }, enabled = index < rows.lastIndex && dragged == null, minWidth = 54.dp) { Text("下移") }
                }
            }
        }
        OrderReport(desk, rows, dragged != null)
    }
}
