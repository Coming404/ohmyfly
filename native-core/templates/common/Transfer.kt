// 设置与模版导出复用同一个本机交接会话；运行时令牌不保存到配置。
package com.ohmyfly.templates

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalUriHandler
import com.ohmyfly.catalog.catalogJson
import kotlinx.serialization.json.*
import com.ohmyfly.ui.*
import com.ohmyfly.ui.settings.ChoiceSetting
import com.ohmyfly.ui.settings.SettingsIcons
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.*
import kotlin.time.Clock

// 暂停和恢复后以系统时间判断会话是否仍有效，过期不再提供复制入口。
@Composable
private fun SessionStatus(desk: Desk) {
    val session = desk.snapshot.session
    if (session.token.isBlank()) {
        BasicComponent(title = "路由令牌", summary = "启动交接时随机生成")
        return
    }
    var expires by remember(session) { mutableStateOf(session.expires - Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(session) {
        while (expires > 0) {
            delay(minOf(expires, 1000L))
            expires = session.expires - Clock.System.now().toEpochMilliseconds()
        }
        desk.run { update("read") }
    }
    if (expires > 0) {
        BasicComponent(title = "正在监听", summary = "${session.ip}:${session.port}，剩余 ${(expires + 999) / 1000} 秒")
        Entry("路由令牌", session.token) { copyCatalogText(session.token); desk.message = "令牌已复制" }
        Apply("复制本机配置地址") { copyCatalogText(session.url); desk.message = "地址已复制" }
        Entry("停止分享") { desk.run { update("stop") } }
    }
}

// 生成只使用已保存快照，草稿改变后立即隐藏旧结果。
@Composable
internal fun Export(desk: Desk) {
    val data = desk.snapshot
    val target = desk.target ?: data.options
    val client = data.clients.first { it.name == target.client }
    val uri = LocalUriHandler.current
    fun choose(options: Options) {
        if (desk.target?.client != options.client || options.nodesOnly) desk.remote = emptyList()
        desk.target = options
        desk.file = null
        desk.error = null
    }
    Entry("客户端", target.client, art = { ClientIcon(client) }) { desk.choosingClient = !desk.choosingClient }
    if (desk.choosingClient) data.clients.forEach { item ->
        Entry(item.name, item.format.uppercase(), art = { ClientIcon(item) }, chosen = item.name == target.client) {
            val modes = target.modes + (target.client to target.nodesOnly)
            choose(target.copy(client = item.name, modes = modes, nodesOnly = item.linksOnly || (item.nodes && modes[item.name] == true)))
            desk.choosingClient = false
        }
    }
    if (client.linksOnly) BasicComponent(title = "仅节点")
    else if (client.nodes) Row(Modifier.fillMaxWidth()) {
        listOf(false, true).forEach { nodes ->
            Button(onClick = { choose(target.copy(nodesOnly = nodes, modes = target.modes + (target.client to nodes))) },
                modifier = Modifier.weight(1f), enabled = nodes != target.nodesOnly) {
                Text(if (nodes) "仅节点" else "完整配置")
            }
        }
    } else BasicComponent(title = "完整配置")
    Entry("协议筛选", if (target.excluded.isEmpty()) "全部" else "已排除 ${target.excluded.size} 种") { desk.open(Panel.Protocols) }
    if (client.endpointOption) {
        ChoiceSetting("MASQUE 端点", target.endpoint.toString(),
            listOf("false" to "关闭", "true" to "兼容版本"), SettingsIcons.Tune) {
            choose(target.copy(endpoint = it.toBoolean()))
        }
    }
    if (client.providers && !target.nodesOnly && target.excluded.isEmpty()) RemoteProviders(desk)
    BasicComponent(title = data.plan.name, summary = "${data.count} 个候选航班")
    Apply(if (desk.busy) "处理中…" else if (target.nodesOnly) "生成节点订阅" else "生成完整配置", !desk.busy) {
        desk.generate(target)
    }
    desk.file?.takeIf { target == data.options }?.let { file ->
        ExportSummary(file, desk)
        if (file.blocked.isNotBlank()) { Text(file.blocked); return@let }
        Entry("配置预览", if (file.truncated) "默认预览前 16 KiB" else null, SettingsIcons.File) {
            desk.draft = file.preview
            desk.open(Panel.Preview)
        }
        Entry("分享文件", icon = SettingsIcons.Upload) { desk.run { shareCatalogFile(fullText(), file.file) } }
        Entry("复制完整文件内容", icon = SettingsIcons.Copy) { desk.run { copyCatalogText(fullText()); message = "已复制" } }
        val direct = if (target.nodesOnly) client.subscription else client.install
        if (direct.isNotEmpty()) Apply("导入 ${client.name}", !desk.busy) { desk.connect(uri::openUri) }
        Entry("生成本机链接") { desk.connect(null) }
        SessionStatus(desk)
    }
}

// 按目录实际出现的协议筛选，不因更换客户端改写模版。
@Composable
internal fun Protocols(desk: Desk) {
    val options = desk.target ?: desk.snapshot.options
    var kinds by remember { mutableStateOf(emptyList<String>()) }
    var excluded by remember { mutableStateOf(options.excluded.toSet()) }
    LaunchedEffect(Unit) {
        desk.run { kinds = catalogJson.decodeFromJsonElement<List<String>>(call("protocols").getValue("items")) }
    }
    (kinds + options.excluded).distinct().forEach { kind ->
        Entry(kind.uppercase(), if (kind in excluded) "不参与导出" else null, chosen = kind !in excluded) {
            excluded = if (kind in excluded) excluded - kind else excluded + kind
        }
    }
    Apply("应用筛选", !desk.busy) {
        desk.target = options.copy(excluded = excluded.toList())
        if (excluded.isNotEmpty()) desk.remote = emptyList()
        desk.file = null
        desk.close()
    }
}

@Composable
internal fun Skipped(desk: Desk) {
    val output = desk.file ?: return
    LazyColumn(Modifier.fillMaxSize()) {
        if (output.skipped > output.reasons.size) item { Text("显示前 ${output.reasons.size} 个航班") }
        items(output.reasons, key = { it.id }) { item ->
            BasicComponent(title = item.name, summary = listOf(item.kind.uppercase(), item.reason).filter { it.isNotEmpty() }.joinToString(" / "))
        }
    }
}

// 仅附加用户本次填写的远程订阅；移除最后一项即可关闭，绝不自动使用现有塔台地址。
@Composable
private fun RemoteProviders(desk: Desk) {
    fun replace(addresses: List<String>) {
        desk.remote = addresses
        desk.file = null
    }
    val addresses = desk.remote
    if (addresses.isEmpty()) {
        Entry("附加远程代理集合", "仅本次导出", SettingsIcons.Download) { replace(listOf("")) }
        return
    }
    SmallTitle("远程集合地址将写入配置，由客户端更新")
    addresses.forEachIndexed { index, address ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Field("HTTPS 订阅 ${index + 1}", address) { value ->
                    replace(addresses.toMutableList().apply { this[index] = value })
                }
            }
            TextButton(text = "移除", onClick = { replace(addresses.filterIndexed { i, _ -> i != index }) })
        }
    }
    if (addresses.none { it.isBlank() }) Entry("添加另一个集合") { replace(addresses + "") }
}
