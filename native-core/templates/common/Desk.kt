// 模版模块只经目录桥接访问本机状态，抽屉编辑的数据直到确认才写入。
package com.ohmyfly.templates

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.ohmyfly.catalog.catalogCall
import com.ohmyfly.catalog.catalogJson
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
internal data class Rule(
    val name: String, val route: String, val sets: List<String> = emptyList(),
    val domain: String = "", val exact: Boolean = false, val id: String = "",
    val icon: String = "file", val color: String = "slate",
)

@Serializable
internal data class Feed(
    val id: String = "", val name: String = "", val url: String = "",
    val srs: String = "", val hours: Int = 0, val updated: Long = 0,
    val format: String = "mrs", val behavior: String = "domain", val count: Int = 0,
)

@Serializable
internal data class Policy(
    val id: String, val name: String, val kind: String,
    val members: List<Long> = emptyList(), val children: List<String> = emptyList(),
    val pattern: String = "", val exclude: String = "",
)

@Serializable
internal data class Omission(val id: Long, val name: String, val kind: String, val reason: String)

@Serializable
internal data class Plan(
    val id: String, val name: String, val template: String, val base: String,
    val rules: List<Rule>, val towers: List<Long>, val final: String, val version: Int = 1,
    val groups: List<Policy> = emptyList(),
)

@Serializable
internal data class Options(
    val port: Int, val minutes: Int, val client: String, val nodesOnly: Boolean,
    val endpoint: Boolean = false, val excluded: List<String> = emptyList(), val modes: Map<String, Boolean> = emptyMap(),
)

@Serializable
internal data class Session(
    val ip: String, val port: Int, val token: String, val url: String, val expires: Long,
    val importURL: String,
)

@Serializable
internal data class Client(
    val family: String, val linksOnly: Boolean = false,
    val providers: Boolean = false, val endpointOption: Boolean = false,
    val icon: String = "ClientClashOfficial",
    val name: String, val format: String, val nodes: Boolean, val install: String, val subscription: String,
)

@Serializable
internal data class Snapshot(
    val origin: String, val removed: Map<String, String>, val clients: List<Client>,
    val revision: Long, val plan: Plan, val plans: Map<String, String>,
    val count: Int, val options: Options, val session: Session,
    val feeds: List<Feed> = emptyList(), val kinds: List<String>,
)

@Serializable
internal data class ResultFile(
    val file: String, val count: Int, val skipped: Int, val preview: String,
    val reasons: List<Omission>, val blocked: String, val truncated: Boolean, val structured: Int = 0,
)

@Serializable
internal data class Choice(val id: Long, val name: String)

internal enum class Panel(val title: String) {
    Search("搜索分流"), Plans("模版管理"), Sources("航班来源"), Base("基础配置"), Import("导入模版"),
    Library("规则库"), Groups("策略组"), Sort("匹配顺序"), Rule("编辑分流"),
    Target("选择出口"), Query("域名查询"), Export("导出配置"),
    Group("编辑策略组"), Feed("远程规则集"), Protocols("协议筛选"), Skipped("未输出的航班"),
    Preview("配置预览"), Restore("还原模版"), Remove("删除模版"),
}

// 根据目标方言自动着色；不以高亮代替正式校验。
@Composable
internal expect fun NativeEditor(
    initial: String, format: String, readOnly: Boolean, modifier: Modifier, controls: @Composable (TemplateDocument) -> Unit,
)

internal val exits = mapOf("auto" to "自动选择", "manual" to "手动选择", "DIRECT" to "直连", "REJECT" to "拦截")
internal fun Plan.exitName(route: String): String =
    exits[route] ?: groups.firstOrNull { it.id == route }?.name ?: "航班 #$route"

internal fun Plan.choices(): Map<String, String> = exits + groups.associate { it.id to it.name }

// 每个工作台独占草稿，原生版本号拒绝覆盖另一面板刚保存的改动。
@Stable
internal class Desk(private val scope: CoroutineScope) {
    var data by mutableStateOf<Snapshot?>(null)
    var panel by mutableStateOf<Panel?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var selected by mutableIntStateOf(-1)
    private var parent: Panel? = null
    var file by mutableStateOf<ResultFile?>(null)
    var target by mutableStateOf<Options?>(null)
    var draft by mutableStateOf("")
    var message by mutableStateOf("")
    var remote by mutableStateOf(emptyList<String>())
    var choosingClient by mutableStateOf(false)
    private var previous by mutableStateOf<Plan?>(null)
    private var undoRevision = -1L
    val canUndo get() = previous?.id == plan.id && undoRevision == snapshot.revision
    val snapshot get() = requireNotNull(data)
    val plan get() = snapshot.plan

