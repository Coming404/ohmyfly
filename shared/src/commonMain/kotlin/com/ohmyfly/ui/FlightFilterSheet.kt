// 航班筛选由目录会话持有，抽屉关闭不改变条件，设置页导入规则保持独立。
package com.ohmyfly.ui

import androidx.compose.animation.core.animateFloatAsState

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.ohmyfly.catalog.FlightFilter
import com.ohmyfly.catalog.appCatalog
import com.ohmyfly.ui.settings.SettingsIcons
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text

@Composable
internal fun FlightFilterAction(onClick: () -> Unit) {
    val state by appCatalog.state.collectAsState()
    CatalogToolbarAction(
        label = if (state.appliedFilter.active) "航班筛选（已启用）" else "航班筛选",
        icon = SettingsIcons.Filter,
        onClick = onClick,
    )
}

private const val CompactHeight = 0.42f
private const val ExpandedHeight = 0.72f

/** 收起后重新打开回到紧凑档，输入框聚焦和手动展开共用高度动画。 */
@Composable
internal fun FlightFilterSheet(show: Boolean, onClose: () -> Unit) {
    if (!show) return
    val state by appCatalog.state.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val target = if (expanded) ExpandedHeight else CompactHeight
    val fraction = if (LocalAppMotionAllowed.current) {
        animateFloatAsState(target, AppPageSpring, label = "航班筛选高度").value
    } else target
    val height = LocalWindowInfo.current.containerDpSize.height
    val filter = state.flightFilter
    CatalogSheet(
        title = "航班筛选", onClose = onClose,
        startAction = { CatalogTextButton(text = "重置", onClick = hapticClick { appCatalog.updateFlightFilter(FlightFilter()) }) },
        endAction = { dismiss -> CatalogTextButton(text = "关闭", onClick = hapticClick(dismiss)) },
    ) {
        Column(Modifier.fillMaxWidth().height(height * fraction)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(when {
                    !state.ready -> "正在读取航班…"
                    state.matchCount == null -> if (state.failure != null) "筛选未完成" else "正在筛选…"
                    else -> "匹配 ${state.matchCount} 个航班"
                }, modifier = Modifier.weight(1f), style = catalogInputStyle())
                CatalogTextButton(text = if (expanded) "收起" else "展开", onClick = hapticClick { expanded = !expanded })
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().toggleable(filter.enabled, role = Role.Switch,
                    onValueChange = hapticChange { appCatalog.updateFlightFilter(filter.copy(enabled = it)) })
                    .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("启用筛选", Modifier.weight(1f), style = catalogInputStyle())
                    Switch(checked = filter.enabled, onCheckedChange = null, modifier = Modifier.clearAndSetSemantics {})
                }
                FlightFilterInput("名称包含", filter.includePattern, filter.enabled, onFocus = { expanded = true }) {
                    appCatalog.updateFlightFilter(appCatalog.state.value.flightFilter.copy(includePattern = it), debounce = true)
                }
                FlightFilterInput("名称排除", filter.excludePattern, filter.enabled, onFocus = { expanded = true }) {
                    appCatalog.updateFlightFilter(appCatalog.state.value.flightFilter.copy(excludePattern = it), debounce = true)
                }
                state.filterError?.let { CatalogNotice(it) }
                state.failure?.let { CatalogNotice(it) }
                Text("协议", style = catalogInputStyle())
                (state.protocols + filter.protocols).sorted().forEach { protocol ->
                    FlightProtocolChoice(protocol, protocol in filter.protocols, filter.enabled) {
                        val selected = if (protocol in filter.protocols) filter.protocols - protocol else filter.protocols + protocol
                        appCatalog.updateFlightFilter(filter.copy(protocols = selected))
                    }
                }
                if (state.ready && state.protocols.isEmpty() && filter.protocols.isEmpty()) Text("暂无协议", style = catalogInputStyle())
            }
        }
    }
}

@Composable
private fun FlightProtocolChoice(name: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(selected, enabled = enabled, role = Role.Checkbox,
        onValueChange = hapticChange { onClick() }).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = catalogInputStyle())
        Checkbox(state = if (selected) ToggleableState.On else ToggleableState.Off,
            onClick = null, modifier = Modifier.clearAndSetSemantics {})
    }
}
