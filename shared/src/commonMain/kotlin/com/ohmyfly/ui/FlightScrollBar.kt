// 航班列表共用 Miuix 原生滚动条；初始隐藏，滚动后由组件自动淡出。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ScrollBarDefaults
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalScrollBarApi::class)
@Composable
internal fun BoxScope.FlightScrollBar(
    state: LazyListState, padding: PaddingValues = PaddingValues(0.dp), endOutset: Dp = 0.dp,
) {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    Box(Modifier.matchParentSize()) {
    VerticalScrollBar(
        adapter = rememberScrollBarAdapter(state),
        // Miuix 自报窄绘制宽度；放松最小宽度并靠末端，避免被 48dp 约束居中。
        modifier = Modifier.align(Alignment.CenterEnd).offset(x = endOutset).fillMaxHeight()
            .width(ScrollBarDefaults.TouchTargetWidth).wrapContentWidth(Alignment.End),
        trackPadding = padding,
        colors = ScrollBarDefaults.scrollBarColors(
            thumbColor = if (dark) Color(0xFFB8B8BE) else Color(0xFF62626A),
            trackColor = Color.Transparent,
        ),
    )
    }
}
