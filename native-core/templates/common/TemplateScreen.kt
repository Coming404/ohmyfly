// 使用正式主题与悬浮抽屉，方案主体、航班票根和分流各自独立操作。
package com.ohmyfly.templates

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.*
import com.ohmyfly.ui.settings.SettingsIcons
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 页面只读目录摘要。所有编辑通过抽屉确认，禁止从当前分页构建导出。
@Composable
internal fun TemplateScreen(
    listState: LazyListState, failure: String?, contentPadding: PaddingValues,
) {
    val desk = LocalTemplateDesk.current
    val data = desk.data
    val padding = contentPadding.withPageSpacing(LocalLayoutDirection.current)
    if (data == null) {
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(desk.error ?: failure ?: "正在载入模版")
                if (desk.error != null && !desk.busy) TextButton(text = "重新读取", onClick = {
                    desk.run { update("read") }
                })
            }
        }
        return
    }
    val loaded = checkNotNull(data)
    val currentClient = loaded.clients.firstOrNull { it.name == loaded.options.client }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
        LazyColumn(Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { TemplatePass(desk, loaded) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("分流 ${loaded.plan.rules.size}", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    CatalogAction("域名查询", SettingsIcons.Search) { desk.open(Panel.Query) }
                    CatalogAction("排序", SettingsIcons.Filter) { desk.open(Panel.Sort) }
                }
            }
            item { RoutingCard(desk, loaded.plan) }
            if (desk.panel == null) desk.error?.let { error -> item { Text(error, color = MiuixTheme.colorScheme.error) } }
        }
        if (desk.canUndo) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("模版已更新", Modifier.weight(1f))
            TextButton(text = "撤销", onClick = desk::undo)
        }
        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth(), cornerRadius = AppCorners.SettingsCard) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable { desk.openExport(true) },
                    verticalAlignment = Alignment.CenterVertically) {
                    currentClient?.let { ClientIcon(it, Modifier.size(28.dp)) }
                    Spacer(Modifier.width(8.dp))
                    Text(loaded.options.client, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false), overflow = TextOverflow.Ellipsis)
                    CatalogExpansionArrow(false)
                }
                Button(onClick = {
                    if (loaded.count == 0) desk.open(Panel.Sources) else desk.openExport(false)
                }, enabled = !desk.busy) {
                    Text(when {
                        loaded.count == 0 -> "选择来源"
                        loaded.options.nodesOnly -> "导出节点"
                        else -> "导出配置"
                    })
                }
            }
        }
    }
    TemplatePanels(desk)
}

// 左侧切换方案，右侧票根直达塔台选择。
@Composable
private fun TemplatePass(desk: Desk, data: Snapshot) {
    val p = data.plan
    val style = data.origin.ifBlank { "自定义模版" }
    val colors = MiuixTheme.colorScheme
    val page = LocalAppSurfaceColors.current.page
    // 数量来自当前方案的真实资源和生成分组，域名分流不会生成同名策略组。
    val resources = remember(p) { p.rules.flatMap { it.sets }.distinct().size }
    val groups = p.groups.size + p.rules.count { it.sets.isNotEmpty() } + 3
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("模版", Modifier.weight(1f), fontSize = 32.sp, fontWeight = FontWeight.Bold)
        CatalogAction("基础配置", SettingsIcons.Tune) { desk.open(Panel.Base) }
    }
    Spacer(Modifier.height(10.dp))
    Card(Modifier.fillMaxWidth(), cornerRadius = AppCorners.SettingsCard) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable { desk.open(Panel.Plans) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, Modifier.weight(1f, fill = false), fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    CatalogExpansionArrow(false)
                    Spacer(Modifier.weight(.05f))
                    if (style != p.name) Text(style, fontSize = 12.sp, color = colors.onSurfaceVariantSummary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 86.dp)
                            .background(page, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Spacer(Modifier.fillMaxWidth().height(.5.dp).background(colors.onSurface.copy(alpha = .1f)))
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    CatalogAction("规则库 $resources", SettingsIcons.File, Modifier.weight(1f, fill = false)) { desk.open(Panel.Library) }
                    CatalogAction("策略组 $groups", DriftIcons.Nodes, Modifier.weight(1f, fill = false)) { desk.open(Panel.Groups) }
                }
            }
            Column(Modifier.width(98.dp).fillMaxHeight().background(colors.primary.copy(alpha = .1f))
                .drawWithContent {
                    drawContent()
                    // 撕口贴在两块背景的接缝，不改变右侧整块点击区域。
                    drawCircle(page, 8.dp.toPx(), Offset.Zero)
                    drawCircle(page, 8.dp.toPx(), Offset(0f, size.height))
                }.clickable { desk.open(Panel.Sources) }, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                FlightPath()
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = 25.sp, fontWeight = FontWeight.Bold)) { append(data.count.toString()) }
                    append(" 航班")
                }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.primary, maxLines = 1)
                Text("${p.towers.size} 个塔台", fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
            }
        }
    }
}

// 飞机和虚线共享主题色，航线随票根宽度缩放。
@Composable
private fun FlightPath() {
    val color = MiuixTheme.colorScheme.primary
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val path = Path().apply {
                moveTo(0f, size.height * .8f)
                cubicTo(size.width * .4f, -size.height, size.width * .7f, size.height * 1.8f, size.width, size.height * .3f)
            }
            drawPath(path, color, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
        }
        Icon(DriftIcons.Flights, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
    }
}

// 出口分组不改变规则存储顺序，保存时仍使用原下标。
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutingCard(desk: Desk, plan: Plan) {
    Card(Modifier.fillMaxWidth(), cornerRadius = AppCorners.SettingsCard) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            if (plan.rules.isEmpty()) Entry("添加第一条分流", icon = SettingsIcons.Tune) { desk.open(Panel.Rule) }
            plan.rules.withIndex().groupBy { it.value.route }.forEach { (route, members) ->
                var expanded by remember(route) { mutableStateOf(true) }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically) {
                    RuleRouteIcon(
                        Rule(plan.exitName(route), route, id = route,
                            icon = when (route) { "REJECT" -> "ad"; "DIRECT" -> "private"; "auto" -> "global"; else -> "global" },
                            color = when (route) { "REJECT" -> "red"; "DIRECT" -> "green"; else -> "blue" }),
                        size = 24.dp,
                    )
                    Text(plan.exitName(route), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text(members.size.toString(), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    CatalogExpansionArrow(expanded)
                }
                if (expanded) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    members.forEach { (index, rule) ->
                        Button(onClick = { desk.open(Panel.Target, index) }, minWidth = 0.dp,
                            insideMargin = PaddingValues(horizontal = 10.dp), minHeight = 44.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RuleRouteIcon(rule, size = 22.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(rule.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            BasicComponent(title = "其余流量", endActions = { Text(plan.exitName(plan.final)) },
                onClick = { desk.open(Panel.Target, plan.rules.size) })
        }
    }
}
