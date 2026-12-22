// 启动时由应用目标注入原生视图工厂，Kotlin 只保留嵌入和内容回调。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.ohmyfly.templates

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import platform.UIKit.UIView

// Swift 只暴露文档命令与承载视图，Kotlin 不依赖 UIKit 内部层级。
public interface TemplateIOSDocument : TemplateDocument {
    public val host: UIView
}

public interface TemplateEditorFactory {
    public fun create(text: String, readOnly: Boolean): TemplateIOSDocument
}

public object TemplateEditors {
    public lateinit var factory: TemplateEditorFactory
}

@Composable
internal actual fun NativeEditor(
    initial: String, format: String, readOnly: Boolean, modifier: Modifier, controls: @Composable (TemplateDocument) -> Unit,
) {
    val document = remember { TemplateEditors.factory.create(initial, readOnly) }
    UIKitView(factory = { document.host }, modifier = modifier)
    controls(document)
}
