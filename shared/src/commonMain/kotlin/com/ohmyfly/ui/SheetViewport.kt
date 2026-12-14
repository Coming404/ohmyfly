// 共用抽屉的可见区域、连续圆角和背景材质，跟随同一份停靠进度。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.glass.SheetGlassShape
import com.ohmyfly.ui.glass.drawGlassRim
import com.ohmyfly.ui.glass.lens
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop

internal val LocalSheetBackdrop = staticCompositionLocalOf<Backdrop?> { null }

internal object SheetMetrics {
    val gap = 10.dp
    val keyboardGap = 6.dp
    val contentInset = 16.dp
    val maxWidth = 600.dp
    val radius = AppCorners.Input + contentInset
    // 为标题、操作行和至少两行筛选内容留出可用空间。
    val minFilterHeight = ChromeMetrics.ControlSize * 6
    val handleWidth = 36.dp
    val handleHeight = 5.dp
    val handleArea = 20.dp
    val shadow = 18.dp
    val blur = 22.dp
    val refractionBand = 9.dp
    val refractionDepth = 3.dp
    val keyboardTransition = 64.dp
    const val glassStart = 0.50f
    const val dockStart = 0.76f
    const val shadowAlpha = 0.14f
    const val tintAlpha = 0.74f
    const val rimAlpha = 0.64f
    const val handleAlpha = 0.25f
}

/** 两端斜率归零，起拖和贴边时边距不会突然改变速度。 */
private fun sheetProgress(value: Float, start: Float = 0f): Float {
    val t = ((value - start) / (1f - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 在安全区内计算可用高度，键盘的逐帧位移直接驱动底边，不再叠加动画。 */
@Composable
internal fun SheetViewport(
    motion: AppSheetMotion, enabled: Boolean, dismissed: () -> Unit,
    content: @Composable BoxScope.(shell: Modifier, maxHeight: Dp, bottom: Float) -> Unit,
) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val bars = WindowInsets.systemBars.getBottom(density)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val nested = rememberSheetScroll(motion, enabled, dismissed)
    BoxWithConstraints(Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .padding(top = SheetMetrics.gap), contentAlignment = Alignment.BottomCenter) {
        val safe = maxOf(with(density) { bars.toDp() }, SheetMetrics.gap)
        val keyboardHeight = with(density) { ime.toDp() }
        val keyboardLift = sheetProgress((keyboardHeight - safe) / SheetMetrics.keyboardTransition)
        val clearance = maxOf(safe, keyboardHeight) + SheetMetrics.keyboardGap * keyboardLift
        val viewport = (maxHeight - clearance).coerceAtLeast(0.dp)
        val clearPx = with(density) { clearance.toPx() }
        val heightPx = with(density) { viewport.toPx() }.coerceAtLeast(1f)
        val wide = maxWidth > SheetMetrics.maxWidth
        val clearKeyboard = Modifier.pointerInput(focus, keyboard) {
            // 子控件先消费点按，保留空白处收键盘的行为。
            detectTapGestures { focus.clearFocus(); keyboard?.hide() }
        }
        Box(Modifier.widthIn(max = SheetMetrics.maxWidth).fillMaxWidth().sheetPosition(motion)) {
            // 让外壳独立追随手指。表单确定高度，背景层不参与正文测量。
            SheetBackground(Modifier.matchParentSize(), motion, heightPx, wide, safe, clearance, keyboardLift)
            val body = Modifier.fillMaxWidth().padding(horizontal = SheetMetrics.gap)
                .padding(bottom = clearance).then(clearKeyboard).nestedScroll(nested)
            content(body, viewport, clearPx)
        }
    }
}

/** 仅背景层跟随高度改变宽度、边角和折射，正文可复用文本测量结果。 */
@Composable
private fun SheetBackground(
    modifier: Modifier, motion: AppSheetMotion, heightPx: Float, wide: Boolean,
    safe: Dp, clearance: Dp, keyboardLift: Float,
) {
    val fraction = motion.visibleHeight / heightPx
    val progress = sheetProgress(fraction, SheetMetrics.glassStart)
    val dock = if (wide) 0f else sheetProgress(fraction, SheetMetrics.dockStart) * (1f - keyboardLift)
    val side = SheetMetrics.gap * (1f - dock)
    Box(modifier.padding(start = side, end = side, bottom = clearance - safe * dock)
        .sheetSurface(progress, dock)
        .pointerInput(Unit) { detectTapGestures { } })
}

/** 半高采样页面，展开时逐步压实背景；减少透明度时直接使用实体表面。 */
@Composable
private fun Modifier.sheetSurface(progress: Float, dock: Float): Modifier {
    val top = lerp(SheetMetrics.radius, AppCorners.Sheet, progress)
    val bottom = SheetMetrics.radius * (1f - dock)
    val shape = remember(top, bottom) { SheetGlassShape(top, bottom) }
    val shadowColor = Color.Black.copy(alpha = SheetMetrics.shadowAlpha)
    val base = shadow(SheetMetrics.shadow, shape, clip = false, ambientColor = shadowColor, spotColor = shadowColor)
    val color = LocalAppSurfaceColors.current.card
    val backdrop = LocalSheetBackdrop.current ?: return base.clip(shape).background(color)
    val tint = SheetMetrics.tintAlpha + (1f - SheetMetrics.tintAlpha) * progress
    val glass = 1f - progress
    val dark = color.luminance() < 0.5f
    if (glass <= 0f) return base.clip(shape).background(color)
    return base.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = {
            blur(SheetMetrics.blur.toPx())
            // 只折射模糊后的窄边，正文、输入光标和操作按钮不参与采样。
            lens(SheetMetrics.refractionBand.toPx(), SheetMetrics.refractionDepth.toPx() * glass)
        },
        onDrawSurface = { drawRect(color.copy(alpha = tint)) },
        onDrawFront = { drawGlassRim(shape, dark, alpha = SheetMetrics.rimAlpha * glass) },
    )
}
