// 五项导航和选择操作共享同一块玻璃，切换时连续改变宽度而不重建材质。
package com.ohmyfly.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.ohmyfly.settings.AppSettings
import com.ohmyfly.ui.glass.*
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
internal fun MochiBottomBar(
    destination: AppDestination, onDestination: (AppDestination) -> Unit,
    backdrop: Backdrop, settings: AppSettings, dark: Boolean,
    selectionMode: CatalogSelectionMode?, selectionTowerId: Long,
    nodeIds: Set<Long>, towerIds: Set<Long>, onDone: () -> Unit,
) {
    val motion = LocalAppMotionAllowed.current
    var displayedMode by remember { mutableStateOf(selectionMode) }
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(selectionMode, motion) {
        if (motion && displayedMode != selectionMode) opacity.animateTo(0f, tween(70))
        displayedMode = selectionMode
        if (motion) opacity.animateTo(1f, tween(110)) else opacity.snapTo(1f)
    }
    val changing = displayedMode != selectionMode || opacity.isRunning
    val preset = rememberAnimatedGlassPreset(settings.materialMode, dark, true, motion)
        .withSettings(settings.glassMaterial, dark)
    val response = rememberGlassNavigationGesture(destination.ordinal, AppDestination.entries.size,
        true, true, motion, mochi = true, onSelect = hapticChange { onDestination(AppDestination.entries[it]) })
    val lens = rememberMochiLens(response)
    val scope = rememberCoroutineScope()
    val touch = remember(scope) { InteractiveHighlight(scope) }
    NavigationBarContainer {
        BoxWithConstraints(Modifier.widthIn(max = ChromeMetrics.NavigationMaxWidth).fillMaxWidth(),
            contentAlignment = Alignment.Center) {
            val targetWidth = selectionMode?.let {
                minOf(maxWidth, ChromeMetrics.NavigationHeight * if (it == CatalogSelectionMode.Towers) 2 else 5)
            } ?: maxWidth
            val width by animateDpAsState(targetWidth, spring(0.85f, 450f))
            MochiSurface(backdrop, preset,
                Modifier.width(if (motion) width else targetWidth)
                    .onSizeChanged { response.width = it.width.toFloat() }
                    .then(if (displayedMode == null && !changing) response.drag.modifier else Modifier)
                    .then(if (motion) touch.trackingGestureModifier else Modifier)
                    .then(if (changing) Modifier.blockMochiInput().clearAndSetSemantics {} else Modifier),
                press = { if (displayedMode == null) response.drag.pressProgress else if (motion) touch.pressProgress else 0f },
                touch = { touch.normalizedPosition }, contentOpacity = { opacity.value },
                lens = if (displayedMode == null) lens else null,
            ) {
                if (displayedMode == null) {
                    MochiNavigationContent(destination, onDestination)
                } else key(displayedMode, selectionTowerId) {
                    CatalogSelectionHost(displayedMode!!, nodeIds, towerIds, settings,
                        toolbarModifier = Modifier, embedded = true, onDone = onDone)
                }
            }
        }
    }
}

/** 切换中的旧动作不可触发，实际操作仍由原控件承接。 */
private fun Modifier.blockMochiInput(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}
