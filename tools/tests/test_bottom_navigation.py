"""Glass bottom-navigation guards; not Compose rendering or accessibility tests."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
COMMON = ROOT / 'shared/src/commonMain/kotlin/com/ohmyfly'
UI = COMMON / 'ui'
GLASS = UI / 'glass'


class BottomNavigationTests(unittest.TestCase):
    def test_five_existing_destinations_and_single_navigation_owner(self):
        nav = (UI / 'DriftNavigationBar.kt').read_text()
        surface = (GLASS / 'GlassNavigationSurface.kt').read_text()
        destinations = (UI / 'AppDestination.kt').read_text()
        app = (COMMON / 'App.kt').read_text()
        labels = ['概览', '塔台', '起飞', '航班', '设置']
        positions = [destinations.index(f'("{label}"') for label in labels]
        self.assertEqual(sorted(positions), positions)
        self.assertIn('GlassNavigationSurface(', nav)
        self.assertIn('destination = destination', nav)
        self.assertIn('onDestination = onDestination', nav)
        self.assertIn('onSelect = com.ohmyfly.ui.hapticChange { index: Int -> onDestination(AppDestination.entries[index]) }', surface)
        self.assertIn('onDestination = navigate', app)
        self.assertIn('destination = next', app)
        self.assertNotIn('onDestination = { destination = it }', app)
        routing = (COMMON / 'AppBottomBar.kt').read_text()
        self.assertIn('if (settingsChild || imeVisible || mode != null) return', routing)
        self.assertIn('DriftNavigationBar(destination, onDestination', routing)
        self.assertIn('backdrop = backdrop', nav)
        self.assertIn('rememberLayerBackdrop()', surface)
        self.assertNotIn('ChromeBackdrop', surface)
        self.assertNotIn('liquidCapsule', surface)
        self.assertFalse((GLASS / 'ChromeBackdrop.kt').exists())
        self.assertFalse((GLASS / 'LiquidSurface.kt').exists())
        self.assertNotIn('FloatingNavigationBar(', surface)
        self.assertIn('count = AppDestination.entries.size', surface)
        self.assertFalse((GLASS / 'SplitGlassNavigation.kt').exists())
        self.assertFalse((GLASS / 'NavigationBridge.kt').exists())

    def test_labels_are_always_below_existing_icons(self):
        tabs = (GLASS / 'GlassNavigationTabs.kt').read_text()
        self.assertIn('Column(', tabs)
        self.assertLess(tabs.index('Icon(item.icon'), tabs.index('Text('))
        self.assertIn('NavigationLabel(item.label, isSelected, color)', tabs)
        self.assertIn('Modifier.size(ChromeMetrics.NavigationIconSize)', tabs)
        self.assertIn('fontSize = ChromeMetrics.NavigationLabelSize', tabs)
        self.assertIn('lineHeight = ChromeMetrics.NavigationLabelHeight', tabs)
        self.assertIn('Arrangement.spacedBy(ChromeMetrics.NavigationLabelGap, Alignment.CenterVertically)', tabs)
        label = tabs.split('private fun NavigationLabel(', 1)[1]
        self.assertIn('listOf(FontWeight.Normal, FontWeight.Bold).forEach { weight ->', label)
        self.assertIn('fontWeight = weight', label)
        self.assertIn('color = if (selected == (weight == FontWeight.Bold)) color else Color.Transparent', label)
        self.assertNotIn('fontWeight = if', label)
        self.assertNotIn('TooltipBox', tabs)

    def test_equal_touch_regions_and_single_tab_semantics(self):
        tabs = (GLASS / 'GlassNavigationTabs.kt').read_text()
        surface = (GLASS / 'GlassNavigationSurface.kt').read_text()
        self.assertIn('Modifier.weight(1f)', tabs)
        self.assertIn('val minimumHeight = ChromeMetrics.NavigationHeight', tabs)
        self.assertIn('val contentHeight = minimumHeight - ChromeMetrics.NavigationVerticalInset - ChromeMetrics.NavigationVerticalInset', tabs)
        self.assertIn('heightIn(min = contentHeight)', tabs)
        self.assertNotIn('.height(64.dp)', tabs)
        self.assertIn('.selectableGroup()', surface)
        self.assertNotIn('.selectable(', tabs)
        self.assertIn('onClick { select(index); true }', tabs)
        self.assertIn('.focusable()', tabs)
        self.assertIn('selected = index == selectedIndex', tabs)
        self.assertIn('val isSelected = index == visualSelectedIndex', tabs)
        self.assertIn('visualSelectedIndex = preview.ordinal', surface)
        self.assertIn('GlassNavigationRecording(preview,', surface)
        self.assertIn('role = Role.Tab', tabs)
        self.assertIn('contentDescription = null', tabs)
        self.assertNotIn('collectIsPressedAsState', tabs)
        self.assertIn('if (recording) Modifier else Modifier', tabs)
        self.assertIn('softWrap = true', tabs)
        self.assertNotIn('maxLines = 1', tabs)
        self.assertNotIn('TextOverflow.Ellipsis', tabs)
        self.assertIn('clearAndSetSemantics { contentDescription = label }', tabs)
        # The recording copy is drawing only: no duplicate semantics or pointer input.
        self.assertIn('clearAndSetSemantics {}', surface)
        self.assertIn('GlassNavigationTabs(destination.ordinal, {}, recording = true)', surface)

    def test_insets_are_applied_once_outside_the_material(self):
        nav = (UI / 'DriftNavigationBar.kt').read_text()
        self.assertIn('val NavigationHeight = 62.dp', (UI / 'ChromeMetrics.kt').read_text())
        self.assertIn('val NavigationBottomInset = 28.dp', (UI / 'ChromeMetrics.kt').read_text())
        self.assertIn('val NavigationIndicatorHeight = 56.dp', (UI / 'ChromeMetrics.kt').read_text())
        self.assertIn('val BottomToolbarLift = 8.dp', (UI / 'ChromeMetrics.kt').read_text())
        metrics = (UI / 'ChromeMetrics.kt').read_text()
        self.assertIn('platform() == Platform.IOS', metrics)
        self.assertIn('return ChromeMetrics.NavigationBottomInset', metrics)
        self.assertIn('WindowInsets.safeDrawing.getBottom(this).toDp()', metrics)
        self.assertIn('val AndroidNavigationBottomInset = 8.dp', metrics)
        self.assertIn('padding(bottom = navigationBottomInset())', nav)
        app = (COMMON / 'App.kt').read_text()
        self.assertIn('WindowInsetsSides.Horizontal', nav)
        self.assertEqual(1, nav.count('.windowInsetsPadding('))
        self.assertIn('padding(horizontal = ChromeMetrics.NavigationOuterInset)', nav)
        self.assertIn('Modifier.widthIn(max = ChromeMetrics.NavigationMaxWidth).fillMaxWidth()', nav)
        self.assertIn('NavigationBarContainer {', nav)
        self.assertIn('Modifier.offset(y = -ChromeMetrics.BottomToolbarLift)', (COMMON / 'AppBottomBar.kt').read_text())
        self.assertIn('.consumeWindowInsets(padding)', app)
        self.assertIn('if (glassEnabled) Modifier.layerBackdrop(backdrop) else Modifier', app)
        self.assertIn('glassEffectsEnabled(reduceTransparency, glassShaderSupported(), systemReduceTransparency)', app)

    def test_navigation_selection_stays_neutral_and_outside_lens_distortion(self):
        surface = (GLASS / 'GlassNavigationSurface.kt').read_text()
        ch = (UI / 'ChromeMaterial.kt').read_text()
        shape = (GLASS / 'GlassShape.kt').read_text()
        self.assertIn('remember { ContinuousNavigationShape() }', surface)
        outline = (UI / 'NavigationBarShape.kt').read_text()
        self.assertIn('AppCorners.Capsule', outline)
        self.assertIn('-size.minDimension * 0.5f', outline)
        self.assertNotIn('cornerPoint(', shape)
        self.assertIn('p - clamp(p, -extent, extent)', shape)
        self.assertIn('glassSurface(', surface)
        selection = surface.split('private fun BoxScope.GlassNavigationSelection(', 1)[1]
        self.assertIn('onSurface.copy(alpha = if (dark) 0.18f else 0.08f)', selection)
        self.assertNotIn('glassNavigationCapsule', surface)
        self.assertIn('rememberCombinedBackdrop(backdrop, tabsBackdrop)', surface)
        self.assertIn('.layerBackdrop(tabsBackdrop)', surface)
        self.assertNotIn('liquidCapsule(', surface)
        self.assertNotIn('ChromeBackdrop', surface)
        self.assertIn('rememberGlassHighlight(', surface)
        self.assertIn('rememberGlassNavigationGesture(', surface)
        gesture = (GLASS / 'GlassNavigationGesture.kt').read_text()
        self.assertIn('val deforming = effectsEnabled && liquid && motionAllowed', gesture)
        self.assertNotIn('platform()', gesture)
        self.assertIn('val spot = if (deforming) InteractiveHighlight(', gesture)
        self.assertIn('InteractiveHighlight', ch + (GLASS / 'InteractiveHighlight.kt').read_text())
        self.assertIn('internal abstract class GlassShape', shape)
        self.assertIn('surface.createOutline(size, layoutDirection, density)', shape)
        self.assertIn('private val ChromeShape = NavigationBarShape', ch)
        self.assertIn('fun tile(', shape)
        preset = (GLASS / 'GlassPreset.kt').read_text()
        self.assertIn('selectionShadowRadiusDp = 1f', preset)
        self.assertIn('selectionShadowAlpha = 0.03f', preset)
        self.assertNotIn('ChromeMetrics.OutlineWidth', surface)
        self.assertIn('val highlight = rememberGlassHighlight(enabled, motion, preset)', surface)
        effects = (GLASS / 'GlassEffects.kt').read_text()
        self.assertNotIn('(preset.lensHeight + preset.pressLensHeight * press)', effects)
        self.assertIn('if (progress > 0f) InnerShadow(', surface)
        for shared in ('rememberAnimatedGlassPreset(materialMode, dark, enabled, motion)', 'glassSurface(', 'val outline = shape'):
            with self.subTest(shared=shared):
                self.assertIn(shared, ch)
        self.assertNotIn('textureBlur(', ch)
        self.assertIn('else {\n        base.background(surface)', ch)


if __name__ == '__main__':
    unittest.main()
