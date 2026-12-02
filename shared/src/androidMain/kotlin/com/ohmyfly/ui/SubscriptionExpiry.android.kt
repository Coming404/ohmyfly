// Android 使用系统时区和固定数字格式显示塔台到期时间。
package com.ohmyfly.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val expiryFormatter = DateTimeFormatter.ofPattern(SubscriptionExpiryPattern, Locale.ROOT)

/** 每次读取当前时区，避免用户切换时区后沿用旧值。 */
internal actual fun formatSubscriptionExpiry(epochSeconds: Long): String =
    expiryFormatter.withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(epochSeconds))
