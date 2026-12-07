// 公告日期使用设备时区并严格校验年月日。
package com.ohmyfly.subscription

import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId

internal actual fun subscriptionNoticeExpiry(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long? =
    try { LocalDateTime.of(year, month, day, hour, minute, second).atZone(ZoneId.systemDefault()).toEpochSecond() }
    catch (_: DateTimeException) { null }
