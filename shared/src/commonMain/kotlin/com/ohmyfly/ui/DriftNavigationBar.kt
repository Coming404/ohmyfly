package com.ohmyfly.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.utils.Platform
import top.yukonga.miuix.kmp.utils.platform
import com.ohmyfly.settings.MaterialMode
import com.ohmyfly.ui.glass.GlassNavigationSurface
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
internal fun DriftNavigationBar(
    destination: AppDestination,
    onDestination: (AppDestination) -> Unit,
    backdrop: Backdrop,
    glassEnabled: Boolean,
    dark: Boolean,
    materialMode: MaterialMode,
) {
    NavigationBarContainer {
        GlassNavigationSurface(
            destination = destination,
            onDestination = onDestination,
            backdrop = backdrop,
            enabled = glassEnabled,
            dark = dark,
            materialMode = materialMode,
            modifier = Modifier.widthIn(max = ChromeMetrics.NavigationMaxWidth).fillMaxWidth(),
        )
    }
}

/** 两种底栏共用系统安全区，材质内部尺寸不再按平台分叉。 */
@Composable
internal fun NavigationBarContainer(content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .then(if (platform() == Platform.IOS) Modifier.padding(bottom = ChromeMetrics.NavigationBottomInset)
                else Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(bottom = 8.dp))
            .padding(horizontal = ChromeMetrics.NavigationOuterInset),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
