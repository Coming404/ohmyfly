"""Source-wiring guards only, not native accessibility/render/lifecycle execution."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
COMMON = ROOT / 'shared/src/commonMain/kotlin/com/ohmyfly'
GLASS = COMMON / 'ui/glass'


class GlassAccessibilityTests(unittest.TestCase):
    def test_system_reduction_reaches_the_single_effect_gate(self):
        app = (COMMON / 'App.kt').read_text()
        preset = (GLASS / 'GlassPreset.kt').read_text()
        self.assertIn('val systemReduceTransparency by rememberSystemReduceTransparency()', app)
        self.assertIn('glassEffectsEnabled(reduceTransparency, glassShaderSupported(), systemReduceTransparency)', app)
        self.assertIn('!reduceTransparency && !systemReduceTransparency && shaderSupported', preset)
        topbar = (COMMON / 'AppTopBar.kt').read_text()
        self.assertIn('ChromeSurface(backdrop', topbar)
        chrome = (COMMON / 'ui/ChromeSurface.kt').read_text()
        self.assertIn('if (!enabled || mode != MaterialMode.LiquidGlass || !settings.convexLensEnabled)', chrome)
        self.assertIn('modifier.chromeMaterial(backdrop, enabled, dark, mode', chrome)
        self.assertNotIn('mirrorOverlay', app)
        self.assertNotIn('.blur(depth)', app)
        # System accessibility input never replaces the saved application choice.
        self.assertNotIn('copy(reduceTransparency', app)
        for file in ('settings/AppSettings.kt', 'settings/SettingsCodec.kt'):
            self.assertNotIn('systemReduceTransparency', (COMMON / file).read_text())

    def test_ios_observes_changes_refreshes_foreground_and_disposes(self):
        ios = (ROOT / 'shared/src/iosMain/kotlin/com/ohmyfly/ui/SystemTransparency.ios.kt').read_text()
        android = (ROOT / 'shared/src/androidMain/kotlin/com/ohmyfly/ui/SystemTransparency.android.kt').read_text()
        contract = (COMMON / 'ui/SystemTransparency.kt').read_text()
        self.assertIn('expect fun rememberSystemReduceTransparency(): State<Boolean>', contract)
        self.assertIn('mutableStateOf(UIAccessibilityIsReduceTransparencyEnabled())', ios)
        for notification in ('UIAccessibilityReduceTransparencyStatusDidChangeNotification',
                             'UIApplicationDidBecomeActiveNotification'):
            self.assertIn(notification, ios)
        self.assertIn('NSOperationQueue.mainQueue) { refresh() }', ios)
        self.assertIn('onDispose { observers.forEach(center::removeObserver) }', ios)
        self.assertIn('remember { mutableStateOf(false) }', android)

    def test_fallback_stops_recording_and_requests_static_highlights(self):
        app = (COMMON / 'App.kt').read_text()
        surface = (GLASS / 'GlassNavigationSurface.kt').read_text()
        chrome = (COMMON / 'ui/ChromeMaterial.kt').read_text()
        highlight = (GLASS / 'GlassHighlight.kt').read_text()
        self.assertIn('if (glassEnabled) Modifier.layerBackdrop(backdrop) else Modifier', app)
        self.assertIn('if (enabled) {', surface)
        self.assertLess(surface.index('if (enabled) {'), surface.index('.layerBackdrop(tabsBackdrop)'))
        self.assertIn('else Modifier.background(surface, NavigationBarShape)', surface)
        self.assertIn('base.background(surface)', chrome)
        self.assertIn('enabled && motionAllowed && preset.highlightAlpha > 0f && preset.lightAngleDegrees == null', highlight)

    def test_keyboard_focus_is_visible_above_the_static_capsule_without_duplicate_targets(self):
        tabs = (GLASS / 'GlassNavigationTabs.kt').read_text()
        surface = (GLASS / 'GlassNavigationSurface.kt').read_text()
        self.assertIn('if (recording) Modifier else Modifier', tabs)
        self.assertIn('.onFocusChanged { onFocusChange(index, it.isFocused) }', tabs)
        self.assertNotIn('.selectable(', tabs)
        self.assertIn('onClick { select(index); true }', tabs)
        self.assertIn('.focusable()', tabs)
        self.assertIn('if (focused) focusedIndex = index else if (focusedIndex == index) focusedIndex = -1', surface)
        self.assertNotIn('glassNavigationCapsule', surface)
        marker = surface.index('if (focusedIndex in AppDestination.entries.indices)')
        selection = surface[:marker]
        self.assertIn('onSurface.copy(alpha = if (dark) 0.18f else 0.08f)', selection)
        focus = surface[marker:]
        self.assertIn('clearAndSetSemantics {}', focus)
        self.assertIn('glassTabOffset(focusedIndex.toFloat(), response.tabWidth, response.ltr)', focus)
        self.assertIn('.border(2.dp, MiuixTheme.colorScheme.onSurface, focusShape)', focus)
        self.assertNotIn('onDestination', focus)

    def test_settings_errors_are_associated_with_input_and_actions_can_wrap(self):
        controls = (COMMON / 'ui/settings/SettingsControls.kt').read_text()
        components = (COMMON / 'ui/settings/SettingsComponents.kt').read_text()
        reset = (COMMON / 'ui/settings/ResetSettings.kt').read_text()
        self.assertIn('value = draft.value', controls)
        self.assertIn('onValueChange = { edits.input(draft, it) }', controls)
        self.assertIn('SettingsInputMenu {', controls)
        self.assertIn('contentDescription = title; draft.error?.let { error(it) }', controls)
        self.assertIn('SettingsHint(it, isError = true)', controls)
        self.assertIn('liveRegion = LiveRegionMode.Polite', components)
        self.assertIn('FlowRow(', reset)
        self.assertIn('enabled = !state.busy', reset)
        self.assertNotIn('fontScale =', controls)


if __name__ == '__main__':
    unittest.main()
