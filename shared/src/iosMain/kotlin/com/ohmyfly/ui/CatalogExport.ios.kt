// iOS 文件导出使用临时文件与系统分享页，完成后删除导出副本。
package com.ohmyfly.ui

import platform.Foundation.*
import platform.UIKit.*
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal actual fun copyCatalogText(text: String) { UIPasteboard.generalPasteboard.string = text }
internal actual fun readCatalogText(): String? = UIPasteboard.generalPasteboard.string

// 以设备本地时区和公历生成稳定的八位日期，不受用户系统历法影响。
@OptIn(ExperimentalForeignApi::class)
internal actual fun exportDay(): String = NSDateFormatter().apply {
    locale = NSLocale(localeIdentifier = "en_US_POSIX")
    timeZone = NSTimeZone.localTimeZone
    dateFormat = "yyyyMMdd"
}.stringFromDate(NSDate())

// 外层目录隔离并发分享；同一份配置与在线地址保持相同的文件名。
@OptIn(ExperimentalForeignApi::class)
internal actual suspend fun shareCatalogFile(text: String, fileName: String) {
    val directory = NSTemporaryDirectory() + NSUUID().UUIDString
    val url = withContext(Dispatchers.Default) {
        check(NSFileManager.defaultManager.createDirectoryAtPath(directory, true, null, null)) { "无法建立分享目录" }
        val path = "$directory/$fileName"
        val bytes = text.encodeToByteArray()
        bytes.usePinned {
            check(NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong())
                .writeToFile(path, atomically = true)) { "无法写入配置文件" }
        }
        NSURL.fileURLWithPath(path)
    }
    val scene = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
    var controller = (scene?.windows?.filterIsInstance<UIWindow>()?.firstOrNull { it.isKeyWindow() })?.rootViewController
        ?: error("系统分享入口尚未就绪")
    while (controller.presentedViewController != null) controller = controller.presentedViewController!!
    val activity = UIActivityViewController(listOf(url), null)
    activity.popoverPresentationController?.apply {
        sourceView = controller.view
        sourceRect = controller.view.bounds
    }
    activity.completionWithItemsHandler = { _, _, _, _ ->
        NSFileManager.defaultManager.removeItemAtPath(directory, null)
    }
    controller.presentViewController(activity, true, null)
}
