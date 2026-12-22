// 所有模板和分流操作都在同一个悬浮抽屉中完成。离开抽屉即丢弃当前草稿。
package com.ohmyfly.templates

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ohmyfly.subscription.LocalSubscriptionFilePicker
import com.ohmyfly.ui.*
import com.ohmyfly.ui.settings.SettingsIcons
import kotlinx.serialization.json.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 页面切换不另起导航层，主抽屉负责键盘、手柄和关闭。
@Composable
internal fun TemplatePanels(desk: Desk) {
    val panel = desk.panel ?: return
    if (desk.data == null) return
    val heights = when (panel) {
        Panel.Preview, Panel.Base, Panel.Import -> .84f.. .96f
        Panel.Restore, Panel.Remove, Panel.Query -> .42f.. .82f
        Panel.Sources, Panel.Group, Panel.Library, Panel.Sort, Panel.Target -> .72f.. .94f
        else -> .66f.. .94f
    }
    var presentation by remember { mutableIntStateOf(0) }
    // 手势关闭后 motion.closing 为真。返回父面板时不能复用这份已经关闭的实例。
    key(presentation) {
        CatalogSheet(panel.title, onClose = { desk.close(); presentation++ }, busy = desk.busy, heights = heights) {
            // 键盘边距由宿主的可用视口处理，避免正文与输入法之间双倍留白。
            Column(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
                desk.error?.let { Text(it, color = MiuixTheme.colorScheme.error) }
                if (desk.message.isNotBlank()) Text(desk.message, color = MiuixTheme.colorScheme.primary)
                key(panel, desk.selected) {
                    when (panel) {
                        Panel.Base, Panel.Import, Panel.Preview -> EditorSheet(desk, panel)
                        Panel.Group -> GroupForm(desk)
                        Panel.Search -> SearchRules(desk)
                        Panel.Sort -> Sort(desk)
                        Panel.Skipped -> Skipped(desk)
                        Panel.Sources, Panel.Target -> PickSheet(desk, panel)
                        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            when (panel) {
                                Panel.Plans -> Plans(desk)
                                Panel.Restore, Panel.Remove -> Confirm(desk, panel)
                                Panel.Library -> Library(desk)
                                Panel.Groups -> Groups(desk)
                                Panel.Rule -> RuleForm(desk)
                                Panel.Query -> Query(desk)
                                Panel.Feed -> FeedForm(desk)
                                Panel.Protocols -> Protocols(desk)
                                Panel.Export -> Export(desk)
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

// 复制使用新 ID，导入的模版绝不替换同名本地数据。
@Composable
private fun Plans(desk: Desk) {
    val p = desk.plan
    var name by remember { mutableStateOf("") }
    val picker = LocalSubscriptionFilePicker.current
    SmallTitle("我的模版")
    desk.snapshot.plans.forEach { (id, title) ->
        Entry(title, chosen = p.id == id) {
            desk.run { update("select") { put("id", id) }; close() }
        }
    }
    SmallTitle("管理当前模版")
    Field("模版名称", name) { name = it }
    Apply("复制为新模版", name.isNotBlank()) { desk.run { update("copy") { put("text", name) }; close() } }
    Entry("重命名当前模版") { if (name.isNotBlank()) desk.save(p.copy(name = name.trim())) else desk.error = "请先填写名称" }
    SmallTitle("导入与备份")
    Entry("导入本地模版", icon = SettingsIcons.Download) {
        desk.run {
            val choice = picker.pickTemplate() ?: return@run
            draft = choice.read(384 * 1024).content
            desk.open(Panel.Import)
        }
    }
    Entry("粘贴模版", icon = SettingsIcons.Copy) {
        desk.draft = readCatalogText().orEmpty()
        desk.open(Panel.Import)
    }
    Entry("导出模版 JSON", "包含引用的自定义规则和地址") {
        desk.run {
            val saved = call("backup") { put("day", exportDay()) }
            shareCatalogFile(saved.getValue("text").jsonPrimitive.content, saved.getValue("file").jsonPrimitive.content)
        }
    }
    Entry("复制模版 JSON", icon = SettingsIcons.Copy) {
        desk.run {
            copyCatalogText(call("backup").getValue("text").jsonPrimitive.content)
            message = "已复制模版"
        }
    }
    if (desk.snapshot.origin.isNotEmpty()) Entry("还原内置配置") { desk.open(Panel.Restore) }
    if (desk.snapshot.plans.size > 1) Entry("删除当前模版", destructive = true) { desk.open(Panel.Remove) }
    desk.snapshot.removed.forEach { (id, title) ->
        Entry("重新添加$title") { desk.run { update("undelete") { put("id", id) }; close() } }
    }
}

@Composable
private fun Confirm(desk: Desk, panel: Panel) {
    val remove = panel == Panel.Remove
    Text(if (remove) "删除后无法找回此模版。" else "保留已选塔台，恢复原始分流和基础配置。")
    Apply(if (remove) "确认删除" else "确认还原", destructive = remove) {
        desk.run { update(if (remove) "delete" else "reset"); close() }
    }
}
