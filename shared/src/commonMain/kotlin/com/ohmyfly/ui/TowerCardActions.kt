// 塔台状态与单选操作菜单；复杂操作通过各自的 Miuix 抽屉继续。
package com.ohmyfly.ui

import com.ohmyfly.shapes.AppCorners

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.catalog.*
import com.ohmyfly.ui.settings.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.popup.OverlayDropdownPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 头部来源和时间放在同一胶囊内，选择框按整个头部居中。 */
@Composable
internal fun TowerIdentity(tower: CatalogTower, loading: Boolean, progress: CatalogTaskProgress?,
    tasks: List<CatalogSourceTask>, selected: Boolean, selectionMode: Boolean, statusColor: Color) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        if (selectionMode) CatalogSelectionCheck(selected, Modifier.align(Alignment.CenterVertically))
        CatalogTile(if (tower.sourceKind == "http") MirrorIcons.Link else SettingsIcons.File,
            color = when {
                loading -> if (colors.background.luminance() < 0.5f) Color(0xFFFFD180) else Color(0xFF996000)
                tower.failure.isNotBlank() -> statusColor
                else -> colors.primary
            })
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tower.displayName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            val source = if (tower.sourceKind == "merged") "${tower.sourceCount} 个来源" else sourceLabel(tower.sourceKind)
            val syncProgress = tasks.joinToString("；") { task ->
                val phase = when (task.phase) {
                    "排队" -> "等待同步"
                    "等待请求" -> "等待请求下个 UA"
                    "下载" -> "正在请求塔台"
                    "读取" -> "正在读取文件"
                    "等待解析" -> "等待解析"
                    "解析" -> "正在解析"
                    "比较" -> "正在比较订阅内容"
                    "处理" -> "正在整理航班"
                    "准备入库" -> "正在准备入库"
                    "提交" -> "正在提交"
                    else -> "正在准备"
                }
                val count = if (task.total > 0) " ${task.completed} / ${task.total}"
                    else if (task.completed > 0) " ${task.completed} 个" else ""
                if (tasks.size > 1) "${task.name}：$phase$count" else "$phase$count"
            }.ifBlank { "等待同步" }
            if (loading) {
                val elapsed = progress?.elapsedMillis ?: 0L
                Row(Modifier.background(colors.primary.copy(alpha = if (colors.background.luminance() < 0.5f) 0.16f else 0.08f),
                    AppCorners.Capsule).padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(syncProgress, modifier = Modifier.weight(1f, fill = false),
                        fontSize = 11.sp, color = colors.onSurfaceVariantSummary,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(com.ohmyfly.logging.formatElapsed(elapsed), fontSize = 11.sp,
                        color = colors.onSurfaceVariantSummary, maxLines = 1)
                }
            } else {
                Text("$source ${catalogAge(tower.lastSuccessAt)}", fontSize = 11.sp,
                    color = colors.onSurfaceVariantSummary, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        TowerStatusBadge(tower, loading)
    }
}

/** 底部操作栏按图标和文案自适应宽度，统一大小与间距。 */
@Composable
internal fun TowerFooter(tower: CatalogTower, loading: Boolean, ready: Boolean, flightsEnabled: Boolean,
    expanded: Boolean, revision: Long, syncColor: Color, onExpand: () -> Unit, onRefresh: () -> Unit,
    onStop: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit, onSourceImport: (CatalogSource) -> Unit) {
    Layout(modifier = Modifier.fillMaxWidth().padding(horizontal = ChromeMetrics.TowerCardInset), content = {
        TowerFooterAction("航班 ${tower.nodeCount}", DriftIcons.Nodes, Modifier, flightsEnabled,
            MiuixTheme.colorScheme.primary, expanded, onExpand)
        TowerFooterAction(if (loading) "停止" else if (tower.sourceKind == "http" || tower.sourceKind == "merged") "同步" else "重导",
            if (loading) DriftIcons.Clear else SettingsIcons.Retry, Modifier, loading || ready,
            if (loading) MiuixTheme.colorScheme.error else syncColor, onClick = if (loading) onStop else onRefresh)
        TowerMoreMenu(tower, loading, revision, Modifier, onEdit, onRemove, onSourceImport)
    }) { measurables, constraints ->
        // 先确定中间操作的真实宽度，左右只在各自剩余空间内伸缩，绝不推移中线。
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val center = measurables[1].measure(loose)
        val centerX = (width - center.width) / 2
        val side = loose.copy(maxWidth = (centerX - ChromeMetrics.ActionGap.roundToPx()).coerceAtLeast(0))
        val left = measurables[0].measure(side)
        val right = measurables[2].measure(side)
        val height = maxOf(center.height, left.height, right.height)
        layout(width, height) {
            left.placeRelative(0, (height - left.height) / 2)
            center.placeRelative(centerX, (height - center.height) / 2)
            right.placeRelative(width - right.width, (height - right.height) / 2)
        }
    }
}

/** 操作按钮只提供点击行为，视觉内容与菜单锚点共用。 */
@Composable
private fun TowerFooterAction(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier, enabled: Boolean, color: Color, expanded: Boolean? = null, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val colors = MiuixTheme.colorScheme
    val tint = when {
        !enabled -> colors.disabledOnSurface
        pressed -> colors.onSurfaceVariantSummary
        else -> color
    }
    Box(modifier.sizeIn(minWidth = ChromeMetrics.ControlSize, minHeight = ChromeMetrics.TowerActionSize)
        .clickable(enabled = enabled, interactionSource = interaction, indication = null,
            role = Role.Button, onClick = hapticClick(onClick)), contentAlignment = Alignment.Center) {
        TowerFooterLabel(text, icon, tint, expanded)
    }
}

/** 固定字号避免长标签改变同一操作栏的视觉尺寸。 */
@Composable
private fun TowerFooterLabel(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color, expanded: Boolean? = null) {
    Row(Modifier.heightIn(min = ChromeMetrics.TowerActionSize),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ChromeMetrics.ActionGap)) {
        Icon(icon, null, Modifier.size(ChromeMetrics.ToolbarIconSize), tint = color)
        Text(text, modifier = if (expanded != null) Modifier.weight(1f, fill = false) else Modifier,
            color = color, fontSize = ChromeMetrics.ToolbarLabelSize,
            fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        expanded?.let { CatalogExpansionArrow(it, color) }
    }
}

/** 状态独立配色，正常使用绿色对勾，同步中使用琥珀色刷新标记。 */
@Composable
internal fun TowerStatusBadge(tower: CatalogTower, loading: Boolean) {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val normal = !loading && tower.failure.isBlank() && tower.lastSuccessAt != null
    val normalGreen = statusIconColor(StatusSemantic.Success)
    val color = when {
        loading -> if (dark) Color(0xFFFFD180) else Color(0xFF996000)
        tower.failure.isNotBlank() -> if (dark) Color(0xFFFF8282) else Color(0xFFC62828)
        normal -> normalGreen
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val text = when {
        loading -> "同步中"
        tower.failure.isNotBlank() -> "异常"
        tower.lastSuccessAt != null -> "正常"
        else -> "待同步"
    }
    val icon = when {
        loading -> SettingsIcons.Retry
        tower.failure.isNotBlank() -> MirrorIcons.Alert
        tower.lastSuccessAt != null -> DriftIcons.Check
        else -> SettingsIcons.Timer
    }
    val background = if (normal && dark) Color(0xFFB6DCC2)
        else color.copy(alpha = if (dark) 0.22f else 0.13f)
    Row(Modifier.background(background, AppCorners.Capsule)
        .padding(start = 4.dp, end = 9.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        StatusIcon(icon, when {
            loading -> StatusSemantic.Warning
            tower.failure.isNotBlank() -> StatusSemantic.Error
            normal -> StatusSemantic.Success
            else -> StatusSemantic.Pending
        })
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** 菜单自身负责单选关闭，编辑、结果、来源与删除各自进入独立抽屉。 */
@Composable
internal fun TowerMoreMenu(tower: CatalogTower, loading: Boolean, revision: Long, modifier: Modifier,
    onEdit: () -> Unit, onRemove: () -> Unit, onSourceImport: (CatalogSource) -> Unit) {
    var panel by remember(tower.id) { mutableStateOf("") }
    var menuOpen by remember(tower.id) { mutableStateOf(false) }
    val messages = LocalAppMessages.current
    val entries = listOf(DropdownEntry(items = buildList {
        add(DropdownItem(text = "编辑塔台", enabled = !loading, onClick = onEdit,
            icon = { Icon(SettingsIcons.Rename, null, it) }))
        if (tower.sourceKind == "http" && tower.address.isNotBlank()) {
            add(DropdownItem(text = "复制订阅地址", onClick = {
                copyCatalogText(tower.address)
                messages.show(AppMessageKind.Success, "已复制订阅地址")
            }, icon = { Icon(SettingsIcons.Copy, null, it) }))
        }
        add(DropdownItem(text = "模版来源", onClick = { panel = "templates" },
            icon = { Icon(DriftIcons.Nodes, null, it) }))
        add(DropdownItem(text = "导入结果", onClick = { panel = "result" },
            icon = { Icon(SettingsIcons.Hint, null, it) }))
        if (tower.sourceKind == "merged") add(DropdownItem(text = "管理来源", onClick = { panel = "sources" },
            icon = { Icon(DriftIcons.Subscriptions, null, it) }))
        add(DropdownItem(text = "删除塔台", enabled = !loading, onClick = { panel = "delete" },
            icon = { Icon(MirrorIcons.Trash, null, it, tint = MiuixTheme.colorScheme.error) }))
    }))
    Box(modifier) {
        TowerFooterAction("更多", MirrorIcons.More, Modifier, true, MiuixTheme.colorScheme.primary) {
            menuOpen = !menuOpen
        }
        OverlayDropdownPopup(entries = entries, show = menuOpen, onDismiss = { menuOpen = false },
            onDismissFinished = {}, maxHeight = null, dropdownColors = DropdownDefaults.dropdownColors(),
            renderInRootScaffold = true, collapseOnSelection = true)
    }
    if (panel == "templates") com.ohmyfly.templates.TowerAssignment(tower.id) { panel = "" }
    if (panel == "result") TowerImportResultSheet(tower) { panel = "" }
    if (panel == "sources") CatalogSheet("管理来源", onClose = { panel = "" }) {
        TowerSources(tower.id, revision) { source ->
            close(onDismiss = { panel = ""; onSourceImport(source) })
        }
    }
    if (panel == "delete") CatalogSheet("删除塔台", onClose = { panel = "" }) { dismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tower.displayName, style = catalogInputStyle())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CatalogTextButton("取消", onClick = dismiss, modifier = Modifier.weight(1f))
                CatalogAction("确认删除", MirrorIcons.Trash, Modifier.weight(1f), destructive = true) {
                    close(onDismiss = { panel = ""; onRemove() })
                }
            }
        }
    }
}
