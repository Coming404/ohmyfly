// 同一顶栏内的少量同级玻璃共用轮廓；子元素只登记位置并保持原有交互。
package com.ohmyfly.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.ohmyfly.ui.LocalAppMotionAllowed
import top.yukonga.miuix.kmp.blur.Backdrop

internal class MochiGroupState {
    private var coordinates: LayoutCoordinates? = null
    private val items = mutableMapOf<Any, LayoutCoordinates>()
    val targets = mutableStateMapOf<Any, Rect>()
    val bodies = mutableStateMapOf<Any, Rect>()
    var contentOpacity by mutableFloatStateOf(1f)

    fun locate(parent: LayoutCoordinates) {
        coordinates = parent
        items.forEach { (token, child) -> update(token, child) }
    }
    fun place(token: Any, child: LayoutCoordinates) {
        items[token] = child
        update(token, child)
    }
    fun remove(token: Any) { items.remove(token); targets.remove(token) }
    private fun update(token: Any, child: LayoutCoordinates) {
        val parent = coordinates ?: return
        if (parent.isAttached && child.isAttached) targets[token] = parent.localBoundingBoxOf(child, clipBounds = false)
    }
}
internal val LocalMochiGroup = staticCompositionLocalOf<MochiGroupState?> { null }

/** 顶栏控件共处一个背景平面，靠近时共享法线、高光和阴影，而非叠连接桥。 */
@Composable
internal fun MochiGroup(
    backdrop: Backdrop, preset: GlassPreset, modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val group = remember { MochiGroupState() }
    val scope = rememberCoroutineScope()
    val touch = remember(scope) { InteractiveHighlight(scope) }
    val motion = LocalAppMotionAllowed.current
    AnimateMochiGroup(group, motion)
    CompositionLocalProvider(LocalMochiGroup provides group) {
        MochiSurface(backdrop, preset, modifier.onGloballyPositioned { group.locate(it) }
            .then(if (motion) touch.trackingGestureModifier else Modifier),
            press = { if (motion) touch.pressProgress else 0f }, touch = { touch.normalizedPosition },
            group = group, contentOpacity = { group.contentOpacity }, content = content)
    }
}

/** 图形范围依据实际布局获得，销毁时立即移除，不改变子控件点击区。 */
@Composable
internal fun MochiGroupItem(
    group: MochiGroupState, modifier: Modifier, content: @Composable BoxScope.() -> Unit,
) {
    val token = remember { Any() }
    DisposableEffect(group, token) { onDispose { group.remove(token) } }
    Box(modifier.onGloballyPositioned { group.place(token, it) }, content = content)
}

internal const val MOCHI_GROUP_FUNCTIONS = """
uniform float groupEnabled;
uniform float groupCount;
uniform float4 groupBody0;
uniform float4 groupBody1;
uniform float4 groupBody2;
uniform float4 groupBody3;
uniform float mergeDistance;
float4 groupBody(int index) {
    if (index == 0) return groupBody0;
    if (index == 1) return groupBody1;
    if (index == 2) return groupBody2;
    return groupBody3;
}
float groupDistance(float2 p) {
    if (groupEnabled < 0.5) return glassBoundary(p, size * 0.5, cornerTile).z;
    float d = 1e5;
    for (int i = 0; i < 4; i++) {
        if (float(i) >= groupCount) break;
        float4 body = groupBody(i);
        float2 halfBody = body.zw * 0.5;
        float2 center = body.xy + halfBody - size * 0.5;
        float next = glassBoundary(p - center, halfBody, -min(halfBody.x, halfBody.y)).z;
        if (i == 0 || mergeDistance <= 0.0) d = min(d, next);
        else {
            float h = max(mergeDistance - abs(d - next), 0.0) / mergeDistance;
            d = min(d, next) - h * h * mergeDistance * 0.25;
        }
    }
    return d;
}
float3 materialBoundary(float2 p) {
    if (groupEnabled < 0.5) return glassBoundary(p, size * 0.5, cornerTile);
    float e = max(density * 0.25, 0.5);
    float2 n = float2(groupDistance(p + float2(e, 0.0)) - groupDistance(p - float2(e, 0.0)),
        groupDistance(p + float2(0.0, e)) - groupDistance(p - float2(0.0, e)));
    return float3(n / max(length(n), 0.001), groupDistance(p));
}
"""
