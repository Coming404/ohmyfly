package com.ohmyfly.ui

import android.content.Context

internal lateinit var catalogClipboardContext: Context
private var catalogFileSharing: (suspend (String, String) -> Unit)? = null

// Activity 持有系统分享入口，销毁时解除引用。
public fun initializeCatalogFileSharing(handler: (suspend (String, String) -> Unit)?) { catalogFileSharing = handler }

// 在生成时读取系统日期，避免分享或再次启动链接跨日后变名。
internal actual fun exportDay(): String = java.time.LocalDate.now()
    .format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)

internal actual suspend fun shareCatalogFile(text: String, fileName: String) {
    checkNotNull(catalogFileSharing) { "文件分享入口尚未就绪" }(text, fileName)
}

internal actual fun copyCatalogText(text: String) {
    catalogClipboardContext.getSystemService(android.content.ClipboardManager::class.java)
        .setPrimaryClip(android.content.ClipData.newPlainText("Mihomo YAML", text))
}

internal actual fun readCatalogText(): String? =
    catalogClipboardContext.getSystemService(android.content.ClipboardManager::class.java)
        .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(catalogClipboardContext)?.toString()
