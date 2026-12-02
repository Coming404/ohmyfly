// iOS 使用固定公历与二十四小时格式，设备时区仍随系统设置变化。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ohmyfly.ui

import platform.Foundation.*

private val expiryFormatter = NSDateFormatter().apply {
    locale = NSLocale(localeIdentifier = "en_US_POSIX")
    dateFormat = SubscriptionExpiryPattern
    timeZone = NSTimeZone.localTimeZone
}

/** Unix 秒数直接交给系统转换，不手工偏移时区。 */
internal actual fun formatSubscriptionExpiry(epochSeconds: Long): String =
    expiryFormatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochSeconds.toDouble()))