    // 桥接调用必须离开主线程。错误只在对应面板展示。
    fun run(block: suspend Desk.() -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "无法操作本地模版"
            } finally {
                busy = false
            }
        }
    }

    suspend fun call(op: String, values: JsonObjectBuilder.() -> Unit = {}): JsonObject {
        val request = buildJsonObject {
            put("op", op)
            put("revision", data?.revision ?: 0L)
            values()
        }
        return withContext(Dispatchers.IO) { catalogCall("template") { put("payload", request.toString()) } }
    }

    suspend fun update(op: String, values: JsonObjectBuilder.() -> Unit = {}) {
        val result = catalogJson.decodeFromJsonElement<Snapshot>(call(op, values))
        if (data?.revision != result.revision) {
            file = null
            previous = null
        }
        data = result
        if (op != "read") {
            publishedChange++
            seenChange = publishedChange + TemplateBackground.changes.value
        }
    }

    // 只广播变更序号，避免令牌或草稿在页面之间传递。
    var seenChange = -1L

    fun open(next: Panel?, index: Int = -1) {
        error = null
        message = ""
        parent = when {
            next == Panel.Rule && panel == Panel.Library -> Panel.Library
            next == Panel.Target && panel in listOf(Panel.Groups, Panel.Search) -> panel
            else -> null
        }
        selected = index
        if (next != Panel.Preview && next != Panel.Import) draft = ""
        panel = next
    }

    // 返回时不将未确认的输入写入快照。
    fun close() {
        val next = when (panel) {
            Panel.Preview, Panel.Skipped, Panel.Protocols -> Panel.Export
            Panel.Rule, Panel.Target -> parent
            Panel.Remove, Panel.Restore, Panel.Import -> Panel.Plans
            Panel.Group -> Panel.Groups
            Panel.Feed -> Panel.Library
            else -> null
        }
        if (next == null) {
            target = null
            remote = emptyList()
        }
        this.open(next)
    }

    // 撤销只针对最近一次分流、来源或策略编辑，切换模版和外部写入都会使它失效。
    fun save(next: Plan) = run {
        val old = plan
        update("save") { put("plan", catalogJson.encodeToJsonElement(next)) }
        if (next.rules != old.rules || next.final != old.final || next.towers != old.towers || next.groups != old.groups) {
            previous = old
            undoRevision = snapshot.revision
        }
        close()
    }

    fun undo() = run {
        val old = previous ?: return@run
        check(canUndo) { "模版已更新，不能撤销" }
        update("save") { put("plan", catalogJson.encodeToJsonElement(old)) }
    }

    // 从底栏直接选择客户端，与导出按钮共用同一份草稿。
    fun openExport(choose: Boolean) {
        target = snapshot.options
        choosingClient = choose
        file = null
        this.open(Panel.Export)
    }

    // 操作期间禁用再次触发，地址只在用户点击后传给系统。
    fun connect(launch: ((String) -> Unit)?) = run {
        update("start")
        if (launch != null) {
            try {
                launch(snapshot.session.importURL)
            } catch (_: Exception) {
                error = "无法打开客户端，请确认已安装或复制本机链接"
            }
        }
    }

    fun generate(options: Options) = run {
        file = null
        if (options != snapshot.options) update("options") { put("options", catalogJson.encodeToJsonElement(options)) }
        else if (snapshot.session.token.isNotBlank()) update("stop")
        val providers = remote.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        file = catalogJson.decodeFromJsonElement<ResultFile>(call("generate") {
            put("day", com.ohmyfly.ui.exportDay())
            put("providers", catalogJson.encodeToJsonElement(providers))
        })
    }

    // 文件大于桥接限制时按 UTF-8 边界接续读取。
    suspend fun fullText(): String = withContext(Dispatchers.Default) {
        val out = StringBuilder()
        var offset = 0
        while (true) {
            val part = call("part") { put("anchor", offset) }
            out.append(part.getValue("text").jsonPrimitive.content)
            if (part.getValue("done").jsonPrimitive.boolean) break
            offset = part.getValue("next").jsonPrimitive.int
        }
        out.toString()
    }
}

// 懒加载的相邻页复用时仍要同步。开启的抽屉保留原快照，提交时由版本校验拦截冲突。
private var publishedChange by mutableLongStateOf(0L)

@Composable
internal fun rememberDesk(ready: Boolean, revision: Long): Desk {
    val scope = rememberCoroutineScope()
    val desk = remember { Desk(scope) }
    var lastCatalogRevision by remember { mutableLongStateOf(-1L) }
    val background by TemplateBackground.changes.collectAsState()
    val change = publishedChange + background
    LaunchedEffect(ready, revision, change, desk.panel, desk.busy) {
        if (ready && !desk.busy && desk.panel == null &&
            (desk.seenChange != change || revision != lastCatalogRevision)) {
            desk.seenChange = change
            lastCatalogRevision = revision
            desk.run { update("read") }
        }
    }
    return desk
}
