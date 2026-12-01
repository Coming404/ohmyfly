// 只动画玻璃轮廓，不移动实际点击区域；新旧轮廓采用同一有界过渡。
package com.ohmyfly.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect

@Composable
internal fun AnimateMochiGroup(group: MochiGroupState, motion: Boolean) {
    val targets = group.targets.toMap()
    LaunchedEffect(targets, motion) {
        val start = group.bodies.toMap().entries.sortedBy { it.value.left }
        val end = targets.entries.sortedBy { it.value.left }
        if (!motion || start.isEmpty()) {
            group.contentOpacity = 1f
            group.bodies.clear(); group.bodies.putAll(targets)
            return@LaunchedEffect
        }
        val replacingContent = start.map { it.key }.toSet() != targets.keys
        val initialOpacity = if (replacingContent) 0f else group.contentOpacity
        group.contentOpacity = initialOpacity
        val progress = Animatable(0f)
        progress.animateTo(1f, spring(1f, 600f)) {
            Snapshot.withMutableSnapshot {
                val visibility = ((value - 0.2f) / 0.8f).coerceIn(0f, 1f)
                group.contentOpacity = initialOpacity + (1f - initialOpacity) * visibility
                group.bodies.clear()
                repeat(maxOf(start.size, end.size)) { index ->
                    val from = start.getOrNull(index)?.value ?: end[index].value.collapsed()
                    val to = end.getOrNull(index)?.value ?: start[index].value.collapsed()
                    val token = end.getOrNull(index)?.key ?: start[index].key
                    val t = value
                    group.bodies[token] = Rect(from.left + (to.left - from.left) * t,
                        from.top + (to.top - from.top) * t, from.right + (to.right - from.right) * t,
                        from.bottom + (to.bottom - from.bottom) * t)
                }
            }
        }
        group.contentOpacity = 1f
        group.bodies.clear(); group.bodies.putAll(targets)
    }
}

/** 出现和离场都在原控件中心收敛，保留有限尺寸避免退化法线。 */
private fun Rect.collapsed(): Rect = Rect(center.x - 0.5f, center.y - 0.5f, center.x + 0.5f, center.y + 0.5f)
