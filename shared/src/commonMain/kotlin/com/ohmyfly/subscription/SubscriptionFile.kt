package com.ohmyfly.subscription

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)
@kotlin.native.HiddenFromObjC
public data class SubscriptionFile(val name: String, val content: String)

// 队列只持有本次选择的引用；正文在取得来源任务名额后才读取。
@OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)
@kotlin.native.HiddenFromObjC
public class SubscriptionFileSelection(public val name: String, public val read: suspend (Int) -> SubscriptionFile)

// 双端文件选择器均由 Kotlin 实现，Swift 只持有页面控制器。
@OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)
@kotlin.native.HiddenFromObjC
public interface SubscriptionFilePicker {
    public suspend fun pick(maxFiles: Int, template: Boolean = false): List<SubscriptionFileSelection>

    // 模版 JSON 独立于原有订阅允许的文件类型。
    public suspend fun pickTemplate(): SubscriptionFileSelection? = pick(1, template = true).singleOrNull()
}

// 文件格式只在平台选择结果进入应用时校验，文件内容仍在后台按既有上限读取。
@OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)
@kotlin.native.HiddenFromObjC
public object SubscriptionFileTypes {
    public val extensions: List<String> = listOf("yaml", "yml", "txt", "conf", "ini", "json")
    public val description: String = extensions.joinToString("、") { ".$it" }

    public fun requireSupported(name: String) {
        require(name.substringAfterLast('.', "").lowercase() in extensions) { "仅支持 $description 文件" }
    }
}

internal fun subscriptionAddresses(text: String, limit: Int): List<String> {
    val addresses = text.lineSequence().map(String::trim).filter(String::isNotEmpty).distinct().toList()
    require(addresses.isNotEmpty() && addresses.size <= limit) { "每批需为 1–$limit 个地址" }
    addresses.forEachIndexed { index, address ->
        require(address.length <= 8192 && validateSubscriptionUrl(address) == null) { "第 ${index + 1} 行订阅地址无效" }
    }
    return addresses
}

internal data class SubscriptionBody(val name: String, val content: String, val kind: String)

@OptIn(ExperimentalUuidApi::class)
internal fun newBodyAddress(kind: String): String = "local:$kind:${Uuid.random()}"

internal fun validateSubscriptionBody(content: String, maxMiB: Int) {
    require(content.isNotBlank()) { "文件或正文为空" }
    require(content.length <= maxMiB * 1024 * 1024 && content.encodeToByteArray().size <= maxMiB * 1024 * 1024) {
        "文件或正文超过 $maxMiB MiB 上限"
    }
}
