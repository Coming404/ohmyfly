// 塔台到期文案显示剩余天数和设备本地时间，省略时间末尾为零的字段。
package com.ohmyfly.ui

import kotlin.math.ceil
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

internal const val SubscriptionExpiryPattern = "yyyy-MM-dd HH:mm:ss"

/** 两端使用同一格式，由系统时间库处理本地时区和夏令时。 */
internal expect fun formatSubscriptionExpiry(epochSeconds: Long): String

/** 剩余不足一天按一天显示；日期和非零时间保持设备本地时区。 */
internal fun subscriptionExpiryLabel(epochSeconds: Long): String {
    val remaining = Instant.fromEpochSeconds(epochSeconds) - Clock.System.now()
    val relative = if (remaining <= Duration.ZERO) "已过期"
        else "${ceil(remaining / 1.days).toLong()} 天后到期"
    // 只剔除时间末尾为零的字段；日期中的零和中间的零保持原样。
    val localTime = formatSubscriptionExpiry(epochSeconds)
        .removeSuffix(":00").removeSuffix(":00").removeSuffix(" 00")
    return "$relative / $localTime"
}
