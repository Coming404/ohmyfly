// 顶部操作和模版页使用同一个工作台。规则只在应用运行、目录就绪后更新。
package com.ohmyfly.templates

import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

internal val LocalTemplateDesk = staticCompositionLocalOf<Desk> { error("缺少模版工作台") }
internal val feedPeriods = listOf("0" to "手动", "1" to "每小时", "24" to "每天")

// 只挂载一次；切页不重置刷新时间。应用恢复时根据上次成功的时间补一次过期更新。
@Composable
internal fun rememberTemplateWorkspace(ready: Boolean, revision: Long): Desk {
    val desk = rememberDesk(ready, revision)

    val hours = desk.data?.feeds?.map { it.hours }?.filter { it > 0 }?.minOrNull() ?: 0
    if (desk.data != null) LaunchedEffect(hours) { TemplateBackground.scheduler?.configure(hours) }
    LaunchedEffect(ready, hours) {
        if (!ready || hours == 0) return@LaunchedEffect
        while (isActive) {
            val now = Clock.System.now().epochSeconds
            val due = desk.data?.feeds?.any { it.hours > 0 && now - it.updated >= it.hours * 3600L } == true
            if (due && !desk.busy && desk.panel == null && desk.snapshot.session.expires <= now * 1000L) {
                desk.run {
                    val success = withContext(Dispatchers.IO) { TemplateBackground.refresh() }
                    if (!success) error = "部分规则更新失败，已保留原内容"
                }
                delay(15.minutes)
            } else delay(1.minutes)
        }
    }
    return desk
}
