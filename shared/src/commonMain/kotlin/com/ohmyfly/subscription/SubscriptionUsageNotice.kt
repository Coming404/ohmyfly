// 从选定订阅正文的状态行及节点公告补齐缺失用量，响应头始终优先。
package com.ohmyfly.subscription

import com.ohmyfly.logging.logger
import com.ohmyfly.nativecore.NativeSubscription

private val amountPattern = Regex("^\\s*[:：=]?\\s*([0-9]+(?:\\.[0-9]+)?)\\s*([KMGTPE]?I?B|[KMGT])\\b", RegexOption.IGNORE_CASE)
private val expiryPattern = Regex("(?:套餐到期|到期时间|过期时间|有效期至|expires?|expiration)\\s*[:：=]?\\s*(\\d{4})[-/.年](\\d{1,2})[-/.月](\\d{1,2})日?(?:[ T]+(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?", RegexOption.IGNORE_CASE)
private val amountMarkers = mapOf(
    "remaining" to listOf("剩余流量余额", "剩余流量", "remaining traffic", "traffic remaining", "remaining data", "data remaining"),
    "used" to listOf("已用流量", "已使用流量", "used traffic", "traffic used"),
    "total" to listOf("总流量", "总共流量", "total traffic", "traffic total", "TOT:"),
    "upload" to listOf("↑:"), "download" to listOf("↓:"),
)
private val byteUnits = mapOf("B" to 1.0, "K" to 1024.0, "M" to 1048576.0, "G" to 1073741824.0,
    "T" to 1099511627776.0, "P" to 1125899906842624.0, "E" to 1152921504606846976.0)

// 只处理主订阅自身的元信息，不从其他 UA 正文或 provider 借用额度。
internal fun resolveSubscriptionUsage(header: SubscriptionUsage?, parsed: NativeSubscription, body: String?, operation: String): SubscriptionUsage? {
    var upload: Long? = null
    var download: Long? = null
    var total: Long? = null
    var used: Long? = null
    var remaining: Long? = null
    var expire: Long? = null
    val status = body.orEmpty().lineSequence().filter { it.trimStart().startsWith("STATUS=", true) }.take(8)
    val notices = status + parsed.nodes.asSequence().map { it.name }
    for (notice in notices) {
        upload = upload ?: noticeAmount(notice, "upload")
        download = download ?: noticeAmount(notice, "download")
        total = total ?: noticeAmount(notice, "total")
        used = used ?: noticeAmount(notice, "used")
        remaining = remaining ?: noticeAmount(notice, "remaining")
        if (expire == null) expiryPattern.find(notice)?.let { match ->
            val parts = match.groupValues.drop(1).map { it.toIntOrNull() ?: 0 }
            expire = subscriptionNoticeExpiry(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
        }
    }
    val result = SubscriptionUsage(header?.upload ?: upload, header?.download ?: download, header?.total ?: total,
        header?.expireEpochSeconds ?: expire, header?.remaining ?: remaining, header?.used ?: used)
    val empty = result == SubscriptionUsage()
    logger.debug {
        "[订阅 $operation] 流量与到期信息：响应头${if (header == null) "未提供" else "已提供"}，" +
            "正文公告${if (listOf(upload, download, total, used, remaining, expire).any { it != null }) "已识别" else "未识别"}；" +
            "上传=${result.upload ?: "未知"} B，下载=${result.download ?: "未知"} B，已用=${result.used ?: "未知"} B，" +
            "总量=${result.total ?: "未知"} B，剩余=${result.remaining ?: "未知"} B，到期时间戳=${result.expireEpochSeconds ?: "未知"}"
    }
    return result.takeUnless { empty }
}

// 标记之后必须紧接数值和单位，避免把普通节点名称中的其他数字误作配额。
private fun noticeAmount(text: String, kind: String): Long? {
    for (marker in amountMarkers.getValue(kind)) {
        val index = text.indexOf(marker, ignoreCase = true)
        if (index < 0) continue
        val match = amountPattern.find(text.substring(index + marker.length)) ?: continue
        val amount = match.groupValues[1].toDoubleOrNull() ?: continue
        val unit = match.groupValues[2].uppercase().replace("I", "").removeSuffix("B").ifEmpty { "B" }
        val bytes = amount * byteUnits.getValue(unit)
        if (bytes.isFinite() && bytes >= 0 && bytes < Long.MAX_VALUE.toDouble()) return bytes.toLong()
    }
    return null
}

// 日期按设备本地时区解释，非法日期返回空，不自动滚动到下个月。
internal expect fun subscriptionNoticeExpiry(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long?
