// 导入日志共用耗时显示规则；桥接计量和超时计算继续使用原始毫秒值。
package com.ohmyfly.logging

/** 按实际时长选择单位，使用整数四舍五入避免浮点格式和平台区域设置差异。 */
internal fun formatElapsed(milliseconds: Long): String {
    val (scale, unit) = when {
        milliseconds >= 3_600_000L -> 3_600_000L to "小时"
        milliseconds >= 60_000L -> 60_000L to "分钟"
        milliseconds >= 1_000L -> 1_000L to "秒"
        else -> 1L to "毫秒"
    }
    val hundredths = (milliseconds % scale * 100 + scale / 2) / scale
    val whole = milliseconds / scale + hundredths / 100
    val fraction = (hundredths % 100).toString().padStart(2, '0')
    return "$whole.$fraction $unit"
}
