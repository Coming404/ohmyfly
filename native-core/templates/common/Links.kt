// 塔台和航班只在用户打开分流抽屉时加载当前方案。直接引用单航班不修改塔台范围。
package com.ohmyfly.templates

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.ohmyfly.catalog.catalogJson
import com.ohmyfly.ui.CatalogAction
import com.ohmyfly.ui.CatalogSheet
import com.ohmyfly.ui.DriftIcons
import kotlinx.serialization.json.*
import top.yukonga.miuix.kmp.basic.Text

// 统一提交时附带打开抽屉时的版本，避免编辑了另一方案。
private fun Desk.applyChoice(next: Plan, done: () -> Unit) = run {
    update("save") { put("plan", catalogJson.encodeToJsonElement(next)) }
    done()
}

@Composable
internal fun TowerAssignment(id: Long, done: () -> Unit) {
    val desk = rememberDesk(true, id)
    CatalogSheet("模版来源", onClose = done, busy = desk.busy) { dismiss ->
        desk.error?.let { Text(it) }
        val p = desk.data?.plan
        if (p == null) Text("正在读取模版") else {
            Text(p.name)
            val active = id in p.towers
            Apply(if (active) "移出此塔台" else "加入此塔台", !desk.busy) {
                desk.applyChoice(p.copy(towers = if (active) p.towers - id else p.towers + id), dismiss)
            }
        }
    }
}

@Composable
internal fun FlightAssignment(id: Long) {
    var active by remember(id) { mutableStateOf(false) }
    CatalogAction("用于分流", DriftIcons.Flights) { active = true }
    if (!active) return
    val desk = rememberDesk(true, id)
    CatalogSheet("用于分流", onClose = { active = false }, busy = desk.busy, heights = .55f.. .92f) { dismiss ->
        desk.error?.let { Text(it) }
        desk.data?.plan?.let { plan ->
            LazyColumn(Modifier.fillMaxSize()) {
                item { Text(plan.name) }
                items(plan.rules, key = { it.id }) { rule ->
                    Entry(rule.name, plan.exitName(rule.route)) {
                        val next = plan.rules.map { if (it.id == rule.id) rule.copy(route = id.toString()) else it }
                        desk.applyChoice(plan.copy(rules = next), dismiss)
                    }
                }
                item { Entry("其余流量", plan.exitName(plan.final)) { desk.applyChoice(plan.copy(final = id.toString()), dismiss) } }
            }
        }
    }
}
