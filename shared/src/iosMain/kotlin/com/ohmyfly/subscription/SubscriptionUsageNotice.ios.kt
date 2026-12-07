// 每次解析使用独立 formatter，避免并发订阅共享可变 Foundation 格式器。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ohmyfly.subscription

import platform.Foundation.*

internal actual fun subscriptionNoticeExpiry(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long? {
    val formatter = NSDateFormatter().apply {
        locale = NSLocale(localeIdentifier = "en_US_POSIX")
        timeZone = NSTimeZone.localTimeZone
        dateFormat = "yyyy-MM-dd HH:mm:ss"
        lenient = false
    }
    fun Int.two() = toString().padStart(2, '0')
    val text = "${year.toString().padStart(4, '0')}-${month.two()}-${day.two()} ${hour.two()}:${minute.two()}:${second.two()}"
    val date = formatter.dateFromString(text) ?: return null
    if (formatter.stringFromDate(date) != text) return null
    return date.timeIntervalSince1970.toLong()
}
