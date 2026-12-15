// Derived from Melox LiquidGlassNavigationBar.kt, 49ee06a, Apache-2.0.
// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0
package com.ohmyfly.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.focusable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.ohmyfly.ui.ChromeMetrics
import kotlin.math.abs
import kotlin.math.sign
import com.ohmyfly.ui.AppDestination
import com.ohmyfly.ui.appIconTint
import com.ohmyfly.ui.hapticChange
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** The recording copy is drawing only: no selectable, pointer input or focus targets. */
@Composable
internal fun RowScope.GlassNavigationTabs(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    response: GlassNavigationGesture,
    recording: Boolean = false,
    visualSelectedIndex: Int = selectedIndex,
    onFocusChange: (Int, Boolean) -> Unit = { _, _ -> },
) {
    val select = if (recording) onSelect else hapticChange(onSelect)
    val minimumHeight = ChromeMetrics.NavigationHeight
    AppDestination.entries.forEachIndexed { index, item ->
        val isSelected = index == visualSelectedIndex
        val color = if (isSelected) MiuixTheme.colorScheme.primary else appIconTint()
        val input = if (recording) Modifier else Modifier
            .onFocusChanged { onFocusChange(index, it.isFocused) }
            .onPreviewKeyEvent { event ->
                val activation = event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Spacebar
                if (activation && event.type == KeyEventType.KeyUp) select(index)
                activation
            }
            .semantics(mergeDescendants = true) {
                // 读屏只报告已打开的页面，拖动过程不广播临时高亮。
                selected = index == selectedIndex
                role = Role.Tab
                onClick { select(index); true }
            }
            .focusable()

        Column(
            modifier = Modifier.weight(1f).heightIn(min = minimumHeight)
                .then(input)
                .padding(horizontal = ChromeMetrics.NavigationInnerInset, vertical = ChromeMetrics.NavigationVerticalInset)
                .graphicsLayer {
                    // 两个录制层用同一倍率，镜片边缘经过文字时不出现第二份轮廓。
                    scaleX = if (isSelected) LiquidGlassParameters.selectedContentScale else 1f
                    scaleY = scaleX
                    // 只在镜片接近停靠点时让相邻内容移开，位移限定在原点击格内。
                    val delta = index - response.drag.value
                    val near = (1f - 2f * abs(abs(delta) - 1f)).coerceAtLeast(0f)
                    val halfIcon = ChromeMetrics.NavigationIconSize.toPx() * 0.5f
                    val room = (response.tabWidth * 0.5f - halfIcon - ChromeMetrics.NavigationInnerInset.toPx()).coerceAtLeast(0f)
                    val gap = pressedLensWidth(response) * 0.5f + halfIcon + ChromeMetrics.NavigationLabelGap.toPx()
                    val shift = (gap - response.tabWidth).coerceIn(0f, room)
                    val progress = near * response.drag.pressProgress * (1f - response.stretch)
                    translationX = glassTabOffset(delta.sign, shift * progress, response.ltr)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ChromeMetrics.NavigationLabelGap, Alignment.CenterVertically),
        ) {
            Icon(item.icon(isSelected), contentDescription = null, modifier = Modifier.size(ChromeMetrics.NavigationIconSize), tint = color)
            NavigationLabel(item.label, isSelected, color)
        }
    }
}

@Composable
private fun NavigationLabel(label: String, selected: Boolean, color: Color) {
    // Measure both weights so selection cannot change the tab's height or hit region.
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label }) {
        listOf(FontWeight.Normal, FontWeight.Bold).forEach { weight ->
            Text(
                label,
                modifier = Modifier.fillMaxWidth(),
                fontSize = ChromeMetrics.NavigationLabelSize,
                lineHeight = ChromeMetrics.NavigationLabelHeight,
                fontWeight = weight,
                textAlign = TextAlign.Center,
                color = if (selected == (weight == FontWeight.Bold)) color else Color.Transparent,
                softWrap = true,
            )
        }
    }
}
