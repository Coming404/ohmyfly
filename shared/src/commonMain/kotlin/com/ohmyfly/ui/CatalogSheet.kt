// 目录抽屉保留贴底外观，位移、返回和遮罩由共用抽屉宿主管理。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.shapes.continuousCorners
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SheetShape = continuousCorners(AppCorners.Sheet, AppCorners.Sheet, 0.dp, 0.dp)

/** 普通关闭使用 dismiss，切到其他面板时通过 close 将跳转留到退场完成。 */
@Composable
internal fun CatalogSheet(
    title: String,
    onClose: () -> Unit,
    busy: Boolean = false,
    startAction: @Composable (() -> Unit)? = null,
    endAction: @Composable ((dismiss: () -> Unit) -> Unit)? = null,
    content: @Composable AppSheetMotion.(dismiss: () -> Unit) -> Unit,
) {
    val motion = rememberSheetMotion()
    val allowed = LocalAppMotionAllowed.current
    AppSheetHost(title, motion, busy, onClose, dismissOnOutside = true) { dismiss, dismissed ->
        val enabled = !busy && !motion.closing
        val nested = rememberSheetScroll(motion, enabled, dismissed)
        val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
        var height by remember { mutableIntStateOf(0) }
        LaunchedEffect(height, keyboard, allowed) {
            // 隐藏距离包含键盘占用的区域，退场时即使键盘收起也能完全离屏。
            val fit = height.toFloat()
            if (height > 0) motion.updateBounds(fit, fit, fit + keyboard, allowed)
        }
        Box(Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .imePadding(), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.widthIn(max = BottomSheetDefaults.maxWidth).fillMaxWidth()
                .onSizeChanged { height = it.height }.sheetPosition(motion, keyboard.toFloat())
                .clip(SheetShape).background(BottomSheetDefaults.backgroundColor())
                .pointerInput(Unit) { detectTapGestures { } }.nestedScroll(nested)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Column(Modifier.fillMaxWidth().sheetDrag(motion, enabled, dismissed)) {
                    Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(45.dp, 4.dp).background(BottomSheetDefaults.dragHandleColor(), AppCorners.Capsule))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        startAction?.invoke()
                        Text(title, modifier = Modifier.weight(1f).semantics { heading() },
                            fontSize = MiuixTheme.textStyles.title4.fontSize,
                            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                        endAction?.invoke(dismiss)
                    }
                }
                motion.content(dismiss)
            }
        }
    }
}
