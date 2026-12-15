// 共用抽屉固定连续圆角和左右留白，底边与导航或键盘对齐。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    const val shadowAlpha = 0.14f
    const val tintAlpha = 0.74f
    const val rimAlpha = 0.64f
    const val handleAlpha = 0.25f
}

/** 在安全区内计算可用高度，键盘的逐帧位移直接驱动底边，不再叠加动画。 */
@Composable
internal fun SheetViewport(
    motion: AppSheetMotion, enabled: Boolean, dismissed: () -> Unit,
    content: @Composable BoxScope.(shell: Modifier, maxHeight: Dp, bottom: Float) -> Unit,
) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val bottomInset = navigationBottomInset()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val nested = rememberSheetScroll(motion, enabled, dismissed)
    BoxWithConstraints(Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .padding(top = SheetMetrics.gap), contentAlignment = Alignment.BottomCenter) {
        val clearance = maxOf(bottomInset, with(density) { ime.toDp() } + SheetMetrics.keyboardGap)
        val viewport = (maxHeight - clearance).coerceAtLeast(0.dp)
        val clearPx = with(density) { clearance.toPx() }
        val clearKeyboard = Modifier.pointerInput(focus, keyboard) {
            // 子控件先消费点按，保留空白处收键盘的行为。
            detectTapGestures { focus.clearFocus(); keyboard?.hide() }
        }
        // 外壳裁剪当前可见范围。玻璃层不包含正文、输入光标和按钮。
        val shape = remember { SheetGlassShape(SheetMetrics.radius, SheetMetrics.radius) }
        val shadow = Color.Black.copy(alpha = SheetMetrics.shadowAlpha)
        Box(Modifier.widthIn(max = SheetMetrics.maxWidth).fillMaxWidth()
            .padding(horizontal = SheetMetrics.gap).padding(bottom = clearance)
            .sheetPosition(motion)
            .shadow(SheetMetrics.shadow, shape, clip = true, ambientColor = shadow, spotColor = shadow)
            .then(clearKeyboard).nestedScroll(nested)) {
            SheetBackground(Modifier.matchParentSize(), shape, motion)
            content(Modifier.fillMaxWidth(), viewport, clearPx)
        }
    }
}

/** 模糊采样与当前抽屉高度解耦，缩放档位和纹理尺寸在拖动期间保持稳定。 */
@Composable
private fun SheetBackground(modifier: Modifier, shape: SheetGlassShape, motion: AppSheetMotion) {
    val color = LocalAppSurfaceColors.current.card
    val backdrop = LocalSheetBackdrop.current
    if (backdrop == null) {
        Box(modifier.background(color))
        return
    }
    val dark = color.luminance() < 0.5f
    val density = LocalDensity.current
    val top = with(density) { motion.clippedTopPx.toDp() }
    // 外层裁剪只改变可见区域。内层始终保持展开尺寸，使模糊缓存不随拖动反复换尺寸。
    Box(modifier.clip(shape)) {
        Box(Modifier.fillMaxWidth().height(with(density) { motion.maximumPx.toDp() })
            .offset(y = -top)
            .drawBackdrop(
                backdrop = backdrop, shape = { shape },
                effects = {
                    blur(SheetMetrics.blur.toPx())
                    lens(SheetMetrics.refractionBand.toPx(), SheetMetrics.refractionDepth.toPx())
                },
                onDrawSurface = { drawRect(color.copy(alpha = SheetMetrics.tintAlpha)) },
            ))
        Box(Modifier.matchParentSize().drawBehind { drawGlassRim(shape, dark, alpha = SheetMetrics.rimAlpha) })
    }
}
