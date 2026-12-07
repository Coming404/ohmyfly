// Mochi 导航使用单个材质宿主，字形、融合透镜与环境适配共同合成。
package com.ohmyfly.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.AppDestination
import com.ohmyfly.ui.LocalAppMotionAllowed
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 控制尾瓣距离而不改变布局；静止与减少动态效果时是同一个胶囊。 */
@Composable
internal fun rememberMochiLens(response: GlassNavigationGesture): MochiLensState {
    val motion = LocalAppMotionAllowed.current
    val value = response.drag.value
    val tail by animateFloatAsState(value, spring(0.85f, 500f))
    val tabWidth = if (response.width > 0f) response.tabWidth / response.width else 1f / AppDestination.entries.size
    val inset = (1f - tabWidth * AppDestination.entries.size) * 0.5f
    val normalized = inset + (value + 0.5f) * tabWidth
    val tailValue = if (motion) tail.coerceIn(value - 0.25f, value + 0.25f) else value
    val trailing = inset + (tailValue + 0.5f) * tabWidth
    return MochiLensState(if (response.ltr) normalized else 1f - normalized,
        if (response.ltr) trailing else 1f - trailing,
        tabWidth, if (motion) response.drag.pressProgress else 0f)
}

@Composable
internal fun MochiNavigationSurface(
    destination: AppDestination, onDestination: (AppDestination) -> Unit,
    backdrop: Backdrop, preset: GlassPreset, response: GlassNavigationGesture,
    modifier: Modifier = Modifier,
) {
    val motion = LocalAppMotionAllowed.current
    val lens = rememberMochiLens(response)
    MochiSurface(backdrop, preset,
        modifier.onSizeChanged { response.width = it.width.toFloat() }
            .graphicsLayer { translationX = response.panelOffset }
            .then(response.drag.modifier)
            .then(if (motion) response.spot.trackingGestureModifier else Modifier),
        press = { response.drag.pressProgress }, touch = { response.spot.normalizedPosition }, lens = lens,
    ) { MochiNavigationContent(destination, onDestination) }
}

/** 焦点边框与标签一同录入前景，两种导航宿主共用同一无障碍与键盘行为。 */
@Composable
internal fun MochiNavigationContent(
    destination: AppDestination, onDestination: (AppDestination) -> Unit,
) {
    var focused by remember { mutableIntStateOf(-1) }
    Box {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = com.ohmyfly.ui.ChromeMetrics.NavigationSelectionInset),
            verticalAlignment = Alignment.CenterVertically) {
            GlassNavigationTabs(destination.ordinal, { onDestination(AppDestination.entries[it]) },
                onFocusChange = { index, active ->
                    if (active) focused = index else if (focused == index) focused = -1
                })
        }
        if (focused >= 0) BoxWithConstraints(Modifier.matchParentSize()
            .padding(com.ohmyfly.ui.ChromeMetrics.NavigationSelectionInset).clearAndSetSemantics {}) {
            val width = maxWidth / AppDestination.entries.size
            Box(Modifier.fillMaxHeight().width(width).offset(x = width * focused)
                .border(2.dp, MiuixTheme.colorScheme.onSurface, AppCorners.Capsule))
        }
    }
}
