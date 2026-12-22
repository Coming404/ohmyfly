// 编辑操作只作用于当前原生文档，完整配置按需取回，不进入可保存状态。
package com.ohmyfly.templates

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ohmyfly.ui.copyCatalogText
import kotlinx.serialization.json.*
import top.yukonga.miuix.kmp.basic.TextButton

// 由各原生编辑器持有文档和撤销栈，避免每次按键经过跨语言桥接。
public interface TemplateDocument {
    public fun content(): String
    public fun composing(): Boolean
    public fun find(replace: Boolean)
    public fun undo()
    public fun redo()
    public fun replaceAll(value: String)
}

// 只读预览的全文不会与模版草稿、下一次生成的配置共享。
@Composable
internal fun EditorSheet(desk: Desk, panel: Panel) {
    val base = panel == Panel.Base
    val preview = panel == Panel.Preview
    val result = desk.file
    val short = preview && result?.truncated == true
    val source = remember { if (base) desk.plan.base else desk.draft }
    var complete by remember { mutableStateOf<String?>(null) }
    val format = when {
        base -> "yaml"
        preview -> result?.file?.substringAfterLast('.').orEmpty()
        else -> "json"
    }
    Column(Modifier.fillMaxSize()) {
        // 只有从截断切换到全文时重建原生视图。其他重组不能改变选区和撤销记录。
        key(complete != null) {
            NativeEditor(complete ?: source, format, preview, Modifier.fillMaxWidth().weight(1f)) { document ->
                EditorBar(desk, document, format, preview)
                if (!preview) Apply(if (base) "保存基础配置" else "导入为新模版", !desk.busy) {
                    if (document.composing()) desk.error = "请先完成输入"
                    else if (base) desk.save(desk.plan.copy(base = document.content()))
                    else desk.run { update("import") { put("text", document.content()) }; close() }
                }
            }
        }
        if (preview) {
            if (short && complete == null) Apply(if (desk.busy) "正在读取…" else "预览全部", !desk.busy) {
                desk.run { complete = fullText() }
            }
            Apply("复制完整配置", !desk.busy) {
                desk.run {
                    copyCatalogText(complete ?: if (short) fullText() else source)
                    message = "已复制"
                }
            }
        }
    }
}

// 格式化期间若用户继续输入，保留最新文字而不是用旧快照替换。
@Composable
private fun EditorBar(desk: Desk, document: TemplateDocument, format: String, preview: Boolean) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(text = "查找", onClick = { document.find(false) })
        if (preview) return@Row
        TextButton(text = "替换", onClick = { document.find(true) })
        TextButton(text = "撤销", onClick = document::undo)
        TextButton(text = "重做", onClick = document::redo)
        TextButton(text = "格式化", onClick = {
            desk.run {
                check(!document.composing()) { "请先完成输入" }
                val source = document.content()
                val value = if (format == "yaml") {
                    call("formatBase") { put("text", source) }.getValue("text").jsonPrimitive.content
                } else {
                    val json = Json { prettyPrint = true }
                    val parsed = json.parseToJsonElement(source)
                    json.encodeToString(JsonElement.serializer(), parsed)
                }
                check(!document.composing() && document.content() == source) { "内容已改变，请重新格式化" }
                if (source != value) document.replaceAll(value)
            }
        })
    }
}
