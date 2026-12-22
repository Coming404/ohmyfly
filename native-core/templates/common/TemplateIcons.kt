// 彩色标志只用于模版界面，图标槽独立于文字字号，图形不进入客户端配置。
package com.ohmyfly.templates

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ohmyfly.shapes.AppCorners

internal data class RuleGlyph(val vector: ImageVector, val ink: Color? = Color.Unspecified)

// 分类图标使用统一圆头线条，品牌图标使用独立填充。
internal fun glyph(key: String, path: String, ink: Color?): RuleGlyph {
    val brush = SolidColor(Color.Black)
    val vector = ImageVector.Builder(key, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes(path), fill = if (ink == null) null else brush,
            stroke = if (ink == null) brush else null, strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()
    return RuleGlyph(vector, ink)
}

// 多色轮廓不施加主题色，非方形标志保持纵横比。
internal fun multicolor(key: String, w: Float, h: Float, vararg paths: Pair<String, Color>): RuleGlyph {
    val side = maxOf(w, h)
    return RuleGlyph(ImageVector.Builder(key, 24.dp, 24.dp, side, side).apply {
        addGroup(translationX = (side - w) / 2, translationY = (side - h) / 2)
        for ((data, color) in paths) addPath(pathData = addPathNodes(data), fill = SolidColor(color))
        clearGroup()
    }.build())
}

// 颜色语义使用有限调色板，不把资产清单文本直接当作颜色解码。
private val routePalette = mapOf(
    "red" to Color(0xFFE04447), "green" to Color(0xFF168752), "blue" to Color(0xFF166CD4),
    "teal" to Color(0xFF00887F), "orange" to Color(0xFFE58116), "slate" to Color(0xFF475B70),
)

// 旧用户副本按稳定规则或资源标识加载，不要求重建现有模版。
@Composable
internal fun RuleRouteIcon(rule: Rule, size: Dp = 28.dp, resource: String? = null) {
    val icon = RuleArt.lookup(resource ?: rule.id) ?: RuleArt.lookup(when {
        rule.domain.isNotEmpty() -> "custom"
        rule.icon != "file" -> rule.icon
        else -> "file"
    }) ?: RuleArt.lookup("file")!!
    val category = icon.ink == null
    val surface = if (category) routePalette[rule.color] ?: routePalette.getValue("slate") else Color.White
    val foreground = icon.ink ?: Color.White
    Box(Modifier.size(size).background(surface, AppCorners.tile(size)), contentAlignment = Alignment.Center) {
        Image(icon.vector, null, Modifier.size(size * if (category) .69f else .76f),
            colorFilter = if (foreground == Color.Unspecified) null else ColorFilter.tint(foreground))
    }
}

// 远程域名、IP 和混合规则明确使用不同彩色类别标记。
@Composable
internal fun FeedIcon(feed: Feed, size: Dp = 28.dp) {
    RuleRouteIcon(Rule(feed.name, "", id = feed.id, icon = feed.behavior,
        color = when (feed.behavior) { "ipcidr" -> "teal"; "domain" -> "blue"; else -> "orange" }), size)
}

// 图像只从打包资源加载；缺失的清单图标以资源名作为错误信息，尽早失败。
@Composable
internal expect fun ClientArtwork(key: String, modifier: Modifier)

@Composable
internal fun ClientIcon(client: Client, modifier: Modifier = Modifier.size(30.dp)) {
    Box(modifier.clip(AppCorners.tile(30.dp)).background(Color.White).padding(3.dp),
        contentAlignment = Alignment.Center) {
        ClientArtwork(client.icon, Modifier.fillMaxSize())
    }
}
