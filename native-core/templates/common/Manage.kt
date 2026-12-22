// 管理策略组与远程规则。编辑只变更当前草稿，退出时不写入。
package com.ohmyfly.templates

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.ohmyfly.catalog.catalogJson
import com.ohmyfly.ui.DriftIcons
import com.ohmyfly.ui.settings.ChoiceSetting
import com.ohmyfly.ui.settings.SettingsIcons
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import kotlin.uuid.Uuid
import top.yukonga.miuix.kmp.basic.*

internal fun policyName(kind: String): String = when (kind) {
    "select" -> "手动选择"
    "url-test" -> "自动选择"
    "fallback" -> "故障转移"
    "load-balance" -> "负载均衡"
    else -> kind
}

// 单独选择的成员只进入本组，不会把整座塔台加入自动组。
@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
@Composable
internal fun GroupForm(desk: Desk) {
    val plan = desk.plan
    val original = plan.groups.getOrNull(desk.selected)
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var kind by remember { mutableStateOf(original?.kind ?: desk.snapshot.kinds.first()) }
    var members by remember { mutableStateOf(original?.members.orEmpty().toSet()) }
    var children by remember { mutableStateOf(original?.children.orEmpty().toSet()) }
    var pattern by remember { mutableStateOf(original?.pattern.orEmpty()) }
    var exclude by remember { mutableStateOf(original?.exclude.orEmpty()) }
    var matchByName by remember { mutableStateOf(pattern.isNotEmpty()) }
    var query by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(emptyList<Long>()) }
    var rows by remember { mutableStateOf(emptyList<Choice>()) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(query, page) {
        try {
            val result = desk.call("flights") { put("anchor", page.lastOrNull() ?: 0L); put("text", query) }
            rows = catalogJson.decodeFromJsonElement<List<Choice>>(result.getValue("items"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) { desk.error = error.message }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item { Field("组名", name) { name = it } }
            item {
                ChoiceSetting("策略类型", kind, desk.snapshot.kinds.map { it to policyName(it) }, DriftIcons.Nodes) { kind = it }
            }
            item {
                ChoiceSetting("动态成员", matchByName.toString(), listOf("false" to "关闭", "true" to "按名称匹配"), SettingsIcons.Filter) {
                    matchByName = it.toBoolean()
                }
            }
            if (matchByName) item {
                Field("包含（正则表达式）", pattern) { pattern = it }
                Field("排除（可选）", exclude) { exclude = it }
            }
            if (plan.groups.any { it.id != original?.id }) item { SmallTitle("子策略组") }
            items(plan.groups.filter { it.id != original?.id }, key = { it.id }) { group ->
                Entry(group.name, chosen = group.id in children) {
                    children = if (group.id in children) children - group.id else children + group.id
                }
            }
            item { Field("搜索航班", query) { query = it; page = emptyList() } }
            if (members.isNotEmpty()) item { Entry("清空已选 ${members.size} 个航班") { members = emptySet() } }
            if (rows.isEmpty() && query.isNotBlank()) item { Entry("没有匹配的航班", "清除搜索") { query = ""; page = emptyList() } }
            items(rows, key = { it.id }) { row ->
                Entry(row.name, chosen = row.id in members) {
                    members = if (row.id in members) members - row.id else members + row.id
                }
            }
            if (page.isNotEmpty()) item { Entry("上一批") { page = page.dropLast(1) } }
            if (rows.size == 50) item { Entry("下一批") { page = page + rows.last().id } }
        }
        if (original != null) Entry(if (confirm) "确认删除策略组" else "删除策略组", destructive = true) {
            if (plan.final == original.id || plan.rules.any { it.route == original.id } ||
                plan.groups.any { original.id in it.children }) desk.error = "请先移除此组在分流或其他策略组中的引用"
            else if (!confirm) confirm = true
            else desk.save(plan.copy(groups = plan.groups - original))
        }
        Apply("保存策略组", !desk.busy && name.isNotBlank() && (if (matchByName) pattern.isNotBlank() else members.isNotEmpty() || children.isNotEmpty())) {
            val group = Policy(original?.id ?: "group:${Uuid.random()}", name.trim(), kind, members.toList(), children.toList(),
                if (matchByName) pattern.trim() else "", if (matchByName) exclude.trim() else "")
            val next = if (original == null) plan.groups + group else plan.groups.map { if (it.id == group.id) group else it }
            desk.save(plan.copy(groups = next))
        }
    }
}

// 后缀只决定表单默认值，实际格式和内容由原生加载器校验。
@Composable
internal fun FeedForm(desk: Desk) {
    val origin = desk.snapshot.feeds.getOrNull(desk.selected)
    var feed by remember { mutableStateOf(origin ?: Feed()) }
    var deleting by remember { mutableStateOf(false) }
    val formats = listOf("mrs" to "MRS", "srs" to "SRS", "yaml" to "YAML", "text" to "文本")
    val behaviors = listOf("domain" to "域名", "ipcidr" to "IP 网段", "classical" to "混合规则")
    Field("名称", feed.name) { feed = feed.copy(name = it) }
    Field("规则文件地址", feed.url) { input ->
        val path = input.substringBefore('?').lowercase()
        val fmt = when (path.substringAfterLast('.')) {
            "mrs", "srs" -> path.substringAfterLast('.')
            "yaml", "yml" -> "yaml"
            "list", "txt" -> "text"
            else -> feed.format
        }
        val kind = if ("/geoip/" in path) "ipcidr" else if (fmt == "srs") "classical" else if (fmt == "mrs" && feed.behavior == "classical") "domain" else feed.behavior
        feed = feed.copy(url = input.trim(), format = fmt, behavior = kind, srs = if (fmt == "srs") "" else feed.srs)
    }
    ChoiceSetting("格式", feed.format, formats, SettingsIcons.File) {
        feed = feed.copy(format = it, srs = if (it == "srs") "" else feed.srs,
            behavior = if (it == "srs") "classical" else if (it == "mrs" && feed.behavior == "classical") "domain" else feed.behavior)
    }
    ChoiceSetting("规则类型", feed.behavior, if (feed.format == "mrs") behaviors.take(2) else behaviors, SettingsIcons.Filter) {
        feed = feed.copy(behavior = it)
    }
    if (feed.format != "srs") Field("同内容 SRS 地址（可选）", feed.srs) { feed = feed.copy(srs = it.trim()) }
    ChoiceSetting("更新周期", feed.hours.toString(), feedPeriods, SettingsIcons.Timer) {
        feed = feed.copy(hours = it.toInt())
    }
    Apply(if (origin == null) "下载并保存" else "更新规则集", !desk.busy && feed.url.isNotBlank() && feed.name.isNotBlank()) {
        desk.run {
            update("feed") { put("feed", catalogJson.encodeToJsonElement(feed)) }
            close()
        }
    }
    if (origin == null) return
    val p = desk.plan
    val used = p.rules.any { it.id == origin.id }
    if (feed == origin) Entry(if (used) "从当前模版移除" else "加入当前模版") {
        val rule = Rule(origin.name, "auto", sets = listOf(origin.id), id = origin.id)
        desk.save(p.copy(rules = if (used) p.rules.filterNot { it.id == origin.id } else listOf(rule) + p.rules))
    }
    Entry(if (deleting) "确认从规则库删除" else "删除规则集", destructive = true) {
        if (!deleting) deleting = true else desk.run { update("deleteFeed") { put("id", origin.id) }; close() }
    }
}
