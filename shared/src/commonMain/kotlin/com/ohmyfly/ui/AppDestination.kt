package com.ohmyfly.ui

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Send
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Stopwatch

internal enum class AppDestination(val label: String, val icon: ImageVector, private val selectedIcon: ImageVector) {
    Subscriptions("塔台", DriftIcons.Subscriptions, MiuixIcons.Demibold.Link),
    Speed("起飞", DriftIcons.Speed, MiuixIcons.Demibold.Stopwatch),
    NodeLibrary("航班", DriftIcons.Flights, MiuixIcons.Demibold.Send),
    Overview("模版", DriftIcons.Nodes, MiuixIcons.Demibold.Layers),
    Settings("设置", DriftIcons.Settings, MiuixIcons.Demibold.Settings);

    // 镜片经过时同步切换字重，保持五个入口的图标语义不变。
    fun icon(selected: Boolean): ImageVector = if (selected) selectedIcon else icon
}
