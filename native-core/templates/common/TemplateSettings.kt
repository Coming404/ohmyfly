// 设置页直接展示模版选项。下拉菜单与应用分组共享原有设置组件。
package com.ohmyfly.templates

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohmyfly.catalog.appCatalog
import com.ohmyfly.catalog.catalogJson
import com.ohmyfly.ui.copyCatalogText
import com.ohmyfly.ui.settings.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Clock

private val portModes = listOf("auto" to "自动", "custom" to "自定义")
private val timeouts = (1..3).map { it.toString() to "$it 分钟" }
private val portRange = 1..65535

// 只读信息不展示虚假的下拉箭头；有令牌时允许复制。
@Composable
private fun Info(title: String, icon: ImageVector, value: String, action: (() -> Unit)? = null) {
    BasicComponent(
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        startAction = { SettingsLeadingIcon(icon) }, onClick = action,
        endActions = { Text(value, fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary) },
    ) { SettingsName(title) }
}

// 只有有效数值能提交，删除输入不能隐式切换回自动。
@Composable
private fun PortInput(initial: Int, save: (Int) -> Unit) {
    var text by remember(initial) { mutableStateOf(if (initial == 0) "" else initial.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in portRange && text.all { c -> c in '0'..'9' } }
    val colors = MiuixTheme.colorScheme
    BasicComponent(
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        startAction = { SettingsLeadingIcon(SettingsIcons.Tune) },
        endActions = {
            BasicTextField(text, { text = it }, Modifier.width(86.dp), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (value != null) save(value) }),
                textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp, textAlign = TextAlign.End),
                cursorBrush = SolidColor(colors.primary))
            if (value != null && initial != value) TextButton(text = "保存", onClick = { save(value) })
        },
    ) { SettingsName("自定义端口") }
    if (value == null) Text("请输入 1 至 65535 的整数", color = colors.error,
        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp), fontSize = 13.sp)
}

// 端口和超时由原生模块统一持久化，设置面板只拥有当前输入草稿。
@Composable
internal fun TemplateSettings() {
    val catalog by appCatalog.state.collectAsState()
    val desk = rememberDesk(catalog.ready, catalog.summary.revision)
    val data = desk.data
    SettingsCard {
        if (data == null) {
            Text(desk.error ?: "正在读取模版设置", Modifier.padding(16.dp))
            return@SettingsCard
        }
        val options = data.options
        val session = data.session
        var custom by remember(options.port) { mutableStateOf(options.port != 0) }
        fun apply(next: Options) {
            desk.run { update("options") { put("options", catalogJson.encodeToJsonElement(next)) } }
        }
        Info("本机 IP", SettingsIcons.Hint, session.ip)
        ChoiceSetting("端口", if (custom) "custom" else "auto", portModes, SettingsIcons.Tune) { key ->
            if (key == "custom") custom = true
            else if (options.port == 0) custom = false else apply(options.copy(port = 0))
        }
        if (custom) PortInput(options.port) { apply(options.copy(port = it)) }
        if (!custom && session.port != 0) Info("当前端口", SettingsIcons.Hint, session.port.toString())
        if (session.token.isBlank()) Info("路由令牌", SettingsIcons.Lock, "随机生成")
        else {
            Info("路由令牌", SettingsIcons.Lock, "复制令牌") { copyCatalogText(session.token) }
            LaunchedEffect(session.expires) {
                delay((session.expires - Clock.System.now().toEpochMilliseconds()).coerceAtLeast(0) + 100)
                desk.run { update("read") }
            }
        }
        ChoiceSetting("超时", options.minutes.toString(), timeouts, SettingsIcons.Timer) {
            apply(options.copy(minutes = it.toInt()))
        }
        desk.error?.let { Text(it, color = MiuixTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
    }
}
