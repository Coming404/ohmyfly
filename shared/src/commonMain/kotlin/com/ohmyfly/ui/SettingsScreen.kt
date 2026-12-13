// 设置子页沿用统一导航与编辑会话，页面动作发布给透明顶栏。
package com.ohmyfly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.LayoutDirection
import com.ohmyfly.settings.AppSettings
import com.ohmyfly.settings.SettingsSession
import com.ohmyfly.ui.settings.*
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions

@Composable
internal fun SettingsScreen(
    listState: LazyListState,
    settings: AppSettings,
    onChange: (String, (AppSettings) -> AppSettings) -> Unit,
    backStack: NavBackStack,
    onPage: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    editorBackActive: Boolean,
    onEditorBackChange: ((() -> Unit)?) -> Unit,
    session: SettingsSession,
    runner: MirrorProbeRunner,
    onMirrorAddChange: ((() -> Unit)?) -> Unit,
    onLogClearChange: ((() -> Unit)?) -> Unit,
    version: String,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val pageActive = LocalScrollPageActive.current
    val motionAllowed = LocalAppMotionAllowed.current
    val direction = LocalLayoutDirection.current
    val background = LocalAppSurfaceColors.current.page
    val swipeDirection = when {
        editorBackActive || !motionAllowed -> NavSwipeDirection.None
        direction == LayoutDirection.Rtl -> NavSwipeDirection.RightToLeft
        else -> NavSwipeDirection.LeftToRight
    }
    SettingsEditHost(session) {
        NavDisplay(
            backStack = backStack,
            onBack = onBack,
            modifier = Modifier.fillMaxSize().clipToBounds(),
            transition = if (motionAllowed) AppNavTransition else NavTransitions.None,
            effects = if (motionAllowed) {
                NavDisplayEffects(
                    enableCornerClip = false,
                    dimAmount = 0f,
                    blockInputDuringTransition = true,
                    backdropColor = background,
                )
            } else NavDisplayEffects.None,
        ) {
            entry<SettingsPage>(swipeDismiss = swipeDirection) { page ->
                CompositionLocalProvider(LocalScrollPageActive provides (pageActive && page == backStack.last())) {
                SettingsPageScope(page) {
                    val pageContent: @Composable () -> Unit = {
                    Column(Modifier.fillMaxSize().background(background)) {
                        when (page) {
                            SettingsPage.Home -> SettingsHome(settings, onChange, onPage, version, listState, contentPadding)
                            SettingsPage.Glass -> GlassMaterialSettingsPage(settings, onChange, contentPadding)
                            SettingsPage.Speed -> SpeedSettingsPage(settings, onChange, contentPadding)
                            SettingsPage.Media -> MediaSettingsPage(settings, onChange, contentPadding)
                            SettingsPage.Subscription -> SubscriptionSettingsPage(contentPadding)
                            SettingsPage.Mirrors -> MirrorSettingsPage(settings, onChange, contentPadding, onEditorBackChange,
                                session, runner, onMirrorAddChange)
                            SettingsPage.Logs -> LogsSettingsPage(settings, contentPadding, onLogClearChange)
                            SettingsPage.Privacy -> PrivacySettingsPage(contentPadding)
                            SettingsPage.About -> AboutSettingsPage(version, contentPadding)
                            SettingsPage.Sponsor -> SponsorSettingsPage(contentPadding)
                        }
                    }
                    }
                    val messages = LocalAppMessages.current
                    val refreshSettings = LocalSettingsRefresh.current
                    val pageModifier = if (motionAllowed) {
                        Modifier.settingsRebound(LocalNavTransitionScope.current, home = page == SettingsPage.Home)
                    } else Modifier
                    Box(pageModifier.fillMaxSize()) {
                        if (page == SettingsPage.Logs) pageContent()
                        else PageRefresh(contentPadding, {
                            if (page in listOf(SettingsPage.Privacy, SettingsPage.About, SettingsPage.Sponsor)) {
                                messages.show(AppMessageKind.Default, "此页为静态说明，无需刷新")
                            } else refreshSettings()
                        }, refreshingText = "正在刷新${page.title}", content = pageContent)
                    }
                }
                }
            }
        }
    }
}
