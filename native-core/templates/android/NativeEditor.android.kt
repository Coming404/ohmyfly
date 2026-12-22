// 安卓使用独立生产源的编辑器，按配置格式选择内置或分区语法着色。
package com.ohmyfly.templates

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.scripta.editor.*
import top.yukonga.scripta.editor.text.TextPosition
import top.yukonga.scripta.editor.highlight.*

// 分区配置与规则列表使用相同的逐行语法，避免把注释和字符串中的分隔符误判为键。
private object ProfileSyntax : SyntaxHighlighter {
    private val tokens = Regex("""^\s*\[[^]]+]|^\s*[;#].*|"(?:\\.|[^"\\])*"|[^,=\s]+(?=\s*=)|\b\d+\b|[=,]|^[A-Za-z][A-Za-z0-9_-]*""")
    override val lineCommentPrefix = "#"

    override fun highlightLine(text: String, entryState: LineState?): LineHighlight {
        val spans = tokens.findAll(text).map { match ->
            val item = match.value.trimStart()
            val type = when (item.first()) {
                '[' -> TokenType.Heading
                ';', '#' -> TokenType.Comment
                '"' -> TokenType.String
                '=', ',' -> TokenType.Punctuation
                in '0'..'9' -> TokenType.Number
                else -> TokenType.Key
            }
            HighlightSpan(match.range.first, match.range.last + 1, type)
        }.toList()
        return LineHighlight(spans, null)
    }
}

// JSON 使用 JavaScript 的字符串、数字、标点和关键字高亮，并不交给 JS 执行。
@Composable
internal actual fun NativeEditor(
    initial: String, format: String, readOnly: Boolean, modifier: Modifier, controls: @Composable (TemplateDocument) -> Unit,
) {
    val controller = rememberCodeEditorController(initial)
    val language = when (format.lowercase()) {
        "yaml", "yml" -> EditorLanguage.Yaml
        "js", "json", "jsonc" -> EditorLanguage.JavaScript
        else -> EditorLanguage.PlainText
    }
    CodeEditor(
        controller = controller, modifier = modifier, readOnly = readOnly, language = language,
        colors = if (MiuixTheme.colorScheme.onSurface.luminance() > .5f) EditorColors.Default else EditorColors.Light,
        highlighter = if (language == EditorLanguage.PlainText) ProfileSyntax else null,
    )
    controls(remember(controller) { ScriptaDocument(controller) })
}

// 原生查找条、撤销栈与 IME 同步使用同一个控制器。
private class ScriptaDocument(private val editor: CodeEditorController) : TemplateDocument {
    override fun content(): String = editor.getText()
    override fun composing(): Boolean = editor.isComposing
    override fun find(replace: Boolean) = if (replace) editor.openReplace() else editor.openFind()
    override fun undo() { if (editor.canUndo) editor.undo() }
    override fun redo() { if (editor.canRedo) editor.redo() }

    // 控制器把超出文档的终点钳制到文件末尾；整篇替换只产生一条撤销记录。
    override fun replaceAll(value: String) {
        val caret = editor.caret
        editor.replaceRange(TextPosition(0, 0), TextPosition(Int.MAX_VALUE, Int.MAX_VALUE), value)
        editor.jumpTo(caret)
    }
}
