// 共用 Compose 玻璃宿主保留原字形绘制，并独立记录前景供采样。
package com.ohmyfly.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.ohmyfly.ui.LocalAppMotionAllowed
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.drawBackdrop

/** 自绘阴影和轮廓一起输出，宿主矩形不裁断真实表面外的投影。 */
private object MochiCanvasShape : GlassShape() {
    override val surface = RectangleShape
    override fun tile(size: Size, density: Density): Float =
        -(size.minDimension - with(density) { MochiEnvironmentParameters.ShadowOutsetDp.dp.roundToPx().toFloat() } * 2f) * 0.5f
}

@Composable
internal fun MochiSurface(
    backdrop: Backdrop, preset: GlassPreset, modifier: Modifier = Modifier,
    press: () -> Float = { 0f }, touch: () -> Offset = { Offset(0.5f, 0.5f) },
    contentOpacity: () -> Float = { 1f },
    lens: MochiLensState? = null, group: MochiGroupState? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val foreground = rememberMochiForeground()
    val packed = remember(backdrop, foreground) { MochiBackdrop(backdrop, foreground) }
    val motion = LocalAppMotionAllowed.current
    val reveal = remember { Animatable(if (motion) 0f else 1f) }
    val contrast by rememberGlassHighContrast()
    LaunchedEffect(motion) {
        if (motion) reveal.animateTo(1f, spring(1f, 500f)) else reveal.snapTo(1f)
    }
    Box(modifier) {
        // 玻璃表面先绘制；实际控件由 Compose 在其上绘制，避免材质采样坐标裁掉图文。
        Box(Modifier.matchParentSize().clearAndSetSemantics {}
            .layout { measurable, constraints ->
                val inset = MochiEnvironmentParameters.ShadowOutsetDp.dp.roundToPx()
                val expanded = measurable.measure(constraints.offset(inset * 2, inset * 2))
                layout(expanded.width - inset * 2, expanded.height - inset * 2) {
                    expanded.place(-inset, -inset)
                }
            }.drawBackdrop(
                backdrop = packed, shape = { MochiCanvasShape },
                effects = { mochiRegular(preset, press(), touch(), packed,
                    if (motion) reveal.value else 1f, 0f, contrast, lens, group) },
            ))
        Box(foreground.modifier.graphicsLayer {
            alpha = contentOpacity().coerceIn(0f, 1f) * (if (motion) reveal.value else 1f)
        }, content = content)
    }
}
