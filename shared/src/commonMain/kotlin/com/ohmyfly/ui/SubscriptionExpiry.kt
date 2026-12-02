// 塔台到期文案统一显示剩余天数和设备本地时间，精度保留到秒。
package com.ohmyfly.ui

import kotlin.math.ceil
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

internal const val SubscriptionExpiryPattern = "yyyy-MM-dd HH:mm:ss"

/** 两端使用同一格式，由系统时间库处理本地时区和夏令时。 */
internal expect fun formatSubscriptionExpiry(epochSeconds: Long): String

/** 剩余不足一天按一天显示，到期后仍保留完整时间供核对。 */
internal fun subscriptionExpiryLabel(epochSeconds: Long): String {
    val remaining = Instant.fromEpochSeconds(epochSeconds) - Clock.System.now()
    val relative = if (remaining <= Duration.ZERO) "已过期"
        else "${ceil(remaining / 1.days).toLong()} 天后到期"
    return "$relative / ${formatSubscriptionExpiry(epochSeconds)}"
}
