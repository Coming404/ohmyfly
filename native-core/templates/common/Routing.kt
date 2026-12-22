// 分流编辑始终操作当前模版的有序引用，不改变规则库定义。
package com.ohmyfly.templates

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ohmyfly.catalog.catalogJson
import kotlinx.serialization.json.*
import top.yukonga.miuix.kmp.basic.*

// 按 ID 分批读取完整目录，查找或翻页不会丢失已勾选来源。
@Composable
internal fun PickSheet(desk: Desk, panel: Panel) {
    val towers = panel == Panel.Sources
    val p = desk.plan
    var selected by remember { mutableStateOf(p.towers.toSet()) }
    var rows by remember { mutableStateOf(emptyList<Choice>()) }
    var search by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf(emptyList<Long>()) }
    val rule = p.rules.getOrNull(desk.selected)
    val pick: (String) -> Unit = { route ->
        if (rule == null) desk.save(p.copy(final = route))
        else desk.save(p.copy(rules = p.rules.map { if (it.id == rule.id) it.copy(route = route) else it }))
    }
    LaunchedEffect(page, search) {
        fetching = true
        rows = emptyList()
        try {
            val response = desk.call(if (towers) "towers" else "flights") {
                put("text", search); put("anchor", page.lastOrNull() ?: 0L)
            }
            rows = catalogJson.decodeFromJsonElement(response.getValue("items"))
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            desk.error = failure.message
        } finally { fetching = false }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            if (!towers) {
                if (rule != null) item { Entry(rule.name, "编辑或移除此分流") { desk.open(Panel.Rule, desk.selected) } }
                p.choices().forEach { (key, title) -> item { Entry(title, chosen = key == (rule?.route ?: p.final)) { pick(key) } } }
            }
            item { Field(if (towers) "查找塔台" else "指定单个航班", search) { search = it; page = emptyList() } }
            if (fetching) item { SmallTitle("正在读取…") }
            else if (rows.isEmpty()) item {
                when {
                    page.isNotEmpty() -> SmallTitle("已到末尾")
                    search.isNotBlank() -> Entry("没有匹配结果", "清除搜索") { search = "" }
                    towers -> SmallTitle("请先在塔台导入订阅")
                    else -> SmallTitle("没有可指定的航班")
                }
            }
            items(rows, key = { it.id }) { row ->
                Entry(row.name, chosen = if (towers) row.id in selected else (rule?.route ?: p.final) == row.id.toString()) {
                    if (!towers) pick(row.id.toString())
                    else selected = if (row.id in selected) selected - row.id else selected + row.id
                }
            }
            if (page.isNotEmpty()) item { Entry("上一批") { page = page.dropLast(1) } }
            if (rows.size == 50) item { Entry("下一批") { page = page + rows.last().id } }
        }
        if (towers) Apply("保存 ${selected.size} 个塔台", !desk.busy) { desk.save(p.copy(towers = selected.toList())) }
    }
}

// 规则从独立目录加载；禁用仅移除当前模版中的引用。
@Composable
internal fun Library(desk: Desk) {
    var rules by remember { mutableStateOf(emptyList<Rule>()) }
    LaunchedEffect(Unit) {
        desk.run { rules = catalogJson.decodeFromJsonElement<List<Rule>>(call("library").getValue("rules")) }
    }
    val plan = desk.plan
    var search by remember { mutableStateOf("") }
    val key = search.trim()
    Field("搜索规则库", search) { search = it }
    SmallTitle("自定义资源")
    Entry("添加远程规则集") { desk.open(Panel.Feed) }
    desk.snapshot.feeds.forEachIndexed { index, feed ->
        if (!feed.name.contains(key, true) && !feed.url.contains(key, true)) return@forEachIndexed
        val used = plan.rules.any { feed.id in it.sets }
        Entry(feed.name, "${feed.format.uppercase()} / ${feed.count} 条" + if (used) "，已使用" else "", art = { FeedIcon(feed) }) {
            desk.open(Panel.Feed, index)
        }
    }
    Entry("添加自定义域名") { desk.open(Panel.Rule) }
    SmallTitle("内置规则")
    val matching = rules.filter { it.matches(key) }
    if (matching.isEmpty() && key.isNotEmpty() && desk.snapshot.feeds.none {
        it.name.contains(key, true) || it.url.contains(key, true)
    }) Entry("没有匹配的规则集", "清除搜索") { search = "" }
    matching.forEach { item ->
        val index = plan.rules.indexOfFirst { it.id == item.id }
        Entry(item.name, if (index >= 0) "已使用，点按编辑" else "${item.sets.size} 个规则集，点按添加", art = { RuleRouteIcon(item, size = 30.dp) }) {
            if (index >= 0) desk.open(Panel.Rule, index)
            else desk.save(plan.copy(rules = listOf(item) + plan.rules))
        }
    }
}

// 按组检查服务引用，修改单条分流不重排其他规则。
@Composable
internal fun Groups(desk: Desk) {
    Entry("新建策略组") { desk.open(Panel.Group) }
    desk.plan.groups.forEachIndexed { index, group ->
        val summary = buildList {
            add(policyName(group.kind))
            if (group.members.isNotEmpty()) add("${group.members.size} 个航班")
            if (group.children.isNotEmpty()) add("${group.children.size} 个子组")
            if (group.pattern.isNotEmpty()) add("动态匹配")
        }.joinToString("，")
        Entry(group.name, summary) { desk.open(Panel.Group, index) }
    }
    desk.plan.rules.withIndex().groupBy { it.value.route }.forEach { (route, members) ->
        SmallTitle(desk.plan.exitName(route))
        members.forEach { (index, rule) -> Entry(rule.name) { desk.open(Panel.Target, index) } }
    }
}

// 改名不改变引用标识；规则库条目和自定义域名共用保存路径。
@Composable
internal fun RuleForm(desk: Desk) {
    val p = desk.plan
    val original = p.rules.getOrNull(desk.selected)
    var rule by remember { mutableStateOf(original ?: Rule("", "auto")) }
    Field("名称", rule.name) { rule = rule.copy(name = it) }
    if (rule.sets.isEmpty()) {
        Field("域名", rule.domain) { rule = rule.copy(domain = it.trim().lowercase()) }
        Entry(if (rule.exact) "仅完整域名" else "域名与子域名") { rule = rule.copy(exact = !rule.exact) }
    } else Text(rule.sets.joinToString(", "))
    p.choices().forEach { (key, name) -> Entry(name, chosen = rule.route == key) { rule = rule.copy(route = key) } }
    Apply("保存分流", !desk.busy) {
        val updated = if (original == null) listOf(rule) + p.rules else p.rules.map { if (it.id == original.id) rule else it }
        desk.save(p.copy(rules = updated))
    }
    if (original != null) Entry("从当前模版移除", destructive = true) { desk.save(p.copy(rules = p.rules.filterNot { it.id == original.id })) }
}

// 输入域名仅查询本机规则，不将用户输入发送到远端。
@Composable
internal fun Query(desk: Desk) {
    var domain by remember { mutableStateOf("") }
    Field("域名或 IP 地址", domain) { domain = it }
    Apply("查询去向", domain.isNotBlank()) {
        desk.run {
            val result = call("query") { put("text", domain) }
            message = result.getValue("name").jsonPrimitive.content + " → " + plan.exitName(result.getValue("route").jsonPrimitive.content)
        }
    }
}
